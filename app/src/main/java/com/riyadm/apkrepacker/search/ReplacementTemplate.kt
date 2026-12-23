package com.riyadm.apkrepacker.search

import java.util.regex.MatchResult

/**
 * A replacement text, ready to be filled in for each match. Expanded here and not by
 * java.util.regex, whose replacement syntax differs between Android versions.
 */
internal class ReplacementTemplate private constructor(private val parts: List<Part>) {

    private sealed interface Part
    private class Fixed(val text: String) : Part
    private class Group(val number: Int) : Part

    /** Adds the replacement for [match]; a group that took no part in it gives nothing. */
    fun appendTo(out: StringBuilder, match: MatchResult) {
        for (part in parts) {
            when (part) {
                is Fixed -> out.append(part.text)
                is Group -> match.group(part.number)?.let(out::append)
            }
        }
    }

    companion object {
        /** Inserts [text] as it is. */
        fun literal(text: String) = ReplacementTemplate(listOf(Fixed(text)))

        /**
         * Reads the replacement syntax of the regex mode: `$0` is the whole match, `$1`... a group,
         * `\n`, `\r` and `\t` a control character, and `\` makes any other character ordinary.
         *
         * @throws IllegalArgumentException for a reference to no group of the regex, or a `\` at the end
         */
        fun parse(text: String, groupCount: Int): ReplacementTemplate {
            val parts = ArrayList<Part>()
            val fixed = StringBuilder()
            var next = 0
            while (next < text.length) {
                when (val char = text[next++]) {
                    '\\' -> {
                        require(next < text.length) { "Nothing after \\ at the end of the replacement" }
                        fixed.append(unescape(text[next++]))
                    }
                    '$' -> {
                        val digits = groupDigits(text, next, groupCount)
                        parts += Fixed(fixed.toString())
                        parts += Group(digits.toInt())
                        fixed.clear()
                        next += digits.length
                    }
                    else -> fixed.append(char)
                }
            }
            parts += Fixed(fixed.toString())
            return ReplacementTemplate(parts)
        }

        private fun unescape(char: Char): Char = when (char) {
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            else -> char
        }

        /** The group number at [start]: one digit, and more only as long as there is such a group. */
        private fun groupDigits(text: String, start: Int, groupCount: Int): String {
            var end = start
            while (end < text.length && text[end] in '0'..'9' && text.substring(start, end + 1).toInt() <= groupCount) end++
            require(end > start) { "No group of the regex after $ at position $start of the replacement" }
            return text.substring(start, end)
        }
    }
}
