package com.vlist.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.ContextCompat
import com.vlist.app.R
import com.vlist.app.data.TaskEntity
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.VListPrefs

/**
 * Provides scrollable task rows for the classic RemoteViews ListView.
 */
class VListWidgetService : RemoteViewsService() {

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return VListRemoteViewsFactory(applicationContext)
    }

    private class VListRemoteViewsFactory(
        private val context: Context
    ) : RemoteViewsFactory {

        private val repository = TaskRepository.getInstance(context)
        private val prefs = VListPrefs(context)

        private var tasks: List<TaskEntity> = emptyList()
        private var textSizeSp: Float = 18f
        private var isEditMode: Boolean = false

        override fun onCreate() = Unit

        override fun onDataSetChanged() {
            val now = System.currentTimeMillis()
            // RemoteViewsService invokes onDataSetChanged on a binder thread off the main thread.
            tasks = repository.getVisibleTasksSync(now)
            textSizeSp = prefs.getTextSize().sp
            isEditMode = prefs.isEditModeActive(now)
        }

        override fun onDestroy() {
            tasks = emptyList()
        }

        override fun getCount(): Int = tasks.size

        override fun getViewAt(position: Int): RemoteViews {
            if (position < 0 || position >= tasks.size) {
                return RemoteViews(context.packageName, R.layout.widget_task_row)
            }
            val task = tasks[position]
            val row = RemoteViews(context.packageName, R.layout.widget_task_row)

            row.setTextViewText(R.id.row_text, task.text)
            row.setTextViewTextSize(R.id.row_text, TypedValue.COMPLEX_UNIT_SP, textSizeSp)

            if (task.isDone) {
                row.setImageViewResource(R.id.row_checkbox, R.drawable.ic_checkbox_checked)
                row.setInt(
                    R.id.row_text,
                    "setPaintFlags",
                    Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
                )
                row.setTextColor(
                    R.id.row_text,
                    ContextCompat.getColor(context, R.color.task_done_text)
                )
            } else {
                row.setImageViewResource(R.id.row_checkbox, R.drawable.ic_checkbox_unchecked)
                row.setInt(R.id.row_text, "setPaintFlags", Paint.ANTI_ALIAS_FLAG)
                row.setTextColor(
                    R.id.row_text,
                    ContextCompat.getColor(context, R.color.text_primary)
                )
            }

            if (isEditMode) {
                row.setViewVisibility(R.id.btn_row_delete, View.VISIBLE)
                val editFillIn = Intent().apply {
                    putExtra(
                        VListWidgetProvider.EXTRA_ROW_ACTION,
                        VListWidgetProvider.ROW_ACTION_EDIT
                    )
                    putExtra(VListWidgetProvider.EXTRA_TASK_ID, task.id)
                    putExtra(VListWidgetProvider.EXTRA_TASK_TEXT, task.text)
                }
                row.setOnClickFillInIntent(R.id.row_main, editFillIn)

                val deleteFillIn = Intent().apply {
                    putExtra(
                        VListWidgetProvider.EXTRA_ROW_ACTION,
                        VListWidgetProvider.ROW_ACTION_DELETE
                    )
                    putExtra(VListWidgetProvider.EXTRA_TASK_ID, task.id)
                }
                row.setOnClickFillInIntent(R.id.btn_row_delete, deleteFillIn)
            } else {
                row.setViewVisibility(R.id.btn_row_delete, View.GONE)
                val toggleFillIn = Intent().apply {
                    putExtra(
                        VListWidgetProvider.EXTRA_ROW_ACTION,
                        VListWidgetProvider.ROW_ACTION_TOGGLE
                    )
                    putExtra(VListWidgetProvider.EXTRA_TASK_ID, task.id)
                }
                row.setOnClickFillInIntent(R.id.row_main, toggleFillIn)
            }

            return row
        }

        override fun getLoadingView(): RemoteViews? = null

        override fun getViewTypeCount(): Int = 1

        override fun getItemId(position: Int): Long {
            return if (position in tasks.indices) tasks[position].id else position.toLong()
        }

        override fun hasStableIds(): Boolean = true
    }
}
