package com.riyadm.patchengine.rules

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.copyEntry
import com.riyadm.patchengine.describe
import com.riyadm.patchengine.project.ProjectFiles
import com.riyadm.patchengine.project.SmaliFolders
import com.riyadm.patchengine.project.ZipUnpacker
import com.riyadm.patchengine.unsafeTargetText
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry

/** `[ADD_FILES]`: copies a file of the patch to [target], or unpacks it into the project folder, whatever [target] says. */
internal class AddFilesRule(
    startLine: Int,
    name: String?,
    private val source: String?,
    private val target: String?,
    private val extract: Boolean,
) : PatchRule(startLine, name) {

    override fun isSmaliNeeded(): Boolean = target != null && SmaliFolders.contain(target)

    override fun run(run: RuleRun): String? {
        if (source == null) throw RuleProblem(R.string.patch_error_no_source_file)
        if (target == null || (target.isEmpty() && !extract)) throw RuleProblem(R.string.patch_error_no_target_file)
        run.context.info("Start Adding new files/folder", false)
        val entry = run.patchEntry(run.expand(source))
        val destination = when {
            extract -> run.project.root
            else -> run.project.resolve(run.expand(target)) ?: throw RuleProblem.unsafeTarget(target)
        }
        run.context.info("Copying files from ${run.patchZip.name} to ${destination.path}", false)
        try {
            if (extract) unpack(run, entry) else copy(run, entry, destination)
        } catch (problem: RuleProblem) {
            problem.report(run.context)
        } catch (e: IOException) {
            run.context.error(R.string.general_error, e.describe())
        }
        run.context.info("Finish Adding new files/folder", false)
        return null
    }

    private fun copy(run: RuleRun, entry: ZipEntry, file: File) {
        // If this fails, so does opening the file, with a better message.
        file.parentFile?.mkdirs()
        run.extract(entry, file)
    }

    private fun unpack(run: RuleRun, entry: ZipEntry) = run.withNestedZip(entry) { zip ->
        ZipUnpacker(run.project, run.context).unpack(zip) { file, place -> zip.copyEntry(file, place) }
    }
}

/** `[REMOVE_FILES]`: deletes files, and folders with everything in them. A path that isn't there is fine. */
internal class RemoveFilesRule(
    startLine: Int,
    name: String?,
    private val targets: List<String>,
) : PatchRule(startLine, name) {

    override fun isSmaliNeeded(): Boolean = targets.any(SmaliFolders::contain)

    override fun run(run: RuleRun): String? {
        if (targets.isEmpty()) throw RuleProblem(R.string.patch_error_no_target_file)
        for (target in targets) {
            val path = run.expand(target)
            val file = run.project.resolveEntry(path)
            if (file == null) {
                run.context.error(R.string.general_error, unsafeTargetText(target))
                continue
            }
            delete(file)
            if (file.exists()) run.context.error(R.string.patch_error_write_to, path)
        }
        return null
    }

    private fun delete(file: File) {
        // Works for files, empty folders and links. What a link points to is never entered.
        if (file.delete() || ProjectFiles.isLink(file)) return
        file.listFiles()?.forEach(::delete)
        file.delete()
    }
}
