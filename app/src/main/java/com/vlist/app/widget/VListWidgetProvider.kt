package com.vlist.app.widget

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.vlist.app.ClearAllActivity
import com.vlist.app.EditTaskActivity
import com.vlist.app.MicActivity
import com.vlist.app.R
import com.vlist.app.alarm.AlarmScheduler
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.VListPrefs
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Renders the V list home-screen widget and handles row/button actions off the main thread.
 */
class VListWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        AlarmScheduler.scheduleDaily3AmRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        VListPrefs(context).clearEditMode()
        AlarmScheduler.cancelEditModeExpiry(context)
        AlarmScheduler.cancelDaily3AmRefresh(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetId))
        }
        appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list)
        AlarmScheduler.scheduleDaily3AmRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_EDIT_MODE -> handleToggleEditMode(context)
            ACTION_ROW_CLICK -> handleRowClick(context, intent)
        }
    }

    private fun handleToggleEditMode(context: Context) {
        val prefs = VListPrefs(context)
        val now = System.currentTimeMillis()
        if (prefs.isEditModeActive(now)) {
            prefs.clearEditMode()
            AlarmScheduler.cancelEditModeExpiry(context)
        } else {
            val expiresAt = now + EDIT_MODE_DURATION_MS
            prefs.setEditModeExpiresAt(expiresAt)
            AlarmScheduler.scheduleEditModeExpiry(context, expiresAt)
        }
        WidgetUpdater.updateAllFull(context)
    }

    private fun handleRowClick(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return
        val rowAction = intent.getStringExtra(EXTRA_ROW_ACTION) ?: return

        val prefs = VListPrefs(context)
        val now = System.currentTimeMillis()
        val isEditing = prefs.isEditModeActive(now)

        // If edit mode expired before this tap landed, treat the widget as normal mode and re-render.
        if (!isEditing && (rowAction == ROW_ACTION_EDIT || rowAction == ROW_ACTION_DELETE)) {
            prefs.clearEditMode()
            WidgetUpdater.updateAllFull(context)
            return
        }

        when (rowAction) {
            ROW_ACTION_TOGGLE -> {
                val pendingResult = goAsync()
                TaskRepository.getInstance(context).toggleDoneAsync(taskId) {
                    WidgetUpdater.notifyDataChanged(context)
                    pendingResult.finish()
                }
            }
            ROW_ACTION_DELETE -> {
                renewEditMode(context, prefs, now)
                val pendingResult = goAsync()
                TaskRepository.getInstance(context).deleteByIdAsync(taskId) {
                    WidgetUpdater.notifyDataChanged(context)
                    pendingResult.finish()
                }
            }
            ROW_ACTION_EDIT -> {
                renewEditMode(context, prefs, now)
                val taskText = intent.getStringExtra(EXTRA_TASK_TEXT).orEmpty()
                val editIntent = Intent(context, EditTaskActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EditTaskActivity.EXTRA_TASK_ID, taskId)
                    putExtra(EditTaskActivity.EXTRA_TASK_TEXT, taskText)
                }
                startActivityWithBalOptions(context, editIntent)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_EDIT_MODE = "com.vlist.app.action.TOGGLE_EDIT_MODE"
        const val ACTION_ROW_CLICK = "com.vlist.app.action.ROW_CLICK"

        const val EXTRA_ROW_ACTION = "row_action"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_TASK_TEXT = "task_text"

        const val ROW_ACTION_TOGGLE = "toggle"
        const val ROW_ACTION_EDIT = "edit"
        const val ROW_ACTION_DELETE = "delete"

        const val EDIT_MODE_DURATION_MS = 30_000L

        private const val REQ_MIC = 1001
        private const val REQ_EDIT_TOGGLE = 1002
        private const val REQ_CLEAR_ALL = 1003
        private const val REQ_ROW_TEMPLATE = 1004

        private val HEADER_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

        fun renewEditMode(
            context: Context,
            prefs: VListPrefs = VListPrefs(context),
            nowMillis: Long = System.currentTimeMillis()
        ) {
            val expiresAt = nowMillis + EDIT_MODE_DURATION_MS
            prefs.setEditModeExpiresAt(expiresAt)
            AlarmScheduler.scheduleEditModeExpiry(context, expiresAt)
        }

        fun buildRemoteViews(context: Context, appWidgetId: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_vlist)
            val prefs = VListPrefs(context)
            val now = System.currentTimeMillis()
            val isEditMode = prefs.isEditModeActive(now)

            if (isEditMode) {
                views.setInt(
                    R.id.widget_top_bar,
                    "setBackgroundColor",
                    ContextCompat.getColor(context, R.color.widget_bar_editing)
                )
                views.setTextViewText(R.id.widget_header_text, context.getString(R.string.widget_editing))
                views.setTextColor(
                    R.id.widget_header_text,
                    ContextCompat.getColor(context, R.color.widget_editing_text)
                )
                views.setInt(
                    R.id.btn_widget_edit,
                    "setBackgroundResource",
                    R.drawable.bg_btn_edit_active
                )
            } else {
                // Ensure stale expired timestamps are cleaned up whenever rendered.
                prefs.clearEditMode()
                views.setInt(
                    R.id.widget_top_bar,
                    "setBackgroundColor",
                    ContextCompat.getColor(context, R.color.widget_bar_normal)
                )
                views.setTextViewText(
                    R.id.widget_header_text,
                    HEADER_DATE_FORMATTER.format(LocalDate.now())
                )
                views.setTextColor(
                    R.id.widget_header_text,
                    ContextCompat.getColor(context, R.color.text_primary)
                )
                views.setInt(
                    R.id.btn_widget_edit,
                    "setBackgroundResource",
                    R.drawable.bg_btn_edit
                )
            }

            // Mic button -> translucent MicActivity
            val micIntent = Intent(context, MicActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.btn_widget_mic,
                activityPendingIntent(context, REQ_MIC, micIntent)
            )

            // Pencil button -> toggle edit mode
            val editToggleIntent = Intent(context, VListWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_EDIT_MODE
            }
            views.setOnClickPendingIntent(
                R.id.btn_widget_edit,
                PendingIntent.getBroadcast(
                    context,
                    REQ_EDIT_TOGGLE,
                    editToggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            // Clear-all button -> confirmation dialog Activity
            val clearIntent = Intent(context, ClearAllActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.btn_widget_clear,
                activityPendingIntent(context, REQ_CLEAR_ALL, clearIntent)
            )

            // Collection ListView adapter + empty state
            val adapterIntent = Intent(context, VListWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_list, adapterIntent)
            views.setEmptyView(R.id.widget_list, R.id.widget_empty)

            // Template PendingIntent must be FLAG_MUTABLE so per-row fill-in intents work on Android 12+.
            val rowTemplateIntent = Intent(context, VListWidgetProvider::class.java).apply {
                action = ACTION_ROW_CLICK
            }
            views.setPendingIntentTemplate(
                R.id.widget_list,
                mutableBroadcastPendingIntent(context, REQ_ROW_TEMPLATE, rowTemplateIntent)
            )

            return views
        }

        private fun activityPendingIntent(
            context: Context,
            requestCode: Int,
            intent: Intent
        ): PendingIntent {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                PendingIntent.getActivity(context, requestCode, intent, flags, options)
            } else {
                PendingIntent.getActivity(context, requestCode, intent, flags)
            }
        }

        private fun mutableBroadcastPendingIntent(
            context: Context,
            requestCode: Int,
            intent: Intent
        ): PendingIntent {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            return PendingIntent.getBroadcast(context, requestCode, intent, flags)
        }

        private fun startActivityWithBalOptions(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                context.startActivity(intent, options)
            } else {
                context.startActivity(intent)
            }
        }
    }
}
