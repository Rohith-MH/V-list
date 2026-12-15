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
import com.vlist.app.data.VListPrefs
import com.vlist.app.domain.TaskSplitter

/**
 * Default offline-first SpeechEngine backed by Android's SpeechRecognizer.
 * Prefers on-device segmented recognition on API 33+ (using en-IN or an installed English
 * fallback), and falls back to standard SpeechRecognizer with EXTRA_PREFER_OFFLINE when needed.
 * Keeps listening across long pauses until the user speaks "done", taps Stop, or hits timeout.
 */
class AndroidSpeechEngine(context: Context) : SpeechEngine {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var listener: SpeechEngine.Listener? = null
    private var usingSegmentedSession = false
    private var triedAltEnglish = false
    private var triedLegacyFallback = false
    private var startupRetries = 0
    private var currentLocale = OfflineSpeechChecker.PRIMARY_LOCALE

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

    private val restartRunnable = Runnable {
        if (!isActive || stopRequested) return@Runnable
        startListeningInternal()
    }

    // Short debounce when "done" appears in partials so finalization feels responsive
    // without triggering mid-word if the recognizer revises the hypothesis.
    private val donePartialRunnable = Runnable {
        if (!isActive || stopRequested) return@Runnable
        if (TaskSplitter.containsDone(latestPartial)) {
            stopRequested = true
            val beforeDone = TaskSplitter.textBeforeDone(latestPartial).trim()
            latestPartial = ""
            if (beforeDone.isNotEmpty()) {
                collectedSegments.add(beforeDone)
            }
            completeOrNoSpeech()
        }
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
        triedAltEnglish = false
        triedLegacyFallback = false
        startupRetries = 0
        currentLocale = OfflineSpeechChecker.PRIMARY_LOCALE

        if (!isAvailable(appContext)) {
            isActive = false
            listener.onError(SpeechEngine.SpeechError.OFFLINE_UNAVAILABLE)
            return
        }

        isActive = true
        mainHandler.removeCallbacksAndMessages(null)
        val timeoutMs = VListPrefs(appContext).getListeningTimeout().seconds * 1000L
        mainHandler.postDelayed(hardTimeoutRunnable, timeoutMs)

        // Start directly with one recognizer to avoid IPC teardown races with a preflight check.
        val canUseOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        if (!canUseOnDevice) {
            triedLegacyFallback = true
        }
        beginSession(onDevice = canUseOnDevice)
    }

    private fun beginSession(onDevice: Boolean) {
        if (!isActive || stopRequested) return
        destroyRecognizerOnly()
        usingSegmentedSession = onDevice

        val created = try {
            if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
        } catch (_: RuntimeException) {
            completeWithError(SpeechEngine.SpeechError.RECOGNIZER_ERROR)
            return
        }
        created.setRecognitionListener(recognitionListener)
        recognizer = created
        startListeningInternal()
    }

    override fun stop() {
        if (!isActive) return
        stopRequested = true
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(donePartialRunnable)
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
        mainHandler.removeCallbacksAndMessages(null)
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
        if (!isActive || stopRequested) return
        val intent = buildRecognizerIntent(usingSegmentedSession)
        try {
            recognizer?.startListening(intent)
        } catch (_: RuntimeException) {
            completeWithError(SpeechEngine.SpeechError.RECOGNIZER_ERROR)
        }
    }

    private fun scheduleRestart(delayMs: Long = RESTART_DELAY_MS) {
        if (!isActive || stopRequested) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun buildRecognizerIntent(segmented: Boolean): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLocale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLocale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            // Treat long pauses as natural breaks between tasks without closing the session.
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

    private fun flushLatestPartialIfAny() {
        val pending = latestPartial.trim()
        if (pending.isNotEmpty()) {
            collectedSegments.add(pending)
            latestPartial = ""
        }
    }

    private fun finishFromStop() {
        if (!isActive) return
        flushLatestPartialIfAny()
        completeOrNoSpeech()
    }

    private fun completeOrNoSpeech() {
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
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizerOnly()
        currentListener?.onCompleted(snapshot)
    }

    private fun completeWithError(error: SpeechEngine.SpeechError) {
        val currentListener = listener
        isActive = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizerOnly()
        currentListener?.onError(error)
    }

    private fun notifyDisplayPreview() {
        val previewParts = buildList {
            for (segment in collectedSegments) {
                val cleaned = TaskSplitter.textBeforeDone(segment).trim()
                if (cleaned.isNotEmpty()) add(cleaned)
            }
            val cleanedPartial = TaskSplitter.textBeforeDone(latestPartial).trim()
            if (cleanedPartial.isNotEmpty()) add(cleanedPartial)
        }
        listener?.onPartialText(previewParts.joinToString("\n"))
    }

    private fun handleFinalSegment(text: String, restartIfContinuing: Boolean) {
        mainHandler.removeCallbacks(donePartialRunnable)
        latestPartial = ""
        if (TaskSplitter.containsDone(text)) {
            val beforeDone = TaskSplitter.textBeforeDone(text).trim()
            if (beforeDone.isNotEmpty()) {
                collectedSegments.add(beforeDone)
            }
            stopRequested = true
            completeOrNoSpeech()
            return
        }

        if (text.isNotBlank()) {
            collectedSegments.add(text)
            notifyDisplayPreview()
        }

        if (stopRequested) {
            completeOrNoSpeech()
        } else if (restartIfContinuing) {
            scheduleRestart()
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (isActive) {
                listener?.onListeningStarted()
            }
        }

        override fun onBeginningOfSpeech() {
            startupRetries = 0
        }

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isActive || stopRequested) return
            val top = extractTopText(partialResults) ?: return
            latestPartial = top
            notifyDisplayPreview()

            mainHandler.removeCallbacks(donePartialRunnable)
            if (TaskSplitter.containsDone(top)) {
                mainHandler.postDelayed(donePartialRunnable, DONE_PARTIAL_DEBOUNCE_MS)
            }
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            if (!isActive) return
            val top = extractTopText(segmentResults).orEmpty()
            handleFinalSegment(top, restartIfContinuing = false)
        }

