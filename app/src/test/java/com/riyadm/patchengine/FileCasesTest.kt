package com.riyadm.patchengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** ADD_FILES and REMOVE_FILES: cases F1 to F8 of the engine's specification. */
class FileCasesTest {

    private val start = "Start Adding new files/folder"
    private val finish = "Finish Adding new files/folder"

    private fun copying(path: String) = "Copying files from <tmp>/p.zip to <tmp>/project$path"

    private fun add(source: String, target: String, more: String = "") =
        lines("[ADD_FILES] | SOURCE: | $source | TARGET: | $target | $more[/ADD_FILES]")

    @Test
    fun f1_addAndOverwrite() {
        val case = EngineCase("a" to "x").apply { inPatch["F.smali"] = "new".toByteArray() }
        val result = case.apply(patch(add("F.smali", "smali/com/x/F.smali"), add("F.smali", "a/")))
        result.assertFiles("a" to "new", "smali/com/x/F.smali" to "new")
        result.assertLog("H 1", start, copying("/smali/com/x/F.smali"), finish, "H 7", start, copying("/a"), finish)
    }

    @Test
    fun f2_missingSourceOrTarget() {
        val case = EngineCase()
        case.apply(add("none", "a")).assertLog("H 1", start, "E no_entry(\"none\")")
        case.apply(lines("[ADD_FILES] | TARGET: | a | [/ADD_FILES]")).assertLog("H 1", "E no_source_file()")
        case.apply(lines("[ADD_FILES] | SOURCE: | a | EXTRACT: | true | [/ADD_FILES]")).assertLog("H 1", "E no_target_file()")
    }

    @Test
    fun f3_extract() {
        val case = EngineCase("a" to "x")
        case.inPatch["n.zip"] = zipOf("a" to "A", "dir/" to "", "dir/b" to "B", "../c" to "C", "w\\d" to "D", "/abs" to "E")
        val result = case.apply(add("n.zip", "sub", "EXTRACT: | true | "))
        result.assertFiles("a" to "A", "dir/b" to "B", "w/d" to "D", "abs" to "E")
        result.assertLog("H 1", start, copying(""), "E general_error(\"Skipped unsafe entry name: ../c\")", finish)
    }

    @Test
    fun f4_targetOutsideTheProject() {
        val case = EngineCase().apply { inPatch["F"] = ByteArray(1) }
        val result = case.apply(add("F", "../evil"))
        result.assertLog("H 1", start, "E general_error(\"Unsafe TARGET skipped: ../evil\")")
        result.assertUnchanged(case)
    }

    @Test
    fun f5_folderAsSource() {
        val case = EngineCase().apply { inPatch["sub/"] = ByteArray(0); inPatch["sub/x"] = ByteArray(1) }
        val result = case.apply(add("sub", "b"))
        result.assertLog("H 1", start, "E no_entry(\"sub\")")
        result.assertUnchanged(case)
    }

    @Test
    fun f6_folderAsTarget() {
        val case = EngineCase("d/a" to "x").apply { inPatch["F"] = ByteArray(1) }
        val result = case.apply(add("F", "d"))
        result.assertLog("H 1", start, copying("/d"), "E general_error(…", finish)
        result.assertUnchanged(case)
    }

    @Test
    fun f7_remove() {
        val result = EngineCase("a" to "1", "d/e/f" to "2", "d/g" to "3")
            .apply(lines("[REMOVE_FILES] | TARGET: |   a || d/e | zz | [/REMOVE_FILES] | [REMOVE_FILES] | [/REMOVE_FILES]"))
        result.assertFiles("d/g" to "3")
        result.assertLog("H 1", "H 8", "E no_target_file()")
    }

    @Test
    fun f8_removeOnlyInsideAndLiterally() {
        // EngineCase checks that the patch is still there.
        val case = EngineCase("b.txt" to "x")
        val result = case.apply(lines("[REMOVE_FILES] | TARGET: | ../p.zip | *.txt | [/REMOVE_FILES]"))
        result.assertLog("H 1", "E general_error(\"Unsafe TARGET skipped: ../p.zip\")")
        result.assertUnchanged(case)
    }

    @Test
    fun extractSourceThatIsNotAZip() {
        val case = EngineCase().apply { inPatch["n.zip"] = "no zip".toByteArray() }
        val result = case.apply(add("n.zip", "sub", "EXTRACT: | true | "))
        assertEquals(listOf("H 1", start, copying("")), result.log.take(3))
        assertTrue(result.log[3], result.log[3].startsWith("E general_error("))
        assertEquals(finish, result.log.last())
    }

    @Test
    fun removeALinkAndNotWhatItLeadsTo() {
        val case = EngineCase("d/x" to "1").apply {
            prepare = { root -> Files.createSymbolicLink(File(root, "l").toPath(), File("d").toPath()) }
        }
        val result = case.apply(patch(lines("[REMOVE_FILES] | TARGET: | l | [/REMOVE_FILES]"), mr("l/x", "1", true, "2")))
        result.assertFiles("d/x" to "1")
        // The path through the link is gone with it.
        result.assertLog("H 1", "H 5", "E read_from(\"l/x\")")
    }
}
