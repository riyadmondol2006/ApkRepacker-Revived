package com.riyadm.patchengine.project

import com.riyadm.apkrepacker.utils.SafeZip
import com.riyadm.patchengine.NativeScan
import com.riyadm.patchengine.search.LinesPattern
import com.riyadm.patchengine.search.RegexPattern
import com.riyadm.patchengine.search.Target
import com.riyadm.patchengine.search.TextPattern
import com.riyadm.patchengine.search.Wildcard
import com.riyadm.patchengine.utils.mapOnWorkers
import java.io.File
import java.io.IOException

/**
 * The files of the project folder, named by their path relative to it. Paths from a patch are
 * untrusted: they reach a file only through [resolve], which keeps them inside the project.
 */
internal class ProjectFiles(folder: File) {

    val root: File = folder.canonicalFile

    /** The file a path from a patch means, or null when it is outside the project or the project itself. */
    fun resolve(path: String): File? = SafeZip.resolve(root, path)

    /** Like [resolve], but for a path that names a link, the link itself instead of the file it leads to. */
    fun resolveEntry(path: String): File? {
        val file = resolve(path) ?: return null
        val named = File(root, path.replace('\\', '/'))
        if (named.name == "." || named.name == "..") return file
        val entry = File(named.parentFile!!.canonicalFile, named.name)
        return if (isLink(entry)) entry else file
    }

    /** The path of a [resolve]d file. */
    fun pathOf(file: File): String = file.path.removePrefix(root.path + File.separator)

    fun filesOf(target: Target): TargetFiles = when (target) {
        is Target.ExactPath -> TargetFiles(this, listOf(target.path), isWildcard = false)
        is Target.Classes -> TargetFiles(this, classFiles(target.names), isWildcard = false)
        is Target.Matching -> TargetFiles(this, find(target.wildcard), isWildcard = true)
        is Target.Unknown -> TargetFiles(this, emptyList(), isWildcard = false)
    }

    /** The smali files of [classes]: the first dex that has the class wins, as at run time. */
    private fun classFiles(classes: List<String>): List<String> {
        if (classes.isEmpty()) return emptyList()
        val folders = root.list().orEmpty().filter(SmaliFolders::isOne).sortedWith(SmaliFolders.ORDER)
        return classes.map { name ->
            val file = name.replace('.', '/') + ".smali"
            (folders.firstOrNull { File(root, "$it/$file").isFile } ?: "smali") + "/" + file
        }.distinct()
    }

    /**
     * Every file whose path matches [wildcard]: those with fewer folders in their path first, then
     * folder by folder. The folders of one level are listed on several threads.
     */
    private fun find(wildcard: Wildcard): List<String> {
        val found = ArrayList<String>()
        var level = listOf("")
        while (level.isNotEmpty()) {
            val listings = level.mapOnWorkers { list(it, wildcard) }
            listings.forEach { found += it.files }
            level = listings.flatMap { it.folders }
        }
        return found
    }

    /** What is directly in a folder: paths, those of folders ending with `/`. */
    private class Listing(val files: List<String>, val folders: List<String>)

    private fun list(folder: String, wildcard: Wildcard): Listing {
        val directory = File(root, folder)
        val names = if (isLink(directory)) null else directory.list()
        val (folders, files) = names.orEmpty().partition { File(directory, it).isDirectory }
        return Listing(
            files.map { folder + it }.filter(wildcard::matches).sorted(),
            folders.sortedWith(if (folder.isEmpty()) SmaliFolders.ORDER else naturalOrder())
                .map { "$folder$it/" }.filter(wildcard::canMatchBelow),
        )
    }

    companion object {

        /**
         * Whether [file], whose parent folder is given by its canonical path, is a link. Links are
         * not followed: they can lead out of the project, or round in a circle.
         */
        fun isLink(file: File): Boolean = try {
            file.canonicalPath != file.path
        } catch (_: IOException) {
            true
        }
    }
}

/** The files of a target, in the order they are searched and logged. */
internal class TargetFiles(
    private val project: ProjectFiles,
    val paths: List<String>,
    /** For an exact path or a class a missing match is an error, for a wildcard it's normal. */
    val isWildcard: Boolean,
) {
    /** The file of one of the [paths], or null when it is outside the project. */
    fun locate(path: String): File? {
        if (!isWildcard) return project.resolve(path)
        // Not resolve(): a file name on disk may hold a backslash.
        return File(project.root, path).takeUnless(ProjectFiles::isLink)
    }

    fun read(file: File): String = file.readBytes().toString(Charsets.UTF_8)

    /**
     * Those of [among] that can hold a match of one of [patterns]. Only wildcards are filtered:
     * other targets report each file without a match.
     */
    fun candidates(patterns: List<TextPattern>, among: List<String> = paths): List<String> {
        if (!isWildcard) return among
        val possible = NativeScan.candidates(
            project.root.path,
            among,
            regexes = patterns.filterIsInstance<RegexPattern>().map { it.source },
            lineSets = patterns.filterIsInstance<LinesPattern>().map { it.lines },
        ) ?: return among
        return among.filterIndexed { index, _ -> possible[index] }
    }

    /** The [candidates], found piece by piece: a match near the start doesn't cost a scan of the whole project. */
    fun inOrder(pattern: TextPattern): Sequence<String> =
        paths.asSequence().chunked(NativeScan.CHUNK).flatMap { candidates(listOf(pattern), it) }
}
