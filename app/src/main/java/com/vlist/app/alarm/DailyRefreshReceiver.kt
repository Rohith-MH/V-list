package com.vlist.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vlist.app.widget.WidgetUpdater

/**
 * Handles system-protected boot and clock/timezone broadcasts to reschedule the 3:00 AM alarm
 * and refresh placed widgets.
 */
class DailyRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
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
