package com.vlist.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Single to-do item stored in Room.
 * Done tasks keep [doneAt] so the widget can show them until the next 3:00 AM cutoff.
 */
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val text: String,
    val createdAt: Long,
    val isDone: Boolean = false,
    val doneAt: Long? = null
)
