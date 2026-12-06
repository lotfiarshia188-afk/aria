package com.example.ui

import com.example.domain.PersianCalendarHelper
import com.example.domain.PersianDateTimeInfo
import com.example.voice.SpeechListenMode

sealed interface AriaAnswerState {
    data object ListeningGreeting : AriaAnswerState
    data class ListeningCommand(val partialText: String) : AriaAnswerState
    data object Thinking : AriaAnswerState
    data class Streaming(val text: String) : AriaAnswerState
    data class TimeResult(
        val info: PersianDateTimeInfo,
        val spokenSummary: String
    ) : AriaAnswerState
    data class DateResult(
        val info: PersianDateTimeInfo,
        val spokenSummary: String
    ) : AriaAnswerState
    data class TextResult(
        val title: String? = null,
        val body: String,
        val isLocal: Boolean = false
    ) : AriaAnswerState
    data class Error(val message: String) : AriaAnswerState
}

data class ConversationTurn(
    val id: String,
    val question: String,
    val answerPreview: String,
    val timestampLabel: String,
    val answerState: AriaAnswerState
)

data class AriaUiState(
    val currentDateTime: PersianDateTimeInfo = PersianCalendarHelper.now(),
    val hasMicPermission: Boolean = false,
    val isSpeechAvailable: Boolean = true,
    val wakeListeningEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val speechMode: SpeechListenMode = SpeechListenMode.IDLE,
    val rmsLevel: Float = 0f,
    val isSpeakingTts: Boolean = false,
    val isPopupVisible: Boolean = false,
    val activeQuery: String = "",
    val answerState: AriaAnswerState = AriaAnswerState.ListeningGreeting,
    val draftInput: String = "",
    val history: List<ConversationTurn> = emptyList()
)
