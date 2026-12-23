package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Pair

class CssLexTask : ScannerLexTask("Css") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = CssScanner(text, out)
}

private class CssScanner(text: String, out: MutableList<Pair>) : Scanner(text, out) {

    /** Between an at-word such as `@media` and its `{` or `;`. */
    private var isInQuery = false

    override fun isAsciiWordChar(c: Char): Boolean = super.isAsciiWordChar(c) || c == '-'

    override fun scanToken() {
        val c = text[pos]
        when {
            isSpace(c) -> emitTo(spaceEnd(pos), NORMAL)
            lookingAt("/*") -> emitTo(indexAfter("*/", pos + 2), COMMENT)
            lookingAt("<!--") -> emitTo(pos + 4, OPERATOR)
            lookingAt("-->") -> emitTo(pos + 3, OPERATOR)
            isDigit(c) || c == '.' && isDigit(charAt(pos + 1)) -> emitTo(numberEnd(), LITERAL)
            c == '"' || c == '\'' -> emitTo(quotedEnd(pos, spansLines = true), LITERAL)
            lookingAt("U+") && isUnicodeRangeChar(charAt(pos + 2)) -> emitTo(endOfRun(pos + 2, ::isUnicodeRangeChar), LITERAL)
            startsName(pos) -> scanName(nameEnd(pos))
            c == '#' && nameEnd(pos + 1) > pos + 1 -> emitTo(nameEnd(pos + 1), LITERAL)
            c == '@' && startsName(pos + 1) -> {
                isInQuery = true
                emitTo(nameEnd(pos + 1), KEYWORD)
            }
            c == '!' -> scanImportant()
            lookingAt(":not(", ignoreCase = true) -> emitTo(pos + 5, KEYWORD)
            else -> scanSymbol(c)
        }
    }

    private fun scanName(end: Int) {
        val isFunction = charAt(end) == '('
        when {
            isInQuery && QUERY_WORDS.any { isWord(it, end, ignoreCase = true) } -> emitTo(end, KEYWORD)
            isFunction && isWord("url", end, ignoreCase = true) -> emitTo(urlEnd(end + 1), LITERAL)
            isFunction -> emitTo(end + 1, PACKAGE)
            !isNamedAfterSymbol() && KEYFRAMES.any { isWord(it, end, ignoreCase = true) } -> emitTo(end, KEYWORD)
            else -> emitTo(end, NORMAL)
        }
    }

    /** `.from` is a class and `[from]` an attribute, unlike the `from` of an animation. */
    private fun isNamedAfterSymbol(): Boolean = pos > 0 && text[pos - 1] in ".["

    private fun scanImportant() {
        val word = spaceEnd(pos + 1)
        val isImportant = text.startsWith(IMPORTANT, word, ignoreCase = true) && nameEnd(word) == word + IMPORTANT.length
        if (isImportant) emitTo(word + IMPORTANT.length, KEYWORD) else emitTo(pos + 1, ERROR)
    }

    private fun scanSymbol(c: Char) {
        if (c in "{};") isInQuery = false
        when {
            lookingAt("^=") || lookingAt("$=") -> emitTo(pos + 2, OPERATOR)
            c in "+->~*/|=<&" -> emitTo(pos + 1, OPERATOR)
            c in "(){}[]:;,." -> emitTo(pos + 1, SEPARATOR)
            else -> emitTo(pos + 1, ERROR)
        }
    }

    /** With the unit or percent sign. */
    private fun numberEnd(): Int {
        var end = endOfRun(pos, ::isDigit)
        if (charAt(end) == '.' && isDigit(charAt(end + 1))) end = endOfRun(end + 1, ::isDigit)
        end = exponentEnd(end)
        return when {
            charAt(end) == '%' -> end + 1
            startsName(end) -> nameEnd(end)
            else -> end
        }
    }

    /** End of the `url(` whose content starts at [from]. Its address needs no quotes, but cannot span lines. */
    private fun urlEnd(from: Int): Int {
        var i = spaceEnd(from)
        val c = charAt(i)
        if (c == '"' || c == '\'') {
            val end = quotedEnd(i, spansLines = true)
            val bracket = spaceEnd(end)
            return if (charAt(bracket) == ')') bracket + 1 else end
        }
        i = from
        while (i < text.length && !isLineBreak(text[i])) {
            if (text[i] == ')') return i + 1
            i = if (startsEscape(i)) escapeEnd(i) else i + 1
        }
        return i
    }

    /** A digit cannot start a name, and a hyphen only if a name or another hyphen follows. */
    private fun startsName(at: Int): Boolean {
        val c = charAt(at)
        return when {
            isDigit(c) -> false
            c == '-' -> charAt(at + 1) == '-' || startsName(at + 1)
            else -> nameEnd(at) > at
        }
    }

    /** Like [wordEnd], with escapes as in `.sm\:flex`. */
    private fun nameEnd(from: Int): Int {
        var i = wordEnd(from)
        while (startsEscape(i)) i = wordEnd(escapeEnd(i))
        return i
    }

    private fun startsEscape(at: Int): Boolean = charAt(at) == '\\' && at + 1 < text.length && !isLineBreak(text[at + 1])

    private fun escapeEnd(from: Int): Int = from + 1 + Character.charCount(text.codePointAt(from + 1))

    private fun isUnicodeRangeChar(c: Char) = isHexDigit(c) || c == '?' || c == '-'

    private companion object {
        const val IMPORTANT = "important"
        val QUERY_WORDS = listOf("only", "not", "and", "or")
        val KEYFRAMES = listOf("from", "to")
    }
}
