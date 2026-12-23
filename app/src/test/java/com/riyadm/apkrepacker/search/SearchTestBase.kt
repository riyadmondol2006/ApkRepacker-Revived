package com.riyadm.apkrepacker.search

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.Charset

/**
 * A folder of files to search and replace in. "Case n" in the tests of this package is the number of
 * the acceptance case in the search engine's specification.
 */
abstract class SearchTestBase {

    @get:Rule
    val temporary = TemporaryFolder()

    protected val root: File get() = temporary.root

    protected fun file(path: String, text: String, charset: Charset = Charsets.UTF_8): File = file(path, text.toByteArray(charset))

    protected fun file(path: String, content: ByteArray): File = File(root, path).apply {
        parentFile!!.mkdirs()
        writeBytes(content)
    }

    protected fun search(
        query: TextQuery,
        folder: File = root,
        extensions: List<String> = listOf("smali", "xml", "txt"),
        recursive: Boolean = true,
        maxMatches: Int = Int.MAX_VALUE,
    ): SearchOutcome = runBlocking { TextSearch(query, folder, extensions, recursive).run(maxMatches) }

    protected fun search(text: String, extensions: List<String> = listOf("smali", "xml", "txt"), folder: File = root): SearchOutcome =
        search(TextQuery(text), folder, extensions)

    protected fun replace(query: TextQuery, replacement: String, vararg files: File): ReplaceReport =
        runBlocking { TextReplacer(query, replacement).replaceIn(files.toList()) }

    /** Paths relative to the test folder. */
    protected fun paths(files: List<File>): List<String> = files.map { it.relativeTo(root).path }

    protected fun SearchOutcome.lineNumbers(): List<Int> = matches.map { it.lineNumber }

    protected fun assertNothing(outcome: SearchOutcome) {
        assertEquals(emptyList<String>(), outcome.matches.map { it.line })
        assertEquals(0, outcome.total)
        assertTrue(outcome.files.isEmpty())
    }

    /** The one match of [outcome] is at [start] until [end] of line [lineNumber]. */
    protected fun assertMatch(outcome: SearchOutcome, lineNumber: Int, start: Int, end: Int): LineMatch {
        assertEquals(1, outcome.matches.size)
        assertEquals(1, outcome.total)
        assertEquals(1, outcome.files.size)
        val match = outcome.matches.single()
        assertEquals(outcome.files.single(), match.file)
        assertEquals(listOf(lineNumber, start, end), listOf(match.lineNumber, match.start, match.end))
        return match
    }
}
