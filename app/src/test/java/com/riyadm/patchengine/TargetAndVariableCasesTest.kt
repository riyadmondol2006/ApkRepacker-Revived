package com.riyadm.patchengine

import com.riyadm.apkrepacker.service.PatchService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** Selectors and variables: cases S1 to S4 and V1 to V7 of the engine's specification. */
class TargetAndVariableCasesTest {

    private fun appWith(vararg files: Pair<String, String>) = EngineCase(*files).apply {
        application = "com.app.App"
        activities = listOf("com.app.Main", "com.app.Two")
        launchers = { listOf("com.app.Main") }
    }

    private fun assign(target: String, match: String, vararg assignments: String) = patch(
        "[MATCH_ASSIGN]", "TARGET:", target, "MATCH:", match, "REGEX:", "true", "ASSIGN:", *assignments, "[/MATCH_ASSIGN]",
    )

    // region Selectors

    @Test
    fun s1_selectorsAndDexOrder() {
        val result = appWith(
            "smali/com/app/Main.smali" to "x", "smali_classes10/com/app/App.smali" to "x", "smali_classes9/com/app/App.smali" to "x",
        ).apply(
            patch(
                mr("[ACTIVITIES]", "x", true, "y"),
                mr("[APPLICATION]", "x", true, "y"),
                mr("[ACTIVITIES][LAUNCHER_ACTIVITIES]", "y", true, "z"),
            ),
        )
        result.assertLog(
            "H 1", replaced("smali/com/app/Main.smali"), "E read_from(\"smali/com/app/Two.smali\")",
            "H 11", replaced("smali_classes9/com/app/App.smali"),
            "H 21", replaced("smali/com/app/Main.smali"),
        )
        result.assertFiles(
            "smali/com/app/Main.smali" to "z", "smali_classes10/com/app/App.smali" to "x", "smali_classes9/com/app/App.smali" to "y",
        )
    }

    @Test
    fun s2_unknownSelectors() {
        appWith().apply(
            patch(mr("[NOPE]", "y", true, "z"), mr("[launcher_activities]", "y", true, "z"), mr("[]", "y", true, "z")),
        ).assertLog(
            "E invalid_target(3, \"NOPE\")", "E invalid_target(13, \"launcher_activities\")", "E invalid_target(23, \"[]\")",
            "H 1", "H 11", "H 21",
        )
    }

    @Test
    fun s3_launcherFromBeforeThePatch() {
        fun manifest(main: String, other: String) = """<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.app"><application>
<activity android:name=".$other"/>
<activity android:name=".$main"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity>
</application></manifest>"""
        val case = EngineCase(
            "AndroidManifest.xml" to manifest(main = "Main", other = "Splash"),
            "smali/com/app/Main.smali" to "x", "smali/com/app/Splash.smali" to "x",
        )
        case.launchers = { root -> PatchService.readComponents(File(root, "AndroidManifest.xml")).second }
        val result = case.apply(
            patch(mr("AndroidManifest.xml", "(?s).+", true, manifest(main = "Splash", other = "Main")), mr("[LAUNCHER_ACTIVITIES]", "x", true, "y")),
        )
        result.assertFiles(
            "AndroidManifest.xml" to manifest(main = "Splash", other = "Main"),
            "smali/com/app/Main.smali" to "y", "smali/com/app/Splash.smali" to "x",
        )
    }

    @Test
    fun s4_noClassAndDuplicates() {
        EngineCase().apply(mr("[APPLICATION]", "x", true, "y")).assertLog("H 1", "I no_match_any(\"[APPLICATION]\", 0)")

        val twice = EngineCase("smali/A.smali" to "x").apply { activities = listOf("A", "A") }
        twice.apply(mr("[ACTIVITIES]", "x", true, "y")).assertLog("H 1", replaced("smali/A.smali"))
    }

    // endregion

    // region Variables

    @Test
    fun v1_assignAndUse() {
        val result = appWith(
            "smali_classes2/com/app/Main.smali" to ".class public final Lcom/app/Main;\n", "res/a.txt" to "@",
        ).apply(
            patch(
                lines(
                    "[MATCH_ASSIGN] | TARGET: |     [LAUNCHER_ACTIVITIES] | MATCH: | \\.class (public final|public) (.+) | REGEX: | true | " +
                        "ASSIGN: |     MAIN_CLASS=\${GROUP2} |   B = <\${GROUP1}>  |  C=\${MAIN_CLASS}! | no equals | [/MATCH_ASSIGN]",
                ),
                mr("res/a.txt", "@", true, "\${MAIN_CLASS}|\${B}|\${C}|\${NOPE}"),
            ),
        )
        result.assertLog(
            "H 1", "MAIN_CLASS=\"Lcom/app/Main;\"", "B=\"<public final>\"", "C=\"Lcom/app/Main;!\"", "H 14", replaced("res/a.txt"),
        )
        assertEquals("Lcom/app/Main;|<public final>|Lcom/app/Main;!|\${NOPE}", result.texts["res/a.txt"])
    }

