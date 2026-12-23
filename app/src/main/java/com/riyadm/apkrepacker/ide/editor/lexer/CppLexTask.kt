package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.apkrepacker.ide.editor.lexer.WordTable.Companion.words
import com.riyadm.codeeditor.util.Pair

/** C and C++14. */
class CppLexTask : ScannerLexTask("C++") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = CppScanner(text, out)
}

private class CppScanner(text: String, out: MutableList<Pair>) : CodeScanner(text, out) {

    /** Whether only whitespace and comments came since the line break: a `#` then starts a directive. */
    private var isAtLineStart = true

    override fun scanToken() {
        val start = pos
        if (scanBlank()) {
            if (hasLineBreak(start, pos)) isAtLineStart = true
            return
        }
        val wasAtLineStart = isAtLineStart
        isAtLineStart = false
        val c = text[pos]
        when {
            c == '#' && wasAtLineStart -> scanDirective()
            startsNumber() -> emitTo(numberEnd(quotes = true), LITERAL)
            c == '"' || c == '\'' -> scanQuoted(pos)
            wordEnd(pos) > pos -> scanWord(wordEnd(pos))
            lookingAt(".*") -> emitTo(pos + 2, OPERATOR)
            else -> scanSymbol(operators = "=<>!~?:+-*/&|^%", separators = "(){}[];,.")
        }
    }

    /** Backslashes at the line ends continue it. A comment that is still open then belongs to the code below. */
    private fun scanDirective() {
        var end = lineEnd(pos)
        while (end < text.length && text[end - 1] == '\\') end = lineEnd(lineBreakEnd(end))
        val leavesCommentOpen = leavesCommentOpen(pos, end)
        emitTo(end, PACKAGE)
        if (leavesCommentOpen) emitTo(indexAfter("*/", end), COMMENT)
    }

    private fun leavesCommentOpen(from: Int, end: Int): Boolean {
        var i = from
        while (i < end) {
            when {
                text[i] == '"' || text[i] == '\'' -> i = quotedEnd(i, spansLines = true)
                text.startsWith("//", i) -> return false
                text.startsWith("/*", i) -> i = indexAfter("*/", i + 2)
                else -> i++
            }
        }
        return i > end
    }

    private fun scanWord(end: Int) {
        val c = charAt(end)
        when {
            c == '"' && RAW_PREFIXES.any { isWord(it, end) } -> scanRawString(end)
            (c == '"' || c == '\'') && PREFIXES.any { isWord(it, end) } -> scanQuoted(end)
            else -> emitTo(end, WORDS.typeOf(text, pos, end, other = NORMAL))
        }
    }

    /** Colours from [pos] to the end of the literal whose quote is at [quote], with a suffix such as `"x"s`. */
    private fun scanQuoted(quote: Int) = emitTo(wordEnd(quotedEnd(quote, spansLines = true)), LITERAL)

    /** `R"delimiter(...)delimiter"`: may contain quotes, backslashes and line breaks. */
    private fun scanRawString(quote: Int) {
        val delimiterEnd = endOfRun(quote + 1) { !isSpace(it) && it !in "()\\\"" }
        if (charAt(delimiterEnd) != '(' || delimiterEnd - quote - 1 > MAX_DELIMITER_LENGTH) {
            scanQuoted(quote)
            return
        }
        val terminator = ")" + text.substring(quote + 1, delimiterEnd) + "\""
        emitTo(wordEnd(indexAfter(terminator, delimiterEnd)), LITERAL)
    }

    private companion object {
        const val MAX_DELIMITER_LENGTH = 16
        val RAW_PREFIXES = listOf("R", "LR", "uR", "UR", "u8R")
        val PREFIXES = listOf("L", "u", "U", "u8")
        val WORDS = WordTable(
            words(
                KEYWORD,
                """alignas alignof and and_eq asm auto bitand bitor break case catch class compl const const_cast
                constexpr continue decltype default delete do dynamic_cast else enum explicit export extern for friend
                goto if inline mutable namespace new noexcept not not_eq operator or or_eq private protected public
                register reinterpret_cast return signed sizeof static static_assert static_cast struct switch template
                this thread_local throw try typedef typeid typename union unsigned using virtual volatile while xor
                xor_eq""",
            ) + words(TYPE, "bool char char16_t char32_t wchar_t short int long float double void") +
                words(LITERAL, "true false nullptr"),
        )
    }
}
