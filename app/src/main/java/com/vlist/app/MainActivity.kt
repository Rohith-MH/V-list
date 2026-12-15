package com.vlist.app

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.vlist.app.data.TaskEntity
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.TextSizeOption
import com.vlist.app.data.VListPrefs
import com.vlist.app.widget.WidgetUpdater
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Setup checklist and widget text-size settings screen.
 */
class MainActivity : Activity() {

    private lateinit var prefs: VListPrefs

    private lateinit var iconMicStatus: ImageView
    private lateinit var textMicStatus: TextView
    private lateinit var btnGrantMic: Button

    private lateinit var iconSpeechStatus: ImageView
    private lateinit var textSpeechStatus: TextView
    private lateinit var btnSpeechSettings: Button

    private lateinit var iconWidgetStatus: ImageView
    private lateinit var textWidgetStatus: TextView

    private lateinit var radioTextSize: RadioGroup

    private lateinit var textHistoryEmpty: TextView
    private lateinit var listCompletedHistory: LinearLayout

    private var hasAskedMicInSession = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = VListPrefs(this)

        iconMicStatus = findViewById(R.id.icon_mic_status)
        textMicStatus = findViewById(R.id.text_mic_status)
        btnGrantMic = findViewById(R.id.btn_grant_mic)

        iconSpeechStatus = findViewById(R.id.icon_speech_status)
        textSpeechStatus = findViewById(R.id.text_speech_status)
        btnSpeechSettings = findViewById(R.id.btn_speech_settings)

        iconWidgetStatus = findViewById(R.id.icon_widget_status)
        textWidgetStatus = findViewById(R.id.text_widget_status)

        radioTextSize = findViewById(R.id.radio_text_size)

        textHistoryEmpty = findViewById(R.id.text_history_empty)
        listCompletedHistory = findViewById(R.id.list_completed_history)

        btnGrantMic.setOnClickListener { requestMicPermission() }
        btnSpeechSettings.setOnClickListener { openSpeechSettings() }

        bindTextSizeSelector()
        maybeSeedDemoTask(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        maybeSeedDemoTask(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshChecklist()
        refreshCompletedHistory()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC_PERMISSION) {
            refreshChecklist()
        }
    }

    private fun bindTextSizeSelector() {
        val checkedId = when (prefs.getTextSize()) {
            TextSizeOption.NORMAL -> R.id.radio_size_normal
            TextSizeOption.LARGE -> R.id.radio_size_large
            TextSizeOption.LARGER -> R.id.radio_size_larger
            TextSizeOption.LARGEST -> R.id.radio_size_largest
        }
        radioTextSize.check(checkedId)
        radioTextSize.setOnCheckedChangeListener { _, selectedId ->
            val option = when (selectedId) {
                R.id.radio_size_large -> TextSizeOption.LARGE
                R.id.radio_size_larger -> TextSizeOption.LARGER
                R.id.radio_size_largest -> TextSizeOption.LARGEST
                else -> TextSizeOption.NORMAL
            }
            prefs.setTextSize(option)
            WidgetUpdater.notifyDataChanged(this)
        }
    }

    private fun refreshChecklist() {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        applyStatus(iconMicStatus, micGranted)
        textMicStatus.setText(if (micGranted) R.string.check_mic_ok else R.string.check_mic_missing)
        btnGrantMic.visibility = if (micGranted) View.GONE else View.VISIBLE

        val offlineSpeechAvailable = isOfflineSpeechAvailable()
        applyStatus(iconSpeechStatus, offlineSpeechAvailable)
        textSpeechStatus.text = if (offlineSpeechAvailable) {
            getString(R.string.check_speech_ok) + "\n" + getString(R.string.check_speech_help)
        } else {
            getString(R.string.check_speech_missing)
        }

        val widgetAdded = isWidgetAdded()
        applyStatus(iconWidgetStatus, widgetAdded)
        textWidgetStatus.setText(
            if (widgetAdded) R.string.check_widget_ok else R.string.check_widget_missing
        )
        if (widgetAdded) {
            WidgetUpdater.updateAllFull(this)
        }
    }

    private fun applyStatus(view: ImageView, ok: Boolean) {
        view.setImageResource(if (ok) R.drawable.ic_check_green else R.drawable.ic_cross_red)
        view.contentDescription = getString(
            if (ok) R.string.cd_status_ok else R.string.cd_status_missing
        )
    }

    private fun requestMicPermission() {
        val showRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.RECORD_AUDIO
        )
        // If user previously denied with "Don't ask again", take them to App Info so they aren't stuck.
        if (hasAskedMicInSession && !showRationale) {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
            startActivity(intent)
            return
        }
        hasAskedMicInSession = true
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            REQ_MIC_PERMISSION
        )
    }

    private fun isOfflineSpeechAvailable(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        } else {
            SpeechRecognizer.isRecognitionAvailable(this)
        }
    }

    private fun isWidgetAdded(): Boolean {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, WIDGET_PROVIDER_CLASS)
        return manager.getAppWidgetIds(provider).isNotEmpty()
    }

    private fun openSpeechSettings() {
        val candidates = listOf(
            Intent("android.settings.VOICE_INPUT_SETTINGS"),
            Intent("com.android.settings.VOICE_INPUT_SETTINGS"),
            Intent(Settings.ACTION_LOCALE_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            if (intent.resolveActivity(packageManager) != null) {
                try {
                    startActivity(intent)
                    return
                } catch (_: SecurityException) {
                    // Try the next less-specific system settings screen.
                }
            }
        }
    }

    private fun refreshCompletedHistory() {
        TaskRepository.getInstance(this).getRecentCompletedAsync { completed ->
            if (isFinishing || isDestroyed) return@getRecentCompletedAsync
            renderCompletedHistory(completed)
        }
    }

    private fun renderCompletedHistory(completed: List<TaskEntity>) {
        listCompletedHistory.removeAllViews()
        if (completed.isEmpty()) {
            textHistoryEmpty.visibility = View.VISIBLE
            return
        }
        textHistoryEmpty.visibility = View.GONE
        val inflater = LayoutInflater.from(this)
        for (task in completed) {
            val row = inflater.inflate(R.layout.item_completed_history, listCompletedHistory, false)
            row.findViewById<TextView>(R.id.history_row_text).text = task.text
            val doneAt = task.doneAt ?: task.createdAt
            row.findViewById<TextView>(R.id.history_row_date).text =
                HISTORY_DATE_FORMATTER.format(Instant.ofEpochMilli(doneAt))
            listCompletedHistory.addView(row)
        }
    }

    private fun maybeSeedDemoTask(launchIntent: Intent?) {
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable || launchIntent?.getBooleanExtra(EXTRA_SEED_DEMO_DONE, false) != true) {
            return
        }
        launchIntent.removeExtra(EXTRA_SEED_DEMO_DONE)
        val yesterdayAfternoon = LocalDate.now()
            .minusDays(1)
            .atTime(14, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        TaskRepository.getInstance(this).seedDemoCompletedTaskAsync("Pay salary", yesterdayAfternoon) {
            refreshCompletedHistory()
        }
    }

    companion object {
        private const val REQ_MIC_PERMISSION = 1001
        private const val WIDGET_PROVIDER_CLASS = "com.vlist.app.widget.VListWidgetProvider"
        private const val EXTRA_SEED_DEMO_DONE = "seed_demo_done"
        private val HISTORY_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
                .withZone(ZoneId.systemDefault())
    }
}
