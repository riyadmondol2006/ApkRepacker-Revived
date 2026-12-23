package com.riyadm.apkrepacker.search

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files

/** Replacing in files on disk. */
class ReplaceInFilesTest : SearchTestBase() {

    private val longAgo = 1_000_000_000_000L
    private val premium = TextQuery("premium")

    private fun assertUntouched(file: File, content: ByteArray) {
        assertArrayEquals(content, file.readBytes())
        assertEquals(longAgo, file.lastModified())
    }

    private fun assertOnlyFailed(report: ReplaceReport, vararg files: File) {
        assertEquals(files.toList(), report.failed)
        assertTrue(report.replaced.isEmpty())
    }

    @Test // Case 38
    fun everythingElseStaysAsItIs() {
        val a = file("a.txt", "foo\r\nbar\nfoo").apply { setLastModified(longAgo) }
        assertEquals(listOf(a), replace(TextQuery("foo"), "X", a).replaced)
        assertEquals("X\r\nbar\nX", a.readText())
        assertTrue(a.lastModified() > longAgo)
        assertEquals(listOf("a.txt"), root.list()!!.toList())
    }

    @Test // Case 39
    fun reportsReplacedAndFailedFiles() {
        val a = file("a.txt", "foo")
        val b = file("b.txt", "bar").apply { setLastModified(longAgo) }
        val c = File(root, "c.txt")
        val report = replace(TextQuery("foo"), "X", c, b, a)
        assertEquals(listOf(a), report.replaced)
        assertEquals(listOf(c), report.failed)
        assertEquals("X", a.readText())
        assertUntouched(b, "bar".toByteArray())
    }

    @Test // Case 40
    fun otherCharactersSurviveInAnyCharset() {
        val a = file("a.txt", "café premium", Charsets.ISO_8859_1)
        assertEquals(listOf(a), replace(premium, "free", a).replaced)
        assertArrayEquals("café free".toByteArray(Charsets.ISO_8859_1), a.readBytes())

        val gbk = Charset.forName("GBK")
        val b = file("b.xml", "<string>设置 语言 应用程序</string>", gbk)
        assertEquals(listOf(b), replace(TextQuery("语言"), "程序", b).replaced)
        assertArrayEquals("<string>设置 程序 应用程序</string>".toByteArray(gbk), b.readBytes())
    }

    @Test // Case 41
    fun textTheCharsetCantExpressFails() {
        val content = "café premium".toByteArray(Charsets.ISO_8859_1)
        val a = file("a.txt", content).apply { setLastModified(longAgo) }
        assertOnlyFailed(replace(premium, "Привет", a), a)
        assertUntouched(a, content)
        assertEquals(listOf("a.txt"), root.list()!!.toList())

        val ascii = file("b.txt", "a premium")
        assertEquals(listOf(ascii), replace(premium, "Привет", ascii).replaced)
        assertEquals("a Привет", ascii.readText())
    }

    @Test // Case 42
    fun byteOrderMarkAndCharsetStay() {
        for (charset in listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)) {
            val a = file("a.txt", "\uFEFFpremium é\n", charset)
            assertEquals(listOf(a), replace(premium, "free", a).replaced)
            assertArrayEquals("\uFEFFfree é\n".toByteArray(charset), a.readBytes())
        }
    }

    @Test // Case 43
    fun binaryFilesFail() {
        val content = "\u0089PNG\r\n\u001A\nfoo".toByteArray(Charsets.ISO_8859_1)
        val a = file("a.txt", content).apply { setLastModified(longAgo) }
        assertOnlyFailed(replace(TextQuery("foo"), "X", a), a)
        assertUntouched(a, content)
    }

    @Test // Case 44
    fun linkStaysALink() {
        val target = file("real/t.txt", "foo")
        val link = File(root, "link.txt")
        Files.createSymbolicLink(link.toPath(), target.toPath())
        assertEquals(listOf(link), replace(TextQuery("foo"), "X", link).replaced)
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertEquals("X", target.readText())
        assertEquals(listOf("t.txt"), target.parentFile!!.list()!!.toList())
    }

    @Test
    fun fileReachedTwiceIsRewrittenOnce() {
        val a = file("a.txt", "foo")
        val link = File(root, "link.txt")
        Files.createSymbolicLink(link.toPath(), a.toPath())
        val report = replace(TextQuery("foo"), "foofoo", link, a, a)
        assertEquals(listOf(link, a), report.replaced)
        assertEquals("foofoo", a.readText())
    }

    @Test
    fun readOnlyFileFails() {
        val a = file("a.txt", "foo").apply { setLastModified(longAgo) }
        val b = file("b.txt", "bar")
        assertTrue(a.setWritable(false))
        assertTrue(b.setWritable(false))
        assertOnlyFailed(replace(TextQuery("foo"), "X", a, b), a)
        assertUntouched(a, "foo".toByteArray())
    }

    @Test
    fun readOnlyFolderFails() {
        val a = file("closed/a.txt", "foo").apply { setLastModified(longAgo) }
        val closed = a.parentFile!!
        assertTrue(closed.setWritable(false))
        try {
            assertOnlyFailed(replace(TextQuery("foo"), "X", a), a)
        } finally {
            closed.setWritable(true)
        }
        assertUntouched(a, "foo".toByteArray())
    }

    @Test
    fun matchAfterTheLastLineBreakIsNoMatch() {
        val a = file("a.txt", "").apply { setLastModified(longAgo) }
        val report = replace(TextQuery("$", regex = true), ";", a)
        assertTrue(report.replaced.isEmpty() && report.failed.isEmpty())
        assertUntouched(a, ByteArray(0))
    }

    @Test
    fun regexTooDeepForOneFileFailsOnlyThatFile() {
        val a = file("a.txt", "ab".repeat(500_000))
        val b = file("b.txt", "ab")
        val report = replace(TextQuery("(a|b)+$", regex = true), "X", a, b)
        assertEquals(listOf(a), report.failed)
        assertEquals(listOf(b), report.replaced)
        assertEquals(1_000_000L, a.length())
    }

    @Test // Case 45
    fun manyFiles() {
        val files = List(300) { file("f$it.txt", "a foo $it\n") }
        val report = replace(TextQuery("foo"), "X", *files.toTypedArray())
        assertEquals(files, report.replaced)
        assertTrue(report.failed.isEmpty())
        files.forEachIndexed { i, f -> assertEquals("a X $i\n", f.readText()) }
        assertEquals(300, root.list()!!.size)
    }

    @Test // Case 46
    fun replacesEverythingTheSearchFinds() {
        val queries = listOf(
            TextQuery("a.b\$"), TextQuery("a.b\$", matchCase = true), TextQuery("getId", wholeWords = true), TextQuery("привет"),
        )
        for (query in queries) {
            file("utf8.xml", "A.B$ getId()\r\nПривет a.b$\r\n")
            file("bom.txt", "\uFEFFgetId a.b$ ПРИВЕТ")
            file("utf16.txt", "\uFEFF.getId a.b$ привет\n", Charsets.UTF_16LE)
            file("d/ascii.smali", "getId a.b\$\ngetIds\n")
            val none = file("none.smali", "getIdent axb\n")
            val found = search(query)
            assertTrue(found.files.size >= 3)
            assertFalse(none in found.files)

            val report = replace(query, "-", *found.files.toTypedArray())
            assertEquals(found.files, report.replaced)
            assertTrue(report.failed.isEmpty())
            assertNothing(search(query))
        }
    }
}
