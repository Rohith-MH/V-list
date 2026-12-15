package com.vlist.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CutoffCalculatorTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    @Test
    fun after3Am_returnsSameDay3Am() {
        val now = ZonedDateTime.of(2026, 12, 15, 21, 5, 0, 0, ist)
        val expectedMostRecent = ZonedDateTime.of(2026, 12, 15, 3, 0, 0, 0, ist)
        val expectedNext = ZonedDateTime.of(2026, 12, 16, 3, 0, 0, 0, ist)

        assertEquals(
            expectedMostRecent.toInstant().toEpochMilli(),
            CutoffCalculator.mostRecent3AmMillis(now.toInstant().toEpochMilli(), ist)
        )
        assertEquals(
            expectedNext.toInstant().toEpochMilli(),
            CutoffCalculator.next3AmMillis(now.toInstant().toEpochMilli(), ist)
        )
    }

    @Test
    fun before3Am_returnsPreviousDay3Am() {
        val now = ZonedDateTime.of(2026, 12, 15, 2, 59, 59, 0, ist)
        val expectedMostRecent = ZonedDateTime.of(2026, 12, 14, 3, 0, 0, 0, ist)
        val expectedNext = ZonedDateTime.of(2026, 12, 15, 3, 0, 0, 0, ist)

        assertEquals(
            expectedMostRecent.toInstant().toEpochMilli(),
            CutoffCalculator.mostRecent3AmMillis(now.toInstant().toEpochMilli(), ist)
        )
        assertEquals(
            expectedNext.toInstant().toEpochMilli(),
            CutoffCalculator.next3AmMillis(now.toInstant().toEpochMilli(), ist)
        )
    }

    @Test
    fun exactlyAt3Am_returnsToday3Am() {
        val now = ZonedDateTime.of(2026, 12, 15, 3, 0, 0, 0, ist)
        val expectedNext = ZonedDateTime.of(2026, 12, 16, 3, 0, 0, 0, ist)

        assertEquals(
            now.toInstant().toEpochMilli(),
            CutoffCalculator.mostRecent3AmMillis(now.toInstant().toEpochMilli(), ist)
        )
        assertEquals(
            expectedNext.toInstant().toEpochMilli(),
            CutoffCalculator.next3AmMillis(now.toInstant().toEpochMilli(), ist)
        )
    }

    @Test
    fun sevenDaysAgo_handlesDst() {
        val ny = ZoneId.of("America/New_York")
        // Spring-forward DST occurred on 2026-03-08 in New York.
        val now = ZonedDateTime.of(2026, 3, 10, 12, 0, 0, 0, ny)
        val expected = ZonedDateTime.of(2026, 3, 3, 12, 0, 0, 0, ny)

        assertEquals(
            expected.toInstant().toEpochMilli(),
            CutoffCalculator.sevenDaysAgoMillis(now.toInstant().toEpochMilli(), ny)
        )
    }
}
