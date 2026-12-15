package com.vlist.app

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.vlist.app.data.TextSizeOption
import com.vlist.app.data.VListPrefs
import com.vlist.app.widget.WidgetUpdater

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

        btnGrantMic.setOnClickListener { requestMicPermission() }
        btnSpeechSettings.setOnClickListener { openSpeechSettings() }

        bindTextSizeSelector()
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

    companion object {
        private const val REQ_MIC_PERMISSION = 1001
        private const val WIDGET_PROVIDER_CLASS = "com.vlist.app.widget.VListWidgetProvider"
    }
}
