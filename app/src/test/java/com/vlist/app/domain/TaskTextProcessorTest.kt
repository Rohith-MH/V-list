package com.vlist.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskTextProcessorTest {

    private val processor = TaskTextProcessor(
        CorrectionList(mapOf("l i c" to "LIC"))
    )

    @Test
    fun trimsCorrectsAndCapitalizesInOrder() {
        assertEquals("Pay LIC premium", processor.process("   pay l i c premium   "))
        assertEquals("LIC", processor.process("l i c"))
        assertEquals("Buy milk and eggs", processor.process("  buy milk and eggs "))
    }

    @Test
    fun skipsBlankOrWhitespaceOnlyInputs() {
        assertNull(processor.process(""))
        assertNull(processor.process("   \t "))
    }

    @Test
    fun capsLongTextAtWordBoundaryWithEllipsis() {
        val input = "buy fresh organic vegetables from the neighborhood market"
        val result = processor.process(input)!!
        assertTrue("Expected <= 40 chars, got ${result.length}: $result", result.length <= 40)
        assertEquals("Buy fresh organic vegetables from the…", result)
    }

    @Test
    fun capsSingleVeryLongWordWithoutCrashing() {
        val input = "supercalifragilisticexpialidocioussomethingextra"
        val result = processor.process(input)!!
        assertEquals(40, result.length)
        assertTrue(result.endsWith("…"))
    }

    @Test
    fun processAllSplitsAndCleans() {
        val results = processor.processAll(
            listOf("  pay l i c next buy bread and jam  ", "   ", "call mom")
        )
        assertEquals(
            listOf("Pay LIC", "Buy bread and jam", "Call mom"),
            results
        )
    }
}
