package com.vlist.app

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import com.vlist.app.data.TaskRepository
import com.vlist.app.widget.VListWidgetProvider
import com.vlist.app.widget.WidgetUpdater

/**
 * Light dialog-style Activity opened from edit mode to modify a single task's text.
 */
class EditTaskActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_task)

        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) {
            finish()
            return
        }

        val initialText = intent.getStringExtra(EXTRA_TASK_TEXT).orEmpty()
        val input = findViewById<EditText>(R.id.edit_task_input)
        input.setText(initialText)
        input.setSelection(initialText.length)
        input.requestFocus()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)

        findViewById<Button>(R.id.btn_edit_cancel).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btn_edit_save).setOnClickListener {
            val updated = input.text.toString().trim()
            if (updated.isEmpty()) {
                finish()
                return@setOnClickListener
            }
            VListWidgetProvider.renewEditMode(this)
            TaskRepository.getInstance(this).updateTextAsync(taskId, updated) {
                WidgetUpdater.notifyDataChanged(this)
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TEXT = "extra_task_text"
    }
}
