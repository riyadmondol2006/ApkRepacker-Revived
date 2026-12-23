package com.riyadm.apkrepacker.signing

import android.content.pm.PackageManager
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.apksig.ApkVerifier
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.apktool.ApktoolLogListener
import com.riyadm.apkrepacker.ui.keydialog.KeyGenerator
import com.riyadm.apkrepacker.ui.keydialog.KeyParams
import com.riyadm.apkrepacker.ui.preferences.PreferenceHelper
import com.riyadm.apkrepacker.ui.preferences.PreferenceKeys
import com.riyadm.apkrepacker.utils.InstalledApk
import com.riyadm.apkrepacker.utils.JksSupport
import com.riyadm.apkrepacker.utils.SignUtil
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.cert.X509Certificate
import java.util.logging.Level

/**
 * Loading the key of the settings and signing a whole app with it, on Android's own crypto providers.
 * The signing settings of the installed app are put back afterwards.
 */
@RunWith(AndroidJUnit4::class)
class SignUtilDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = PreferenceManager.getDefaultSharedPreferences(context)
    private val helper = PreferenceHelper.getInstance(context)
    private val dir = File(context.cacheDir, "signtest")
    private val saved = HashMap<String, Any?>()

    @Before
    fun setUp() {
        JksSupport.install()
        dir.deleteRecursively()
        dir.mkdirs()
        KEYS.associateWithTo(saved) { preferences.all[it] }
        // Written to the preferences, but PreferenceHelper has them only after its listener ran.
        preferences.edit(commit = true) { SCHEME_KEYS.forEach(::remove) }
        setCustomKey(false)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
        preferences.edit(commit = true) {
            for ((key, value) in saved) {
                when (value) {
                    null -> remove(key)
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    else -> putString(key, value.toString())
                }
            }
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    private fun setCustomKey(on: Boolean) {
        preferences.edit(commit = true) { putBoolean(PreferenceKeys.KEY_USE_CUSTOM_SIGN, on) }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertEquals(on, helper.isCustomSign)
    }

    private val testCertificate: X509Certificate
        get() = AndroidSigningEnvironment(context).testKey().certificate

    private fun sign(signer: SignUtil, log: ApktoolLogListener? = null): File {
        val out = File(dir, "signed.apk")
        assertTrue(signer.sign(InstalledApk.baseApk(context, context.packageName), out, 14, log))
        return out
    }

    private fun certificateOf(apk: File): X509Certificate {
        val result = ApkVerifier.Builder(apk).build().verify()
        assertTrue(result.allErrors.toString(), result.isVerified)
        return result.signerCertificates.single()
    }

    private class Outcome {
        val signers = ArrayList<SignUtil>()
        val failures = ArrayList<String>()
        val warnings = ArrayList<String>()
    }

    private fun load() = Outcome().also { outcome ->
        SignUtil.loadKey(context, { outcome.signers += it!! }, { outcome.failures += it }, { outcome.warnings += it })
        assertEquals(1, outcome.signers.size + outcome.failures.size)
    }

    private fun createKey(type: Int): Pair<File, String> {
        val file = File(dir, "key$type")
        val aliasOrCertificate = if (type == KeyGenerator.TYPE_PK8) File(dir, "certificate").path else "Mine"
        KeyGenerator.generate(
            KeyParams(type, file.path, aliasOrCertificate, "store", "store", 2048, 30, "Mine", "", "", "", "", ""),
        )
        return file to aliasOrCertificate
    }

    private fun choose(type: Int, key: String, aliasOrCertificate: String, storePassword: String) {
        helper.keyType = type
        helper.privateKeyPath = key
        helper.certPath = aliasOrCertificate
        helper.storeKey = storePassword
        helper.privateKey = ""
        setCustomKey(true)
    }

    @Test
    fun signsAWholeAppThatAndroidAccepts() {
        val lines = ArrayList<Pair<Level, String>>()
        val out = sign(SignUtil.loadTestKey(context)) { level, message -> lines += level to message }
        val result = ApkVerifier.Builder(out).build().verify()
        assertTrue(result.allErrors.toString(), result.isVerified)
        assertTrue(result.isVerifiedUsingV2Scheme && result.isVerifiedUsingV3Scheme)
        assertFalse(SignUtil.v4SignatureFile(out).exists())
        assertEquals(Level.INFO to context.getString(R.string.sign_done), lines.last())
        // Android's own look at the signature.
        @Suppress("DEPRECATION")
        val signatures = context.packageManager.getPackageArchiveInfo(out.path, PackageManager.GET_SIGNATURES)?.signatures
        assertArrayEquals(testCertificate.encoded, checkNotNull(signatures).single().toByteArray())
    }

    @Test
    fun writesV4Signature() {
        val out = sign(SignUtil.loadTestKey(context).apply { v4SigningEnabled = true })
        val signature = SignUtil.v4SignatureFile(out)
        val result = ApkVerifier.Builder(out).setV4SignatureFile(signature).build().verify()
        assertTrue(result.allErrors.toString(), result.isVerified && result.isVerifiedUsingV4Scheme)
    }

    @Test
    fun ignoresTheUsersKeyWhileItIsOff() {
        val (key, certificate) = createKey(KeyGenerator.TYPE_PK8)
        choose(KeyGenerator.TYPE_PK8, key.path, certificate, "")
        setCustomKey(false)
        assertEquals(testCertificate, certificateOf(sign(load().signers.single())))
    }

    @Test
    fun signsWithEveryKindOfKey() {
        for (type in listOf(KeyGenerator.TYPE_JKS, KeyGenerator.TYPE_PKCS12, KeyGenerator.TYPE_BKS, KeyGenerator.TYPE_PK8)) {
            val (key, certificate) = createKey(type)
            // Without an alias the first private key is used.
            choose(type, key.path, if (type == KeyGenerator.TYPE_PK8) certificate else "", "store")
            val outcome = load()
            assertEquals("type $type", emptyList<String>(), outcome.failures + outcome.warnings)
            assertEquals("CN=Mine", certificateOf(sign(outcome.signers.single())).subjectX500Principal.name)
        }
    }

    @Test
    fun reportsWhatIsWrongWithTheKey() {
        for (type in listOf(KeyGenerator.TYPE_JKS, KeyGenerator.TYPE_PKCS12, KeyGenerator.TYPE_BKS)) {
            val (key, _) = createKey(type)
            choose(type, key.path, "", "wrong")
            assertEquals(listOf(context.getString(R.string.load_signature_file_fail, key.path)), load().failures)
            choose(type, key.path, "", "")
            assertEquals(listOf(context.getString(R.string.build_sign_key_password_required, key.path)), load().failures)
        }
    }

    @Test
    fun replacesAMissingKey() {
        val (key, certificate) = createKey(KeyGenerator.TYPE_PK8)
        assertTrue(File(certificate).delete())
        choose(KeyGenerator.TYPE_PK8, key.path, certificate, "")
        val outcome = load()
        assertEquals(listOf(context.getString(R.string.sign_key_missing_warning, certificate)), outcome.warnings)
        val lines = ArrayList<String>()
        assertEquals(testCertificate, certificateOf(sign(outcome.signers.single()) { _, message -> lines += message }))
        assertEquals(context.getString(R.string.signature_file_missing, certificate), lines.first())
    }

    /** The version for the screens, from a context without an activity: no dialog, no exception. */
    @Test
    fun screensFallBackWithoutAnActivity() {
        var signer: SignUtil? = null
        choose(KeyGenerator.TYPE_JKS, File(dir, "missing.jks").path, "", "store")
        InstrumentationRegistry.getInstrumentation().runOnMainSync { SignUtil.loadKey(context) { signer = it } }
        assertNotNull(signer)

        signer = null
        val (key, _) = createKey(KeyGenerator.TYPE_JKS)
        for (password in listOf("", "wrong")) {
            choose(KeyGenerator.TYPE_JKS, key.path, "", password)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { SignUtil.loadKey(context) { signer = it } }
            assertNull(signer)
        }
    }

    private companion object {
        val SCHEME_KEYS = listOf(
            PreferenceKeys.KEY_SIGN_V1, PreferenceKeys.KEY_USE_V2_SIGNATURE, PreferenceKeys.KEY_SIGN_V3, PreferenceKeys.KEY_SIGN_V4,
        )
        val KEYS = SCHEME_KEYS + listOf(
            PreferenceKeys.KEY_USE_CUSTOM_SIGN, PreferenceKeys.KEY_KEY_TYPE, PreferenceKeys.KEY_PRIVATE_KEY_PATH,
            PreferenceKeys.KEY_CERT_PATH, PreferenceKeys.KEY_STORE_KEY, PreferenceKeys.KEY_PRIVATE_KEY,
        )
    }
}
