package com.example.data

import android.util.Log
import com.example.domain.PersianCalendarHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AriaAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiStreamChunk {
    data class Delta(val accumulatedText: String) : AiStreamChunk
    data class Completed(val fullText: String) : AiStreamChunk
}

class AriaAiRepository {

    private val sharedSystemInstruction = content {
        text(
            """
            شما «آریا» هستید؛ یک دستیار صوتی هوشمند، مودب، دقیق و سریع برای گوشی موبایل.
            قوانین پاسخ‌گویی:
            1. به زبان فارسی روان، طبیعی و محترمانه پاسخ دهید (مگر آنکه کاربر به زبان دیگری بپرسد).
            2. پاسخ‌ها کوتاه، دقیق، ساختاریافته و مناسب خواندن روی صفحه موبایل و پخش صوتی باشند (معمولاً ۲ تا ۵ جمله شفاف، مگر اینکه توضیح بیشتر خواسته شده باشد).
            3. از علائم Markdown پیچیده مثل جدول یا کدهای سنگین بدون نیاز استفاده نکنید تا متن برای خواندن صوتی هم زیبا باشد.
            4. اگر سوالی درباره زمان، تاریخ یا روز هفته است، از اطلاعات دقیق زمان و تاریخ فعلی که در پیام همراه ارسال می‌شود استفاده کنید.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sharedSystemInstruction
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun askAriaStream(question: String): Flow<AiStreamChunk> = flow {
        val now = PersianCalendarHelper.now()
        val contextualPrompt = """
            [اطلاعات لحظه‌ای دستگاه: تاریخ شمسی ${now.jalaliFormatted}، فصل ${now.seasonName}، تاریخ میلادی ${now.gregorianFormatted}، ساعت ${now.timeFormatted24} (${now.timeSpokenPersian})]
            پرسش کاربر: $question
        """.trimIndent()

        val accumulated = StringBuilder()
        var lastEmittedLength = 0

        val finalText = runWithFallback { model ->
            accumulated.clear()
            lastEmittedLength = 0
            model.generateContentStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    if (accumulated.length > lastEmittedLength) {
                        lastEmittedLength = accumulated.length
                        emit(AiStreamChunk.Delta(accumulated.toString()))
                    }
                }
            }
            accumulated.toString()
        }

        emit(AiStreamChunk.Completed(finalText))
    }
}
