package com.vlist.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.VListPrefs
import com.vlist.app.widget.WidgetUpdater

/**
 * Non-exported receiver for AlarmManager PendingIntents (3:00 AM daily refresh/cleanup
 * and 30s edit-mode expiry) so external apps cannot trigger alarm actions.
 */
class InternalAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_EDIT_EXPIRE -> {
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
        }
    }
}
