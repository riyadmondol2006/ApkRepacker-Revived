package com.riyadm.apkrepacker.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Replacing in one text. */
class TextReplacerTest {

    private fun literal(text: String, replacement: String, input: String) = TextReplacer(TextQuery(text), replacement).replace(input)

    private fun regex(text: String, replacement: String, input: String) =
        TextReplacer(TextQuery(text, regex = true), replacement).replace(input)

    @Test // Case 30
    fun literalReplacementIsInsertedAsTyped() {
        assertEquals("\$1\\n axb", literal("a.b", "\$1\\n", "a.b axb"))
    }

    @Test // Case 31
    fun groups() {
        assertEquals("0v, 1v", regex("(v)(\\d)", "\$2\$1", "v0, v1"))
        assertEquals("v2, v2", regex("(v)(\\d)", "\$12", "v0, v1"))
        assertEquals("[v0], [v1]", regex("(v)(\\d)", "[\$0]", "v0, v1"))
        assertEquals("k", regex("(a)(b)(c)(d)(e)(f)(g)(h)(i)(j)(k)", "\$11", "abcdefghijk"))
    }

    @Test // Case 32
    fun escapes() {
        assertEquals("a\n\tb", regex(", ", "\\n\\t", "a, b"))
        assertEquals("a\$\\b", regex(", ", "\\\$\\\\", "a, b"))
        assertEquals("a\rqb", regex(", ", "\\r\\q", "a, b"))
    }

    @Test // Case 33
    fun badReplacements() {
        for (replacement in listOf("\$3", "\$B", "\$", "\${n}", "abc\\")) {
            assertThrows(replacement, IllegalArgumentException::class.java) { TextReplacer(TextQuery("(v)(\\d)", regex = true), replacement) }
            assertEquals(replacement, literal("(v)(\\d)", replacement, "(v)(\\d)"))
        }
    }

    @Test // Case 34
    fun groupThatTookNoPartGivesNothing() {
        assertEquals("<a><b>", regex("(a)|(b)", "<\$1\$2>", "ab"))
    }

    @Test // Case 35
    fun anchorsMatchAtEveryLine() {
        assertEquals("# a\r\n# b\r\n", regex("^", "# ", "a\r\nb\r\n"))
        assertEquals("a;\nb;\n", regex("$", ";", "a\nb\n"))
        assertEquals("a;\nb;", regex("$", ";", "a\nb"))
        assertEquals("a;\r\nb;\r\n", regex("$", ";", "a\r\nb\r\n"))
        assertEquals("a;\n;\nb;", regex("$", ";", "a\n\nb"))
        assertEquals("", regex("$", ";", ""))
        assertEquals("", regex("^", ";", ""))
        assertEquals("x\nx\n", regex("^.*$", "x", "a\nbc\n"))
    }

    @Test
    fun emptyMatchesNeverSplitALineBreakOrACharacter() {
        assertEquals("-a-\r\n-b-", regex("x*", "-", "a\r\nb"))
        assertEquals("-\uD83D\uDE00-", regex("x*", "-", "\uD83D\uDE00"))
    }

    @Test // Case 36
    fun regexCanReachAcrossLines() {
        assertEquals("x\nnop\n.end method\n", regex("return-void\\n\\.end", "nop\\n.end", "x\nreturn-void\n.end method\n"))
    }

    @Test // Case 37
    fun ignoresCaseByDefault() {
        assertEquals("x x x", literal("ID", "x", "id Id iD"))
        assertEquals("  ", literal("ID", "", "id Id iD"))
        assertEquals("id x iD", TextReplacer(TextQuery("Id", matchCase = true), "x").replace("id Id iD"))
        assertEquals("x idx", TextReplacer(TextQuery("id", wholeWords = true), "x").replace("id idx"))
    }
}
