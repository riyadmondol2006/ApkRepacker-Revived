package com.riyadm.patchengine.rules

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.android.apksig.ApkVerifier
import com.riyadm.apkrepacker.utils.common.DLog
import com.riyadm.patchengine.ProjectHelper
import com.riyadm.patchengine.utils.PatchZip
import java.io.File

/** Finds what the project's app was originally signed with. */
internal class SigningCertificate(private val helper: ProjectHelper) {

    /** The first of these that there is: the APK's v1 signature file, its v2/v3 certificate, the installed app's. */
    fun find(): ByteArray? {
        val apk = helper.getApkPath()?.let(::File)?.takeIf { it.isFile }
        return apk?.let { attempt { signatureFile(it) } ?: attempt { schemeCertificate(it) } }
            ?: attempt { installedCertificate() }
    }

    /** An APK that can't be read only means that the next place is tried. */
    private fun attempt(source: () -> ByteArray?): ByteArray? = try {
        source()?.takeIf { it.isNotEmpty() }
    } catch (t: Throwable) {
        DLog.w("SigningCertificate", "no certificate: $t")
        null
    }

    private fun signatureFile(apk: File): ByteArray? = PatchZip.openZip(apk.path).use { zip ->
        zip.entries().asSequence().firstOrNull { SIGNATURE_FILE.matches(it.name) }
            ?.let { entry -> zip.getInputStream(entry).use { it.readBytes() } }
    }

    private fun schemeCertificate(apk: File): ByteArray? {
        // For Android 7 and up: a newer minimum would skip the v2 signature when there is a v3 one,
        // and after a key rotation only v2 still has the original key.
        val result = ApkVerifier.Builder(apk).setMinCheckedPlatformVersion(Build.VERSION_CODES.N).build().verify()
        val certificate = result.v2SchemeSigners.firstOrNull()?.certificate
            ?: result.v3SchemeSigners.firstOrNull()?.certificate
            ?: result.signerCertificates.firstOrNull()
        return certificate?.encoded
    }

    private fun installedCertificate(): ByteArray? {
        val context: Context = helper.mContext ?: return null
        val packageName = helper.mApkPackage ?: return null
        val packages = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = packages.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
                ?: return null
            // The history starts with the oldest key.
            val signatures = if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
            return signatures?.firstOrNull()?.toByteArray()
        }
        @Suppress("DEPRECATION")
        return packages.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.toByteArray()
    }

    private companion object {
        val SIGNATURE_FILE = Regex("META-INF/[^/]+\\.(?:RSA|DSA|EC)", RegexOption.IGNORE_CASE)
    }
}
