package com.riyadm.patchengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading patch.txt: cases P1 to P20 of the engine's specification. */
class ParsingCasesTest {

    @Test
    fun p1_bomCrLfAndSpaces() {
        val text = "\uFEFF[MIN_ENGINE_VER]\r\n 2 \r\n[AUTHOR]\r\nNai\r\n\r\nkhair\r\n[PACKAGE]\r\n\t* \r\n\r\n" +
            "  [MATCH_REPLACE]\t\r\nTARGET:\r\n  a.txt \r\nMATCH:\r\n\r\n  a\\(b\\) \r\nREGEX:\r\n true\r\n" +
            "REPLACE:\r\n\tx\r\n  y  \r\n  [/MATCH_REPLACE]  \r\n"
        val result = EngineCase("a.txt" to "1 a(b) 2").apply(text)
        result.assertFiles("a.txt" to "1 \tx\n  y   2")
        result.assertLog("H 10", replaced("a.txt"))
        val patch = parsed(text)
        assertEquals("Nai, khair", patch.author)
        assertEquals(2, patch.requiredEngine)
        assertEquals("*", patch.packagename)
    }

    @Test
    fun p2_missingEndTag() {
        val result = EngineCase("a.xml" to "foo", "b.xml" to "baz").apply(
            lines(
                "[MATCH_REPLACE] | TARGET: | a.xml | MATCH: | foo | REPLACE: | bar | " +
                    "[MATCH_REPLACE] | TARGET: | b.xml | MATCH: | baz | REPLACE: | qux | [/MATCH_REPLACE]",
            ),
        )
        result.assertLog(
            "E cannot_parse(8, \"missing [/MATCH_REPLACE] before this line\")",
            "H 1", replaced("a.xml"), "H 8", replaced("b.xml"),
        )
        result.assertFiles("a.xml" to "bar", "b.xml" to "qux")
    }

    @Test
    fun p3_unknownThings() {
        val result = EngineCase().apply(
            lines(
                "[FOO] | TARGET: | x | [/FOO] | hello | [FUNCTION_REPLACE] | TARGET: | x | FUNCTION: | a | REPLACE: | b | " +
                    "[/FUNCTION_REPLACE] | [/BAR] | [DUMMY] | WHAT: | [/DUMMY]",
            ),
        )
        result.assertLog(
            "E unknown_rule(1, \"[FOO]\")", "E unknown_rule(5, \"hello\")", "E unknown_rule(6, \"[FUNCTION_REPLACE]\")",
            "E unknown_rule(14, \"[/BAR]\")", "E cannot_parse(16, \"WHAT:\")", "H 15",
        )
        assertEquals(1, result.names.size)
    }

    @Test
    fun p4_unknownRuleWithoutAnEnd() {
        EngineCase().apply(lines("[FOO] | abc | def | [DUMMY] | [/DUMMY] | [BAR | xyz"))
            .assertLog("E unknown_rule(1, \"[FOO]\")", "E unknown_rule(6, \"[BAR\")", "E unknown_rule(7, \"xyz\")", "H 4")
    }

    @Test
    fun p5_blankLinesAndComments() {
        val result = EngineCase("a.xml" to "x").apply(
            lines(
                "[MATCH_REPLACE] || TARGET: || a.xml || MATCH: | x | REGEX: | true || # comment | REPLACE: | y | [/MATCH_REPLACE]",
            ),
        )
        result.assertLog("H 1", replaced("a.xml"))
        result.assertFiles("a.xml" to "y")
    }

    @Test
    fun p6_blankLinesBeforeHeaderValues() {
        val text = lines("[AUTHOR] || Jane | [MIN_ENGINE_VER] || # two | 2 | [DUMMY] | [/DUMMY]")
        EngineCase().apply(text).assertLog("H 8")
        val patch = parsed(text)
        assertEquals("Jane", patch.author)
        assertEquals(2, patch.requiredEngine)
    }

