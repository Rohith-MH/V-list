package com.vlist.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Default offline-first SpeechEngine backed by Android's SpeechRecognizer.
 * Prefers on-device segmented recognition on API 33+, falling back to EXTRA_PREFER_OFFLINE
 * with auto-restart across pauses on older API levels.
 */
class AndroidSpeechEngine(context: Context) : SpeechEngine {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var listener: SpeechEngine.Listener? = null
    private var usingSegmentedSession = false

    private val collectedSegments = mutableListOf<String>()
    private var latestPartial: String = ""
    private var isActive = false
    private var stopRequested = false

    private val hardTimeoutRunnable = Runnable {
        if (!isActive) return@Runnable
        stopRequested = true
        finishFromStop()
    }

    private val stopFallbackRunnable = Runnable {
        if (!isActive) return@Runnable
        finishFromStop()
    }

    override fun isAvailable(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context) ||
                SpeechRecognizer.isRecognitionAvailable(context)
        } else {
            SpeechRecognizer.isRecognitionAvailable(context)
        }
    }

    override fun start(listener: SpeechEngine.Listener) {
        destroyRecognizerOnly()
        this.listener = listener
        collectedSegments.clear()
        latestPartial = ""
        stopRequested = false

        if (!isAvailable(appContext)) {
            isActive = false
            listener.onError(SpeechEngine.SpeechError.OFFLINE_UNAVAILABLE)
            return
        }

        val useOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        usingSegmentedSession = useOnDevice

        val created = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
        } else {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }
        created.setRecognitionListener(recognitionListener)
        recognizer = created

        isActive = true
        mainHandler.removeCallbacks(hardTimeoutRunnable)
        mainHandler.postDelayed(hardTimeoutRunnable, HARD_OVERALL_TIMEOUT_MS)

        startListeningInternal()
    }

    override fun stop() {
        if (!isActive) return
        stopRequested = true
        try {
            recognizer?.stopListening()
        } catch (_: RuntimeException) {
            finishFromStop()
            return
        }
        // Guard against recognizers that fail to fire onResults/onEndOfSegmentedSession on stop.
        mainHandler.removeCallbacks(stopFallbackRunnable)
        mainHandler.postDelayed(stopFallbackRunnable, STOP_GRACE_MS)
    }

    override fun destroy() {
        isActive = false
        listener = null
        mainHandler.removeCallbacks(hardTimeoutRunnable)
        mainHandler.removeCallbacks(stopFallbackRunnable)
        destroyRecognizerOnly()
    }

    private fun destroyRecognizerOnly() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: RuntimeException) {
            // Ignore vendor recognizer teardown errors.
        }
        recognizer = null
    }

    private fun startListeningInternal() {
        if (!isActive) return
        val intent = buildRecognizerIntent(usingSegmentedSession)
        try {
            recognizer?.startListening(intent)
        } catch (_: RuntimeException) {
            completeWithError(SpeechEngine.SpeechError.RECOGNIZER_ERROR)
        }
    }

    private fun buildRecognizerIntent(segmented: Boolean): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE_TAG)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANGUAGE_TAG)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            // Generous silence thresholds because the user often pauses mid-thought.
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                COMPLETE_SILENCE_MS
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                POSSIBLY_COMPLETE_SILENCE_MS
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                MIN_SPEECH_MS
            )
            if (segmented && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(
                    RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS
                )
            }
        }
    }

    private fun finishFromStop() {
        if (!isActive) return
        if (collectedSegments.isEmpty() && latestPartial.isNotBlank()) {
            collectedSegments.add(latestPartial)
        }
        if (collectedSegments.isNotEmpty()) {
            completeWithSegments()
        } else {
            completeWithError(SpeechEngine.SpeechError.NO_SPEECH)
        }
    }

    private fun completeWithSegments() {
        val currentListener = listener
        val snapshot = collectedSegments.toList()
        isActive = false
        mainHandler.removeCallbacks(hardTimeoutRunnable)
        mainHandler.removeCallbacks(stopFallbackRunnable)
        destroyRecognizerOnly()
        currentListener?.onCompleted(snapshot)
    }

    private fun completeWithError(error: SpeechEngine.SpeechError) {
        val currentListener = listener
        isActive = false
        mainHandler.removeCallbacks(hardTimeoutRunnable)
        mainHandler.removeCallbacks(stopFallbackRunnable)
        destroyRecognizerOnly()
        currentListener?.onError(error)
    }

    private fun notifyDisplayPreview() {
        val previewParts = buildList {
            addAll(collectedSegments)
            if (latestPartial.isNotBlank()) add(latestPartial)
        }
        listener?.onPartialText(previewParts.joinToString("\n"))
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (isActive) {
                listener?.onListeningStarted()
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isActive) return
            val top = extractTopText(partialResults)
            if (!top.isNullOrBlank()) {
                latestPartial = top
                notifyDisplayPreview()
            }
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            if (!isActive) return
            val top = extractTopText(segmentResults)
            if (!top.isNullOrBlank()) {
                collectedSegments.add(top)
                latestPartial = ""
                notifyDisplayPreview()
            }
        }

        override fun onEndOfSegmentedSession() {
            if (!isActive) return
            if (collectedSegments.isEmpty() && latestPartial.isNotBlank()) {
                collectedSegments.add(latestPartial)
            }
            if (collectedSegments.isNotEmpty()) {
                completeWithSegments()
            } else {
                completeWithError(SpeechEngine.SpeechError.NO_SPEECH)
            }
        }

        override fun onResults(results: Bundle?) {
            if (!isActive) return
            val top = extractTopText(results)
            if (!top.isNullOrBlank()) {
                collectedSegments.add(top)
                latestPartial = ""
                notifyDisplayPreview()
            }
            if (usingSegmentedSession || stopRequested) {
                if (collectedSegments.isNotEmpty()) {
                    completeWithSegments()
                } else {
                    completeWithError(SpeechEngine.SpeechError.NO_SPEECH)
                }
            } else {
                // Pre-API 33 fallback: restart listening after a pause until Stop or timeout.
                startListeningInternal()
            }
        }

        override fun onError(error: Int) {
            if (!isActive) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (collectedSegments.isNotEmpty()) {
                        completeWithSegments()
                    } else if (latestPartial.isNotBlank() && stopRequested) {
                        collectedSegments.add(latestPartial)
                        completeWithSegments()
                    } else {
                        completeWithError(SpeechEngine.SpeechError.NO_SPEECH)
                    }
                }

                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> {
                    completeWithError(SpeechEngine.SpeechError.OFFLINE_UNAVAILABLE)
                }

                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    completeWithError(SpeechEngine.SpeechError.PERMISSION_DENIED)
                }

                else -> {
                    if (collectedSegments.isNotEmpty() && stopRequested) {
                        completeWithSegments()
                    } else {
                        completeWithError(SpeechEngine.SpeechError.RECOGNIZER_ERROR)
                    }
                }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun extractTopText(bundle: Bundle?): String? {
        val matches = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        return matches?.firstOrNull()?.trim()
    }

    companion object {
        private const val LANGUAGE_TAG = "en-IN"
        private const val COMPLETE_SILENCE_MS = 3500L
        private const val POSSIBLY_COMPLETE_SILENCE_MS = 3000L
        private const val MIN_SPEECH_MS = 1500L
        private const val HARD_OVERALL_TIMEOUT_MS = 25_000L
        private const val STOP_GRACE_MS = 1500L
    }
}
