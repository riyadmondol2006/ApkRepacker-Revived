package com.riyadm.apkrepacker.search

import com.riyadm.apkrepacker.utils.common.DLog
import com.riyadm.patchengine.NativeScan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/** One line that contains a match. */
class LineMatch(
    val file: File,
    /** From 1. */
    val lineNumber: Int,
    /** The whole line without its line break. */
    val line: String,
    /** Where the first match in [line] starts. */
    val start: Int,
    /** Where it ends, exclusive; the same as [start] for an empty match. */
    val end: Int,
)

class SearchOutcome(
    /** The first matching lines in file and line order, at most the requested number. */
    val matches: List<LineMatch>,
    /** The number of all matching lines, also those not in [matches]. */
    val total: Int,
    /** Every file with a match, also those with no line in [matches]. */
    val files: List<File>,
)

/**
 * Searches the files under [folder] whose names end in one of [extensions] line by line for [query].
 * [folder] may also be a single file.
 */
class TextSearch(
    val query: TextQuery,
    val folder: File,
    val extensions: Collection<String>,
    val recursive: Boolean,
) {
    /**
     * Runs the search on background threads and returns the first [maxMatches] lines; the counts
     * always cover all files. A file that can't be read contributes nothing. Can be cancelled.
     */
    suspend fun run(maxMatches: Int = Int.MAX_VALUE): SearchOutcome {
        require(maxMatches >= 0) { "maxMatches: $maxMatches" }
        return withContext(Dispatchers.IO) {
            val files = candidates(files())
            ensureActive()
            val collector = MatchCollector(files, maxMatches)
            files.forEachParallel { index, file ->
                searchOrSkip(file, collector.limitFor(index)) { ensureActive() }?.let { collector.add(index, it) }
            }
            collector.outcome()
        }
    }

    private suspend fun files(): List<File> {
        val filter = ExtensionFilter(extensions)
        return if (filter.matches(folder.name) && folder.isFile) listOf(folder) else FileListing.listFiles(folder, filter, recursive)
    }

    /** Leaves out the files the native scanner rules out, so they are never read here. */
    private fun candidates(files: List<File>): List<File> {
        val pattern = query.linePattern.pattern()
        val possible = NativeScan.textCandidates(files.map { it.absolutePath }, pattern, ignoreCase = !query.matchCase) ?: return files
        return files.filterIndexed { index, _ -> possible[index] }
    }

    /** Null if [file] fails: it was deleted, can't be read, or the regex is too much for its text. */
    private fun searchOrSkip(file: File, limit: Int, checkActive: () -> Unit): FileMatches? = try {
        search(file, limit, checkActive)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        skipped(file, e)
    } catch (e: StackOverflowError) {
        skipped(file, e)
    }

    private fun skipped(file: File, reason: Throwable): FileMatches? {
        DLog.w(TAG, "$file is left out of the search: $reason")
        return null
    }

    private fun search(file: File, limit: Int, checkActive: () -> Unit): FileMatches {
        val content = FileInputStream(file).use { it.readContent(LARGE_FILE_SIZE) }
        if (content == null) return searchLarge(file, limit, checkActive)
        if (isBinaryFormat(content)) return NO_MATCHES
        val text = TextDecoding.decode(content).text
        val lines = text.reader().buffered(text.length.coerceIn(1, DEFAULT_BUFFER_SIZE))
        return searchLines(file, lines, limit, checkActive)
    }

    /** Streams a file that is too big to load on every thread at once. */
    private fun searchLarge(file: File, limit: Int, checkActive: () -> Unit): FileMatches {
        val head = ByteArray(BINARY_HEAD_SIZE)
        FileInputStream(file).use { DataInputStream(it).readFully(head) }
        if (isBinaryFormat(head)) return NO_MATCHES
        return TextDecoding.readLarge(file, head) { searchLines(file, it, limit, checkActive) }
    }

    private fun searchLines(file: File, lines: BufferedReader, limit: Int, checkActive: () -> Unit): FileMatches {
        // One matcher for the whole file: on Android each is a native object.
        val matcher = query.linePattern.matcher("")
        val first = ArrayList<LineMatch>()
        var count = 0
        var lineNumber = 0
        while (true) {
            val line = lines.readLine() ?: break
            lineNumber++
            if (lineNumber % LINES_PER_CHECK == 0) checkActive()
            if (!matcher.reset(line).find()) continue
            count++
            if (first.size < limit) first += LineMatch(file, lineNumber, line, matcher.start(), matcher.end())
        }
        return FileMatches(count, first)
    }

    private companion object {
        const val TAG = "TextSearch"

        /** Bigger files are streamed. */
        const val LARGE_FILE_SIZE = 32 * 1024 * 1024

        /** Lines searched between two looks at the cancellation. */
        const val LINES_PER_CHECK = 4096

        val NO_MATCHES = FileMatches(0, emptyList())
    }
}

/** The whole file, or null if it has more than [maxSize] bytes. */
@Throws(IOException::class)
internal fun FileInputStream.readContent(maxSize: Int): ByteArray? {
    val size = channel.size()
    if (size > maxSize) return null
    return ByteArray(size.toInt()).also { DataInputStream(this).readFully(it) }
}