    @Test
    fun p7_newerEngineNeeded() {
        val case = EngineCase("a" to "x")
        val result = case.apply(patch(lines("[MIN_ENGINE_VER] | 3"), mr("a", "x", true, "y")))
        assertEquals(result.calls.toString(), 2, result.calls.size)
        assertEquals("I patch_start_parse()", result.calls[0])
        assertTrue(result.calls[1], Regex("E general_error\\(.*3.*2.*").matches(result.calls[1]))
        assertEquals(emptyList<Int>(), result.progress)
        result.assertUnchanged(case)
    }

    @Test
    fun p8_badEngineVersion() {
        EngineCase().apply(lines("[MIN_ENGINE_VER] | abc | [DUMMY] | [/DUMMY]")).assertLog("E cannot_parse(2, \"abc\")", "H 3")
    }

    @Test
    fun p9_valueMissingAtTheEndOfTheFile() {
        val result = EngineCase("a" to "x")
            .apply(patch(mr("a", "x", true, "y"), lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | y | REGEX:")))
        result.assertLog("E cannot_parse(16, \"REGEX:\")", "H 1", replaced("a"))
        result.assertFiles("a" to "y")
        assertEquals(1, result.names.size)
    }

    @Test
    fun p10_endTagMissingAtTheEndOfTheFile() {
        val result = EngineCase("a" to "x").apply(lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | x | REPLACE: | y"))
        result.assertLog("H 1", replaced("a"))
        result.assertFiles("a" to "y")
    }

    @Test
    fun p11_valueMissingInTheMiddle() {
        val case = EngineCase("a" to "x")
        val result = case.apply(
            lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | x | REGEX: | REPLACE: | y | [/MATCH_REPLACE] | [DUMMY] | [/DUMMY]"),
        )
        result.assertLog("E cannot_parse(6, \"REGEX:\")", "H 10")
        result.assertUnchanged(case)
    }

    @Test
    fun p12_nameAsTheLastKeyword() {
        val result = EngineCase("a" to "x").apply(
            lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | x | REGEX: | true | REPLACE: | y | NAME: | lab | [/MATCH_REPLACE]"),
        )
        result.assertFiles("a" to "y")
        assertEquals(listOf("lab"), result.names)
    }

    @Test
    fun p13_wrongCaseAndValueOnTheSameLine() {
        val result = EngineCase("a" to "x").apply(
            lines("[match_replace] | TARGET: | a | [/match_replace] | [MATCH_REPLACE] | TARGET: a | MATCH: | x | [/MATCH_REPLACE]"),
        )
        result.assertLog(
            "E unknown_rule(1, \"[match_replace]\")", "E cannot_parse(6, \"TARGET: a\")", "H 5", "E no_target_file()",
        )
    }

    @Test
    fun p14_ruleTagInsteadOfAValue() {
        val result = EngineCase().apply(lines("[MATCH_GOTO] | TARGET: | [DUMMY] | NAME: | q | [/DUMMY] | [DUMMY] | [/DUMMY]"))
        assertEquals(
            setOf("E cannot_parse(3, \"missing [/MATCH_GOTO] before this line\")", "E cannot_parse(2, \"TARGET:\")"),
            result.log.take(2).toSet(),
        )
        assertEquals(listOf("H 3", "H 7"), result.log.drop(2))
        assertEquals(listOf("q", null), result.names)
    }

    @Test
    fun p15_badInterfaceVersion() {
        EngineCase().apply(lines("[EXECUTE_DEX] | SCRIPT: | x.dex | INTERFACE_VERSION: | abc | [/EXECUTE_DEX] | [DUMMY] | [/DUMMY]"))
            .assertLog("E cannot_parse(5, \"abc\")", "H 7")
    }

    @Test
    fun p16_indentationAndComments() {
        val result = EngineCase("a" to "# x\nx").apply(
            lines(
                "# head |    # c2 |   [MATCH_REPLACE] |     TARGET: |       a |     # note |     MATCH: |       # x |       x | " +
                    "    REPLACE: |       y |     [/MATCH_REPLACE]",
            ),
        )
        result.assertLog("H 3", replaced("a"))
        result.assertFiles("a" to "      y")
    }

    @Test
    fun p17_repeatedKeywords() {
        val result = EngineCase("a" to "l1\nl2").apply(
            lines(
                "[MATCH_REPLACE] | TARGET: | zz | TARGET: | a | MATCH: | l1 | REPLACE: | 1 | MATCH: | l2 | REPLACE: | 2 | [/MATCH_REPLACE]",
            ),
        )
        result.assertLog("H 1", replaced("a"))
        result.assertFiles("a" to "1\n2")
    }

    @Test
    fun p18_emptyPatchTxt() {
        val result = EngineCase().apply("")
        result.assertLog()
        assertEquals(listOf(0, 0), result.progress)
    }

    @Test
    fun p19_headerTagInAnOpenRuleIsText() {
        val result = EngineCase("a" to "x").apply(
            lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | x | REPLACE: | y | [AUTHOR] | J | [DUMMY] | [/DUMMY]"),
        )
        result.assertLog("E cannot_parse(10, \"missing [/MATCH_REPLACE] before this line\")", "H 1", replaced("a"), "H 10")
        result.assertFiles("a" to "y\n[AUTHOR]\nJ")
    }

    @Test
    fun p20_linesEndedByCrOnly() {
        val result = EngineCase("a" to "x")
            .apply("\uFEFF[MATCH_REPLACE]\rTARGET:\ra\rMATCH:\rx\rREPLACE:\ry\r[/MATCH_REPLACE]\r")
        result.assertLog("H 1", replaced("a"))
        result.assertFiles("a" to "y")
    }

    // A keyword with a blank line instead of a value: existing patches leave out what they don't need that way.

    @Test
    fun blankValueOfASwitchMeansNo() {
        val result = EngineCase("a" to "x.y xzy").apply(
            lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | x.y xzy | REGEX: || DOTALL: || REPLACE: | y | [/MATCH_REPLACE]"),
        )
        result.assertLog("H 1", replaced("a"))
        result.assertFiles("a" to "y")
    }

    @Test
    fun blankRegexKeepsAJump() {
        val result = EngineCase("a" to "done x").apply(
            patch(
                lines("[MATCH_GOTO] | TARGET: | a | MATCH: | done x | REGEX: || GOTO: | end | [/MATCH_GOTO]"),
                mr("a", "x", true, "xx"),
                lines("[DUMMY] | NAME: | end | [/DUMMY]"),
            ),
        )
        result.assertFiles("a" to "done x")
        result.assertLog("H 1", "H 21")
    }

    @Test
    fun blankTargetOfAnUnpackedZip() {
        fun add(extract: String) = EngineCase().apply { inPatch["n.zip"] = zipOf("b" to "1") }
            .apply(lines("[ADD_FILES] | SOURCE: | n.zip | TARGET: || EXTRACT: | $extract | [/ADD_FILES]"))
        add("true").assertFiles("b" to "1")
        add("false").also { it.assertFiles() }.assertLog("H 1", "E no_target_file()")
    }

    @Test
    fun blankValuesThatAreNeeded() {
        val result = EngineCase("a" to "x").apply(
            patch(
                lines("[MATCH_REPLACE] | TARGET: || MATCH: | x | [/MATCH_REPLACE]"),
                lines("[GOTO] | GOTO: || [/GOTO]"),
                lines("[DUMMY] | NAME: || [/DUMMY]"),
            ),
        )
        result.assertLog("H 1", "E no_target_file()", "H 7", "E no_goto_target()", "H 11")
        assertEquals(listOf(null, null, null), result.names)
    }
}
