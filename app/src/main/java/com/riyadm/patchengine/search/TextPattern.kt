package com.riyadm.patchengine.search

import java.util.regex.Matcher
import java.util.regex.Pattern

/** One match: [start] to [end] (exclusive) of the text. Valid only until the next match is asked for. */
internal interface TextMatch {
    val start: Int
    val end: Int
    val groupCount: Int

    /** The text of a group, empty when it took no part in the match. */
    fun group(number: Int): String
}

/** What a MATCH block looks for. */
internal sealed interface TextPattern {

    /** How many `${GROUPn}` there are. */
    val groupCount: Int

    /** The matches from the top to the bottom, without overlaps. Can be walked through once. */
    fun matches(text: String): Sequence<TextMatch>
}

/** `REGEX: true`: a Java regex over the whole text. */
internal class RegexPattern(val source: String, dotAll: Boolean) : TextPattern {

    private val pattern: Pattern = Pattern.compile(source, if (dotAll) Pattern.DOTALL else 0)

    override val groupCount: Int = pattern.matcher("").groupCount()

    override fun matches(text: String): Sequence<TextMatch> {
        val matcher = pattern.matcher(text)
        val match = CurrentMatch(matcher)
        return generateSequence { match.takeIf { matcher.find() } }
    }

    private class CurrentMatch(private val matcher: Matcher) : TextMatch {
        override val start: Int get() = matcher.start()
        override val end: Int get() = matcher.end()
        override val groupCount: Int get() = matcher.groupCount()
        override fun group(number: Int): String = matcher.group(number).orEmpty()
    }
}

/**
 * Plain mode: consecutive [lines] of the text, compared without the blanks around them. Blank lines
 * of the text don't count. A match goes from the start of its first line to the end of its last one,
 * without the line end.
 */
internal class LinesPattern(val lines: List<String>) : TextPattern {

    override val groupCount: Int get() = 0

    override fun matches(text: String): Sequence<TextMatch> {
        // Most files don't have the lines at all, and this is much cheaper than splitting them.
        if (lines.any { it !in text }) return emptySequence()
        val spans = linesWithText(text)
        var from = 0
        return generateSequence {
            while (from + lines.size <= spans.size && !matchesAt(text, spans, from)) from++
            val last = from + lines.size - 1
            if (last >= spans.size) null else Span(spans[from].start, spans[last].end).also { from = last + 1 }
        }
    }

    private fun matchesAt(text: String, spans: List<Span>, from: Int): Boolean =
        lines.indices.all { spans[from + it].holds(text, lines[it]) }

    /** A piece of the text, given by its place so that no line has to be copied. */
    private class Span(override val start: Int, override val end: Int) : TextMatch {

        override val groupCount: Int get() = 0

        override fun group(number: Int): String = ""

        fun holds(text: String, line: String): Boolean {
            var first = start
            while (text[first] <= ' ') first++
            var after = end
            while (text[after - 1] <= ' ') after--
            return after - first == line.length && text.startsWith(line, first)
        }
    }

    /** The lines of [text] (ended by LF, CR LF or CR) that aren't blank. */
    private fun linesWithText(text: String): List<Span> {
        val spans = ArrayList<Span>()
        var start = 0
        while (start < text.length) {
            var end = start
            var hasText = false
            while (end < text.length && text[end] != '\n' && text[end] != '\r') {
                if (text[end] > ' ') hasText = true
                end++
            }
            if (hasText) spans += Span(start, end)
            // For CR LF this gives an empty line in between, which doesn't count.
            start = end + 1
        }
        return spans
    }
}

/** The text after a replacement, and how many matches were replaced. */
internal class Replaced(val text: String, val count: Int)

/** [text] with every match replaced, or null when there is none. */
internal fun TextPattern.replaceIn(text: String, replacement: Template): Replaced? {
    val out = StringBuilder(0)
    var done = 0
    var count = 0
    for (match in matches(text)) {
        if (count++ == 0) out.ensureCapacity(text.length)
        out.append(text, done, match.start)
        replacement.appendTo(out, match)
        done = match.end
    }
    if (count == 0) return null
    return Replaced(out.append(text, done, text.length).toString(), count)
}
