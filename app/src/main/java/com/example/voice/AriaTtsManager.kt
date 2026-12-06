package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

private const val TAG = "AriaTtsManager"

class AriaTtsManager(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onUtteranceFinished: () -> Unit = {}
) {
    private var tts: TextToSpeech? = null
    private var isReady = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val persianLocale = Locale("fa", "IR")
                val langResult = tts?.setLanguage(persianLocale)
                isReady = langResult != TextToSpeech.LANG_MISSING_DATA &&
                    langResult != TextToSpeech.LANG_NOT_SUPPORTED
                if (!isReady) {
                    Log.w(TAG, "Persian TTS voice not available on device (code=$langResult)")
                } else {
                    tts?.setSpeechRate(1.02f)
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onSpeakingChanged(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeakingChanged(false)
                        onUtteranceFinished()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onSpeakingChanged(false)
                        onUtteranceFinished()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onSpeakingChanged(false)
                        onUtteranceFinished()
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    fun speak(text: String) {
        val clean = text
            .replace("**", "")
            .replace("*", "")
            .replace("#", "")
            .trim()
        if (!isReady || clean.isEmpty()) {
            onSpeakingChanged(false)
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        onSpeakingChanged(false)
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isReady = false
    }
}
