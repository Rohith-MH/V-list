package com.vlist.app.domain

/**
 * Splits spoken recognition segments into raw task candidates on pauses and the whole word "next".
 * Intentionally does NOT split on "and" so phrases like "bread and butter" remain a single task.
 */
object TaskSplitter {

    private val NEXT_WORD_REGEX = Regex("(?i)\\bnext\\b")

    fun split(segments: List<String>): List<String> {
        if (segments.isEmpty()) return emptyList()
        val result = ArrayList<String>(segments.size)
        for (segment in segments) {
            if (segment.isBlank()) continue
            val parts = NEXT_WORD_REGEX.split(segment)
            for (part in parts) {
                if (part.isNotBlank()) {
                    result.add(part)
                }
            }
        }
        return result
    }

    fun split(text: String): List<String> = split(listOf(text))
}
