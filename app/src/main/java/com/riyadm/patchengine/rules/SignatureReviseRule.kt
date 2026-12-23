package com.riyadm.patchengine.rules

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.unsafeTargetText
import com.riyadm.patchengine.utils.HexUtil
import com.riyadm.patchengine.utils.replaceContent
import java.io.File
import java.io.IOException

/**
 * `[SIGNATURE_REVISE]`: writes the app's package name and original certificate into smali files that
 * answer signature checks with them.
 */
internal class SignatureReviseRule(
    startLine: Int,
    name: String?,
    private val targets: List<String>,
) : PatchRule(startLine, name) {

    override fun isSmaliNeeded(): Boolean = true

    override fun run(run: RuleRun): String? {
        if (targets.isEmpty()) throw RuleProblem(R.string.patch_error_no_target_file)
        val files = targets.map(run::expand).mapNotNull { path -> readable(run, path)?.let { path to it } }
        // Looked for only when it's needed: it can mean verifying the whole APK. And before any file is changed.
        val certificate = if (files.any { (_, file) -> CERTIFICATE in file.readText() }) certificateHex(run) else ""
        for ((path, file) in files) {
            val text = file.readText()
            val filled = text.replace(PACKAGE, run.helper.mApkPackage.orEmpty()).replace(CERTIFICATE, certificate)
            if (filled == text) continue
            try {
                file.replaceContent(filled.encodeToByteArray())
            } catch (_: IOException) {
                run.context.error(R.string.patch_error_write_to, path)
            }
        }
        return null
    }

    /** The file of a target, or null when it can't be read, which is reported. */
    private fun readable(run: RuleRun, path: String): File? {
        val file = run.project.resolve(path)
        if (file == null) {
            run.context.error(R.string.general_error, unsafeTargetText(path))
            return null
        }
        return try {
            file.inputStream().use { it.read() }
            file
        } catch (_: IOException) {
            run.context.error(R.string.patch_error_read_from, path)
            null
        }
    }

    private fun certificateHex(run: RuleRun): String = HexUtil.bytesToHexString(SigningCertificate(run.helper).find())
        ?: throw RuleProblem.other("No signing certificate found in the APK or in the installed app")

    private companion object {
        const val PACKAGE = "%PACKAGE_NAME%"
        const val CERTIFICATE = "%RSA_DATA%"
    }
}
