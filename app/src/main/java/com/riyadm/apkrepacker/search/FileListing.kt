package com.riyadm.apkrepacker.search

import com.riyadm.apkrepacker.utils.WorkerThreads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Which file names a search covers: those ending in one of the extensions, in any case. */
internal class ExtensionFilter(extensions: Collection<String>) {

    private val suffixes = extensions.map { it.removePrefix(".") }.filter { it.isNotBlank() }.map { ".$it" }

    /** Without extensions nothing is searched; there is no "all files". */
    val matchesNothing: Boolean get() = suffixes.isEmpty()

    fun matches(name: String): Boolean = suffixes.any { name.endsWith(it, ignoreCase = true) }
}

/** Lists the files of a folder tree by extension, reading several folders at a time. */
object FileListing {

    /**
     * The files under [directory] whose names end in one of [extensions], sorted by name: a folder's
     * own files first, then its subfolders one after another. What can't be read is left out, and a
     * [directory] that is missing or a file gives an empty list. Blocks the calling thread.
     */
    fun listFiles(directory: File, extensions: Collection<String>, recursive: Boolean): List<File> =
        runBlocking { listFiles(directory, ExtensionFilter(extensions), recursive) }

    /** The same without blocking; can be cancelled. */
    internal suspend fun listFiles(directory: File, filter: ExtensionFilter, recursive: Boolean): List<File> {
        if (filter.matchesNothing) return emptyList()
        return withContext(Dispatchers.IO.limitedParallelism(WorkerThreads.count())) {
            if (recursive) tree(directory, filter, emptySet()) else entries(directory, filter, false).files
        }
    }

    /** [ancestors] are the canonical paths of the folders [folder] was reached through. */
    private suspend fun tree(folder: File, filter: ExtensionFilter, ancestors: Set<String>): List<File> = coroutineScope {
        val path = canonicalPath(folder)
        // A link back to a folder above would lead around in circles.
        if (path == null || path in ancestors) return@coroutineScope emptyList()
        val entries = entries(folder, filter, true)
        val below = entries.folders.map { async { tree(it, filter, ancestors + path) } }
        entries.files + below.awaitAll().flatten()
    }

    private class Entries(val files: List<File>, val folders: List<File>)

    /**
     * What [folder] itself holds. Asking for a file's status dominates the time on shared storage,
     * so the name is tested first, and an entry of no interest isn't asked for at all.
     */
    private suspend fun entries(folder: File, filter: ExtensionFilter, withFolders: Boolean): Entries {
        val context = currentCoroutineContext()
        val files = ArrayList<File>()
        val folders = ArrayList<File>()
        for (name in folder.list().orEmpty().sortedArray()) {
            context.ensureActive()
            val entry = File(folder, name)
            if (filter.matches(name) && entry.isFile) {
                files += entry
            } else if (withFolders && entry.isDirectory) {
                folders += entry
            }
        }
        return Entries(files, folders)
    }

    private fun canonicalPath(folder: File): String? = try {
        folder.canonicalPath
    } catch (e: IOException) {
        null
    }
}
