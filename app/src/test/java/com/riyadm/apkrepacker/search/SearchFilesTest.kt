package com.riyadm.apkrepacker.search

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Which files are searched, in which order, and how the outcome is put together. */
class SearchFilesTest : SearchTestBase() {

    private fun createTree() {
        for (path in listOf("b.smali", "a.smali", "z/1.smali", "c/2.smali", "c/d/3.smali")) file(path, "x hello\n")
    }

    private val treeInOrder = listOf("a.smali", "b.smali", "c/2.smali", "c/d/3.smali", "z/1.smali")

    /**
     * Finds `hello`, and takes twice as long for every `x` more in a line without it: 0.1 ms for 10,
     * 50 ms for 20. (Without the back reference the JVM remembers what it tried and is done at once.)
     */
    private val slowQuery = TextQuery("(x+)+\\1y|hello", regex = true)

    private fun numbered(name: String, lines: Int) = file(name, (1..lines).joinToString("") { "hello $it\n" })

    @Test // Case 15
    fun filesBeforeFoldersSortedByName() {
        createTree()
        val outcome = search("hello")
        assertEquals(treeInOrder, paths(outcome.files))
        assertEquals(treeInOrder, paths(outcome.matches.map { it.file }))
    }

    @Test // Case 16
    fun notRecursive() {
        createTree()
        assertEquals(listOf("a.smali", "b.smali"), paths(search(TextQuery("hello"), recursive = false).files))
    }

    @Test // Case 17
    fun extensionsAreSuffixesInAnyCase() {
        for (path in listOf("a.xml", "B.XML", "axml", "a.xml.bak", ".xml", "dir.xml/n.txt")) file(path, "hello")
        assertEquals(listOf(".xml", "B.XML", "a.xml"), paths(search("hello", listOf("xml")).files))
        assertEquals(listOf(".xml", "B.XML", "a.xml"), paths(search("hello", listOf(".xml")).files))
        assertEquals(listOf(".xml", "B.XML", "a.xml"), paths(search("hello", listOf("Xml")).files))
        assertEquals(listOf("a.xml.bak"), paths(search("hello", listOf("xml.bak")).files))
    }

    @Test // Case 18
    fun withoutExtensionsNothingIsSearched() {
        file("a.txt", "hello")
        file("b.smali", "hello")
        file("none", "hello")
        assertNothing(search("hello", emptyList()))
        assertNothing(search("hello", listOf("", " ", ".")))
        assertEquals(listOf("a.txt"), paths(search("hello", listOf("", "txt")).files))
    }

    @Test // Case 19
    fun folderMissingOrAFile() {
        val single = file("a.smali", "hello")
        file("b.smali", "hello")
        assertNothing(search("hello", folder = File(root, "missing")))
        assertEquals(listOf("a.smali"), paths(search("hello", folder = single).files))
        assertNothing(search("hello", listOf("xml"), folder = single))
    }

    @Test // Case 20
    fun linkCycleEnds() {
        file("p/a.txt", "hello")
        Files.createSymbolicLink(File(root, "p/loop").toPath(), File(root, "p").toPath())
        assertEquals(listOf("p/a.txt"), paths(search("hello").matches.map { it.file }))
        assertEquals(listOf("a.txt"), search("hello", folder = File(root, "p")).matches.map { it.file.name })
    }

    @Test
    fun linksAreFollowed() {
        file("real/a.txt", "hello")
        file("b.txt", "hello")
        Files.createSymbolicLink(File(root, "link").toPath(), File(root, "real").toPath())
        Files.createSymbolicLink(File(root, "c.txt").toPath(), File(root, "b.txt").toPath())
        Files.createSymbolicLink(File(root, "d.txt").toPath(), File(root, "gone.txt").toPath())
        assertEquals(listOf("b.txt", "c.txt", "link/a.txt", "real/a.txt"), paths(search("hello").files))
    }

    @Test // Case 21
    fun binaryFilesAreSkippedByContent() {
        val signatures = listOf(
            "\u0089PNG\r\n\u001A\n", "\u00FF\u00D8\u00FF", "GIF87a", "GIF89a", "RIFF1234WEBP", "PK\u0003\u0004", "dex\n035\u0000", "\u007FELF",
            "\u0000\u0001\u0000\u0000", "OTTO", "wOFF", "wOF2", "\u0003\u0000\u0008\u0000", "\u0002\u0000\u000C\u0000",
        )
        for (signature in signatures) {
            file("icon.txt", "$signature hello", Charsets.ISO_8859_1)
            assertNothing(search("hello"))
        }
        for (text in listOf("GIF hello", "PK hello", "RIFF hello world!", "dex\nnot hello", "a\u0000b hello")) {
            file("icon.txt", text)
            assertEquals(text, 1, search("hello").total)
        }
        for (text in listOf("PK", "RIFF", "dex\n03")) {
            file("icon.txt", text)
            assertEquals(text, 1, search(text.take(2)).total)
        }
    }

    @Test // Case 22
    fun capKeepsTheFirstLinesAndCountsAll() {
        for (name in listOf("a.txt", "b.txt", "c.txt")) numbered(name, 4)
        val capped = search(TextQuery("hello"), maxMatches = 5)
        assertEquals(listOf("a.txt:1", "a.txt:2", "a.txt:3", "a.txt:4", "b.txt:1"), capped.matches.map { "${it.file.name}:${it.lineNumber}" })
        assertEquals(12, capped.total)
        assertEquals(listOf("a.txt", "b.txt", "c.txt"), paths(capped.files))
        assertEquals(12, search("hello").matches.size)

        val none = search(TextQuery("hello"), maxMatches = 0)
        assertTrue(none.matches.isEmpty())
        assertEquals(12, none.total)
        assertEquals(3, none.files.size)
    }