        override fun onEndOfSegmentedSession() {
            if (!isActive) return
            mainHandler.removeCallbacks(donePartialRunnable)
            flushLatestPartialIfAny()
            if (stopRequested) {
                completeOrNoSpeech()
            } else {
                // Keep mic open across long pauses by starting a fresh session.
                scheduleRestart()
            }
        }

        override fun onResults(results: Bundle?) {
            if (!isActive) return
            val top = extractTopText(results).orEmpty()
            handleFinalSegment(top, restartIfContinuing = true)
        }

        override fun onError(error: Int) {
            if (!isActive) return
            mainHandler.removeCallbacks(donePartialRunnable)
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    flushLatestPartialIfAny()
                    if (stopRequested) {
                        completeOrNoSpeech()
                    } else {
                        // Long pause timed out this recognizer session; keep recording.
                        scheduleRestart()
                    }
                }

                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_CLIENT,
                SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
                SpeechRecognizer.ERROR_AUDIO -> {
                    if (stopRequested) {
                        completeOrNoSpeech()
                    } else if (startupRetries < MAX_STARTUP_RETRIES) {
                        // System speech service often needs a brief moment after cold start or teardown.
                        startupRetries++
                        destroyRecognizerOnly()
                        mainHandler.postDelayed(
                            { beginSession(usingSegmentedSession) },
                            BUSY_RETRY_DELAY_MS
                        )
                    } else if (collectedSegments.isNotEmpty()) {
                        completeWithSegments()
                    } else {
                        completeWithError(SpeechEngine.SpeechError.RECOGNIZER_ERROR)
                    }
                }

                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> {
                    handleLanguageOrOfflineError()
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

    private fun handleLanguageOrOfflineError() {
        destroyRecognizerOnly()
        if (!triedAltEnglish &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        ) {
            triedAltEnglish = true
            mainHandler.postDelayed({
                if (!isActive || stopRequested) return@postDelayed
                OfflineSpeechChecker.check(appContext) { result ->
                    if (!isActive || stopRequested) return@check
                    if (result.status == OfflineSpeechChecker.Status.READY_OTHER_ENGLISH &&
                        result.activeLocale != null
                    ) {
                        currentLocale = result.activeLocale
                        mainHandler.postDelayed(
                            { beginSession(onDevice = true) },
                            TEARDOWN_GAP_MS
                        )
                    } else {
                        tryLegacyOrFailOffline()
                    }
                }
            }, TEARDOWN_GAP_MS)
            return
        }
        tryLegacyOrFailOffline()
    }

    private fun tryLegacyOrFailOffline() {
        if (!triedLegacyFallback && SpeechRecognizer.isRecognitionAvailable(appContext)) {
            triedLegacyFallback = true
            currentLocale = OfflineSpeechChecker.PRIMARY_LOCALE
            mainHandler.postDelayed({ beginSession(onDevice = false) }, TEARDOWN_GAP_MS)
        } else {
            completeWithError(SpeechEngine.SpeechError.OFFLINE_UNAVAILABLE)
        }
    }

    private fun extractTopText(bundle: Bundle?): String? {
        val matches = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        return matches?.firstOrNull()?.trim()
    }

    companion object {
        // Shorter silence threshold marks pauses as task boundaries cleanly before restarting.
        private const val COMPLETE_SILENCE_MS = 2000L
        private const val POSSIBLY_COMPLETE_SILENCE_MS = 1800L
        private const val MIN_SPEECH_MS = 800L
        private const val STOP_GRACE_MS = 1500L
        private const val RESTART_DELAY_MS = 120L
        private const val BUSY_RETRY_DELAY_MS = 300L
        private const val TEARDOWN_GAP_MS = 150L
        private const val MAX_STARTUP_RETRIES = 3
        private const val DONE_PARTIAL_DEBOUNCE_MS = 450L
    }
}
