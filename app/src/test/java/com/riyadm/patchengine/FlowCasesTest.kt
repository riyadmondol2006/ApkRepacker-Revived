package com.riyadm.patchengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** GOTO, MATCH_GOTO and DUMMY: cases G1 to G9 of the engine's specification. */
class FlowCasesTest {

    private val end = lines("[DUMMY] | NAME: | end | [/DUMMY]")

    private fun goTo(name: String) = lines("[GOTO] | GOTO: | $name | [/GOTO]")

    @Test
    fun g1_jumpForward() {
        val case = EngineCase("a" to "x")
        val result = case.apply(patch(goTo("end"), mr("a", "x", true, "y"), end))
        result.assertLog("H 1", "H 15")
        assertEquals(listOf(3, 0, 2, 3), result.progress)
        result.assertUnchanged(case)
    }

    @Test
    fun g2_noSuchRule() {
        EngineCase("a" to "x").apply(patch(goTo("nope"), lines("[GOTO] | [/GOTO]"), mr("a", "x", true, "y")))
            .assertLog("H 1", "E goto_target_notfound(\"nope\")", "H 5", "E no_goto_target()", "H 7", replaced("a"))
    }

    @Test
    fun g3_endlessLoop() {
        val log = EngineCase().apply(patch(lines("[DUMMY] | NAME: | s | [/DUMMY]"), goTo("s"))).log
        assertEquals(100_000, log.count { it.startsWith("H ") })
        assertEquals(100_001, log.size)
        assertTrue(log.last(), log.last().startsWith("E general_error(") && "100000" in log.last())
    }

    @Test
    fun g4_matchGotoPlain() {
        fun rules(second: String) = patch(
            lines("[MATCH_GOTO] | TARGET: | a | MATCH: | two | $second | GOTO: | end | [/MATCH_GOTO]"),
            mr("a", "one", true, "ONE"),
            end,
        )
        val case = EngineCase("a" to "one\n  two\n\n three")
        val jumped = case.apply(rules("three"))
        jumped.assertLog("H 1", "H 20")
        jumped.assertUnchanged(case)
        val stayed = case.apply(rules("four"))
        stayed.assertLog("H 1", "H 10", replaced("a"), "H 20")
        stayed.assertFiles("a" to "ONE\n  two\n\n three")
    }

    @Test
    fun g5_matchGotoDotAll() {
        fun jumps(dotAll: String) = EngineCase("a" to "one\n  two\n\n three").apply(
            patch(
                lines("[MATCH_GOTO] | TARGET: | a | MATCH: | one.*three | REGEX: | true | ${dotAll}GOTO: | end | [/MATCH_GOTO]"),
                lines("[DUMMY] | NAME: | skipped | [/DUMMY]"),
                end,
            ),
        ).progress == listOf(3, 0, 2, 3)
        assertEquals(true, jumps("DOTALL: | TRUE | "))
        assertEquals(false, jumps(""))
    }

    private fun regexGoto(target: String, match: String) =
        lines("[MATCH_GOTO] | TARGET: | $target | MATCH: | $match | REGEX: | true | GOTO: | end | [/MATCH_GOTO]")

    @Test
    fun g6_badRegexAndMissingFile() {
        val result = EngineCase("a" to "x").apply(patch(regexGoto("a", "("), regexGoto("zz", "x"), end))
        result.assertLog("H 1", "E regex_syntax(\"…", "H 11", "E read_from(\"zz\")", "H 21")
        assertEquals(listOf(3, 0, 1, 2, 3), result.progress)
    }

    @Test(timeout = 10_000)
    fun g7_emptyMatchTerminates() {
        EngineCase("a" to "b").apply(patch(regexGoto("a", "a*"), mr("a", "b", true, "c"), end)).assertLog("H 1", "H 21")
    }

    @Test
    fun g8_jumpIntoRulesWithTheSameTarget() {
        val named = lines("[MATCH_REPLACE] | NAME: | n2 | TARGET: | a | MATCH: | x | REGEX: | true | REPLACE: | 2 | [/MATCH_REPLACE]")
        val result = EngineCase("a" to "x").apply(patch(goTo("n2"), mr("a", "x", true, "1"), named))
        result.assertLog("H 1", "H 15", replaced("a"))
        result.assertFiles("a" to "2")
    }

    @Test
    fun g9_firstOfTwoNamesAndHeadersBetweenRules() {
        val text = lines(
            "[GOTO] | GOTO: | A | [/GOTO] | [DUMMY] | NAME: | A | [/DUMMY] | [AUTHOR] | X | Y | " +
                "[DUMMY] | NAME: | A | [/DUMMY] | [PACKAGE] | all | zzz",
        )
        val result = EngineCase().apply(text)
        result.assertLog("E unknown_rule(18, \"zzz\")", "H 1", "H 5", "H 12")
        assertEquals(listOf(null, "A", "A"), result.names)
        assertEquals("X, Y", parsed(text).author)
    }
}
