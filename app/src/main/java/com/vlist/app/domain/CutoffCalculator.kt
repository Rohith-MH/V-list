package com.vlist.app.domain

import java.time.Instant
import java.time.ZoneId

/**
 * Computes local 3:00 AM visibility cutoffs and 7-day retention thresholds.
 * Pure functions allow exact verification in unit tests and consistent evaluation on widget renders.
 */
object CutoffCalculator {

    private const val CUTOFF_HOUR = 3

    /**
     * Returns the epoch millis of the most recent 3:00 AM in [zoneId] at or before [nowMillis].
     * Done tasks with doneAt after this instant remain visible until the next 3:00 AM.
     */
    fun mostRecent3AmMillis(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today3Am = now.toLocalDate().atTime(CUTOFF_HOUR, 0).atZone(zoneId)
        val cutoff = if (now.isBefore(today3Am)) {
            now.toLocalDate().minusDays(1).atTime(CUTOFF_HOUR, 0).atZone(zoneId)
        } else {
            today3Am
        }
        return cutoff.toInstant().toEpochMilli()
    }

    /**
     * Returns the epoch millis of the next upcoming 3:00 AM strictly after [nowMillis]
     * (or today's 3:00 AM if [nowMillis] is before it).
     */
    fun next3AmMillis(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today3Am = now.toLocalDate().atTime(CUTOFF_HOUR, 0).atZone(zoneId)
        val next = if (now.isBefore(today3Am)) {
            today3Am
        } else {
            now.toLocalDate().plusDays(1).atTime(CUTOFF_HOUR, 0).atZone(zoneId)
        }
        return next.toInstant().toEpochMilli()
    }

    /**
     * Returns the epoch millis 7 calendar days before [nowMillis] in [zoneId] for permanent cleanup.
     */
    fun sevenDaysAgoMillis(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        return now.minusDays(7).toInstant().toEpochMilli()
    }
}
