package com.vlist.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.VListPrefs
import com.vlist.app.widget.WidgetUpdater

/**
 * Handles the inexact 3:00 AM daily refresh/cleanup, edit-mode expiry re-render,
 * and alarm rescheduling after reboot or clock/timezone changes.
 */
class DailyRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_EDIT_EXPIRE -> {
                // Only re-render if edit mode has actually expired (guards against stale alarms).
                val prefs = VListPrefs(context)
                if (!prefs.isEditModeActive()) {
                    prefs.clearEditMode()
                    WidgetUpdater.updateAllFull(context)
                }
            }

            AlarmScheduler.ACTION_DAILY_3AM -> {
                val pendingResult = goAsync()
                TaskRepository.getInstance(context).runOnIo { repo ->
                    try {
                        repo.deleteOldDoneTasksSync()
                        if (WidgetUpdater.getWidgetIds(context).isNotEmpty()) {
                            AlarmScheduler.scheduleDaily3AmRefresh(context)
                            WidgetUpdater.updateAllFull(context)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                if (WidgetUpdater.getWidgetIds(context).isNotEmpty()) {
                    AlarmScheduler.scheduleDaily3AmRefresh(context)
                    WidgetUpdater.updateAllFull(context)
                }
            }
        }
    }
}
