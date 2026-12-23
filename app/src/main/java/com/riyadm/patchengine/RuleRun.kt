package com.riyadm.patchengine

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.interfaces.IPatchContext
import com.riyadm.patchengine.project.ProjectFiles
import com.riyadm.patchengine.search.Template
import com.riyadm.patchengine.utils.PatchZip
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** What a running rule works with: the project, the patch zip and the log. */
internal class RuleRun(val helper: ProjectHelper, val patchZip: ZipFile, val context: IPatchContext) {

    val project: ProjectFiles by lazy {
        // An empty path would be the current folder, which is "/" on Android.
        val path = helper.mProject?.takeIf { it.isNotEmpty() } ?: throw RuleProblem.other("No project folder")
        ProjectFiles(File(path))
    }

    /** [text] with every known `${NAME}` replaced by its value. */
    fun expand(text: String): String = Template.parse(text, groupCount = 0, context::getVariableValue).toString()

    /**
     * The file [name] of the patch. Compared by hand, since ZipFile.getEntry("a") also finds a
     * folder "a/" (and old Android versions then don't even tell that it is one).
     */
    fun patchEntry(name: String): ZipEntry =
        patchZip.entries().asSequence().firstOrNull { it.name == name && !it.isDirectory }
            ?: throw RuleProblem(R.string.patch_error_no_entry, name)

    /** Opens [entry] of the patch, itself a zip, for [action]. ZipFile needs a real file, so it is copied for that time. */
    fun <T> withNestedZip(entry: ZipEntry, action: (ZipFile) -> T): T {
        val copy = File.createTempFile("nested", ".zip", helper.tempFolder())
        try {
            val zip = try {
                extract(entry, copy)
                PatchZip.openZip(copy.path)
            } catch (e: IOException) {
                throw RuleProblem.other(e.describe())
            }
            return zip.use(action)
        } finally {
            copy.delete()
        }
    }

    /** Writes [entry] of the patch to [file]. */
    fun extract(entry: ZipEntry, file: File) = patchZip.copyEntry(entry, file)
}

/** Streams [entry] to [file], which is overwritten. */
internal fun ZipFile.copyEntry(entry: ZipEntry, file: File) {
    getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it) } }
}
