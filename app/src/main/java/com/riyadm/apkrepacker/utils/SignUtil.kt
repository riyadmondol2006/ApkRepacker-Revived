package com.riyadm.apkrepacker.utils

import android.content.Context
import android.util.Log
import com.android.apksig.ApkSigner
import com.android.apksig.KeyConfig
import com.android.apksig.apk.ApkUtils
import com.android.apksig.util.DataSources
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.apktool.ApktoolEngine
import com.riyadm.apkrepacker.apktool.ApktoolLogListener
import com.riyadm.apkrepacker.signing.AndroidSigningEnvironment
import com.riyadm.apkrepacker.signing.BackgroundKeyReceiver
import com.riyadm.apkrepacker.signing.KeyDialogs
import com.riyadm.apkrepacker.signing.KeyReceiver
import com.riyadm.apkrepacker.signing.KeySettings
import com.riyadm.apkrepacker.signing.RealignedApk
import com.riyadm.apkrepacker.signing.SchemeSwitches
import com.riyadm.apkrepacker.signing.SigningEnvironment
import com.riyadm.apkrepacker.signing.SigningKey
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.logging.Level

/**
 * Signs APKs with one key: the test key that comes with the app, or the user's own.
 * Get one from [loadKey] or [loadTestKey].
 */
class SignUtil internal constructor(
    private val key: SigningKey,
    private val environment: SigningEnvironment,
    /** The user's key file, if it is gone and [key] is the test key in its place. */
    private val missingKeyPath: String? = null,
) {
    /** These replace the switches in the settings unless they are null. */
    var v1SigningEnabled: Boolean? = null
    var v2SigningEnabled: Boolean? = null
    var v3SigningEnabled: Boolean? = null
    var v4SigningEnabled: Boolean? = null

    /**
     * Signs [input] into [out], replacing it. Blocks, so call it on a worker thread.
     *
     * @param minSdk what to assume if the manifest of [input] can't be read.
     * @return false if signing failed; the reason is in the log and [out] doesn't exist then.
     * @throws IOException if [out] can't be replaced or is [input] itself.
     */
    fun sign(input: File, out: File, minSdk: Int, logger: ApktoolLogListener? = null): Boolean {
        val log = SigningLog(logger)
        missingKeyPath?.let { log.warn(environment.text(R.string.signature_file_missing, it)) }
        val signature = v4SignatureFile(out)
        removeOldOutput(input, out, signature)

        val schemes = schemesFor(input, minSdk)
        schemes.notes.forEach { log.warn(it) }
        log.info("Signing with ${schemes.describe()} (minSdk ${schemes.minSdk}, targetSdk ${schemes.targetSdk ?: "unknown"})")
        log.info("Signing ${input.path}")
        var failure = trySigning(input, out, signature, schemes)
        if (schemes.v4) {
            if (failure == null) {
                log.info("Wrote the v4 signature ${signature.path}")
            } else {
                // A file of its own that only makes installing with adb faster: the APK is fine without it.
                val reason = ApktoolEngine.describe(failure)
                failure = trySigning(input, out, signature, schemes.copy(v4 = false))
                if (failure == null) log.warn("No v4 signature: $reason")
            }
        }
        if (failure != null) {
            log.warn("Signing failed: ${ApktoolEngine.describe(failure)}", failure)
            return false
        }
        log.info(environment.text(R.string.sign_done))
        return true
    }

    /** Null if it worked. Otherwise neither [out] nor [signature] is left. */
    private fun trySigning(input: File, out: File, signature: File, schemes: Schemes): Exception? = try {
        runApkSigner(input, out, signature, schemes)
        null
    } catch (e: Exception) {
        delete(out, signature)
        e
    } catch (e: Error) {
        delete(out, signature)
        throw e
    }

    /** The schemes [sign] uses for [apk]: the wanted ones, plus those the APK can't be installed without. */
    fun schemesFor(apk: File, fallbackMinSdk: Int): Schemes {
        val switches = environment.schemeSwitches()
        val wanted = SchemeSwitches(
            v1 = v1SigningEnabled ?: switches.v1,
            v2 = v2SigningEnabled ?: switches.v2,
            v3 = v3SigningEnabled ?: switches.v3,
            v4 = v4SigningEnabled ?: switches.v4,
        )
        val manifest = orNull {
            RandomAccessFile(apk, "r").use { ApkUtils.getAndroidManifest(DataSources.asDataSource(it)) }
        } ?: return Schemes.choose(wanted, fallbackMinSdk, null)
        return schemesFor(manifest, wanted, fallbackMinSdk)
    }

    private fun schemesFor(manifest: ByteBuffer, wanted: SchemeSwitches, fallbackMinSdk: Int): Schemes {
        val minSdk = orNull { ApkUtils.getMinSdkVersionFromBinaryAndroidManifest(manifest.duplicate()) }
        // Of a damaged manifest apksig says that it targets SDK 1.
        val targetSdk = orNull { ApkUtils.getTargetSdkVersionFromBinaryAndroidManifest(manifest.duplicate()) }
            .takeUnless { it == 1 && minSdk == null }
        return Schemes.choose(wanted, minSdk ?: fallbackMinSdk, targetSdk)
    }

    private fun <T> orNull(read: () -> T): T? = try {
        read()
    } catch (e: Exception) {
        Log.i(TAG, "Can't read the SDK versions of the APK: $e")
        null
    }

    private fun removeOldOutput(input: File, out: File, signature: File) {
        // All checks first: nothing may be gone when this throws because of the input.
        if (isSameFile(input, out) || isSameFile(input, signature)) {
            throw IOException("Can't sign ${input.path} onto itself")
        }
        for (file in listOf(out, signature)) {
            if (file.exists() && !file.delete()) throw IOException("Can't replace ${file.path}")
        }
    }

    /** Also true for two spellings of one file: shared storage ignores upper and lower case. */
    private fun isSameFile(a: File, b: File): Boolean =
        a.canonicalFile == b.canonicalFile ||
            (a.exists() && b.exists() && runCatching { Files.isSameFile(a.toPath(), b.toPath()) }.getOrDefault(false))

    private fun runApkSigner(input: File, out: File, signature: File, schemes: Schemes) {
        val signer = ApkSigner.SignerConfig.Builder(
            SIGNER_NAME, KeyConfig.Jca(key.privateKey), listOf(key.certificate),
        ).build()
        RandomAccessFile(input, "r").use { file ->
            ApkSigner.Builder(listOf(signer))
                .setInputApk(RealignedApk.of(DataSources.asDataSource(file), LIBRARY_ALIGNMENT))
                .setOutputApk(out)
                .setMinSdkVersion(schemes.minSdk)
                // All four, because apksig has defaults of its own.
                .setV1SigningEnabled(schemes.v1)
                .setV2SigningEnabled(schemes.v2)
                .setV3SigningEnabled(schemes.v3)
                .setV4SigningEnabled(schemes.v4)
                .apply { if (schemes.v4) setV4SignatureOutputFile(signature) }
                // Otherwise a v4 signature that can't be written goes unnoticed.
                .setV4ErrorReportingEnabled(schemes.v4)
                .setLibraryPageAlignmentBytes(LIBRARY_ALIGNMENT)
                .setCreatedBy(CREATED_BY)
                .build()
                .sign()
        }
    }

    private fun delete(vararg files: File) = files.forEach { it.delete() }

    /** Every line goes to logcat and to the job's own log. */
    private class SigningLog(private val listener: ApktoolLogListener?) {
        fun info(message: String) {
            Log.i(TAG, message)
            listener?.onLog(Level.INFO, message)
        }

        fun warn(message: String, cause: Throwable? = null) {
            Log.w(TAG, message, cause)
            listener?.onLog(Level.WARNING, message)
        }
    }

    /** The signature schemes for one APK, and why they differ from the wanted ones ([notes]). */
    data class Schemes(
        val v1: Boolean,
        val v2: Boolean,
        val v3: Boolean,
        val v4: Boolean,
        val minSdk: Int,
        /** Null if the manifest can't be read. */
        val targetSdk: Int?,
        val notes: List<String>,
    ) {
        /** The active schemes, such as `v1 + v2 + v3`. */
        fun describe(): String =
            listOf("v1" to v1, "v2" to v2, "v3" to v3, "v4" to v4).filter { it.second }.joinToString(" + ") { it.first }

        internal companion object {
            /** The first Android version that knows the v2 scheme. */
            private const val V2_SDK = 24

            /** The first Android version that knows the v3 scheme. */
            private const val V3_SDK = 28

            /** Android 11 and newer refuse an APK for this target or a later one if it only has a v1 signature. */
            private const val V2_REQUIRED_TARGET_SDK = 30

            /** [wanted], completed so that the APK can be installed. */
            fun choose(wanted: SchemeSwitches, minSdk: Int, targetSdk: Int?): Schemes {
                var v1 = wanted.v1
                var v2 = wanted.v2
                val v3 = wanted.v3
                val v4 = wanted.v4
                val notes = ArrayList<String>()
                if (!v1 && !v2 && !v3) {
                    v1 = true
                    v2 = true
                    notes += "The v1, v2 and v3 signatures are all off: v1 and v2 are used, so that the APK can be installed (minSdk $minSdk)."
                }
                if (targetSdk != null && targetSdk >= V2_REQUIRED_TARGET_SDK && !v2 && !v3) {
                    v2 = true
                    notes += "The app targets SDK $targetSdk: v2 is turned on, because Android 11 (API $V2_REQUIRED_TARGET_SDK) " +
                        "and newer refuse such an APK with a v1 signature only."
                }
                if (v4 && !v2 && !v3) {
                    v2 = true
                    notes += "The v4 signature needs v2 or v3: v2 is turned on (minSdk $minSdk)."
                }
                if (!v1 && minSdk < (if (v2) V2_SDK else V3_SDK)) {
                    val oldest = if (v2) "7.0 (API $V2_SDK)" else "9 (API $V3_SDK)"
                    notes += "The v1 signature is off: the APK won't install on Android older than $oldest, although its minSdk is $minSdk."
                }
                return Schemes(v1, v2, v3, v4, minSdk, targetSdk, notes)
            }
        }
    }

    fun interface LoadKeyCallback {
        fun call(signTool: SignUtil?)
    }

    fun interface LoadKeyFailure {
        fun call(message: String)
    }

    companion object {
        private const val TAG = "SignUtil"

        /** Names the files of the v1 signature: `META-INF/CERT.SF`. */
        private const val SIGNER_NAME = "CERT"
        private const val CREATED_BY = "Apk Repacker Revived"

        /** Uncompressed native libraries start at multiples of 16 KB: some devices have memory pages of that size. */
        private const val LIBRARY_ALIGNMENT = 16 * 1024

        /** Where the v4 signature of [apk] is, the place `adb install --incremental` looks for it. */
        fun v4SignatureFile(apk: File): File = File(apk.path + ".idsig")

        /** A signer with the test key; throws if that can't be read. */
        fun loadTestKey(context: Context): SignUtil {
            val environment = AndroidSigningEnvironment(context)
            return SignUtil(environment.testKey(), environment)
        }

        /**
         * For the screens: loads the key chosen in the settings and asks for its password if need be.
         * Call it on the main thread. [callback] runs there too, at once or after a dialog, but not
         * at all if the user cancels or the key can't be loaded (the user is told).
         */
        fun loadKey(context: Context, callback: LoadKeyCallback) = loadKey(context, callback, null, null)

        /**
         * For background jobs: loads the key chosen in the settings without any dialog, on any thread.
         * Before it returns, it has called either [callback] or [onFailure], once. [onWarning] hears
         * of it when the test key replaces a missing key of the user.
         *
         * Without [onFailure] this is the version for the screens.
         */
        fun loadKey(context: Context, callback: LoadKeyCallback, onFailure: LoadKeyFailure?, onWarning: LoadKeyFailure?) {
            val environment = AndroidSigningEnvironment(context)
            val receiver = if (onFailure != null) {
                BackgroundKeyReceiver(environment, callback, onFailure, onWarning)
            } else {
                KeyDialogs(context, environment, callback)
            }
            loadKey(environment, receiver)
        }

        internal fun loadKey(environment: SigningEnvironment, receiver: KeyReceiver) {
            val custom = environment.customKey()
            if (custom != null) {
                loadCustomKey(environment, custom, receiver)
            } else {
                testKeyOrReport(environment, receiver)?.let { receiver.onLoaded(SignUtil(it, environment)) }
            }
        }

        // The receiver is called outside of any try block: what it throws is its caller's business
        // and must not look like a problem with the key.
        internal fun loadCustomKey(environment: SigningEnvironment, key: KeySettings, receiver: KeyReceiver) {
            when (val result = key.load()) {
                is KeySettings.Result.Loaded -> receiver.onLoaded(SignUtil(result.key, environment))
                is KeySettings.Result.PasswordNeeded -> receiver.onPasswordNeeded(key)
                is KeySettings.Result.FileMissing -> testKeyOrReport(environment, receiver)?.let {
                    receiver.onFileMissing(result.path, SignUtil(it, environment, result.path))
                }
                is KeySettings.Result.Unusable -> {
                    Log.w(TAG, "Can't load the signing key ${key.keyPath}", result.cause)
                    receiver.onFailed(key.keyPath)
                }
            }
        }

        private fun testKeyOrReport(environment: SigningEnvironment, receiver: KeyReceiver): SigningKey? {
            val key = try {
                environment.testKey()
            } catch (e: Exception) {
                Log.w(TAG, "Can't load the test key", e)
                null
            }
            if (key == null) receiver.onFailed(SigningEnvironment.TEST_KEY)
            return key
        }
    }
}
