package com.riyadm.patchengine.resource

/**
 * The text of a res/values file. Edited as text, since writing a parsed document again would change
 * the parts of the file nobody asked to change.
 *
 * @throws IllegalArgumentException when there is no `<resources>` element
 */
internal class ValuesXml(private val text: String) {

    private val root: MatchResult = ROOT.findAll(text).firstOrNull { it.groups[ATTRIBUTES] != null }
        ?: throw IllegalArgumentException("no <resources> element")

    /** `<resources/>` */
    private val isSelfClosing = root.groupValues[SELF_CLOSING].isNotEmpty()

    private val contentStart = root.range.last + 1

    private val contentEnd: Int = when {
        isSelfClosing -> contentStart
        else -> END.findAll(text, contentStart).lastOrNull()?.range?.first
            ?: throw IllegalArgumentException("no </resources>")
    }

    /** The namespace declarations of the root, e.g. ` xmlns:tools="…"`, by prefix. */
    private val namespaces: Map<String, String> =
        NAMESPACE.findAll(root.groupValues[ATTRIBUTES]).associate { it.groupValues[1] to it.value }

    /** What is inside the root, as written but without blank lines around it. */
    private fun content(): String {
        val content = text.substring(contentStart, contentEnd)
        val first = content.indexOfFirst { !it.isWhitespace() }
        if (first < 0) return ""
        val lastLineEnd = content.indexOf('\n', content.indexOfLast { !it.isWhitespace() })
        return content
            .substring(content.lastIndexOf('\n', first) + 1, if (lastLineEnd < 0) content.length else lastLineEnd)
            .removeSuffix("\r")
    }

    /** This file with everything from [other] added at its end. */
    fun plus(other: ValuesXml): String {
        val added = other.content()
        if (added.isEmpty()) return text
        val declarations = (other.namespaces - namespaces.keys).values.joinToString("")
        return plusLines(added, declarations)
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

        const val ATTRIBUTES = 1
        const val SELF_CLOSING = 2

        /** The root's opening tag. Comments and the XML declaration match too, so that a tag in them is passed over. */
        val ROOT = Regex(
            "<!--.*?-->|<\\?.*?\\?>|" +
                "<resources(?=[\\s/>])((?:[^>\"'/]++|\"[^\"]*+\"|'[^']*+'|/(?!>))*+)(/?)>",
            RegexOption.DOT_MATCHES_ALL,
        )
        val END = Regex("</resources\\s*>")
        val NAMESPACE = Regex("\\sxmlns:([\\w.-]+)\\s*=\\s*(?:\"[^\"]*\"|'[^']*')")
    }
}
