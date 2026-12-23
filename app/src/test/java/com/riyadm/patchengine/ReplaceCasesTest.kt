package com.riyadm.patchengine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** MATCH_REPLACE: cases R1 to R25 and X7 of the engine's specification. */
class ReplaceCasesTest {

    // region Plain mode

    @Test
    fun r1_linesWithBlankOnesBetween() {
        val result = EngineCase("a.xml" to "x\r\n\r\n  <a/>\r\n\r\n\t<b/>  \r\n\r\nz").apply(
            lines("[MATCH_REPLACE] | TARGET: | a.xml | MATCH: | <a/> || <b/> | REGEX: | false | REPLACE: | <c/> | <d/> | [/MATCH_REPLACE]"),
        )
        result.assertFiles("a.xml" to "x\r\n\r\n<c/>\n<d/>\r\n\r\nz")
        result.assertLog("H 1", replaced("a.xml"))
    }

    @Test
    fun r2_noOverlap() {
        val result = EngineCase("a" to "x\nx\nx\nq\nx\nx").apply(mr("a", "x\nx", false, "y"))
        result.assertFiles("a" to "y\nx\nq\ny")
        result.assertLog("H 1", replaced("a", 2))
    }

    @Test
    fun r3_delete() {
        EngineCase("a" to "l1\nl2\nl3").apply(lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | l2 | REPLACE: | [/MATCH_REPLACE]"))
            .assertFiles("a" to "l1\n\nl3")
    }

    @Test
    fun r4_indentationIsPartOfTheSpan() {
        EngineCase("a" to "    const/4 v0, 0x0   \n\n    return v0\n")
            .apply(mr("a", "const/4 v0, 0x0\nreturn v0", false, "    const/4 v0, 0x1\n\n    return v0"))
            .assertFiles("a" to "    const/4 v0, 0x1\n\n    return v0\n")
    }

    @Test
    fun r5_selfClosingTagOnlyInRegexMode() {
        val case = EngineCase("a.xml" to "<c n=\"L\"/>")
        val plain = case.apply(mr("a.xml", "<c n=\"L\" />", false, "z"))
        plain.assertLog("H 1", "E no_match(\"a.xml\")")
        plain.assertUnchanged(case)
        case.apply(mr("a.xml", "<c n=\"L\" />", true, "z")).assertFiles("a.xml" to "z")
    }

    // endregion

    // region Regex mode

    @Test
    fun r6_groupsAndLiteralText() {
        val result = EngineCase("smali/A.smali" to "    foo v1, v2\n    foo p0, p1\n")
            .apply(mr("smali/A.smali", """foo (v\d), (v\d)|foo (p0)""", true, "bar \${GROUP1}\${GROUP3} \${GROUP9} $1 \\n"))
        result.assertFiles("smali/A.smali" to "    bar v1 \${GROUP9} $1 \\n\n    bar p0 \${GROUP9} $1 \\n, p1\n")
        result.assertLog("H 1", replaced("smali/A.smali", 2))
    }

    @Test
    fun r7_exactTargetsReport() {
        val result = EngineCase("a.xml" to "x")
            .apply(patch(mr("a.xml", "foo", true, "b"), mr("b.xml", "foo", true, "b"), mr("a.xml", "foo", false, "b")))
        result.assertLog("H 1", "E no_match(\"a.xml\")", "H 11", "E read_from(\"b.xml\")", "H 21", "E no_match(\"a.xml\")")
        assertEquals(listOf(3, 0, 1, 2, 3), result.progress)
    }

    @Test
    fun r8_wildcardWithoutAMatch() {
        val case = EngineCase("smali/A.smali" to "x", "smali_classes2/b/B.smali" to "y", "res/x.xml" to "foo")
        val result = case.apply(mr("smali*/*.smali", "foo", true, "bar"))
        result.assertLog("H 1", "I no_match_any(\"smali*/*.smali\", 2)")
        result.assertUnchanged(case)
    }

    @Test
    fun r9_orderOfFiles() {
        val result = EngineCase(
            "smali/z/A.smali" to "foo foo", "smali_classes10/C.smali" to "foo", "smali_classes2/D.smali" to "foo",
            "smali_classes2/b/B.smali" to "foo", "smali/a.smali" to "foo", "res/x.xml" to "foo",
        ).apply(mr("smali*/*.smali", "foo", true, "bar"))
        result.assertLog(
            "H 1", replaced("smali/a.smali"), replaced("smali_classes2/D.smali"), replaced("smali_classes10/C.smali"),
            replaced("smali/z/A.smali", 2), replaced("smali_classes2/b/B.smali"),
        )
        assertEquals("foo", result.texts["res/x.xml"])
    }

    @Test
    fun r10_wildcardCoversEverything() {
        val result = EngineCase("a.xml" to "x", ".h/a.xml" to "x", "build/a.xml" to "x", "res/values/a.xml" to "x")
            .apply(patch(mr("*.xml", "x", true, "y"), mr("res/*/a.xml", "y", true, "z")))
        result.assertLog(
            "H 1", replaced("a.xml"), replaced(".h/a.xml"), replaced("build/a.xml"), replaced("res/values/a.xml"),
            "H 11", replaced("res/values/a.xml"),
        )
        result.assertFiles("a.xml" to "y", ".h/a.xml" to "y", "build/a.xml" to "y", "res/values/a.xml" to "z")
    }

    @Test
    fun r11_selfClosingTags() {
        EngineCase("a.xml" to "<category n=\"L\"/>\n<category n=\"L\" />")
            .apply(mr("a.xml", "<category n=\"L\" />", true, "<c/>"))
            .assertFiles("a.xml" to "<c/>\n<c/>")
    }

    @Test
    fun r12_replacementIsWrittenAsItIs() {
        val delete = lines("[MATCH_REPLACE] | TARGET: | a | MATCH: | b | REGEX: | true | REPLACE: | [/MATCH_REPLACE]")
        EngineCase("a" to "a\r\nb\r\nc").apply(patch(delete, mr("a", "c", true, "\n# x\n  y \n")))
            .assertFiles("a" to "a\r\n\r\n\n# x\n  y \n")
    }

    @Test
    fun r13_dotAll() {
        val case = EngineCase("a" to "<a>\n1\n</a><a>2</a>")
        fun rule(dotAll: String) =
            lines("[MATCH_REPLACE] | TARGET: | a | ${dotAll}REGEX: | true | MATCH: | <a>.*?</a> | REPLACE: | - | [/MATCH_REPLACE]")
        case.apply(rule("DOTALL: | true | ")).assertFiles("a" to "--")
        case.apply(rule("")).assertFiles("a" to "<a>\n1\n</a>-")
    }

    @Test
    fun r14_anchorsAndTheFirstMatchLine() {
        EngineCase("a" to "ab\nab").apply(patch(mr("a", "^ab\nignored", true, "X"), mr("a", "(?m)^ab$", true, "Y")))
            .assertFiles("a" to "X\nY")
    }

    @Test
    fun r15_rulesSeeEarlierResults() {
        val result = EngineCase("a" to "one")
            .apply(patch(mr("a", "one", true, "two"), mr("a", "two", true, "three"), mr("a", "one", true, "four")))
        result.assertLog("H 1", replaced("a"), "H 11", replaced("a"), "H 21", "E no_match(\"a\")")
        result.assertFiles("a" to "three")
    }

    @Test
    fun r16_badRegexAmongGoodOnes() {
        val result = EngineCase("a" to "xy").apply(patch(mr("a", "(x", true, "1"), mr("a", "y", true, "2")))
        result.assertLog("H 1", "E regex_syntax(\"…", "H 11", replaced("a"))
        result.assertFiles("a" to "x2")
    }

    @Test
    fun r17_missingFileForSeveralRules() {
        EngineCase("b" to "x").apply(patch(mr("a", "x", true, "y"), mr("a", "y", true, "z")))
            .assertLog("H 1", "E read_from(\"a\")", "H 11", "E read_from(\"a\")")
    }

    @Test
    fun r18_encoding() {
        val result = EngineCase("a" to "\uFEFFпривет мир").apply(mr("a", "мир", true, "světe"))
        assertArrayEquals("\uFEFFпривет světe".toByteArray(), result.files["a"])

        val notUtf8 = byteArrayOf(0x78, 0xFF.toByte(), 0x79)
        val untouched = EngineCase().apply { project["a"] = notUtf8 }.apply(mr("*", "nope", true, ""))
        assertArrayEquals(notUtf8, untouched.files["a"])
    }

    @Test
    fun r19_emptyMatches() {
        val result = EngineCase("a" to "ab").apply(mr("a", "q*", true, "-"))
        result.assertFiles("a" to "-a-b-")
        result.assertLog("H 1", replaced("a", 3))
    }

    @Test
    fun r20_percentInNames() {
        val result = EngineCase("a%s.txt" to "x")
            .apply(patch(mr("*.txt", "x", true, "y"), mr("*.txt", "y", false, "z"), mr("nope*", "q", false, "z")))
        result.assertLog("H 1", replaced("a%s.txt"), "H 11", replaced("a%s.txt"), "H 21", "I no_match_any(\"nope*\", 0)")
        result.assertFiles("a%s.txt" to "z")
    }

    @Test
    fun r21_missingParts() {
        val case = EngineCase("a" to "x")
        val result = case.apply(
            lines(
                "[MATCH_REPLACE] | TARGET: | a | MATCH: || REPLACE: | y | [/MATCH_REPLACE] | " +
                    "[MATCH_REPLACE] | MATCH: | x | REPLACE: | y | [/MATCH_REPLACE]",
            ),
        )
        result.assertLog("H 1", "E no_match_content()", "H 9", "E no_target_file()")
        result.assertUnchanged(case)
    }

    @Test
    fun r22_outsideTheProject() {
        // EngineCase checks that the file next to the project keeps its content.
        val result = EngineCase().apply { outside["p2"] = "x" }.apply(mr("../p2", "x", true, "y"))
        result.assertLog("H 1", "E general_error(\"Unsafe TARGET skipped: ../p2\")")
    }

    @Test
    fun r23_withoutAContext() {
        val result = EngineCase("a" to "x\ny").apply(patch(mr("a", "x", true, "y"), mr("a", "y", false, "z")))
        result.assertLog("H 1", "a: 1 match(es) replaced.", "H 11", "a: 2 match(es) replaced.")
        result.assertFiles("a" to "z\nz")
    }

    @Test
    fun r24_patternEmptyAfterExpansion() {
        val case = EngineCase("a" to "ab").apply { variables["E"] = "" }
        val result = case.apply(mr("a", "\${E}", true, "-"))
        result.assertLog("H 1", "E no_match_content()")
        result.assertUnchanged(case)
    }

    // endregion

    /** EngineCase compares the shared pass with single ones, and checks the thread of every call (case X7). */
    @Test
    fun r25_x7_manyRulesOverManyFiles() {
        val paths = List(200) { "smali${if (it % 3 == 0) "_classes2" else ""}/p${it % 7}/C%03d.smali".format(it) }
        val rules = (1..19).map { mr("smali*/*.smali", "t$it$", true, "t${it + 1}") }
        val result = EngineCase(*paths.map { it to "t1" }.toTypedArray()).apply(patch(*rules.toTypedArray()))
        result.assertFiles(*paths.map { it to "t20" }.toTypedArray())
        val inOrder = paths.sortedWith(compareBy({ it.startsWith("smali_") }, { it })).map { replaced(it) }
        assertEquals((0 until 19).flatMap { listOf("H ${it * 10 + 1}") + inOrder }, result.log)
        assertEquals(listOf(19) + (0..19), result.progress)
    }
}
