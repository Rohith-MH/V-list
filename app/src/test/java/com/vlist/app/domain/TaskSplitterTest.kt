package com.vlist.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskSplitterTest {

    @Test
    fun splitsOnPausesAndWholeWordNext() {
        val segments = listOf(
            "buy milk next pay electricity bill",
            "call doctor NEXT book cab"
        )
        val result = TaskSplitter.split(segments).map { it.trim() }
        assertEquals(
            listOf("buy milk", "pay electricity bill", "call doctor", "book cab"),
            result
        )
    }

    @Test
    fun doesNotSplitOnAndOrSubstringsContainingNext() {
        val result = TaskSplitter.split("buy bread and butter in context of nextdoor")
        assertEquals(listOf("buy bread and butter in context of nextdoor"), result)
    }

    @Test
    fun skipsEmptyAndLeadingTrailingNext() {
        val result = TaskSplitter.split(listOf("  ", "next buy milk next", ""))
            .map { it.trim() }
        assertEquals(listOf("buy milk"), result)
    }

    @Test
    fun stopsAtWholeWordDoneAndDiscardsTrailingText() {
        val result = TaskSplitter.split(
            listOf("buy milk next pay bill DONE ignore extra", "call mom")
        ).map { it.trim() }
        assertEquals(listOf("buy milk", "pay bill"), result)
    }

    @Test
    fun doesNotTreatSubstringsOfDoneAsStopCommand() {
        assertFalse(TaskSplitter.containsDone("don't forget milk"))
        assertTrue(TaskSplitter.containsDone("buy milk done"))
        val result = TaskSplitter.split("don't forget milk").map { it.trim() }
        assertEquals(listOf("don't forget milk"), result)
    }
}
