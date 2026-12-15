package com.vlist.app.domain

import org.junit.Assert.assertEquals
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
}
