package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Lexer
import com.riyadm.codeeditor.util.Pair

/**
 * Walks through [text] once and adds a span to [out] for everything it passes.
 *
 * Whatever a scanner looks at ahead of a token has to become part of that token, or be bounded in some
 * other way. That keeps the time linear in the length of the text.
 */
internal abstract class Scanner(protected val text: String, private val out: MutableList<Pair>) {

    /** Start of the next token: all chars before it have their colour. */
    protected var pos = 0
        private set

    private var lastSpan: Pair? = null

    /** Colours the next token. Returns false at the end of the text. */
    fun scanNext(): Boolean {
        if (pos >= text.length) return false
        scanToken()
        return true
    }

    /** Passes at least one char. */
    protected abstract fun scanToken()

    /** Gives the chars from [pos] up to [end] the colour [type] and goes on at [end]. */
    protected open fun emitTo(end: Int, type: Int) {
        if (end == pos) return
        val last = lastSpan
        if (last != null && last.second == type) {
            last.first = end - 1
        } else {
            lastSpan = Pair(end - 1, type).also { out.add(it) }
        }
        pos = end
    }

    /** The char at [index], or NUL behind the end of the text. */
    protected fun charAt(index: Int): Char = if (index < text.length) text[index] else '\u0000'

    protected fun lookingAt(prefix: String, ignoreCase: Boolean = false): Boolean = text.startsWith(prefix, pos, ignoreCase)

    /** Whether the text from [pos] to [end] is [word]. */
    protected fun isWord(word: String, end: Int, ignoreCase: Boolean = false): Boolean =
        end - pos == word.length && lookingAt(word, ignoreCase)

    /** Index behind the next [terminator] at or after [from]; without one, the end of the text. */
    protected fun indexAfter(terminator: String, from: Int): Int {
        val index = text.indexOf(terminator, from)
        return if (index < 0) text.length else index + terminator.length
    }

    protected fun spaceEnd(from: Int): Int = endOfRun(from) { isSpace(it) }

    protected fun lineEnd(from: Int): Int = endOfRun(from) { !isLineBreak(it) }

    /** Index of the first char at or after [from] that does not match. */
    protected inline fun endOfRun(from: Int, matches: (Char) -> Boolean): Int {
        var i = from
        while (i < text.length && matches(text[i])) i++
        return i
    }

    protected fun hasLineBreak(from: Int, end: Int): Boolean {
        for (i in from until end) {
            if (isLineBreak(text[i])) return true
        }
        return false
    }

    /** End of the word at [from], or [from] itself if there is none. */
    protected open fun wordEnd(from: Int): Int {
        var i = from
        while (i < text.length) {
            val c = text[i]
            if (c.code < 0x80) {
                if (!isAsciiWordChar(c)) break
                i++
            } else {
                val codePoint = text.codePointAt(i)
                if (!Character.isJavaIdentifierPart(codePoint)) break
                i += Character.charCount(codePoint)
            }
        }
        return i
    }

    /** What words consist of, besides the letters and digits of other scripts. */
    protected open fun isAsciiWordChar(c: Char): Boolean = isAsciiLetterOrDigit(c) || c == '_'

    /**
     * End of the string or char literal that starts at [from]. Without a closing quote that is the end of
     * the line, so that a quote just typed does not change the colours of the lines below.
     *
     * With [spansLines], a backslash at the end of a line continues the literal on the next one.
     */
    protected fun quotedEnd(from: Int, spansLines: Boolean = false): Int {
        val quote = text[from]
        var i = from + 1
        while (i < text.length) {
            when (text[i]) {
                quote -> return i + 1
                '\\' -> i = escapeEnd(i, spansLines)
                '\n', '\r' -> return i
                else -> i++
            }
        }
        return i
    }

    /** End of the backslash at [from] and the char it escapes; a line break only with [spansLines]. */
    private fun escapeEnd(from: Int, spansLines: Boolean): Int {
        val next = from + 1
        return when {
            next == text.length -> next
            !isLineBreak(text[next]) -> next + 1
            spansLines -> lineBreakEnd(next)
            else -> next
        }
    }

    /** End of the exponent at [from], as in `1.5e-3`, or [from] itself if there is none. */
    protected fun exponentEnd(from: Int): Int {
        if (charAt(from) != 'e' && charAt(from) != 'E') return from
        val sign = charAt(from + 1)
        val digits = if (sign == '+' || sign == '-') from + 2 else from + 1
        val end = endOfRun(digits, ::isDigit)
        return if (end > digits) end else from
    }

    protected fun lineBreakEnd(from: Int): Int = if (text.startsWith("\r\n", from)) from + 2 else from + 1

    protected companion object {
        const val NORMAL = Lexer.NORMAL
        const val KEYWORD = Lexer.KEYWORD
        const val OPERATOR = Lexer.OPERATOR
        const val NAME = Lexer.NAME
        const val LITERAL = Lexer.LITERAL
        const val COMMENT = Lexer.COMMENT
        const val SEPARATOR = Lexer.SEPARATOR
        const val PACKAGE = Lexer.PACKAGE
        const val TYPE = Lexer.TYPE
        const val ERROR = Lexer.ERROR

        fun isSpace(c: Char) = c == ' ' || c in '\t'..'\r'

        fun isLineBreak(c: Char) = c == '\n' || c == '\r'

        fun isDigit(c: Char) = c in '0'..'9'

        fun isHexDigit(c: Char) = isDigit(c) || c in 'a'..'f' || c in 'A'..'F'

        fun isAsciiLetterOrDigit(c: Char) = isDigit(c) || c in 'a'..'z' || c in 'A'..'Z'
    }
}
