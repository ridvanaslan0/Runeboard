// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.runeboard.keyboard.R

/**
 * Voice typing through Android's own speech recogniser. The keyboard only starts it
 * while the microphone button is on; partial words are shown on screen and the final
 * text is typed into the editor. With [offline] the phone is asked to use its
 * downloaded offline speech pack when there is one.
 */
class VoiceInput(private val context: Context) {

    interface Listener {
        fun onVoiceListening()
        fun onVoicePartial(text: String)
        fun onVoiceResult(text: String)
        /** A string resource to show as a toast. */
        fun onVoiceError(message: Int)
    }

    private var recognizer: SpeechRecognizer? = null
    private var active = false

    fun start(listener: Listener, languageTag: String, offline: Boolean): Boolean {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
        stop()
        val speech = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        recognizer = speech
        active = true
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onError(error: Int) {
                if (!active) return
                val message = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission_needed
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_no_match
                    else -> R.string.voice_failed
                }
                stop()
                listener.onVoiceError(message)
            }

            override fun onResults(results: Bundle?) {
                if (!active) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                stop()
                if (text.isEmpty()) listener.onVoiceError(R.string.voice_no_match)
                else listener.onVoiceResult(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!active) return
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                listener.onVoicePartial(text)
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (languageTag.isNotEmpty()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            if (offline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        return try {
            speech.startListening(intent)
            listener.onVoiceListening()
            true
        } catch (_: Exception) {
            stop()
            listener.onVoiceError(R.string.voice_failed)
            false
        }
    }

    fun stop() {
        active = false
        val speech = recognizer ?: return
        recognizer = null
        runCatching { speech.cancel() }
        runCatching { speech.destroy() }
    }

    fun destroy() = stop()
}
