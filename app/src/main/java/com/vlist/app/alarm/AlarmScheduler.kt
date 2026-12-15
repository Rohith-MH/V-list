package com.vlist.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.vlist.app.domain.CutoffCalculator

/**
 * Schedules non-waking inexact alarms for daily 3:00 AM widget refresh/cleanup
 * and best-effort edit-mode 30s expiry re-renders. Never uses exact alarms.
 */
object AlarmScheduler {

    const val ACTION_DAILY_3AM = "com.vlist.app.action.DAILY_3AM"
    const val ACTION_EDIT_EXPIRE = "com.vlist.app.action.EDIT_EXPIRE"

    private const val REQ_DAILY_3AM = 2001
    private const val REQ_EDIT_EXPIRE = 2002

    fun scheduleDaily3AmRefresh(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = CutoffCalculator.next3AmMillis(nowMillis)
        alarmManager.set(AlarmManager.RTC, triggerAt, dailyPendingIntent(context))
    }

    fun cancelDaily3AmRefresh(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(dailyPendingIntent(context))
    }

    fun scheduleEditModeExpiry(context: Context, expiresAtMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.set(AlarmManager.RTC, expiresAtMillis, editExpirePendingIntent(context))
    }

    fun cancelEditModeExpiry(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(editExpirePendingIntent(context))
    }

    private fun dailyPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, InternalAlarmReceiver::class.java).setAction(ACTION_DAILY_3AM)
        return PendingIntent.getBroadcast(
            context,
            REQ_DAILY_3AM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun editExpirePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, InternalAlarmReceiver::class.java).setAction(ACTION_EDIT_EXPIRE)
        return PendingIntent.getBroadcast(
            context,
            REQ_EDIT_EXPIRE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
