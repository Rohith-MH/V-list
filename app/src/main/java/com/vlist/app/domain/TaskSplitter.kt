package com.vlist.app.domain

/**
 * Splits spoken recognition segments into raw task candidates on pauses and the whole word "next",
 * and stops at the whole word "done".
 * Intentionally does NOT split on "and" so phrases like "bread and butter" remain a single task.
 */
object TaskSplitter {

    private val NEXT_WORD_REGEX = Regex("(?i)\\bnext\\b")
    private val DONE_WORD_REGEX = Regex("(?i)\\bdone\\b")

    fun split(segments: List<String>): List<String> {
        if (segments.isEmpty()) return emptyList()
        val result = ArrayList<String>(segments.size)
        for (segment in segments) {
            if (segment.isBlank()) continue
            val doneMatch = DONE_WORD_REGEX.find(segment)
            val effective = if (doneMatch != null) {
                segment.substring(0, doneMatch.range.first)
            } else {
                segment
            }
            if (effective.isNotBlank()) {
                val parts = NEXT_WORD_REGEX.split(effective)
                for (part in parts) {
                    if (part.isNotBlank()) {
                        result.add(part)
                    }
                }
            }
            if (doneMatch != null) break
        }
        return result
    }

    fun split(text: String): List<String> = split(listOf(text))

    fun containsDone(text: String): Boolean = DONE_WORD_REGEX.containsMatchIn(text)

    fun textBeforeDone(text: String): String {
        val match = DONE_WORD_REGEX.find(text) ?: return text
        return text.substring(0, match.range.first)
    }
}
