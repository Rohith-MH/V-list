package com.vlist.app.speech

import android.content.Context

/**
 * Abstraction over speech-to-text so the underlying recognizer (e.g. Android SpeechRecognizer
 * or a future Vosk engine) can be swapped without touching MicActivity.
 */
interface SpeechEngine {

    interface Listener {
        fun onListeningStarted()
        fun onPartialText(text: String)
        fun onCompleted(segments: List<String>)
        fun onError(error: SpeechError)
    }

    enum class SpeechError {
        OFFLINE_UNAVAILABLE,
        NO_SPEECH,
        PERMISSION_DENIED,
        RECOGNIZER_ERROR
    }

    fun isAvailable(context: Context): Boolean
    fun start(listener: Listener)
    fun stop()
    fun destroy()
}
