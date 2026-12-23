package com.riyadm.apkrepacker.task

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProjectFoldersTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun choose(name: String?, apk: String, force: Boolean): String =
        ProjectFolders.choose(folder.root, ProjectFolders.baseName(name, File(apk)), force).also {
            assertEquals("must be right inside the projects folder", folder.root.canonicalFile, it.canonicalFile.parentFile)
        }.name

    @Test
    fun replacesOrCounts() {
        folder.newFolder("My App")
        assertEquals("My App", choose("My App", "/x.apk", force = true))
        assertEquals("My App(1)", choose("My App", "/x.apk", force = false))
        folder.newFolder("My App(1)")
        assertEquals("My App(2)", choose("My App", "/x.apk", force = false))
        assertEquals("Other", choose("Other", "/x.apk", force = false))
    }

    @Test
    fun namesTheFolder() {
        val table = listOf(
            Triple(null, "/a/foo.bar.apk", "foo.bar"),
            Triple("v1.2", "/x.apk", "v1.2"),
            Triple("a/b\\c", "/x.apk", "a_b_c"),
            Triple("..", "/x.apk", "project"),
            Triple(".", "/x.apk", "project"),
            Triple("   ", "/x.apk", "project"),
            Triple("", "/x.apk", "project"),
            Triple(" .. ", "/x.apk", "project"),
            Triple("../../x", "/x.apk", ".._.._x"),
            Triple("a\nb\u0000c\u007f", "/x.apk", "a_b_c_"),
            Triple(null, "/a/.apk", "project"),
            Triple(null, "/a/foo", "foo"),
        )
        for ((name, apk, expected) in table) assertEquals("$name, $apk", expected, choose(name, apk, force = true))
    }

    @Test
    fun cutsLongNamesBetweenCharacters() {
        for (character in listOf("a", "ß", "あ", "\uD83D\uDE00")) {
            val size = character.toByteArray().size
            val name = ProjectFolders.baseName(character.repeat(300), File("/x.apk"))
            assertEquals(character.repeat(200 / size), name)
        }
        val mixed = ProjectFolders.baseName("a" + "\uD83D\uDE00".repeat(100), File("/x.apk"))
        assertTrue(mixed.toByteArray().size <= 200)
        assertEquals("a" + "\uD83D\uDE00".repeat(49), mixed)
        assertEquals("a".repeat(199), ProjectFolders.baseName("a".repeat(199) + " b", File("/x.apk")))
    }
}
