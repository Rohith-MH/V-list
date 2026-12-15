package com.vlist.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.ModelDownloadListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat

/**
 * Checks whether an offline English speech pack is actually installed on-device (API 33+)
 * and can trigger the system's built-in on-device model download.
 */
object OfflineSpeechChecker {

    enum class Status {
        READY_EN_IN,
        READY_OTHER_ENGLISH,
        DOWNLOADING,
        NEEDS_DOWNLOAD,
        LEGACY_AVAILABLE,
        UNAVAILABLE
    }

    data class Result(
        val status: Status,
        val activeLocale: String? = null
    ) {
        val isReady: Boolean
            get() = status == Status.READY_EN_IN ||
                status == Status.READY_OTHER_ENGLISH ||
                status == Status.LEGACY_AVAILABLE
    }

    fun check(context: Context, onResult: (Result) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val status = if (SpeechRecognizer.isRecognitionAvailable(context)) {
                Status.LEGACY_AVAILABLE
            } else {
                Status.UNAVAILABLE
            }
            onResult(Result(status, if (status == Status.LEGACY_AVAILABLE) PRIMARY_LOCALE else null))
            return
        }

        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            val status = if (SpeechRecognizer.isRecognitionAvailable(context)) {
                Status.LEGACY_AVAILABLE
            } else {
                Status.UNAVAILABLE
            }
            onResult(Result(status, if (status == Status.LEGACY_AVAILABLE) PRIMARY_LOCALE else null))
            return
        }

        val recognizer = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
        } catch (_: RuntimeException) {
            onResult(Result(Status.NEEDS_DOWNLOAD))
            return
        }

        val executor = ContextCompat.getMainExecutor(context)
        recognizer.checkRecognitionSupport(
            buildLocaleIntent(PRIMARY_LOCALE),
            executor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                    val installed = recognitionSupport.installedOnDeviceLanguages
                    val pending = recognitionSupport.pendingOnDeviceLanguages
                    safeDestroy(recognizer)

                    val exact = installed.firstOrNull { it.equals(PRIMARY_LOCALE, ignoreCase = true) }
                    if (exact != null) {
                        onResult(Result(Status.READY_EN_IN, exact))
                        return
                    }
                    val otherEnglish = installed.firstOrNull {
                        it.startsWith("en", ignoreCase = true)
                    }
                    if (otherEnglish != null) {
                        onResult(Result(Status.READY_OTHER_ENGLISH, otherEnglish))
                        return
                    }
                    if (pending.any { it.startsWith("en", ignoreCase = true) }) {
                        onResult(Result(Status.DOWNLOADING))
                        return
                    }
                    onResult(Result(Status.NEEDS_DOWNLOAD))
                }

                override fun onError(error: Int) {
                    safeDestroy(recognizer)
                    onResult(Result(Status.NEEDS_DOWNLOAD))
                }
            }
        )
    }

    fun canTriggerModelDownload(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }

    fun triggerDownload(
        context: Context,
        onStatusMessage: (String) -> Unit,
        onCompleted: (installed: Boolean) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            onStatusMessage("Automatic pack download requires Android 13+ on-device speech.")
            onCompleted(false)
            return
        }

        val recognizer = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
        } catch (_: RuntimeException) {
            onStatusMessage("Could not open on-device speech downloader.")
            onCompleted(false)
            return
        }

        val intent = buildLocaleIntent(PRIMARY_LOCALE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onStatusMessage("Starting English (India) offline pack download…")
            recognizer.triggerModelDownload(
                intent,
                ContextCompat.getMainExecutor(context),
                object : ModelDownloadListener {
                    override fun onProgress(completedPercent: Int) {
                        onStatusMessage("Downloading English (India) pack… $completedPercent%")
                    }

                    override fun onScheduled() {
                        safeDestroy(recognizer)
                        onStatusMessage("Download scheduled by system. Check notifications or retry shortly.")
                        onCompleted(false)
                    }

                    override fun onSuccess() {
                        safeDestroy(recognizer)
                        onStatusMessage("English (India) offline pack installed!")
                        onCompleted(true)
                    }

                    override fun onError(error: Int) {
                        safeDestroy(recognizer)
                        onStatusMessage("Download failed (code $error). Check internet or language settings.")
                        onCompleted(false)
                    }
                }
            )
        } else {
            recognizer.triggerModelDownload(intent)
            safeDestroy(recognizer)
            onStatusMessage("Download requested. Check system notifications for progress.")
            onCompleted(false)
        }
    }

    private fun buildLocaleIntent(locale: String): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale)
        }
    }

    private fun safeDestroy(recognizer: SpeechRecognizer) {
        try {
            recognizer.destroy()
        } catch (_: RuntimeException) {
            // Ignore vendor teardown errors.
        }
    }

    const val PRIMARY_LOCALE = "en-IN"
}
