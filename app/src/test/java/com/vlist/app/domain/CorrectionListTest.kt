package com.vlist.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CorrectionListTest {

    @Test
    fun parsesJsonAndAppliesCaseInsensitiveWholePhraseMatch() {
        val json = """
            {
              "l i c": "LIC",
              "u p i": "UPI"
            }
        """.trimIndent()
        val list = CorrectionList.fromJson(json)

        assertEquals("Pay LIC premium", list.apply("Pay L I C premium"))
        assertEquals("Send via UPI", list.apply("Send via u p i"))
        assertEquals("LIC", list.apply("l i c"))
    }

    @Test
    fun doesNotReplaceInsideWords() {
        val list = CorrectionList(mapOf("lic" to "LIC"))
        assertEquals("Public park", list.apply("Public park"))
        assertEquals("LIC office", list.apply("lic office"))
    }

    @Test
    fun longerPhraseTakesPrecedenceOverShorter() {
        val list = CorrectionList(
            mapOf(
                "bank" to "Bank",
                "state bank" to "SBI"
            )
        )
        assertEquals("Visit SBI branch", list.apply("Visit state bank branch"))
    }

    @Test
    fun parsesEmptyJsonObject() {
        val list = CorrectionList.fromJson("{}")
        assertEquals("hello", list.apply("hello"))
    }
}
