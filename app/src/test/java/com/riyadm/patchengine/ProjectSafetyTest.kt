package com.riyadm.patchengine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Patches come from strangers: no rule may reach a file outside the project. [EngineCase] checks
 * after every run that the files next to the project are what they were, and that there are no new ones.
 */
class ProjectSafetyTest {

    private fun unsafe(path: String) = "E general_error(\"Unsafe TARGET skipped: $path\")"

    private fun secretNextDoor(vararg files: Pair<String, String>) = EngineCase(*files).apply { outside["secret"] = "secret" }

    @Test
    fun targetsOfEverySearchingRule() {
        val target = "smali/../../secret"
        val assign = lines("[MATCH_ASSIGN] | TARGET: | $target | MATCH: | (.*) | REGEX: | true | ASSIGN: | S=\${GROUP1} | [/MATCH_ASSIGN]")
        val goTo = lines("[MATCH_GOTO] | TARGET: | $target | MATCH: | secret | GOTO: | end | [/MATCH_GOTO]")
        val result = secretNextDoor("smali/A" to "x").apply(
            patch(assign, goTo, mr(target, "secret", false, "x"), lines("[DUMMY] | NAME: | end | [/DUMMY]")),
        )
        result.assertLog("H 1", unsafe(target), "H 11", unsafe(target), "H 19", unsafe(target), "H 29")
        assertEquals(emptyMap<String, String>(), result.variables)
    }

    @Test
    fun targetFromAVariable() {
        val result = secretNextDoor("a" to "../secret").apply(
            patch(
                lines("[MATCH_ASSIGN] | TARGET: | a | MATCH: | .+ | REGEX: | true | ASSIGN: | F=..\\secret | [/MATCH_ASSIGN]"),
                mr("\${F}", "s", true, "x"),
                lines("[REMOVE_FILES] | TARGET: | \${F} | . | [/REMOVE_FILES]"),
                lines("[SIGNATURE_REVISE] | TARGET: | \${F} | [/SIGNATURE_REVISE]"),
            ),
        )
        result.assertLog(
            "H 1", "F=\"..\\secret\"", "H 11", unsafe("..\\secret"), "H 21", unsafe("\${F}"), unsafe("."), "H 26", unsafe("..\\secret"),
        )
        result.assertFiles("a" to "../secret")
    }

    @Test
    fun entriesOfNestedZips() {
        val names = listOf("..\\..\\x", "a/../../x", "/../x", "res/../../x")
        val case = EngineCase("res/values/public.xml" to "<resources/>")
        case.inPatch["n.zip"] = zipOf("res/values/public.xml" to "<resources/>", *names.map { it to "evil" }.toTypedArray())
        val refused = names.map { "E general_error(\"Skipped unsafe entry name: $it\")" }.toTypedArray()

        val merged = case.apply(lines("[MERGE] | SOURCE: | n.zip | [/MERGE]"))
        merged.assertLog("H 1", *refused)
        merged.assertUnchanged(case)
        val extracted = case.apply(lines("[ADD_FILES] | SOURCE: | n.zip | TARGET: | x | EXTRACT: | true | [/ADD_FILES]"))
        extracted.assertLog("H 1", "Start…", "Copying…", *refused, "Finish…")
        extracted.assertUnchanged(case)
    }

    @Test(timeout = 20_000)
    fun linksAreNotFollowed() {
        val case = secretNextDoor("d/a.txt" to "secret")
        case.prepare = { root ->
            Files.createSymbolicLink(File(root, "file.txt").toPath(), File(root.parentFile, "secret").toPath())
            Files.createSymbolicLink(File(root, "d/up").toPath(), root.parentFile!!.toPath())
            Files.createSymbolicLink(File(root, "d/round").toPath(), root.toPath())
        }
        val searched = case.apply(patch(mr("*", "secret", true, "x"), mr("file.txt", "secret", true, "x")))
        searched.assertLog("H 1", replaced("d/a.txt"), "H 11", unsafe("file.txt"))
        // Deletes the links in the folder, not what they lead to.
        case.apply(lines("[REMOVE_FILES] | TARGET: | d | [/REMOVE_FILES]")).assertFiles()
    }

    @Test
    fun fileThatCannotBeWritten() {
        // As if one by one: the second rule finds the text the first one could not change.
        val case = EngineCase("a" to "one two")
        case.prepare = { root -> File(root, "a").setReadOnly() }
        val result = case.apply(patch(mr("*", "one", true, "two"), mr("*", "two two", true, "x"), mr("*", "two", true, "x")))
        result.assertLog(
            "H 1", "E write_to(\"a\")", "I no_match_any(\"*\", 1)", "H 11", "I no_match_any(\"*\", 1)",
            "H 21", "E write_to(\"a\")", "I no_match_any(\"*\", 1)",
        )
        result.assertUnchanged(case)
    }
}