    @Test // Case 23
    fun orderDoesNotDependOnThreads() {
        val expected = ArrayList<String>()
        for (i in 0 until 500) {
            val number = i.toString().padStart(3, '0')
            file("f$number.txt", "hello $number a\nhello $number b\n\nhello $number c\n")
            listOf("1:hello $number a", "2:hello $number b", "4:hello $number c").mapTo(expected) { "f$number.txt:$it" }
        }
        fun rows(outcome: SearchOutcome) = outcome.matches.map { "${it.file.name}:${it.lineNumber}:${it.line}" }
        repeat(20) {
            assertEquals(expected, rows(search("hello")))
            val capped = search(TextQuery("hello"), maxMatches = 700)
            assertEquals(expected.take(700), rows(capped))
            assertEquals(1500, capped.total)
            assertEquals(500, capped.files.size)
        }
    }

    @Test
    fun collectorHoldsOnlyLinesThatCanBeShown() {
        val files = List(6) { File("$it") }
        val collector = MatchCollector(files, 5)
        fun finish(index: Int, count: Int) =
            collector.add(index, FileMatches(count, List(minOf(count, collector.limitFor(index))) { LineMatch(files[index], it + 1, "", 0, 0) }))
        finish(3, 4)
        assertEquals(5, collector.limitFor(5))
        finish(4, 9) // 3 and 4 fill the outcome, whatever comes before them.
        assertEquals(0, collector.limitFor(5))
        assertEquals(5, collector.limitFor(4))
        finish(1, 2)
        assertEquals(0, collector.limitFor(4))
        finish(0, 7)
        assertEquals(0, collector.limitFor(1))
        finish(5, 100)
        finish(2, 1)
        val outcome = collector.outcome()
        assertEquals(listOf("0:1", "0:2", "0:3", "0:4", "0:5"), outcome.matches.map { "${it.file}:${it.lineNumber}" })
        assertEquals(123, outcome.total)
        assertEquals(files, outcome.files)
    }

    @Test // Case 24
    fun unreadableFilesAreLeftOut() {
        val unreadable = file("b.txt", "hello")
        file("a.txt", "hello")
        file("c.txt", "hello")
        assertTrue(unreadable.setReadable(false, false))
        assertEquals(listOf("a.txt", "c.txt"), paths(search("hello").files))
        assertEquals(2, search("hello").total)
    }

    @Test // Case 24
    fun filesDeletedDuringTheSearchAreLeftOut() {
        // At most 8 threads: all of them are busy with the first files when the last one is deleted.
        repeat(16) { file("a$it.txt", ("x".repeat(20) + "\n").repeat(8) + "hello\n") }
        val last = file("z.txt", "hello")
        val outcome = runBlocking {
            val search = async(Dispatchers.Default) { TextSearch(slowQuery, root, listOf("txt"), true).run() }
            delay(150)
            assertTrue("The search was over too soon for this test", search.isActive)
            last.delete()
            search.await()
        }
        assertEquals(16, outcome.files.size)
        assertEquals(16, outcome.total)
    }

    @Test
    fun regexTooDeepForOneFileIsNoError() {
        file("a.txt", "ab".repeat(500_000))
        file("b.txt", "ab")
        assertEquals(listOf("b.txt"), paths(search(TextQuery("(a|b)*$", regex = true)).files))
    }

    @Test // Case 47
    fun cancelledBetweenFiles() {
        repeat(2000) { file("f$it.txt", "x".repeat(20)) }
        assertCancelsPromptly()
    }

    @Test // Case 47
    fun cancelledWithinABigFile() {
        file("big.txt", ("x".repeat(10) + "\n").repeat(1_000_000))
        assertCancelsPromptly()
    }

    private fun assertCancelsPromptly() = runBlocking {
        val search = async(Dispatchers.Default) { TextSearch(slowQuery, root, listOf("txt"), true).run() }
        delay(300)
        assertTrue("The search was over too soon for this test", search.isActive)
        val cancelled = System.nanoTime()
        search.cancel()
        assertThrows(CancellationException::class.java) { runBlocking { search.await() } }
        search.join()
        val millis = (System.nanoTime() - cancelled) / 1_000_000
        assertTrue("Took $millis ms to stop", millis < 5000)
    }

    @Test // Case 48
    fun fileListing() {
        createTree()
        assertEquals(treeInOrder, paths(FileListing.listFiles(root, listOf("smali"), true)))
        assertEquals(treeInOrder.take(2), paths(FileListing.listFiles(root, listOf("smali"), false)))
        assertTrue(FileListing.listFiles(File(root, "missing"), listOf("smali"), true).isEmpty())
        assertTrue(FileListing.listFiles(File(root, "a.smali"), listOf("smali"), true).isEmpty())
        assertTrue(FileListing.listFiles(root, emptyList(), true).isEmpty())
    }

    @Test
    fun unreadableFolderIsLeftOut() {
        file("a.txt", "hello")
        file("closed/b.txt", "hello")
        val closed = File(root, "closed")
        assertTrue(closed.setReadable(false, false))
        try {
            assertEquals(listOf("a.txt"), paths(search("hello").files))
        } finally {
            closed.setReadable(true)
        }
    }
}
