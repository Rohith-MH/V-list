package com.vlist.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.vlist.app.data.ListeningTimeoutOption
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.TextSizeOption
import com.vlist.app.data.VListPrefs
import com.vlist.app.speech.OfflineSpeechChecker
import com.vlist.app.widget.VListWidgetProvider
import com.vlist.app.widget.WidgetUpdater

/**
 * Dedicated Settings screen containing the setup checklist, widget pin/text-size options,
 * voice timeout/shortcut info, and history/widget maintenance actions.
 */
class SettingsActivity : Activity() {

    private lateinit var prefs: VListPrefs

    private lateinit var iconMicStatus: ImageView
    private lateinit var textMicStatus: TextView
    private lateinit var btnGrantMic: Button

    private lateinit var iconSpeechStatus: ImageView
    private lateinit var textSpeechStatus: TextView
    private lateinit var btnDownloadSpeech: Button
    private lateinit var btnSpeechSettings: Button

    private lateinit var iconWidgetStatus: ImageView
    private lateinit var textWidgetStatus: TextView
    private lateinit var btnPinWidget: Button

    private lateinit var radioTextSize: RadioGroup
    private lateinit var switchShowTime: Switch
    private lateinit var radioListeningTimeout: RadioGroup
    private lateinit var textVoiceTipsBody: TextView

    private var hasAskedMicInSession = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        prefs = VListPrefs(this)

        findViewById<ImageButton>(R.id.btn_settings_back).setOnClickListener { finish() }

        iconMicStatus = findViewById(R.id.icon_mic_status)
        textMicStatus = findViewById(R.id.text_mic_status)
        btnGrantMic = findViewById(R.id.btn_grant_mic)

        iconSpeechStatus = findViewById(R.id.icon_speech_status)
        textSpeechStatus = findViewById(R.id.text_speech_status)
        btnDownloadSpeech = findViewById(R.id.btn_download_speech)
        btnSpeechSettings = findViewById(R.id.btn_speech_settings)

        iconWidgetStatus = findViewById(R.id.icon_widget_status)
        textWidgetStatus = findViewById(R.id.text_widget_status)
        btnPinWidget = findViewById(R.id.btn_pin_widget)

        radioTextSize = findViewById(R.id.radio_text_size)
        switchShowTime = findViewById(R.id.switch_show_time)
        radioListeningTimeout = findViewById(R.id.radio_listening_timeout)
        textVoiceTipsBody = findViewById(R.id.text_voice_tips_body)

        btnGrantMic.setOnClickListener { requestMicPermission() }
        btnDownloadSpeech.setOnClickListener { downloadSpeechPack() }
        btnSpeechSettings.setOnClickListener { openSpeechSettings() }
        btnPinWidget.setOnClickListener { requestPinWidget() }

        findViewById<Button>(R.id.btn_refresh_widget).setOnClickListener {
            WidgetUpdater.updateAllFull(this)
            Toast.makeText(this, R.string.msg_widget_refreshed, Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btn_clear_history).setOnClickListener {
            confirmClearHistory()
        }

        bindPreferences()
        bindVoiceTipsAndVersion()
    }

