package com.riyadm.apkrepacker.search

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * What to look for: a literal text or a regular expression. Compiled once, immutable, safe to use
 * from several threads.
 *
 * @throws PatternSyntaxException for a bad regex; its message refers to [text] as the user typed it
 * @throws IllegalArgumentException for an empty [text]
 */
class TextQuery(
    val text: String,
    val regex: Boolean = false,
    val matchCase: Boolean = false,
    val wholeWords: Boolean = false,
) {
    init {
        require(text.isNotEmpty()) { "The search text is empty" }
    }

    // Android's regex always ignores case for all of Unicode, the JVM only when told to.
    private val flags = if (matchCase) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE

    /**
     * For matching a single line. Without MULTILINE, since the JVM (unlike Android) doesn't match
     * `^` on an empty line with it.
     */
    internal val linePattern: Pattern = compile()

    /** For matching a whole text: `^` and `$` are the start and end of every line. */
    internal val textPattern: Pattern = Pattern.compile(linePattern.pattern(), flags or Pattern.MULTILINE)

    private fun compile(): Pattern {
        val body = if (regex) text else Pattern.quote(text)
        // On its own first, even if words are added around it below: `a)(b` has to stay an error.
        val pattern = Pattern.compile(body, flags)
        return if (wholeWords) compileWords(body) else pattern
    }

    /** The group makes the word boundaries apply to [body] as a whole, not to its outer alternatives. */
    private fun compileWords(body: String): Pattern {
        var error: PatternSyntaxException? = null
        for (end in GROUP_ENDS) {
            try {
                return Pattern.compile("\\b(?:$body$end\\b", flags)
            } catch (e: PatternSyntaxException) {
                error = error ?: e
            }
        }
        throw error!!
    }

    private companion object {
        /**
         * What closes the group: a plain parenthesis would become part of a regex that ends inside
         * an open `\Q` quote or a `(?x)` comment, so those are ended first.
         */
        val GROUP_ENDS = listOf(")", "\\E)", "\n)")
    }
}
