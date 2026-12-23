package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Pair

/** XML, and HTML where [isHtml] is set. */
internal class MarkupScanner(text: String, out: MutableList<Pair>, private val isHtml: Boolean) : Scanner(text, out) {

    private enum class Place { TEXT, ELEMENT_NAME, ATTRIBUTES, ATTRIBUTE_VALUE }

    private var place = Place.TEXT
    private var isEndTag = false

    /** The element of the current tag if what it contains is not markup, else null. */
    private var rawElement: String? = null

    override fun isAsciiWordChar(c: Char): Boolean = super.isAsciiWordChar(c) || c in "-.:"

    override fun scanToken() {
        if (place == Place.TEXT) scanContent() else scanInTag()
    }

    private fun scanContent() {
        when {
            lookingAt("<!--") -> emitTo(indexAfter("-->", pos + 4), COMMENT)
            lookingAt("<![CDATA[") -> emitTo(indexAfter("]]>", pos + 9), NORMAL)
            lookingAt("<?") -> emitTo(indexAfter("?>", pos + 2), PACKAGE)
            lookingAt("<!DOCTYPE", ignoreCase = true) -> emitTo(doctypeEnd(), PACKAGE)
            lookingAt("<!") -> emitTo(pos + 2, ERROR)
            lookingAt("</") -> startTag(isEndTag = true)
            text[pos] == '<' && startsName(pos + 1) -> startTag(isEndTag = false)
            else -> emitTo(endOfRun(pos + 1) { it != '<' }, NORMAL)
        }
    }

    private fun startTag(isEndTag: Boolean) {
        this.isEndTag = isEndTag
        rawElement = null
        place = Place.ELEMENT_NAME
        emitTo(pos + if (isEndTag) 2 else 1, SEPARATOR)
    }

    private fun scanInTag() {
        val c = text[pos]
        when {
            isSpace(c) -> emitTo(spaceEnd(pos), NORMAL)
            c == '>' -> endTag(pos + 1)
            c == '"' || c == '\'' -> scanQuotedValue()
            // the tag is not finished yet, and here is the next one
            c == '<' -> {
                place = Place.TEXT
                scanContent()
            }
            isHtml && place == Place.ATTRIBUTE_VALUE -> scanBareValue()
            lookingAt("/>") -> endTag(pos + 2)
            c == '=' -> {
                place = Place.ATTRIBUTE_VALUE
                emitTo(pos + 1, OPERATOR)
            }
            place == Place.ATTRIBUTE_VALUE -> scanBareValue()
            place == Place.ELEMENT_NAME && startsName(pos) -> scanElementName(wordEnd(pos))
            attributeNameEnd() > pos -> emitTo(attributeNameEnd(), TYPE)
            else -> emitTo(pos + 1, ERROR)
        }
    }

    private fun scanElementName(end: Int) {
        if (isHtml && !isEndTag) rawElement = RAW_ELEMENTS.find { isWord(it, end, ignoreCase = true) }
        place = Place.ATTRIBUTES
        emitTo(end, KEYWORD)
    }

    private fun endTag(end: Int) {
        place = Place.TEXT
        emitTo(end, SEPARATOR)
        rawElement?.let { emitTo(rawContentEnd(it), NORMAL) }
    }

    /** Start of the next end tag of [element]. */
    private fun rawContentEnd(element: String): Int {
        var i = text.indexOf("</", pos)
        while (i >= 0) {
            val nameEnd = i + 2 + element.length
            if (text.startsWith(element, i + 2, ignoreCase = true) && wordEnd(nameEnd) == nameEnd) return i
            i = text.indexOf("</", i + 2)
        }
        return text.length
    }

    /**
     * A value whose quote is not closed must not swallow the markup that follows. A `<` shows that, because
     * XML does not allow it in values. HTML does, as in `onclick="if (a<b) f()"`, so there the closing quote
     * may come later on the same line. An unclosed value ends with its line, or at the `<` if that is first.
     */
    private fun scanQuotedValue() {
        val quote = text[pos]
        var unclosedEnd = -1
        var isFirstLine = true
        var hasBracket = false
        var i = pos + 1
        while (i < text.length && text[i] != quote) {
            if (text[i] == '<') hasBracket = true
            if (isLineBreak(text[i])) isFirstLine = false
            if (unclosedEnd < 0 && (hasBracket || !isFirstLine)) unclosedEnd = i
            if (hasBracket && !(isHtml && isFirstLine)) break
            i++
        }
        if (charAt(i) == quote) {
            place = Place.ATTRIBUTES
            emitTo(i + 1, LITERAL)
        } else {
            place = Place.TEXT
            emitTo(if (unclosedEnd < 0) i else unclosedEnd, LITERAL)
        }
    }

    /** A value without quotes, which only HTML allows. */
    private fun scanBareValue() {
        place = Place.ATTRIBUTES
        if (isHtml) {
            emitTo(endOfRun(pos) { !isSpace(it) && it != '>' }, LITERAL)
        } else {
            var end = pos + 1
            while (end < text.length && !isSpace(text[end]) && text[end] !in "<>" && !text.startsWith("/>", end)) end++
            emitTo(end, ERROR)
        }
    }

    private fun startsName(at: Int): Boolean = !isDigit(charAt(at)) && charAt(at) !in "-." && wordEnd(at) > at

    /** HTML takes nearly everything as an attribute name, and templates make use of it: `@click`, `[class]`. */
    private fun attributeNameEnd(): Int = when {
        isHtml -> endOfRun(pos) { !isSpace(it) && it !in "\"'<>/=" }
        startsName(pos) -> wordEnd(pos)
        else -> pos
    }

    /** The internal subset between `[` and `]` contains declarations with a `>` of their own. */
    private fun doctypeEnd(): Int {
        var isInSubset = false
        var i = pos + 2
        while (i < text.length) {
            when (text[i]) {
                '"', '\'' -> i = indexAfter(text[i].toString(), i + 1)
                '[' -> { isInSubset = true; i++ }
                ']' -> { isInSubset = false; i++ }
                '>' -> if (isInSubset) i++ else return i + 1
                '<' -> i = when {
                    text.startsWith("<!--", i) -> indexAfter("-->", i + 4)
                    text.startsWith("<?", i) -> indexAfter("?>", i + 2)
                    else -> i + 1
                }
                else -> i++
            }
        }
        return i
    }

    private companion object {
        val RAW_ELEMENTS = listOf("script", "style")
    }
}
