package com.vlist.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.vlist.app.data.TaskRepository
import com.vlist.app.domain.CorrectionList
import com.vlist.app.domain.TaskTextProcessor
import com.vlist.app.speech.AndroidSpeechEngine
import com.vlist.app.speech.OfflineSpeechChecker
import com.vlist.app.speech.SpeechEngine
import com.vlist.app.widget.WidgetUpdater

/**
 * Translucent dialog Activity opened from the widget mic button.
 * Handles runtime RECORD_AUDIO permission, live partial captions, instant insert with 3s Undo,
 * and clear Retry/Close states on silence or offline-recognition errors.
 */
class MicActivity : Activity(), SpeechEngine.Listener {

    private lateinit var speechEngine: SpeechEngine
    private lateinit var repository: TaskRepository
    private lateinit var textProcessor: TaskTextProcessor

    private lateinit var textTitle: TextView
    private lateinit var textBody: TextView
    private lateinit var textSubhint: TextView
    private lateinit var btnStop: Button
    private lateinit var btnUndo: Button
    private lateinit var btnDownloadPack: Button
    private lateinit var rowErrorActions: LinearLayout
    private lateinit var btnClose: Button
    private lateinit var btnRetry: Button

    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoCloseRunnable = Runnable { finish() }

    private var lastAddedIds: List<Long> = emptyList()
    private var lastError: SpeechEngine.SpeechError? = null
    private var hasAskedMicInSession = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_mic)

        repository = TaskRepository.getInstance(this)
        textProcessor = TaskTextProcessor(loadCorrectionList())
        speechEngine = AndroidSpeechEngine(this)

        textTitle = findViewById(R.id.text_mic_title)
        textBody = findViewById(R.id.text_mic_body)
        textSubhint = findViewById(R.id.text_mic_subhint)
        btnStop = findViewById(R.id.btn_mic_stop)
        btnUndo = findViewById(R.id.btn_mic_undo)
        btnDownloadPack = findViewById(R.id.btn_mic_download)
        rowErrorActions = findViewById(R.id.row_mic_error_actions)
        btnClose = findViewById(R.id.btn_mic_close)
        btnRetry = findViewById(R.id.btn_mic_retry)

        btnStop.setOnClickListener {
            btnStop.isEnabled = false
            speechEngine.stop()
        }

        btnUndo.setOnClickListener { undoAddedTasks() }
        btnDownloadPack.setOnClickListener { downloadOfflinePack() }
        btnClose.setOnClickListener { finish() }
        btnRetry.setOnClickListener { handleRetry() }

        beginFlow()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoCloseRunnable)
        speechEngine.destroy()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MIC_PERMISSION) return
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startListening()
        } else {
            showErrorState(SpeechEngine.SpeechError.PERMISSION_DENIED)
        }
    }

    private fun beginFlow() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startListening()
        } else {
            requestMicPermission()
        }
    }

    private fun requestMicPermission() {
        val showRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.RECORD_AUDIO
        )
        if (hasAskedMicInSession && !showRationale) {
            val settingsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
            startActivity(settingsIntent)
            return
        }
        hasAskedMicInSession = true
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            REQ_MIC_PERMISSION
        )
    }

    private fun startListening() {
        mainHandler.removeCallbacks(autoCloseRunnable)
        lastAddedIds = emptyList()
        lastError = null

        textTitle.setText(R.string.mic_listening_title)
        textBody.setText(R.string.mic_hint)
        textBody.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        textSubhint.visibility = View.VISIBLE

        btnStop.isEnabled = true
        btnStop.visibility = View.VISIBLE
        btnUndo.visibility = View.GONE
        btnDownloadPack.visibility = View.GONE
        rowErrorActions.visibility = View.GONE

        speechEngine.start(this)
    }

    override fun onListeningStarted() {
        textTitle.setText(R.string.mic_listening_title)
    }

    override fun onPartialText(text: String) {
        if (text.isNotBlank()) {
            textBody.text = text
            textBody.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        }
    }

    override fun onCompleted(segments: List<String>) {
        val tasks = textProcessor.processAll(segments)
        if (tasks.isEmpty()) {
            showErrorState(SpeechEngine.SpeechError.NO_SPEECH)
            return
        }

        repository.addTasksAsync(tasks) { insertedIds, pendingCount ->
            if (isFinishing || isDestroyed) return@addTasksAsync
            lastAddedIds = insertedIds
            val targetIndex = (pendingCount - 1).coerceAtLeast(0)
            WidgetUpdater.notifyTasksAdded(this, targetIndex)
            // Re-apply scroll after RemoteViewsService finishes async reload so the bottom item stays visible.
            mainHandler.postDelayed(
                { WidgetUpdater.scrollToPosition(this, targetIndex) },
                SCROLL_SETTLE_DELAY_MS
            )
            showAddedState(tasks)
        }
    }

    override fun onError(error: SpeechEngine.SpeechError) {
        showErrorState(error)
    }

    private fun showAddedState(tasks: List<String>) {
        textTitle.setText(R.string.mic_added_title)
        textBody.text = tasks.joinToString("\n") { "• $it" }
        textBody.setTextColor(ContextCompat.getColor(this, R.color.text_primary))

        btnStop.visibility = View.GONE
        textSubhint.visibility = View.GONE
        btnDownloadPack.visibility = View.GONE
        rowErrorActions.visibility = View.GONE
        btnUndo.isEnabled = true
        btnUndo.visibility = View.VISIBLE

        mainHandler.removeCallbacks(autoCloseRunnable)
        mainHandler.postDelayed(autoCloseRunnable, UNDO_WINDOW_MS)
    }

    private fun showErrorState(error: SpeechEngine.SpeechError) {
        lastError = error
        textTitle.setText(R.string.mic_error_title)
        textBody.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        textBody.setText(
            when (error) {
                SpeechEngine.SpeechError.OFFLINE_UNAVAILABLE -> R.string.mic_error_offline
                SpeechEngine.SpeechError.NO_SPEECH -> R.string.mic_error_no_speech
                SpeechEngine.SpeechError.PERMISSION_DENIED -> R.string.mic_error_permission
                SpeechEngine.SpeechError.RECOGNIZER_ERROR -> R.string.mic_error_recognizer
            }
        )

        btnStop.visibility = View.GONE
        textSubhint.visibility = View.GONE
        btnUndo.visibility = View.GONE
        btnDownloadPack.visibility = if (
            error == SpeechEngine.SpeechError.OFFLINE_UNAVAILABLE &&
            OfflineSpeechChecker.canTriggerModelDownload(this)
        ) {
            View.VISIBLE
        } else {
            View.GONE
        }
        btnDownloadPack.isEnabled = true
        rowErrorActions.visibility = View.VISIBLE
    }

    private fun downloadOfflinePack() {
        btnDownloadPack.isEnabled = false
        OfflineSpeechChecker.triggerDownload(
            context = this,
            onStatusMessage = { msg ->
                if (!isFinishing && !isDestroyed) {
                    textBody.text = msg
                }
            },
            onCompleted = { installed ->
                if (!isFinishing && !isDestroyed) {
                    btnDownloadPack.isEnabled = true
                    if (installed) {
                        startListening()
                    }
                }
            }
        )
    }

    private fun handleRetry() {
        if (lastError == SpeechEngine.SpeechError.PERMISSION_DENIED) {
            beginFlow()
        } else {
            startListening()
        }
    }

    private fun undoAddedTasks() {
        mainHandler.removeCallbacks(autoCloseRunnable)
        btnUndo.isEnabled = false
        val ids = lastAddedIds
        if (ids.isEmpty()) {
            finish()
            return
        }
        repository.deleteByIdsAsync(ids) {
            WidgetUpdater.notifyDataChanged(this)
            finish()
        }
    }

    private fun loadCorrectionList(): CorrectionList {
        return try {
            assets.open(CORRECTIONS_ASSET).bufferedReader().use { reader ->
                CorrectionList.fromJson(reader.readText())
            }
        } catch (_: Exception) {
            CorrectionList.EMPTY
        }
    }

    companion object {
        private const val REQ_MIC_PERMISSION = 3001
        private const val UNDO_WINDOW_MS = 3200L
        private const val SCROLL_SETTLE_DELAY_MS = 350L
        private const val CORRECTIONS_ASSET = "corrections.json"
    }
}
