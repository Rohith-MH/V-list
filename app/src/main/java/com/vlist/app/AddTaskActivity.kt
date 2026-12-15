package com.vlist.app

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import com.vlist.app.data.TaskRepository
import com.vlist.app.domain.TaskTextProcessor
import com.vlist.app.widget.WidgetUpdater

/**
 * Light dialog-style Activity for typing a task silently in crowded or quiet environments.
 */
class AddTaskActivity : Activity() {

    private val textProcessor = TaskTextProcessor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_task)

        val input = findViewById<EditText>(R.id.add_task_input)
        val btnConfirm = findViewById<Button>(R.id.btn_add_confirm)
        val btnCancel = findViewById<Button>(R.id.btn_add_cancel)

        input.requestFocus()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)

        fun submit() {
            val cleaned = textProcessor.process(input.text.toString())
            if (cleaned == null) {
                finish()
                return
            }
            btnConfirm.isEnabled = false
            TaskRepository.getInstance(this).addTasksAsync(listOf(cleaned)) { _, pendingCount ->
                val targetIndex = (pendingCount - 1).coerceAtLeast(0)
                WidgetUpdater.notifyTasksAdded(this, targetIndex)
                finish()
            }
        }

        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }

        btnCancel.setOnClickListener { finish() }
        btnConfirm.setOnClickListener { submit() }
    }
}
