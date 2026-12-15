package com.vlist.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface TaskDao {

    /**
     * Returns all unfinished tasks first (oldest-first), followed by tasks completed after
     * [cutoffMillis] (most recent 3:00 AM) at the bottom.
     */
    @Query(
        "SELECT * FROM tasks " +
            "WHERE isDone = 0 OR (isDone = 1 AND doneAt > :cutoffMillis) " +
            "ORDER BY isDone ASC, doneAt ASC, createdAt ASC, id ASC"
    )
    fun getVisibleTasks(cutoffMillis: Long): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM tasks WHERE isDone = 0")
    fun getPendingTaskCount(): Int

    @Query(
        "SELECT COUNT(*) FROM tasks " +
            "WHERE isDone = 0 OR (isDone = 1 AND doneAt > :cutoffMillis)"
    )
    fun getVisibleTaskCount(cutoffMillis: Long): Int

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun getTaskById(id: Long): TaskEntity?

    @Query(
        "SELECT * FROM tasks " +
            "WHERE isDone = 1 AND doneAt IS NOT NULL AND doneAt >= :sinceMillis " +
            "ORDER BY doneAt DESC, id DESC"
    )
    fun getCompletedSince(sinceMillis: Long): List<TaskEntity>

    @Insert
    fun insert(task: TaskEntity): Long

    @Insert
    fun insertAll(tasks: List<TaskEntity>): List<Long>

    @Query("UPDATE tasks SET text = :text WHERE id = :id")
    fun updateText(id: Long, text: String)

    @Query("UPDATE tasks SET isDone = :isDone, doneAt = :doneAt WHERE id = :id")
    fun setDone(id: Long, isDone: Boolean, doneAt: Long?)

    @Query("DELETE FROM tasks WHERE id = :id")
    fun deleteById(id: Long)

    @Query("DELETE FROM tasks WHERE id IN (:ids)")
    fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM tasks")
    fun deleteAll()

    @Query("DELETE FROM tasks WHERE isDone = 1")
    fun deleteAllCompleted(): Int

    @Query("DELETE FROM tasks WHERE isDone = 1 AND doneAt IS NOT NULL AND doneAt < :thresholdMillis")
    fun deleteDoneBefore(thresholdMillis: Long): Int
}
