package com.vlist.app.domain

import java.util.Locale

/**
 * Cleans each raw task segment in the specified order:
 * trim -> correction list -> capitalize first letter -> cap at ~40 chars at word boundary + "…" -> skip empty.
 */
class TaskTextProcessor(
    private val correctionList: CorrectionList = CorrectionList.EMPTY,
    private val maxLength: Int = DEFAULT_MAX_LENGTH
) {

    fun process(rawText: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        val corrected = correctionList.apply(trimmed).trim()
        if (corrected.isEmpty()) return null

        val capitalized = corrected.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.ENGLISH) else ch.toString()
        }

        return capAtWordBoundary(capitalized)
    }

    fun processAll(segments: List<String>): List<String> {
        return TaskSplitter.split(segments).mapNotNull(::process)
    }

    private fun capAtWordBoundary(text: String): String {
        if (text.length <= maxLength) return text
        // Reserve one character for the trailing ellipsis so the output stays within maxLength.
        val limit = (maxLength - 1).coerceAtLeast(1)
        val searchEnd = (limit + 1).coerceAtMost(text.length)
        val lastSpace = text.substring(0, searchEnd).lastIndexOf(' ')
        val cut = if (lastSpace > 0) {
            text.substring(0, lastSpace).trimEnd()
        } else {
            text.substring(0, limit).trimEnd()
        }
        if (cut.isEmpty()) return text.take(limit) + ELLIPSIS
        return cut + ELLIPSIS
    }

    companion object {
        const val DEFAULT_MAX_LENGTH = 40
        private const val ELLIPSIS = "…"
    }
}
