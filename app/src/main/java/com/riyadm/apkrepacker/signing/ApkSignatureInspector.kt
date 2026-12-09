package com.riyadm.apkrepacker.signing

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.android.apksig.ApkVerifier
import java.io.File
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.DSAPublicKey
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.util.Date

/**
 * What an APK is signed with: which signature schemes verify, the signer certificates, and whether
 * its signer matches the copy of the app installed on this device (so it installs as an update).
 */
object ApkSignatureInspector {

    data class Report(
        val verified: Boolean,
        val schemes: List<String>,
        val signers: List<Signer>,
        val errors: List<String>,
        val warnings: List<String>,
        val packageName: String?,
        val versionName: String?,
        val installed: Installed,
    )

    data class Signer(
        val subject: String,
        val issuer: String,
        val serialNumber: String,
        val notBefore: Date,
        val notAfter: Date,
        val publicKey: String,
        val signatureAlgorithm: String,
        val sha256: String,
        val sha1: String,
    )

    enum class Installed { NOT_INSTALLED, SAME_SIGNER, DIFFERENT_SIGNER, UNKNOWN }

    /** Reads and verifies the whole APK: call off the main thread. */
    @JvmStatic
    fun inspect(context: Context, apk: File): Report {
        val builder = ApkVerifier.Builder(apk)
        // A v4 signature lives next to the APK (written by the app when v4 signing is on).
        File(apk.path + ".idsig").takeIf { it.isFile }?.let(builder::setV4SignatureFile)
        val result = builder.build().verify()

        val schemes = buildList {
            if (result.isVerifiedUsingV1Scheme) add("v1 (JAR)")
            if (result.isVerifiedUsingV2Scheme) add("v2")
            if (result.isVerifiedUsingV3Scheme) add("v3")
            if (result.isVerifiedUsingV31Scheme) add("v3.1")
            if (result.isVerifiedUsingV4Scheme) add("v4")
        }
        val certificates = result.signerCertificates.orEmpty()
        val archive = runCatching { context.packageManager.getPackageArchiveInfo(apk.path, 0) }.getOrNull()
        return Report(
            verified = result.isVerified,
            schemes = schemes,
            signers = certificates.map(::describe),
            errors = result.allErrors.orEmpty().map { it.toString() }.distinct(),
            warnings = result.warnings.orEmpty().map { it.toString() }.distinct(),
            packageName = archive?.packageName,
            versionName = archive?.versionName,
            installed = archive?.packageName?.let { compareWithInstalled(context, it, certificates) } ?: Installed.UNKNOWN,
        )
    }

    private fun describe(certificate: X509Certificate): Signer {
        val key = certificate.publicKey
        val keyDescription = when (key) {
            is RSAPublicKey -> "RSA ${key.modulus.bitLength()} bits"
            is ECPublicKey -> "EC ${key.params.order.bitLength()} bits"
            is DSAPublicKey -> "DSA ${key.params.p.bitLength()} bits"
            else -> key.algorithm
        }
        return Signer(
            subject = certificate.subjectX500Principal.name,
            issuer = certificate.issuerX500Principal.name,
            serialNumber = certificate.serialNumber.toString(16),
            notBefore = certificate.notBefore,
            notAfter = certificate.notAfter,
            publicKey = keyDescription,
            signatureAlgorithm = certificate.sigAlgName,
            sha256 = fingerprint("SHA-256", certificate.encoded),
            sha1 = fingerprint("SHA-1", certificate.encoded),
        )
    }

    /**
     * Same signer when one of the APK's certificates is one the installed app is (or was, with key
     * rotation) signed with: Android then accepts the APK as an update.
     */
    private fun compareWithInstalled(context: Context, packageName: String, certificates: List<X509Certificate>): Installed {
        val installed = installedSigners(context.packageManager, packageName) ?: return Installed.NOT_INSTALLED
        if (installed.isEmpty() || certificates.isEmpty()) return Installed.UNKNOWN
        val ours = certificates.map { fingerprint("SHA-256", it.encoded) }.toSet()
        return if (installed.any { it in ours }) Installed.SAME_SIGNER else Installed.DIFFERENT_SIGNER
    }

    /** SHA-256 fingerprints of the installed app's signing certificates, or null when it isn't installed. */
    @Suppress("DEPRECATION")
    private fun installedSigners(packageManager: PackageManager, packageName: String): Set<String>? {
        val info: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { fingerprint("SHA-256", it.toByteArray()) }.toSet()
    }

    private fun fingerprint(algorithm: String, bytes: ByteArray): String =
        MessageDigest.getInstance(algorithm).digest(bytes).joinToString(":") { "%02X".format(it) }
}
