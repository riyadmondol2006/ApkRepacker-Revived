package com.riyadm.apkrepacker.search

import com.riyadm.apkrepacker.utils.common.DLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException

class ReplaceReport(
    /** Files with at least one match, now rewritten. */
    val replaced: List<File>,
    /** Files that could not be read, decoded, encoded or written; they are as they were. */
    val failed: List<File>,
)

/**
 * Replaces every match of [query] with [replacement], which may refer to groups if the query is a
 * regex (see [ReplacementTemplate.parse]) and is inserted as typed otherwise. Unlike the search this
 * works on the whole text, so a regex with `\n` or `\s` can reach across lines.
 *
 * @throws IllegalArgumentException for an invalid [replacement]
 */
class TextReplacer(query: TextQuery, replacement: String) {

    private val pattern = query.textPattern
    private val template =
        if (query.regex) ReplacementTemplate.parse(replacement, pattern.matcher("").groupCount()) else ReplacementTemplate.literal(replacement)

    fun replace(text: String): String = replaceMatches(text) ?: text

    /**
     * Rewrites [files] on background threads; both lists of the report are in their order. A file
     * without a match isn't touched. Cancelling stops between files, never within one. Calls run one
     * after the other: two that rewrite the same file at once would lose the changes of one.
     */
    suspend fun replaceIn(files: List<File>): ReplaceReport = oneAtATime.withLock { rewriteAll(files) }

    private suspend fun rewriteAll(files: List<File>): ReplaceReport = withContext(Dispatchers.IO) {
        val paths = files.distinct()
        // Links are resolved up front: they have to stay links, and a file that can be reached by
        // two of the paths must not be rewritten twice, let alone at the same time.
        val targets = arrayOfNulls<File>(paths.size)
        paths.forEachParallel { index, file -> targets[index] = targetOf(file) }
        val distinctTargets = targets.filterNotNull().distinct()
        val results = arrayOfNulls<FileResult>(distinctTargets.size)
        distinctTargets.forEachParallel { index, target -> results[index] = rewriteOrFail(target) }

        val resultOf = distinctTargets.withIndex().associate { (index, target) -> target to results[index] }
        fun pathsWith(result: FileResult) = paths.filterIndexed { index, _ -> resultOf[targets[index]] == result }
        ReplaceReport(replaced = pathsWith(FileResult.REPLACED), failed = pathsWith(FileResult.FAILED))
    }

    private enum class FileResult { REPLACED, NO_MATCH, FAILED }

    private fun targetOf(file: File): File = try {
        file.canonicalFile
    } catch (e: IOException) {
        file
    }

    private fun rewriteOrFail(file: File): FileResult = try {
        rewrite(file)
    } catch (e: Exception) {
        failed(file, e)
    } catch (e: VirtualMachineError) {
        // Out of memory for a huge file, or a stack overflow in the regex: that's this file's problem.
        failed(file, e)
    }

    private fun failed(file: File, reason: Throwable): FileResult {
        DLog.w(TAG, "Nothing replaced in $file: $reason")
        return FileResult.FAILED
    }

    private fun rewrite(file: File): FileResult {
        val content = FileInputStream(file).use { it.readContent(Int.MAX_VALUE) } ?: throw IOException("Too big to load")
        if (isBinaryFormat(content)) throw IOException("Not a text file")
        val decoded = TextDecoding.decode(content)
        val newText = replaceMatches(decoded.text) ?: return FileResult.NO_MATCH
        // Renaming over it would succeed anyway, as that only depends on the folder.
        if (!file.canWrite()) throw IOException("Read-only")
        if (newText != decoded.text) overwrite(file, decoded.encode(newText))
        return FileResult.REPLACED
    }

    /** Writes a new file next to [file] and renames it over it, so [file] is never half written. */
    private fun overwrite(file: File, content: ByteArray) {
        // Hidden, because aapt2 passes over such files, should the app be killed right now.
        val temp = File.createTempFile(".replace", ".tmp", file.parentFile)
        var renamed = false
        try {
            temp.writeBytes(content)
            renamed = temp.renameTo(file)
            if (!renamed) throw IOException("Can't rename $temp")
        } finally {
            if (!renamed) temp.delete()
        }
    }

    /** [text] with all matches replaced, or null if there is none. */
    private fun replaceMatches(text: String): String? {
        val matcher = pattern.matcher(text)
        var result: StringBuilder? = null
        var copied = 0
        while (matcher.find()) {
            if (matcher.start() == matcher.end() && !isPlaceInLine(text, matcher.start())) continue
            val out = result ?: StringBuilder(text.length).also { result = it }
            out.append(text, copied, matcher.start())
            template.appendTo(out, matcher)
            copied = matcher.end()
        }
        return result?.append(text, copied, text.length)?.toString()
    }

    /**
     * Whether an empty match at [index] counts. After the last line break there is no further line
     * for the search either, and nothing may be inserted in the middle of a `\r\n` or of a character
     * that takes two chars.
     */
    private fun isPlaceInLine(text: String, index: Int): Boolean {
        val before = text.getOrNull(index - 1)
        val after = text.getOrNull(index) ?: return before != null && before != '\n' && before != '\r'
        return !(before == '\r' && after == '\n') && !(before?.isHighSurrogate() == true && after.isLowSurrogate())
    }

    private companion object {
        const val TAG = "TextReplacer"

        val oneAtATime = Mutex()
    }
}
