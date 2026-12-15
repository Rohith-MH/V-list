package com.vlist.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vlist.app.EditTaskActivity
import com.vlist.app.alarm.AlarmScheduler
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.VListPrefs

/**
 * Non-exported receiver for widget PendingIntent clicks (edit toggle, row toggle/delete/edit)
 * so external apps cannot spoof widget broadcasts.
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            VListWidgetProvider.ACTION_TOGGLE_EDIT_MODE -> handleToggleEditMode(context)
            VListWidgetProvider.ACTION_ROW_CLICK -> handleRowClick(context, intent)
        }
    }

    private fun handleToggleEditMode(context: Context) {
        val prefs = VListPrefs(context)
        val now = System.currentTimeMillis()
        if (prefs.isEditModeActive(now)) {
            prefs.clearEditMode()
            AlarmScheduler.cancelEditModeExpiry(context)
        } else {
            val expiresAt = now + VListWidgetProvider.EDIT_MODE_DURATION_MS
            prefs.setEditModeExpiresAt(expiresAt)
            AlarmScheduler.scheduleEditModeExpiry(context, expiresAt)
        }
        WidgetUpdater.updateAllFull(context)
    }

    private fun handleRowClick(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(VListWidgetProvider.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return
        val rowAction = intent.getStringExtra(VListWidgetProvider.EXTRA_ROW_ACTION) ?: return

        val prefs = VListPrefs(context)
        val now = System.currentTimeMillis()
        val isEditing = prefs.isEditModeActive(now)

        if (!isEditing &&
            (rowAction == VListWidgetProvider.ROW_ACTION_EDIT ||
                rowAction == VListWidgetProvider.ROW_ACTION_DELETE)
        ) {
            prefs.clearEditMode()
            WidgetUpdater.updateAllFull(context)
            return
        }

        when (rowAction) {
            VListWidgetProvider.ROW_ACTION_TOGGLE -> {
                val pendingResult = goAsync()
                TaskRepository.getInstance(context).toggleDoneAsync(taskId) {
                    WidgetUpdater.notifyDataChanged(context)
                    pendingResult.finish()
                }
            }

            VListWidgetProvider.ROW_ACTION_DELETE -> {
                VListWidgetProvider.renewEditMode(context, prefs, now)
                val pendingResult = goAsync()
                TaskRepository.getInstance(context).deleteByIdAsync(taskId) {
                    WidgetUpdater.notifyDataChanged(context)
                    pendingResult.finish()
                }
            }

            VListWidgetProvider.ROW_ACTION_EDIT -> {
                VListWidgetProvider.renewEditMode(context, prefs, now)
                val taskText = intent.getStringExtra(VListWidgetProvider.EXTRA_TASK_TEXT).orEmpty()
                val editIntent = Intent(context, EditTaskActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EditTaskActivity.EXTRA_TASK_ID, taskId)
                    putExtra(EditTaskActivity.EXTRA_TASK_TEXT, taskText)
                }
                context.startActivity(editIntent)
            }
        }
    }
}
