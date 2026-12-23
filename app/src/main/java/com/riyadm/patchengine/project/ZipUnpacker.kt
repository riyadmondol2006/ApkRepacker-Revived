package com.riyadm.patchengine.project

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.describe
import com.riyadm.patchengine.interfaces.IPatchContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Puts the files of a zip from a patch into the project. One bad entry (a name that leads out of
 * the project, a file that can't be written) is reported and the rest goes on.
 */
internal class ZipUnpacker(private val project: ProjectFiles, private val context: IPatchContext) {

    /** Calls [write] with each file entry of [zip], in order, and the place for it; its folder exists. */
    fun unpack(zip: ZipFile, write: (ZipEntry, File) -> Unit) {
        for (entry in zip.entries()) {
            // Windows tools end folder names with a backslash, which isDirectory doesn't know.
            if (entry.isDirectory || entry.name.endsWith("\\")) continue
            val file = project.resolve(entry.name)
            if (file == null) {
                context.error(R.string.general_error, "Skipped unsafe entry name: ${entry.name}")
                continue
            }
            val folder = file.parentFile
            if (folder != null && !folder.isDirectory && !folder.mkdirs()) {
                context.error(R.string.failed_create_dir, project.pathOf(folder))
                continue
            }
            try {
                write(entry, file)
            } catch (e: Exception) {
                context.error(R.string.general_error, e.describe())
            }
        }
    }
}
