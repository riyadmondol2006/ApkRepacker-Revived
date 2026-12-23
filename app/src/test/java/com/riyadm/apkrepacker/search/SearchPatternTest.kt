package com.riyadm.apkrepacker.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.regex.PatternSyntaxException

/** What a query matches within the lines of a file. */
class SearchPatternTest : SearchTestBase() {

    private val smali = ".class La;\n    invoke-virtual {v0}, Lt/T;->getDeviceId()Ljava/lang/String;\n"

    private fun searchIn(text: String, query: TextQuery): SearchOutcome {
        file("a.smali", text)
        return search(query)
    }

    private fun assertRange(text: String, query: TextQuery, start: Int, end: Int) {
        assertMatch(searchIn(text, query), 1, start, end)
    }

    private fun assertNoMatch(text: String, query: TextQuery) = assertNothing(searchIn(text, query))

    @Test // Case 1
    fun literalIgnoresCase() {
        val match = assertMatch(searchIn(smali, TextQuery("->getdeviceid()")), 2, 30, 45)
        assertEquals("    invoke-virtual {v0}, Lt/T;->getDeviceId()Ljava/lang/String;", match.line)
    }

    @Test // Case 2
    fun literalMatchesCase() {
        assertNoMatch(smali, TextQuery("->getdeviceid()", matchCase = true))
        assertRange("->getDeviceId()", TextQuery("->getDeviceId()", matchCase = true), 0, 15)
    }

    @Test // Case 3
    fun literalHasNoMetacharacters() {
        assertRange("xa\$b", TextQuery("a\$b"), 1, 4)
        assertNoMatch("axb", TextQuery("a.b"))
        assertRange("x\\Q.\\E", TextQuery("\\Q.\\E"), 1, 6)
    }

    @Test // Case 4
    fun lineCountsOnce() {
        assertRange("id=1 ID=2", TextQuery("id"), 0, 2)
    }

    @Test // Case 5
    fun ignoresCaseOfAllOfUnicode() {
        assertRange("<s>ПРИВЕТ</s>", TextQuery("привет"), 3, 9)
        assertNoMatch("<s>ПРИВЕТ</s>", TextQuery("привет", matchCase = true))
        assertRange("<s>ПРИВЕТ</s>", TextQuery("при[а-я]+", regex = true), 3, 9)
    }

    @Test // Case 6
    fun wholeWords() {
        assertRange("->getId()I ->getIdent()", TextQuery("getId", wholeWords = true), 2, 7)
        assertNoMatch("getIdent getIds", TextQuery("getId", wholeWords = true))
    }

    @Test // Case 7
    fun wholeWordsApplyToTheWholeRegex() {
        val query = TextQuery("foo|bar", regex = true, wholeWords = true)
        assertNoMatch("foobar xbar", query)
        assertRange("foobar xbar foo", query, 12, 15)
    }

    @Test // Case 8
    fun wholeWordsNeedAWordCharacterAtTheBoundary() {
        assertNoMatch(".method public", TextQuery(".method", wholeWords = true))
        assertRange("a.method public", TextQuery(".method", wholeWords = true), 1, 8)
    }

    @Test
    fun wholeWordsWithRegexThatSwallowsWhatFollows() {
        assertRange("xa.b a.b", TextQuery("\\Qa.b", regex = true, wholeWords = true), 5, 8)
        assertRange("xab ab", TextQuery("(?x)a b # comment", regex = true, wholeWords = true), 4, 6)
    }

    @Test // Case 9
    fun regex() {
        assertRange("move v10, v2", TextQuery("v\\d+", regex = true), 5, 8)
        assertNoMatch("move v10, v2", TextQuery("v\\d+"))
    }

    @Test // Case 10
    fun emptyMatches() {
        val everyLine = searchIn("a\n\nb\n", TextQuery("^", regex = true))
        assertEquals(listOf(1, 2, 3), everyLine.lineNumbers())
        assertTrue(everyLine.matches.all { it.start == 0 && it.end == 0 })
        assertEquals(listOf(2), searchIn("a\n\nb\n", TextQuery("^$", regex = true)).lineNumbers())
    }

    @Test // Case 11
    fun endOfLine() {
        val outcome = searchIn("end\r\nend \r\nthe end", TextQuery("end$", regex = true))
        assertEquals(listOf(1, 3), outcome.lineNumbers())
        assertEquals(4 to 7, outcome.matches[1].let { it.start to it.end })
    }

    @Test // Case 12
    fun matchNeverSpansLines() {
        assertNoMatch("a\nb\n", TextQuery("a\\nb", regex = true))
    }

    @Test // Case 13
    fun badRegex() {
        for (text in listOf("(", "[a", "*a")) {
            assertThrows(text, PatternSyntaxException::class.java) { TextQuery(text, regex = true) }
        }
        val error = assertThrows(PatternSyntaxException::class.java) { TextQuery("a)(b", regex = true, wholeWords = true) }
        assertEquals("a)(b", error.pattern)
        assertFalse(TextQuery("(").regex)
    }

    @Test // Case 14
    fun emptyQuery() {
        assertThrows(IllegalArgumentException::class.java) { TextQuery("") }
        assertThrows(IllegalArgumentException::class.java) { TextQuery("", regex = true) }
    }
}
