package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.domain.WakePhraseMatcher

private const val TAG = "AriaSpeechManager"

enum class SpeechListenMode {
    IDLE,
    WAKE_WORD,
    COMMAND
}

interface AriaSpeechCallbacks {
    fun onModeChanged(mode: SpeechListenMode)
    fun onRmsChanged(normalizedLevel: Float)
    fun onPartialTranscript(text: String)
    fun onWakePhraseDetected(trailingCommand: String)
    fun onCommandRecognized(command: String)
    fun onCommandListenFailed(message: String)
    fun onSpeechAvailabilityChanged(available: Boolean)
}

class AriaSpeechManager(
    context: Context,
    private val callbacks: AriaSpeechCallbacks
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentMode: SpeechListenMode = SpeechListenMode.IDLE
    private var wakeHandledInCurrentSession = false
    private var consecutiveErrors = 0
    private var isDestroyed = false

    fun isRecognitionAvailable(): Boolean {
        val available = SpeechRecognizer.isRecognitionAvailable(appContext)
        callbacks.onSpeechAvailabilityChanged(available)
        return available
    }

    fun startWakeWordListening() {
        mainHandler.post {
            if (isDestroyed) return@post
            if (!isRecognitionAvailable()) {
                currentMode = SpeechListenMode.IDLE
                callbacks.onModeChanged(SpeechListenMode.IDLE)
                return@post
            }
            currentMode = SpeechListenMode.WAKE_WORD
            consecutiveErrors = 0
            callbacks.onModeChanged(SpeechListenMode.WAKE_WORD)
            startRecognizerSession()
        }
    }

    fun startCommandListening() {
        mainHandler.post {
            if (isDestroyed) return@post
            if (!isRecognitionAvailable()) {
                currentMode = SpeechListenMode.IDLE
                callbacks.onModeChanged(SpeechListenMode.IDLE)
                callbacks.onCommandListenFailed("سرویس تشخیص گفتار در این دستگاه فعال نیست. می‌توانید سوال خود را تایپ کنید.")
                return@post
            }
            currentMode = SpeechListenMode.COMMAND
            consecutiveErrors = 0
            callbacks.onModeChanged(SpeechListenMode.COMMAND)
            startRecognizerSession()
        }
    }

    fun stopListening() {
        mainHandler.post {
            mainHandler.removeCallbacksAndMessages(null)
            currentMode = SpeechListenMode.IDLE
            callbacks.onModeChanged(SpeechListenMode.IDLE)
            callbacks.onRmsChanged(0f)
            try {
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error cancelling SpeechRecognizer", e)
            }
        }
    }

    fun destroy() {
        isDestroyed = true
        mainHandler.post {
            mainHandler.removeCallbacksAndMessages(null)
            currentMode = SpeechListenMode.IDLE
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (e: Exception) {
                Log.w(TAG, "Error destroying SpeechRecognizer", e)
            }
            speechRecognizer = null
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer {
        val existing = speechRecognizer
        if (existing != null) return existing
        val created = SpeechRecognizer.createSpeechRecognizer(appContext)
        created.setRecognitionListener(listener)
        speechRecognizer = created
        return created
    }

    private fun recreateRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun startRecognizerSession() {
        mainHandler.removeCallbacksAndMessages(null)
        if (isDestroyed || currentMode == SpeechListenMode.IDLE) return

        wakeHandledInCurrentSession = false
        try {
            val recognizer = ensureRecognizer()
            recognizer.cancel()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start listening", e)
            if (currentMode == SpeechListenMode.COMMAND) {
                currentMode = SpeechListenMode.IDLE
                callbacks.onModeChanged(SpeechListenMode.IDLE)
                callbacks.onCommandListenFailed("امکان فعال‌سازی میکروفون وجود ندارد.")
            } else {
                scheduleWakeRestart(1200L)
            }
        }
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        if (isDestroyed || currentMode != SpeechListenMode.WAKE_WORD) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (!isDestroyed && currentMode == SpeechListenMode.WAKE_WORD) {
                startRecognizerSession()
            }
        }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            consecutiveErrors = 0
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            // Normalize SpeechRecognizer rmsdB (-2..10 typical) to 0f..1f
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            callbacks.onRmsChanged(normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            callbacks.onRmsChanged(0f)
        }

        override fun onError(error: Int) {
            callbacks.onRmsChanged(0f)
            if (isDestroyed || currentMode == SpeechListenMode.IDLE) return

            if (currentMode == SpeechListenMode.WAKE_WORD) {
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        consecutiveErrors = 0
                        scheduleWakeRestart(350L)
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        recreateRecognizer()
                        scheduleWakeRestart(700L)
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        currentMode = SpeechListenMode.IDLE
                        callbacks.onModeChanged(SpeechListenMode.IDLE)
                    }
                    else -> {
                        consecutiveErrors++
                        if (consecutiveErrors >= 5) {
                            Log.w(TAG, "Too many consecutive speech errors ($error); pausing wake listener")
                            currentMode = SpeechListenMode.IDLE
                            callbacks.onModeChanged(SpeechListenMode.IDLE)
                        } else {
                            recreateRecognizer()
                            scheduleWakeRestart(1000L * consecutiveErrors)
                        }
                    }
                }
            } else if (currentMode == SpeechListenMode.COMMAND) {
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدایی شنیده نشد. دوباره امتحان کنید یا سوالتان را بنویسید."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "برای تشخیص گفتار اتصال اینترنت برقرار نشد."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "دسترسی میکروفون داده نشده است."
                    SpeechRecognizer.ERROR_AUDIO -> "خطا در دریافت صدا از میکروفون."
                    else -> "خطا در تشخیص گفتار. دوباره تلاش کنید."
                }
                currentMode = SpeechListenMode.IDLE
                callbacks.onModeChanged(SpeechListenMode.IDLE)
                callbacks.onCommandListenFailed(message)
            }
        }

        override fun onResults(results: Bundle?) {
            callbacks.onRmsChanged(0f)
            if (isDestroyed || currentMode == SpeechListenMode.IDLE) return

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            if (currentMode == SpeechListenMode.WAKE_WORD) {
                if (wakeHandledInCurrentSession) return
                for (candidate in matches) {
                    val match = WakePhraseMatcher.match(candidate)
                    if (match.detected) {
                        wakeHandledInCurrentSession = true
                        currentMode = SpeechListenMode.IDLE
                        callbacks.onModeChanged(SpeechListenMode.IDLE)
                        callbacks.onWakePhraseDetected(match.trailingCommand)
                        return
                    }
                }
                scheduleWakeRestart(300L)
            } else if (currentMode == SpeechListenMode.COMMAND) {
                val best = matches.firstOrNull()?.trim().orEmpty()
                currentMode = SpeechListenMode.IDLE
                callbacks.onModeChanged(SpeechListenMode.IDLE)
                if (best.isNotEmpty()) {
                    callbacks.onCommandRecognized(best)
                } else {
                    callbacks.onCommandListenFailed("متوجه نشدم. لطفاً دوباره بپرسید.")
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (isDestroyed || currentMode == SpeechListenMode.IDLE) return
            val partials = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val text = partials.firstOrNull()?.trim().orEmpty()
            if (text.isEmpty()) return

            if (currentMode == SpeechListenMode.WAKE_WORD) {
                if (!wakeHandledInCurrentSession) {
                    for (candidate in partials) {
                        val match = WakePhraseMatcher.match(candidate)
                        if (match.detected) {
                            // Only auto-trigger immediately if user paused or has no trailing word still forming
                            // Wait slightly or trigger if phrase is exact "سلام آریا"
                            if (match.trailingCommand.isEmpty()) {
                                wakeHandledInCurrentSession = true
                                try {
                                    speechRecognizer?.stopListening()
                                } catch (_: Exception) {
                                }
                                currentMode = SpeechListenMode.IDLE
                                callbacks.onModeChanged(SpeechListenMode.IDLE)
                                callbacks.onWakePhraseDetected("")
                                return
                            }
                        }
                    }
                }
            } else if (currentMode == SpeechListenMode.COMMAND) {
                callbacks.onPartialTranscript(text)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
