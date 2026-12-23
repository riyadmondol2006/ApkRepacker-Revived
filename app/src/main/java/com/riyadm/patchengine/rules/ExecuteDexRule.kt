package com.riyadm.patchengine.rules

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.describe
import dalvik.system.DexClassLoader
import java.io.File
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.util.zip.ZipEntry

/** `[EXECUTE_DEX]`: runs a method of a dex file in the patch, with all the rights of the app. */
internal class ExecuteDexRule(
    startLine: Int,
    name: String?,
    private val script: String?,
    private val mainClass: String?,
    private val entrance: String?,
    private val param: String?,
    private val smaliNeeded: Boolean,
    private val interfaceVersion: Int,
) : PatchRule(startLine, name) {

    override fun isSmaliNeeded(): Boolean = smaliNeeded

    override fun run(run: RuleRun): String? {
        if (script == null) throw RuleProblem(R.string.patch_error_no_script_name)
        if (mainClass == null) throw RuleProblem(R.string.patch_error_no_main_class)
        if (entrance == null) throw RuleProblem(R.string.patch_error_no_entrance_func)
        if (interfaceVersion != INTERFACE_VERSION) {
            throw RuleProblem.other("Unsupported interface version: $interfaceVersion")
        }
        val dex = extract(run, run.patchEntry(script))
        run.context.info("Executing dex..", true)
        try {
            execute(run, dex, mainClass, entrance)
        } catch (e: InvocationTargetException) {
            throw RuleProblem.other((e.cause ?: e).stackTraceToString())
        } catch (t: Throwable) {
            throw RuleProblem.other(t.stackTraceToString())
        }
        return null
    }

    /** Copies the script out of the patch. Its name there is not used: it could be any path. */
    private fun extract(run: RuleRun, entry: ZipEntry): File {
        val dex = File(run.helper.tempFolder(), "patch_script.dex")
        try {
            // A copy from an earlier run is read-only: it can be deleted, but not overwritten.
            dex.delete()
            run.extract(entry, dex)
        } catch (e: IOException) {
            throw RuleProblem.other("Cannot extract $script: ${e.describe()}")
        }
        // Android 14 refuses to load code from a file that can be written to.
        dex.setReadOnly()
        return dex
    }

    private fun execute(run: RuleRun, dex: File, mainClass: String, entrance: String) {
        val parent = run.helper.mContext?.classLoader ?: javaClass.classLoader
        val loader = DexClassLoader(dex.path, dex.parent, null, parent)
        val type = loader.loadClass(mainClass)
        val text = String::class.java
        type.getMethod(entrance, text, text, text, text).invoke(
            type.getConstructor().newInstance(),
            run.helper.getApkPath(),
            run.patchZip.name,
            run.helper.getProjectPath(),
            param?.let(run::expand),
        )
    }

    companion object {
        /** The only version there is: `entrance(apkPath, patchZipPath, projectPath, param)`. */
        const val INTERFACE_VERSION = 1
    }
}
