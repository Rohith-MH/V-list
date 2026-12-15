package com.vlist.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import com.vlist.app.R

/**
 * Centralizes widget updates so data-only changes do not trigger a full layout redraw.
 */
object WidgetUpdater {

    private const val SCROLL_SETTLE_DELAY_MS = 350L
    private val mainHandler = Handler(Looper.getMainLooper())

    fun getWidgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(ComponentName(context, VListWidgetProvider::class.java))
    }

    /**
     * Re-renders full widget views (top bar date/edit color, click intents) and notifies list data.
     */
    fun updateAllFull(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = getWidgetIds(context)
        if (ids.isEmpty()) return
        for (id in ids) {
            val views = VListWidgetProvider.buildRemoteViews(context, id)
            manager.updateAppWidget(id, views)
        }
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
    }

    /**
     * Refreshes only the list rows so scroll position is preserved when toggling done/undone.
     */
    fun notifyDataChanged(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = getWidgetIds(context)
        if (ids.isEmpty()) return
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
    }

    /**
     * Refreshes list data after adding tasks and scrolls to the bottom pending task without full redraw.
     */
    fun notifyTasksAdded(context: Context, scrollToIndex: Int) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = getWidgetIds(appContext)
        if (ids.isEmpty()) return
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        scrollToPosition(appContext, scrollToIndex)
        mainHandler.postDelayed(
            { scrollToPosition(appContext, scrollToIndex) },
            SCROLL_SETTLE_DELAY_MS
        )
    }

    fun scrollToPosition(context: Context, position: Int) {
        if (position < 0) return
        val manager = AppWidgetManager.getInstance(context)
        val ids = getWidgetIds(context)
        if (ids.isEmpty()) return
        val partial = RemoteViews(context.packageName, R.layout.widget_vlist)
        partial.setScrollPosition(R.id.widget_list, position)
        manager.partiallyUpdateAppWidget(ids, partial)
    }
}
