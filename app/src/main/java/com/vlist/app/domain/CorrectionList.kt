package com.vlist.app.domain

/**
 * Applies whole-phrase case-insensitive replacements loaded from a simple JSON object asset.
 */
class CorrectionList(entries: Map<String, String>) {

    private data class Rule(val regex: Regex, val replacement: String)

    // Sort longest phrases first so specific multi-word matches win over shorter sub-phrases.
    private val rules: List<Rule> = entries.entries
        .filter { it.key.isNotBlank() }
        .sortedByDescending { it.key.length }
        .map { (heard, replacement) ->
            val escaped = Regex.escape(heard.trim())
            val pattern = Regex("(?i)(?<![\\p{L}\\p{N}_])$escaped(?![\\p{L}\\p{N}_])")
            Rule(pattern, replacement)
        }

    fun apply(text: String): String {
        if (text.isEmpty() || rules.isEmpty()) return text
        var result = text
        for (rule in rules) {
            result = rule.regex.replace(result) { rule.replacement }
        }
        return result
    }

    companion object {
        val EMPTY = CorrectionList(emptyMap())

        /**
         * Parses a flat JSON object (`{"heard": "replacement"}`) without Android framework JSON APIs
         * so it runs identically in pure JVM unit tests.
         */
        fun fromJson(json: String): CorrectionList {
            val map = LinkedHashMap<String, String>()
            var i = 0
            val n = json.length

            fun skipWhitespace() {
                while (i < n && json[i].isWhitespace()) i++
            }

            fun readString(): String {
                if (i >= n || json[i] != '"') {
                    throw IllegalArgumentException("Expected '\"' at index $i")
                }
                i++ // skip opening quote
                val sb = StringBuilder()
                while (i < n) {
                    val c = json[i++]
                    when (c) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (i >= n) throw IllegalArgumentException("Unterminated escape")
                            when (val esc = json[i++]) {
                                '"', '\\', '/' -> sb.append(esc)
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (i + 4 > n) throw IllegalArgumentException("Invalid unicode escape")
                                    val hex = json.substring(i, i + 4)
                                    sb.append(hex.toInt(16).toChar())
                                    i += 4
                                }
                                else -> throw IllegalArgumentException("Unknown escape '\\$esc'")
                            }
                        }
                        else -> sb.append(c)
                    }
                }
                throw IllegalArgumentException("Unterminated string")
            }

            skipWhitespace()
            if (i >= n || json[i] != '{') {
                throw IllegalArgumentException("Expected '{' at index $i")
            }
            i++
            skipWhitespace()
            if (i < n && json[i] == '}') {
                return CorrectionList(map)
            }
            while (i < n) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                if (i >= n || json[i] != ':') {
                    throw IllegalArgumentException("Expected ':' at index $i")
                }
                i++
                skipWhitespace()
                val value = readString()
                map[key] = value
                skipWhitespace()
                if (i >= n) throw IllegalArgumentException("Unexpected end of JSON")
                when (json[i++]) {
                    ',' -> continue
                    '}' -> return CorrectionList(map)
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index ${i - 1}")
                }
            }
            throw IllegalArgumentException("Unterminated JSON object")
        }
    }
}
