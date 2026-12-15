package com.vlist.app

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import com.vlist.app.alarm.AlarmScheduler
import com.vlist.app.data.TaskRepository
import com.vlist.app.data.VListPrefs
import com.vlist.app.widget.WidgetUpdater

/**
 * Light dialog-style Activity confirming permanent deletion of all tasks from the widget.
 */
class ClearAllActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_clear_all)

        val questionView = findViewById<TextView>(R.id.text_clear_all_question)
        val btnNo = findViewById<Button>(R.id.btn_clear_no)
        val btnYes = findViewById<Button>(R.id.btn_clear_yes)

        questionView.text = getString(R.string.clear_all_question, 0)
        TaskRepository.getInstance(this).getVisibleTaskCountAsync { count ->
            questionView.text = getString(R.string.clear_all_question, count)
        }

        btnNo.setOnClickListener { finish() }

        btnYes.setOnClickListener {
            VListPrefs(this).clearEditMode()
            AlarmScheduler.cancelEditModeExpiry(this)
            TaskRepository.getInstance(this).deleteAllAsync {
                WidgetUpdater.updateAllFull(this)
                finish()
            }
        }
    }
}
