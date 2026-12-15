package com.vlist.app

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.SpeechRecognizer
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.vlist.app.data.TaskEntity
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.VListPrefs
import com.vlist.app.domain.HistoryGrouper
import com.vlist.app.widget.VListWidgetProvider
import com.vlist.app.widget.WidgetUpdater
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Main screen showing completed tasks from the last 7 days grouped into separate date cards,
 * with quick access to Settings at the top-right.
 */
class MainActivity : Activity() {

    private lateinit var prefs: VListPrefs
    private lateinit var viewSettingsBadge: View
    private lateinit var bannerSetupIncomplete: View
    private lateinit var textSummaryCount: TextView
    private lateinit var cardHistoryEmpty: View
    private lateinit var listDayCards: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = VListPrefs(this)

        viewSettingsBadge = findViewById(R.id.view_settings_badge)
        bannerSetupIncomplete = findViewById(R.id.banner_setup_incomplete)
        textSummaryCount = findViewById(R.id.text_history_summary_count)
        cardHistoryEmpty = findViewById(R.id.card_history_empty)
        listDayCards = findViewById(R.id.list_day_cards)

        findViewById<ImageButton>(R.id.btn_open_settings).setOnClickListener {
            openSettings()
        }
        bannerSetupIncomplete.setOnClickListener {
            openSettings()
        }

        maybeSeedDemoTask(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        maybeSeedDemoTask(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshSetupBanner()
        refreshCompletedHistory()
        if (WidgetUpdater.getWidgetIds(this).isNotEmpty()) {
            WidgetUpdater.updateAllFull(this)
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun refreshSetupBanner() {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val speechReady = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        } else {
            SpeechRecognizer.isRecognitionAvailable(this)
        }
        val widgetAdded = AppWidgetManager.getInstance(this)
            .getAppWidgetIds(ComponentName(this, VListWidgetProvider::class.java))
            .isNotEmpty()

        val needsAttention = !micGranted || !speechReady || !widgetAdded
        val visibility = if (needsAttention) View.VISIBLE else View.GONE
        viewSettingsBadge.visibility = visibility
        bannerSetupIncomplete.visibility = visibility
    }

    private fun refreshCompletedHistory() {
        TaskRepository.getInstance(this).getRecentCompletedAsync { completed ->
            if (isFinishing || isDestroyed) return@getRecentCompletedAsync
            renderHistory(completed)
        }
    }

    private fun renderHistory(completed: List<TaskEntity>) {
        val count = completed.size
        textSummaryCount.text = if (count == 1) {
            getString(R.string.history_summary_count_one)
        } else {
            getString(R.string.history_summary_count_many, count)
        }

        listDayCards.removeAllViews()
        if (completed.isEmpty()) {
            cardHistoryEmpty.visibility = View.VISIBLE
            return
        }
        cardHistoryEmpty.visibility = View.GONE

        val showTime = prefs.getShowHistoryTime()
        val entries = completed.map { task ->
            HistoryGrouper.HistoryEntry(
                id = task.id,
                text = task.text,
                completedAtMillis = task.doneAt ?: task.createdAt
            )
        }
        val groups = HistoryGrouper.groupByDate(entries)
        val inflater = LayoutInflater.from(this)
        val dividerColor = ContextCompat.getColor(this, R.color.widget_divider)

        for (group in groups) {
            val card = inflater.inflate(R.layout.item_history_day_card, listDayCards, false)
            card.findViewById<TextView>(R.id.day_card_title).text = group.label
            card.findViewById<TextView>(R.id.day_card_count).text =
                getString(R.string.history_day_count, group.items.size)

            val rowsContainer = card.findViewById<LinearLayout>(R.id.day_card_rows)
            group.items.forEachIndexed { index, item ->
                if (index > 0) {
                    val divider = View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            resources.displayMetrics.density.toInt().coerceAtLeast(1)
                        )
                        setBackgroundColor(dividerColor)
                    }
                    rowsContainer.addView(divider)
                }

                val row = inflater.inflate(R.layout.item_completed_history, rowsContainer, false)
                row.findViewById<TextView>(R.id.history_row_text).text = item.text
                val timeView = row.findViewById<TextView>(R.id.history_row_time)
                if (showTime) {
                    timeView.visibility = View.VISIBLE
                    timeView.text = TIME_FORMATTER.format(Instant.ofEpochMilli(item.completedAtMillis))
                } else {
                    timeView.visibility = View.GONE
                }
                rowsContainer.addView(row)
            }

            listDayCards.addView(card)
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
        private const val EXTRA_SEED_DEMO_DONE = "seed_demo_done"
        private val TIME_FORMATTER = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.systemDefault())
    }
}