    @Test
    fun v2_assignErrors() {
        val withoutRegex = lines("[MATCH_ASSIGN] | TARGET: | a | MATCH: | x | ASSIGN: | A=1 | [/MATCH_ASSIGN]")
        val result = EngineCase("a" to "x").apply(patch(withoutRegex, assign("a", "q", "A=1"), assign("zz", "q", "A=1")))
        result.assertLog("H 1", "E regex_not_true()", "H 9", "H 19", "E read_from(\"zz\")")
        assertNull(result.variables["A"])
    }

    @Test
    fun v3_variablesInTargets() {
        val result = EngineCase("a" to "file=b.txt", "b.txt" to "x").apply(
            patch(
                assign("a", "file=(.+)", "F=\${GROUP1}"),
                mr("\${F}", "x", true, "y"),
                mr("\${G}", "x", true, "y"),
                mr("[\${G}]", "x", true, "y"),
            ),
        )
        result.assertLog(
            "H 1", "F=\"b.txt\"", "H 11", replaced("b.txt"), "H 21", "E read_from(\"\${G}\")", "H 31", "E invalid_target(33, \"\${G}\")",
        )
    }

    @Test
    fun v4_loopWithChangingValues() {
        val result = EngineCase("n" to "0").apply(
            patch(
                lines(
                    "[MATCH_ASSIGN] | NAME: | top | TARGET: | n | MATCH: | (\\d+) | REGEX: | true | ASSIGN: | N=\${GROUP1} | [/MATCH_ASSIGN]",
                ),
                mr("n", "^\${N}$", true, "\${N}1"),
                lines("[MATCH_GOTO] | TARGET: | n | MATCH: | ^\\d{1,3}$ | REGEX: | true | GOTO: | top | [/MATCH_GOTO]"),
            ),
        )
        assertEquals("0111", result.texts["n"])
        assertEquals("011", result.variables["N"])
        assertEquals(listOf(3, 0, 1, 2, 0, 1, 2, 0, 1, 2, 3), result.progress)
    }

    @Test
    fun v5_insertedTextIsNotExpandedAgain() {
        val result = EngineCase("a" to "k=$1\\n\${GROUP1}.\nX")
            .apply(patch(assign("a", "k=(.*)", "V=\${GROUP1}"), mr("a", "(X)", true, "[\${V}]")))
        assertEquals("[$1\\n\${GROUP1}.]", result.texts["a"]!!.lines().last())
    }

    @Test
    fun v6_variablesInPatterns() {
        EngineCase("a" to "v=a.c\nabc a.c").apply(
            patch(assign("a", "v=(.*)", "V=\${GROUP1}"), mr("a", "\${V}$", true, "Z"), mr("a", "v=\${V}", false, "Z2")),
        ).assertFiles("a" to "Z2\nabc Z")
    }

    @Test
    fun v7_firstMatchingFileAndVariablesInAddFiles() {
        val case = EngineCase("b.txt" to "hit 1", "d/a.txt" to "q", "d/c.txt" to "hit 2")
        case.inPatch["f1"] = "F".toByteArray()
        val result = case.apply(
            patch(
                assign("*.txt", "hit (\\d)", "V=\${GROUP1}", "W=const"),
                lines("[ADD_FILES] | SOURCE: | f\${V} | TARGET: | out/\${W}.txt | [/ADD_FILES]"),
            ),
        )
        assertEquals(mapOf("V" to "1", "W" to "const"), result.variables)
        assertEquals("F", result.texts["out/const.txt"])
    }

    // endregion

    @Test
    fun referencesInsideOrBehindOtherTextWithTheSameStart() {
        fun replacement(text: String) = EngineCase("a" to "f(q)").apply { variables["V"] = "v" }
            .apply(mr("a", "f\\((\\w)\\)", true, text)).texts["a"]
        assertEquals("`\${m[q]}`", replacement("`\${m[\${GROUP1}]}`"))
        assertEquals("a = \"\${\";\nb = \"q\"", replacement("a = \"\${\";\nb = \"\${GROUP1}\""))
        assertEquals("\${x} v \${", replacement("\${x} \${V} \${"))
        assertEquals("\${\${x}} v}", replacement("\${\${x}} \${V}}"))
    }
}
