package com.vlist.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure date-grouping and header formatting for the 7-day completed task history screen.
 */
object HistoryGrouper {

    data class HistoryEntry(
        val id: Long,
        val text: String,
        val completedAtMillis: Long
    )

    data class DayGroup(
        val date: LocalDate,
        val label: String,
        val items: List<HistoryEntry>
    )

    private val DAY_FORMATTER = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

    fun groupByDate(
        entries: List<HistoryEntry>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<DayGroup> {
        if (entries.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<LocalDate, MutableList<HistoryEntry>>()
        val sorted = entries.sortedByDescending { it.completedAtMillis }
        for (entry in sorted) {
            val localDate = Instant.ofEpochMilli(entry.completedAtMillis)
                .atZone(zoneId)
                .toLocalDate()
            grouped.getOrPut(localDate) { mutableListOf() }.add(entry)
        }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (date, items) ->
                DayGroup(
                    date = date,
                    label = formatDayLabel(date, today),
                    items = items
                )
            }
    }

    fun formatDayLabel(date: LocalDate, today: LocalDate): String {
        val shortDate = DAY_FORMATTER.format(date)
        return when (date) {
            today -> "Today · $shortDate"
            today.minusDays(1) -> "Yesterday · $shortDate"
            else -> shortDate
        }
    }
}
