package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Lexer
import com.riyadm.codeeditor.util.Pair
import org.junit.Assert.fail

private val EMITTED_TYPES = setOf(
    Lexer.NORMAL, Lexer.KEYWORD, Lexer.OPERATOR, Lexer.NAME, Lexer.LITERAL, Lexer.COMMENT, Lexer.SEPARATOR,
    Lexer.PACKAGE, Lexer.TYPE, Lexer.ERROR,
)

/** Checks the rules that hold for the spans of any text: they cover it without a gap, and the view knows their types. */
internal fun assertCovers(text: String, spans: List<Pair>) {
    var end = -1
    var type = -1
    for (span in spans) {
        if (span.first <= end) fail("$span does not end behind $end in ${excerpt(text)}")
        if (span.second !in EMITTED_TYPES) fail("Unexpected type of $span in ${excerpt(text)}")
        if (span.second == type) fail("$span should be merged with the span before it in ${excerpt(text)}")
        end = span.first
        type = span.second
    }
    if (end != text.length - 1) fail("The spans end at $end instead of ${text.length - 1} in ${excerpt(text)}")
}

/** One letter of [TYPE_LETTERS] for each char. */
internal fun typeLetters(spans: List<Pair>): String = buildString {
    for (span in spans) {
        while (length <= span.first) append(TYPE_LETTERS[span.second])
    }
}

private fun excerpt(text: String) = if (text.length <= 200) "\"$text\"" else "\"${text.take(200)}\"..."
