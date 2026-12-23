package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Pair
import java.util.BitSet

class JsonLexTask : ScannerLexTask("Json") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = JsonScanner(text, out)
}

private class JsonScanner(text: String, out: MutableList<Pair>) : Scanner(text, out) {

    /** Number of open brackets. */
    private var depth = 0

    /** At each depth, whether a string would be a key: in an object, up to the `:`. */
    private val expectsKey = BitSet()

    /** At each depth, whether the bracket is a `{`. */
    private val isObject = BitSet()

    override fun scanToken() {
        when (val c = text[pos]) {
            '{', '[' -> {
                depth++
                isObject[depth] = c == '{'
                expectsKey[depth] = c == '{'
                emitTo(pos + 1, SEPARATOR)
            }
            '}', ']' -> {
                if (depth > 0 && isObject[depth] == (c == '}')) depth--
                emitTo(pos + 1, SEPARATOR)
            }
            ',' -> {
                expectsKey[depth] = isObject[depth]
                emitTo(pos + 1, SEPARATOR)
            }
            ':' -> {
                expectsKey[depth] = false
                emitTo(pos + 1, SEPARATOR)
            }
            '"' -> emitTo(quotedEnd(pos), if (expectsKey[depth]) KEYWORD else LITERAL)
            else -> scanOther(c)
        }
    }

    private fun scanOther(c: Char) {
        val wordEnd = wordEnd(pos)
        when {
            isSpace(c) -> emitTo(spaceEnd(pos), NORMAL)
            isDigit(c) || c == '-' && isDigit(charAt(pos + 1)) -> emitTo(numberEnd(), LITERAL)
            wordEnd > pos -> emitTo(wordEnd, if (LITERALS.any { isWord(it, wordEnd) }) LITERAL else ERROR)
            // not JSON, but read as a whole: what is in there does not count as brackets and keys
            lookingAt("//") -> emitTo(lineEnd(pos), ERROR)
            lookingAt("/*") -> emitTo(indexAfter("*/", pos + 2), ERROR)
            c == '\'' -> emitTo(singleQuotedEnd(), ERROR)
            else -> emitTo(pos + 1, ERROR)
        }
    }

    private fun numberEnd(): Int {
        var end = endOfRun(pos + 1, ::isDigit)
        if (charAt(end) == '.' && isDigit(charAt(end + 1))) end = endOfRun(end + 1, ::isDigit)
        return exponentEnd(end)
    }

    /** Only up to a quote on the same line. A single one could be an apostrophe. */
    private fun singleQuotedEnd(): Int {
        val end = endOfRun(pos + 1) { it != '\'' && !isLineBreak(it) }
        return if (charAt(end) == '\'') end + 1 else pos + 1
    }

    private companion object {
        val LITERALS = listOf("true", "false", "null")
    }
}
