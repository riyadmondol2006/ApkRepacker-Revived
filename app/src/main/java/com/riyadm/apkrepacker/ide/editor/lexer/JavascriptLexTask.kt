package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.apkrepacker.ide.editor.lexer.WordTable.Companion.words
import com.riyadm.codeeditor.util.Pair

class JavascriptLexTask : ScannerLexTask("Js") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = JavascriptScanner(text, out)
}

private class JavascriptScanner(text: String, out: MutableList<Pair>) : CodeScanner(text, out) {

    /** Whether the last token can end an expression: a `/` then divides, elsewhere it starts a regular expression. */
    private var isAfterValue = false

    /** One entry per `${` that is still open: how many `{` were opened in it since. */
    private val templateBraces = ArrayDeque<Int>()

    /** A template string is a literal as a whole, but the code in it has to be read to find its end. */
    override fun emitTo(end: Int, type: Int) = super.emitTo(end, if (templateBraces.isEmpty()) type else LITERAL)

    override fun scanBlank(): Boolean {
        if (!lookingAt("<!--")) return super.scanBlank()
        emitTo(indexAfter("-->", pos + 4), COMMENT)
        return true
    }

    override fun scanToken() {
        if (scanBlank()) return
        val c = text[pos]
        when {
            startsNumber() -> scanValue(numberEnd(), LITERAL)
            c == '"' || c == '\'' -> scanValue(quotedEnd(pos, spansLines = true), LITERAL)
            c == '`' -> scanTemplate(pos + 1)
            c == '/' && !isAfterValue -> scanValue(regexEnd(), LITERAL)
            wordEnd(pos) > pos -> scanWord(wordEnd(pos))
            c == '#' && wordEnd(pos + 1) > pos + 1 -> scanValue(wordEnd(pos + 1), NORMAL) // private member
            else -> scanSymbol()
        }
    }

    private fun scanValue(end: Int, type: Int) {
        emitTo(end, type)
        isAfterValue = true
    }

    private fun scanWord(end: Int) {
        val type = WORDS.typeOf(text, pos, end, other = NORMAL)
        isAfterValue = type != KEYWORD || isWord("this", end) || isWord("super", end)
        emitTo(end, type)
    }

    private fun scanSymbol() {
        when (text[pos]) {
            '{' -> if (templateBraces.isNotEmpty()) templateBraces.addLast(templateBraces.removeLast() + 1)
            '}' -> if (templateBraces.isNotEmpty()) {
                val open = templateBraces.removeLast()
                if (open == 0) {
                    scanTemplate(pos + 1)
                    return
                }
                templateBraces.addLast(open - 1)
            }
        }
        // `a++ / 2` divides like `a / 2`, so these two change nothing
        if (!lookingAt("++") && !lookingAt("--")) {
            isAfterValue = text[pos] in ")]}"
            scanSymbol(OPERATORS, SEPARATORS)
        } else {
            emitTo(pos + 2, OPERATOR)
        }
    }

    /** Colours from [pos] to the end of the template string or to its next `${`; [from] is inside the string. */
    private fun scanTemplate(from: Int) {
        var i = from
        while (i < text.length) {
            when {
                text[i] == '\\' -> i += 2
                text[i] == '`' -> {
                    scanValue(i + 1, LITERAL)
                    return
                }
                text[i] == '$' && charAt(i + 1) == '{' -> {
                    emitTo(i + 2, LITERAL)
                    templateBraces.addLast(0)
                    isAfterValue = false
                    return
                }
                else -> i++
            }
        }
        emitTo(text.length, LITERAL)
    }

    /** With its flags. Like a string, an unterminated one ends with the line. */
    private fun regexEnd(): Int {
        var isInClass = false
        var i = pos + 1
        while (i < text.length) {
            when (text[i]) {
                '\n', '\r' -> return i
                '\\' -> if (i + 1 < text.length && !isLineBreak(text[i + 1])) i++
                '[' -> isInClass = true
                ']' -> isInClass = false
                '/' -> if (!isInClass) return wordEnd(i + 1)
            }
            i++
        }
        return i
    }

    /** Stricter than in the other languages, because a method call may follow: `1.5.toFixed()`, `0xF.toString()`. */
    private fun numberEnd(): Int {
        if (text[pos] == '0' && charAt(pos + 1).lowercaseChar() in "xob") {
            return bigIntEnd(endOfRun(pos + 2) { isHexDigit(it) || it == '_' })
        }
        var end = digitsEnd(pos)
        if (charAt(end) == '.') end = digitsEnd(end + 1)
        return bigIntEnd(exponentEnd(end))
    }

    private fun digitsEnd(from: Int): Int = endOfRun(from) { isDigit(it) || it == '_' }

    private fun bigIntEnd(digitsEnd: Int): Int = if (charAt(digitsEnd) == 'n') digitsEnd + 1 else digitsEnd

    private companion object {
        const val OPERATORS = "=<>+-*/%&|^!~?:."
        const val SEPARATORS = "(){}[];,"
        val WORDS = WordTable(
            words(
                KEYWORD,
                """await async break case catch class const continue debugger default delete do else enum export extends
                finally for function if implements import in instanceof interface let new package private protected
                public return static super switch this throw try typeof var void while with yield""",
            ) + words(LITERAL, "true false null"),
        )
    }
}
