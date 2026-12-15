package com.vlist.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class HistoryGrouperTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    @Test
    fun groupsTasksByLocalDateNewestFirstWithFriendlyLabels() {
        val today = LocalDate.of(2026, 12, 15)
        val t1 = ZonedDateTime.of(2026, 12, 15, 18, 0, 0, 0, ist).toInstant().toEpochMilli()
        val t2 = ZonedDateTime.of(2026, 12, 14, 14, 0, 0, 0, ist).toInstant().toEpochMilli()
        val t3 = ZonedDateTime.of(2026, 12, 14, 19, 30, 0, 0, ist).toInstant().toEpochMilli()
        val t4 = ZonedDateTime.of(2026, 12, 12, 9, 15, 0, 0, ist).toInstant().toEpochMilli()

        val groups = HistoryGrouper.groupByDate(
            entries = listOf(
                HistoryGrouper.HistoryEntry(1, "Pay salary", t2),
                HistoryGrouper.HistoryEntry(2, "Buy milk", t1),
                HistoryGrouper.HistoryEntry(3, "Call bank", t4),
                HistoryGrouper.HistoryEntry(4, "Water plants", t3)
            ),
            today = today,
            zoneId = ist
        )

        assertEquals(3, groups.size)
        assertEquals("Today · Tue, 15 Dec", groups[0].label)
        assertEquals(listOf("Buy milk"), groups[0].items.map { it.text })

        assertEquals("Yesterday · Mon, 14 Dec", groups[1].label)
        assertEquals(listOf("Water plants", "Pay salary"), groups[1].items.map { it.text })

        assertEquals("Sat, 12 Dec", groups[2].label)
        assertEquals(listOf("Call bank"), groups[2].items.map { it.text })
    }
}
