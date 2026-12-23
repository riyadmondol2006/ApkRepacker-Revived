package com.riyadm.patchengine.resource

/**
 * The text of a res/values file. Edited as text, since writing a parsed document again would change
 * the parts of the file nobody asked to change.
 *
 * @throws IllegalArgumentException when there is no `<resources>` element
 */
internal class ValuesXml(private val text: String) {

    /** A resource defined directly in the root: what aapt2 wants to see only once, and where it is. */
    private class Entry(val key: String?, val start: Int, val end: Int)

    private val root: MatchResult = MARKUP.findAll(text).firstOrNull { it.groupValues[NAME] == "resources" }
        ?: throw IllegalArgumentException("no <resources> element")

    /** `<resources/>` */
    private val isSelfClosing = root.groupValues[SELF_CLOSING].isNotEmpty()

    private val contentStart = root.range.last + 1

    private val contentEnd: Int

    private val entries: List<Entry>

    /** What the file defines, as `type/name`. */
    val keys: Set<String> get() = entries.mapNotNullTo(HashSet()) { it.key }

    /** The namespace declarations of the root, e.g. ` xmlns:tools="…"`, by prefix. */
    private val namespaces: Map<String, String> =
        NAMESPACE.findAll(root.groupValues[ATTRIBUTES]).associate { it.groupValues[1] to it.value }

    init {
        // Comments and CDATA are markup of their own here, so a tag inside them is passed over.
        val markup = if (isSelfClosing) emptyList() else MARKUP.findAll(text, contentStart).filter { it.groupValues[NAME].isNotEmpty() }.toList()
        val closing = markup.lastOrNull { it.isClosing && it.groupValues[NAME] == "resources" }
        require(isSelfClosing || closing != null) { "no </resources>" }
        contentEnd = closing?.range?.first ?: contentStart
        entries = entriesOf(markup.takeWhile { it !== closing })
    }

    private val MatchResult.isClosing get() = groupValues[CLOSING].isNotEmpty()

    private fun entriesOf(tags: List<MatchResult>): List<Entry> {
        val found = ArrayList<Entry>()
        var depth = 0
        var opening: MatchResult? = null
        for (tag in tags) {
            if (tag.isClosing) depth-- else if (depth++ == 0) opening = tag
            if (!tag.isClosing && tag.groupValues[SELF_CLOSING].isNotEmpty()) depth--
            if (depth == 0) opening?.let { found += Entry(keyOf(it), it.range.first, tag.range.last + 1) }
        }
        return found
    }

    private fun keyOf(tag: MatchResult): String? {
        val attributes = ATTRIBUTE.findAll(tag.groupValues[ATTRIBUTES]).associate { it.groupValues[1] to it.groupValues[2].drop(1).dropLast(1) }
        val name = attributes["name"] ?: return null
        val type = when (val element = tag.groupValues[NAME]) {
            "item" -> attributes["type"] ?: return null
            "string-array", "integer-array" -> "array"
            // They may stand next to the resource itself.
            "public", "java-symbol", "overlayable" -> return null
            else -> element
        }
        // The same string for several products is not a double one.
        return "$type/$name" + attributes["product"]?.let { "@$it" }.orEmpty()
    }

    /** What is inside the root apart from the resources in [without], as written but without blank lines around it. */
    private fun content(without: Set<String>): String {
        val kept = StringBuilder()
        var from = contentStart
        for (entry in entries) {
            if (entry.key == null || entry.key !in without) continue
            // With its indentation and line break, if it has the lines for itself.
            val lineStart = text.lastIndexOf('\n', entry.start) + 1
            val lineEnd = text.indexOf('\n', entry.end).let { if (it < 0) text.length else it + 1 }
            val isAlone = lineStart >= from && lineEnd <= contentEnd &&
                text.substring(lineStart, entry.start).isBlank() && text.substring(entry.end, lineEnd).isBlank()
            kept.append(text, from, if (isAlone) lineStart else entry.start)
            from = if (isAlone) lineEnd else entry.end
        }
        val content = kept.append(text, from, contentEnd).toString()
        val first = content.indexOfFirst { !it.isWhitespace() }
        if (first < 0) return ""
        val lastLineEnd = content.indexOf('\n', content.indexOfLast { !it.isWhitespace() })
        return content
            .substring(content.lastIndexOf('\n', first) + 1, if (lastLineEnd < 0) content.length else lastLineEnd)
            .removeSuffix("\r")
    }

    /** This file with everything from [other] added at its end, apart from the resources in [without]. */
    fun plus(other: ValuesXml, without: Set<String>): String {
        val added = other.content(without)
        if (added.isEmpty()) return text
        val declarations = (other.namespaces - namespaces.keys).values.joinToString("")
        return plusLines(added, declarations)
    }

    /** This file without the resources in [keys]. */
    fun minus(keys: Set<String>): String {
        val kept = content(keys)
        val content = if (kept.isEmpty()) "\n" else "\n$kept\n"
        return text.substring(0, contentStart) + content + text.substring(contentEnd)
    }

    /** This file with [lines] on lines of their own before `</resources>`. */
    fun plusLines(lines: String, declarations: String = ""): String {
        val attributesEnd = root.groups[ATTRIBUTES]!!.range.last + 1
        val start = text.substring(0, attributesEnd) + declarations
        if (isSelfClosing) return "$start>\n$lines\n</resources>" + text.substring(contentEnd)
        val lineStart = text.lastIndexOf('\n', contentEnd - 1) + 1
        val endIsAlone = lineStart >= contentStart && text.substring(lineStart, contentEnd).isBlank()
        val at = if (endIsAlone) lineStart else contentEnd
        return start + text.substring(attributesEnd, at) + (if (endIsAlone) "" else "\n") + lines + "\n" + text.substring(at)
    }

    private companion object {

        const val CLOSING = 1
        const val NAME = 2
        const val ATTRIBUTES = 3
        const val SELF_CLOSING = 4

        /** A tag, or something that may contain what looks like one: a comment, CDATA or the XML declaration. */
        val MARKUP = Regex(
            "<!--.*?-->|<!\\[CDATA\\[.*?]]>|<\\?.*?\\?>|" +
                "<(/?)([^\\s<>/!?\"'=]++)((?:[^>\"'/]++|\"[^\"]*+\"|'[^']*+'|/(?!>))*+)(/?)>",
            RegexOption.DOT_MATCHES_ALL,
        )
        val ATTRIBUTE = Regex("\\s([\\w.:-]+)\\s*=\\s*(\"[^\"]*\"|'[^']*')")
        val NAMESPACE = Regex("\\sxmlns:([\\w.-]+)\\s*=\\s*(?:\"[^\"]*\"|'[^']*')")
    }
}
