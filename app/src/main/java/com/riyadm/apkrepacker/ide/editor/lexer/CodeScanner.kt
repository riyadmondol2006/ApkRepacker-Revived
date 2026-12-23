package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Pair

/** What Java, C++ and JavaScript have in common. */
internal abstract class CodeScanner(text: String, out: MutableList<Pair>) : Scanner(text, out) {

    override fun isAsciiWordChar(c: Char): Boolean = super.isAsciiWordChar(c) || c == '$'

    /** Passes whitespace or a comment, neither of which changes the meaning of the next token. */
    protected open fun scanBlank(): Boolean {
        when {
            isSpace(text[pos]) -> emitTo(spaceEnd(pos), NORMAL)
            lookingAt("//") -> emitTo(lineEnd(pos), COMMENT)
            lookingAt("/*") -> emitTo(indexAfter("*/", pos + 2), COMMENT)
            else -> return false
        }
        return true
    }

    protected fun startsNumber(): Boolean = isDigit(text[pos]) || text[pos] == '.' && isDigit(charAt(pos + 1))

    /**
     * End of the number at [pos], read like a "preprocessing number" of C: anything that could belong to one,
     * such as `0x1F`, `1_000L`, `1.5e-3f` or `0x1p+3`. Where [quotes] are allowed, also `1'000`.
     */
    protected fun numberEnd(quotes: Boolean): Int {
        val exponent = if (lookingAt("0x", ignoreCase = true)) 'p' else 'e'
        var i = pos
        while (true) {
            val c = charAt(i)
            i += when {
                c.lowercaseChar() == exponent && charAt(i + 1).let { it == '+' || it == '-' } -> 2
                isAsciiLetterOrDigit(c) || c == '_' || c == '.' -> 1
                quotes && c == '\'' && isAsciiLetterOrDigit(charAt(i + 1)) -> 2
                else -> return i
            }
        }
    }

    /** Colours one operator or separator. Any other char is not part of the language. */
    protected fun scanSymbol(operators: String, separators: String) {
        val c = text[pos]
        when {
            lookingAt("...") -> emitTo(pos + 3, OPERATOR)
            c in operators -> emitTo(pos + 1, OPERATOR)
            c in separators -> emitTo(pos + 1, SEPARATOR)
            else -> emitTo(pos + 1, ERROR)
        }
    }
}
