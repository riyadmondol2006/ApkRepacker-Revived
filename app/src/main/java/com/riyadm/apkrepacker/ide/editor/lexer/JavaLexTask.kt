package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.apkrepacker.ide.editor.lexer.WordTable.Companion.words
import com.riyadm.codeeditor.util.Pair

class JavaLexTask : ScannerLexTask("Java") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = JavaScanner(text, out)
}

private class JavaScanner(text: String, out: MutableList<Pair>) : CodeScanner(text, out) {

    /** After `import` or `package`, until the `;`. A missing one must not affect the next line. */
    private var isInImport = false

    override fun scanToken() {
        val start = pos
        when {
            scanBlank() -> if (isInImport && hasLineBreak(start, pos)) isInImport = false
            startsNumber() -> emitTo(numberEnd(quotes = false), LITERAL)
            text[pos] == '"' || text[pos] == '\'' -> emitTo(if (startsTextBlock()) textBlockEnd() else quotedEnd(pos), LITERAL)
            wordEnd(pos) > pos -> scanWord(wordEnd(pos))
            isInImport && text[pos] == '*' -> emitTo(pos + 1, PACKAGE)
            else -> {
                if (text[pos] == ';') isInImport = false
                scanSymbol(operators = "=<>!~?:+-*/&|^%@", separators = "(){}[];,.")
            }
        }
    }

    private fun scanWord(end: Int) {
        if (isWord("import", end) || isWord("package", end)) isInImport = true
        emitTo(end, WORDS.typeOf(text, pos, end, other = if (isInImport) PACKAGE else NAME))
    }

    /** Three quotes start a text block only at the end of a line. */
    private fun startsTextBlock(): Boolean {
        if (!lookingAt("\"\"\"")) return false
        val contentStart = endOfRun(pos + 3) { it == ' ' || it == '\t' }
        return contentStart < text.length && isLineBreak(text[contentStart])
    }

    private fun textBlockEnd(): Int {
        var i = pos + 3
        while (i < text.length) {
            when {
                text[i] == '\\' -> i += 2
                text.startsWith("\"\"\"", i) -> return i + 3
                else -> i++
            }
        }
        return text.length
    }

    private companion object {
        val WORDS = WordTable(
            words(
                KEYWORD,
                """abstract assert break case catch class const continue default do else enum extends final finally
                for goto if implements import instanceof interface native new package private protected public return
                static strictfp super switch synchronized this throw throws transient try volatile while""",
            ) + words(TYPE, "boolean byte char short int long float double void") +
                words(LITERAL, "true false null"),
        )
    }
}
