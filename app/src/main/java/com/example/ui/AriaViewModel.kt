package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiStreamChunk
import com.example.data.AriaAiRepository
import com.example.domain.LocalCommandResolver
import com.example.domain.LocalCommandResult
import com.example.domain.PersianCalendarHelper
import com.example.domain.WakePhraseMatcher
import com.example.voice.AriaSpeechCallbacks
import com.example.voice.AriaSpeechManager
import com.example.voice.AriaTtsManager
import com.example.voice.SpeechListenMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "AriaViewModel"

class AriaViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = AriaAiRepository()

    private val _uiState = MutableStateFlow(AriaUiState())
    val uiState: StateFlow<AriaUiState> = _uiState.asStateFlow()

    private var activeInferenceJob: Job? = null
    private var postTtsListenJob: Job? = null

    private val ttsManager = AriaTtsManager(
        context = application,
        onSpeakingChanged = { speaking ->
            _uiState.update { it.copy(isSpeakingTts = speaking) }
        }
    )

    private val speechManager = AriaSpeechManager(
        context = application,
        callbacks = object : AriaSpeechCallbacks {
            override fun onModeChanged(mode: SpeechListenMode) {
                _uiState.update { it.copy(speechMode = mode) }
            }

            override fun onRmsChanged(normalizedLevel: Float) {
                _uiState.update { it.copy(rmsLevel = normalizedLevel) }
            }

            override fun onPartialTranscript(text: String) {
                _uiState.update {
                    it.copy(
                        activeQuery = text,
                        answerState = AriaAnswerState.ListeningCommand(text)
                    )
                }
            }

            override fun onWakePhraseDetected(trailingCommand: String) {
                Log.d(TAG, "Wake phrase detected! trailingCommand='$trailingCommand'")
                onWakeTriggered(trailingCommand)
            }

            override fun onCommandRecognized(command: String) {
                processUserQuestion(command)
            }

            override fun onCommandListenFailed(message: String) {
                _uiState.update {
                    it.copy(
                        answerState = AriaAnswerState.Error(message)
                    )
                }
            }

            override fun onSpeechAvailabilityChanged(available: Boolean) {
                _uiState.update { it.copy(isSpeechAvailable = available) }
            }
        }
    )

    init {
        speechManager.isRecognitionAvailable()
        startClockTicker()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                _uiState.update { it.copy(currentDateTime = PersianCalendarHelper.now()) }
                delay(1000L)
            }
        }
    }

    fun onMicPermissionUpdated(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted) }
        if (granted && _uiState.value.wakeListeningEnabled && !_uiState.value.isPopupVisible) {
            speechManager.startWakeWordListening()
        } else if (!granted) {
            speechManager.stopListening()
        }
    }

    fun setWakeListeningEnabled(enabled: Boolean) {
        _uiState.update { it.copy(wakeListeningEnabled = enabled) }
        if (enabled && _uiState.value.hasMicPermission && !_uiState.value.isPopupVisible) {
            speechManager.startWakeWordListening()
        } else if (!enabled && _uiState.value.speechMode == SpeechListenMode.WAKE_WORD) {
            speechManager.stopListening()
        }
    }

    fun toggleTts() {
        val next = !_uiState.value.ttsEnabled
        _uiState.update { it.copy(ttsEnabled = next) }
        if (!next) {
            ttsManager.stop()
        }
    }

    fun onDraftInputChanged(text: String) {
        _uiState.update { it.copy(draftInput = text) }
    }

    fun onAssistIntentLaunched() {
        onWakeTriggered(trailingCommand = "")
    }

    fun simulateWakePhrase() {
        onWakeTriggered(trailingCommand = "")
    }

    private fun onWakeTriggered(trailingCommand: String) {
        activeInferenceJob?.cancel()
        postTtsListenJob?.cancel()
        ttsManager.stop()

        if (trailingCommand.isNotBlank()) {
            _uiState.update {
                it.copy(
                    isPopupVisible = true,
                    activeQuery = trailingCommand
                )
            }
            processUserQuestion(trailingCommand)
        } else {
            _uiState.update {
                it.copy(
                    isPopupVisible = true,
                    activeQuery = "",
                    answerState = AriaAnswerState.ListeningGreeting
                )
            }
            if (_uiState.value.hasMicPermission && _uiState.value.isSpeechAvailable) {
                if (_uiState.value.ttsEnabled) {
                    ttsManager.speak("بله، در خدمتم!")
                    postTtsListenJob = viewModelScope.launch {
                        delay(1100L)
                        if (_uiState.value.isPopupVisible &&
                            _uiState.value.answerState is AriaAnswerState.ListeningGreeting
                        ) {
                            startActiveCommandListening()
                        }
                    }
                } else {
                    startActiveCommandListening()
                }
            }
        }
    }

    fun startActiveCommandListening() {
        if (!_uiState.value.hasMicPermission) {
            _uiState.update {
                it.copy(
                    isPopupVisible = true,
                    answerState = AriaAnswerState.Error("برای پرسش صوتی، دسترسی میکروفون را فعال کنید.")
                )
            }
            return
        }
        activeInferenceJob?.cancel()
        postTtsListenJob?.cancel()
        ttsManager.stop()
        _uiState.update {
            it.copy(
                isPopupVisible = true,
                activeQuery = "",
                answerState = AriaAnswerState.ListeningCommand("")
            )
        }
        speechManager.startCommandListening()
    }

    fun submitTextInput(rawText: String = _uiState.value.draftInput) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        _uiState.update { it.copy(draftInput = "") }
        val wakeMatch = WakePhraseMatcher.match(trimmed)
        if (wakeMatch.detected) {
            onWakeTriggered(wakeMatch.trailingCommand)
            return
        }
        processUserQuestion(trimmed)
    }

    fun askQuickQuestion(question: String) {
        processUserQuestion(question)
    }

    fun openHistoryTurn(turn: ConversationTurn) {
        ttsManager.stop()
        speechManager.stopListening()
        _uiState.update {
            it.copy(
                isPopupVisible = true,
                activeQuery = turn.question,
                answerState = turn.answerState
            )
        }
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList()) }
    }

    fun dismissPopup() {
        activeInferenceJob?.cancel()
        postTtsListenJob?.cancel()
        ttsManager.stop()
        if (_uiState.value.speechMode == SpeechListenMode.COMMAND) {
            speechManager.stopListening()
        }
        _uiState.update { it.copy(isPopupVisible = false) }
        if (_uiState.value.wakeListeningEnabled && _uiState.value.hasMicPermission) {
            speechManager.startWakeWordListening()
        }
    }

    fun resumeStandbyWakeIfNeeded() {
        val state = _uiState.value
        if (!state.isPopupVisible && state.wakeListeningEnabled && state.hasMicPermission &&
            state.speechMode == SpeechListenMode.IDLE
        ) {
            speechManager.startWakeWordListening()
        }
    }

    fun pauseSpeechOnBackground() {
        if (_uiState.value.speechMode != SpeechListenMode.IDLE) {
            speechManager.stopListening()
        }
        ttsManager.stop()
    }

    private fun processUserQuestion(rawQuestion: String) {
        val cleanQuestion = rawQuestion.trim()
        if (cleanQuestion.isEmpty()) return

        activeInferenceJob?.cancel()
        postTtsListenJob?.cancel()
        ttsManager.stop()
        speechManager.stopListening()

        // Strip leading wake phrase if the user repeated it
        val wakeCheck = WakePhraseMatcher.match(cleanQuestion)
        val effectiveQuestion = if (wakeCheck.detected && wakeCheck.trailingCommand.isNotBlank()) {
            wakeCheck.trailingCommand
        } else {
            cleanQuestion
        }

        _uiState.update {
            it.copy(
                isPopupVisible = true,
                activeQuery = effectiveQuestion,
                answerState = AriaAnswerState.Thinking
            )
        }

        val localResult = LocalCommandResolver.resolve(effectiveQuestion)
        if (localResult != null) {
            val resolvedState = when (localResult) {
                is LocalCommandResult.TimeReply -> AriaAnswerState.TimeResult(
                    info = localResult.info,
                    spokenSummary = localResult.spokenText
                )
                is LocalCommandResult.DateReply -> AriaAnswerState.DateResult(
                    info = localResult.info,
                    spokenSummary = localResult.spokenText
                )
                is LocalCommandResult.IdentityReply -> AriaAnswerState.TextResult(
                    title = localResult.headline,
                    body = localResult.spokenText,
                    isLocal = true
                )
            }
            val spoken = when (localResult) {
                is LocalCommandResult.TimeReply -> localResult.spokenText
                is LocalCommandResult.DateReply -> localResult.spokenText
                is LocalCommandResult.IdentityReply -> localResult.spokenText
            }
            _uiState.update { it.copy(answerState = resolvedState) }
            recordTurn(effectiveQuestion, spoken, resolvedState)
            if (_uiState.value.ttsEnabled) {
                ttsManager.speak(spoken)
            }
            return
        }

        activeInferenceJob = viewModelScope.launch {
            try {
                var finalAnswer = ""
                aiRepository.askAriaStream(effectiveQuestion).collect { chunk ->
                    when (chunk) {
                        is AiStreamChunk.Delta -> {
                            finalAnswer = chunk.accumulatedText
                            _uiState.update {
                                it.copy(answerState = AriaAnswerState.Streaming(chunk.accumulatedText))
                            }
                        }
                        is AiStreamChunk.Completed -> {
                            finalAnswer = chunk.fullText
                        }
                    }
                }
                if (finalAnswer.isNotBlank()) {
                    val resultState = AriaAnswerState.TextResult(body = finalAnswer)
                    _uiState.update { it.copy(answerState = resultState) }
                    recordTurn(effectiveQuestion, finalAnswer, resultState)
                    if (_uiState.value.ttsEnabled) {
                        ttsManager.speak(finalAnswer)
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            answerState = AriaAnswerState.Error("پاسخی از مدل دریافت نشد. لطفاً دوباره امتحان کنید.")
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out after fallback", e)
                _uiState.update {
                    it.copy(
                        answerState = AriaAnswerState.Error("زمان پاسخ‌گویی به پایان رسید. اتصال اینترنت را بررسی کرده و دوباره تلاش کنید.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI inference failed", e)
                _uiState.update {
                    it.copy(
                        answerState = AriaAnswerState.Error(
                            e.localizedMessage ?: "خطا در برقراری ارتباط با هوش مصنوعی رخ داد."
                        )
                    )
                }
            }
        }
    }

    private fun recordTurn(question: String, preview: String, state: AriaAnswerState) {
        val turn = ConversationTurn(
            id = UUID.randomUUID().toString(),
            question = question,
            answerPreview = preview,
            timestampLabel = PersianCalendarHelper.now().timeFormatted24,
            answerState = state
        )
        _uiState.update { current ->
            current.copy(history = (listOf(turn) + current.history).take(15))
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechManager.destroy()
        ttsManager.release()
    }
}