    override fun onResume() {
        super.onResume()
        refreshChecklist()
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

    private fun bindPreferences() {
        val checkedSizeId = when (prefs.getTextSize()) {
            TextSizeOption.NORMAL -> R.id.radio_size_normal
            TextSizeOption.LARGE -> R.id.radio_size_large
            TextSizeOption.LARGER -> R.id.radio_size_larger
            TextSizeOption.LARGEST -> R.id.radio_size_largest
        }
        radioTextSize.check(checkedSizeId)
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

        switchShowTime.isChecked = prefs.getShowHistoryTime()
        switchShowTime.setOnCheckedChangeListener { _, isChecked ->
            prefs.setShowHistoryTime(isChecked)
        }

        val checkedTimeoutId = when (prefs.getListeningTimeout()) {
            ListeningTimeoutOption.SHORT -> R.id.radio_timeout_30
            ListeningTimeoutOption.MEDIUM -> R.id.radio_timeout_60
            ListeningTimeoutOption.LONG -> R.id.radio_timeout_90
        }
        radioListeningTimeout.check(checkedTimeoutId)
        radioListeningTimeout.setOnCheckedChangeListener { _, selectedId ->
            val option = when (selectedId) {
                R.id.radio_timeout_30 -> ListeningTimeoutOption.SHORT
                R.id.radio_timeout_90 -> ListeningTimeoutOption.LONG
                else -> ListeningTimeoutOption.MEDIUM
            }
            prefs.setListeningTimeout(option)
        }
    }

    private fun bindVoiceTipsAndVersion() {
        val shortcutsPreview = "LIC, UPI, ATM, OTP, EMI, GPay"
        textVoiceTipsBody.text = getString(R.string.voice_tips_body, shortcutsPreview)

        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
        findViewById<TextView>(R.id.text_about_footer).text =
            getString(R.string.about_footer, versionName)
    }

    private fun refreshChecklist() {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        applyStatus(iconMicStatus, micGranted)
        textMicStatus.setText(if (micGranted) R.string.check_mic_ok else R.string.check_mic_missing)
        btnGrantMic.visibility = if (micGranted) View.GONE else View.VISIBLE

        OfflineSpeechChecker.check(this) { result ->
            if (isFinishing || isDestroyed) return@check
            applyStatus(iconSpeechStatus, result.isReady)
            textSpeechStatus.text = when (result.status) {
                OfflineSpeechChecker.Status.READY_EN_IN -> getString(R.string.check_speech_ok)
                OfflineSpeechChecker.Status.READY_OTHER_ENGLISH -> getString(
                    R.string.check_speech_other_en,
                    result.activeLocale ?: "en"
                )
                OfflineSpeechChecker.Status.DOWNLOADING -> getString(R.string.check_speech_downloading)
                OfflineSpeechChecker.Status.LEGACY_AVAILABLE -> getString(R.string.check_speech_legacy)
                OfflineSpeechChecker.Status.NEEDS_DOWNLOAD -> getString(R.string.check_speech_missing)
                OfflineSpeechChecker.Status.UNAVAILABLE -> getString(R.string.check_speech_unavailable)
            }
            val showDownload = OfflineSpeechChecker.canTriggerModelDownload(this) &&
                result.status != OfflineSpeechChecker.Status.READY_EN_IN
            btnDownloadSpeech.visibility = if (showDownload) View.VISIBLE else View.GONE
            btnDownloadSpeech.isEnabled = true
        }

        val manager = AppWidgetManager.getInstance(this)
        val widgetAdded = manager.getAppWidgetIds(
            ComponentName(this, VListWidgetProvider::class.java)
        ).isNotEmpty()
        applyStatus(iconWidgetStatus, widgetAdded)
        textWidgetStatus.setText(
            if (widgetAdded) R.string.check_widget_ok else R.string.check_widget_missing
        )
        btnPinWidget.visibility =
            if (!widgetAdded && manager.isRequestPinAppWidgetSupported) View.VISIBLE else View.GONE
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

    private fun downloadSpeechPack() {
        btnDownloadSpeech.isEnabled = false
        OfflineSpeechChecker.triggerDownload(
            context = this,
            onStatusMessage = { msg ->
                if (!isFinishing && !isDestroyed) {
                    textSpeechStatus.text = msg
                }
            },
            onCompleted = { installed ->
                if (!isFinishing && !isDestroyed) {
                    btnDownloadSpeech.isEnabled = true
                    if (installed) refreshChecklist()
                }
            }
        )
    }

    private fun openSpeechSettings() {
        val candidates = listOf(
            Intent(Settings.ACTION_LOCALE_SETTINGS),
            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            if (intent.resolveActivity(packageManager) != null) {
                try {
                    startActivity(intent)
                    return
                } catch (_: SecurityException) {
                    // Try the next less-specific settings screen.
                }
            }
        }
    }

    private fun requestPinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, VListWidgetProvider::class.java)
        if (!manager.isRequestPinAppWidgetSupported ||
            !manager.requestPinAppWidget(provider, null, null)
        ) {
            Toast.makeText(this, R.string.pin_widget_unsupported, Toast.LENGTH_LONG).show()
        }
    }

    private fun confirmClearHistory() {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle(R.string.confirm_clear_history_title)
            .setMessage(R.string.confirm_clear_history_body)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_yes) { _, _ ->
                TaskRepository.getInstance(this).deleteAllCompletedAsync {
                    WidgetUpdater.notifyDataChanged(this)
                    Toast.makeText(this, R.string.msg_history_cleared, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    companion object {
        private const val REQ_MIC_PERMISSION = 4001
    }
}
