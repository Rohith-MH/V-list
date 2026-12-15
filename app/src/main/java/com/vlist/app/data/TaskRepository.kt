package com.vlist.app.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.vlist.app.domain.CutoffCalculator
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Serializes all Room reads/writes onto a single background executor so UI and receivers
 * never touch SQLite on the main thread.
 */
class TaskRepository private constructor(private val dao: TaskDao) {

    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun getVisibleTasksSync(nowMillis: Long = System.currentTimeMillis()): List<TaskEntity> {
        val cutoff = CutoffCalculator.mostRecent3AmMillis(nowMillis)
        return dao.getVisibleTasks(cutoff)
    }

    fun getVisibleTaskCountAsync(
        nowMillis: Long = System.currentTimeMillis(),
        onResult: (Int) -> Unit
    ) {
        ioExecutor.execute {
            val cutoff = CutoffCalculator.mostRecent3AmMillis(nowMillis)
            val count = dao.getVisibleTaskCount(cutoff)
            mainHandler.post { onResult(count) }
        }
    }

    fun getRecentCompletedAsync(
        nowMillis: Long = System.currentTimeMillis(),
        onResult: (List<TaskEntity>) -> Unit
    ) {
        ioExecutor.execute {
            val since = CutoffCalculator.sevenDaysAgoMillis(nowMillis)
            val list = dao.getCompletedSince(since)
            mainHandler.post { onResult(list) }
        }
    }

    fun seedDemoCompletedTaskAsync(
        text: String,
        doneAtMillis: Long,
        onDone: () -> Unit = {}
    ) {
        ioExecutor.execute {
            dao.insert(
                TaskEntity(
                    text = text,
                    createdAt = doneAtMillis - 60_000L,
                    isDone = true,
                    doneAt = doneAtMillis
                )
            )
            mainHandler.post(onDone)
        }
    }

    fun addTasksAsync(
        texts: List<String>,
        onDone: (insertedIds: List<Long>, pendingCount: Int) -> Unit
    ) {
        if (texts.isEmpty()) {
            mainHandler.post { onDone(emptyList(), 0) }
            return
        }
        ioExecutor.execute {
            val baseTime = System.currentTimeMillis()
            // Preserve spoken order even when multiple tasks insert within the same millisecond.
            val entities = texts.mapIndexed { index, text ->
                TaskEntity(text = text, createdAt = baseTime + index)
            }
            val ids = dao.insertAll(entities)
            // Done tasks sit below unfinished ones, so scroll to the last unfinished task.
            val pendingCount = dao.getPendingTaskCount()
            mainHandler.post { onDone(ids, pendingCount) }
        }
    }

    fun toggleDoneAsync(id: Long, onDone: () -> Unit = {}) {
        ioExecutor.execute {
            val existing = dao.getTaskById(id)
            if (existing != null) {
                val nowDone = !existing.isDone
                dao.setDone(id, nowDone, if (nowDone) System.currentTimeMillis() else null)
            }
            mainHandler.post(onDone)
        }
    }

    fun updateTextAsync(id: Long, newText: String, onDone: () -> Unit = {}) {
        ioExecutor.execute {
            dao.updateText(id, newText)
            mainHandler.post(onDone)
        }
    }

    fun deleteByIdAsync(id: Long, onDone: () -> Unit = {}) {
        ioExecutor.execute {
            dao.deleteById(id)
            mainHandler.post(onDone)
        }
    }

    fun deleteByIdsAsync(ids: List<Long>, onDone: () -> Unit = {}) {
        if (ids.isEmpty()) {
            mainHandler.post(onDone)
            return
        }
        ioExecutor.execute {
            dao.deleteByIds(ids)
            mainHandler.post(onDone)
        }
    }

    fun deleteAllAsync(onDone: () -> Unit = {}) {
        ioExecutor.execute {
            dao.deleteAll()
            mainHandler.post(onDone)
        }
    }

    fun deleteAllCompletedAsync(onDone: () -> Unit = {}) {
        ioExecutor.execute {
            dao.deleteAllCompleted()
            mainHandler.post(onDone)
        }
    }

    fun deleteOldDoneTasksSync(nowMillis: Long = System.currentTimeMillis()): Int {
        val threshold = CutoffCalculator.sevenDaysAgoMillis(nowMillis)
        return dao.deleteDoneBefore(threshold)
    }

    fun runOnIo(block: (TaskRepository) -> Unit) {
        ioExecutor.execute { block(this) }
    }

    companion object {
        @Volatile
        private var instance: TaskRepository? = null

        fun getInstance(context: Context): TaskRepository {
            return instance ?: synchronized(this) {
                instance ?: TaskRepository(VListDatabase.getInstance(context).taskDao())
                    .also { instance = it }
            }
        }
    }
}
