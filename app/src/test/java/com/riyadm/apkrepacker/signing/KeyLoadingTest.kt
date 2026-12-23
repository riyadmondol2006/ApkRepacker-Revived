package com.riyadm.apkrepacker.signing

import com.android.apksig.ApkVerifier
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.utils.SignUtil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Provider
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.logging.Level

/** Loading the key of the settings in a background job, from real key files of every kind. */
class KeyLoadingTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** The app's own JKS code, in front of the JDK's. */
    private val jks = object : Provider("KeyLoadingTestJKS", 1.0, "test") {
        init {
            put("KeyStore.JKS", JavaKeyStoreSpi::class.java.name)
        }
    }

    @Before
    fun installJks() {
        Security.insertProviderAt(jks, 1)
    }

    @After
    fun removeJks() = Security.removeProvider(jks.name)

    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val certificate: X509Certificate = SelfSignedCertificate.create(
        pair, SelfSignedCertificate.Name("Mine"), Date(), Date(System.currentTimeMillis() + 1_000_000_000L), BigInteger.TEN,
    )
    private val testCertificate = TestEnvironment().testKey().certificate

    /** What a caller of the background form sees, in the order it happened. */
    private inner class Outcome(environment: SigningEnvironment) {
        val events = ArrayList<String>()
        val signers = ArrayList<SignUtil>()

        init {
            val thread = Thread.currentThread()
            fun record(event: String) {
                assertSame(thread, Thread.currentThread())
                events += event
            }
            SignUtil.loadKey(
                environment,
                BackgroundKeyReceiver(
                    environment,
                    callback = { record("callback"); signers += it!! },
                    onFailure = { record("failure: $it") },
                    onWarning = { record("warning: $it") },
                ),
            )
        }
    }

    private fun failure(text: Int, path: String) = "failure: " + TestEnvironment().text(text, path)

    /** Signs an APK with [signer] and returns the certificate in it. */
    private fun signedWith(signer: SignUtil, log: RecordingLog = RecordingLog()): X509Certificate {
        val out = File(folder.root, "out-${System.nanoTime()}.apk")
        assertTrue(signer.sign(TestApks.create(File(folder.root, "in-${System.nanoTime()}.apk")), out, 14, log))
        return ApkVerifier.Builder(out).build().verify().also { assertTrue(it.isVerified) }.signerCertificates.single()
    }

    private fun keyStore(format: String, alias: String = "Release", keyPassword: String = "store", trusted: Boolean = false): File {
        val store = KeyStore.getInstance(format).apply { load(null, null) }
        if (trusted) store.setCertificateEntry("a-certificate", testCertificate)
        store.setKeyEntry(alias, pair.private, keyPassword.toCharArray(), arrayOf(certificate))
        return folder.newFile().also { file -> file.outputStream().use { store.store(it, "store".toCharArray()) } }
    }

    private fun settings(type: Int, file: File, alias: String = "", store: String? = "store", key: String = "") =
        TestEnvironment(KeySettings(type, file.path, alias, store, key))

    private fun pk8(): Pair<File, File> = Pair(
        folder.newFile("mine.pk8").apply { writeBytes(pair.private.encoded) },
        folder.newFile("mine.x509.pem").apply { writeBytes(certificate.encoded) },
    )

    /** The environment has no custom key when the switch is off, whatever the paths in the settings say. */
    @Test
    fun usesTheTestKeyWithoutCustomKey() {
        val outcome = Outcome(TestEnvironment(custom = null))
        assertEquals(listOf("callback"), outcome.events)
        assertEquals(testCertificate, signedWith(outcome.signers.single()))
    }

    @Test
    fun loadsPkcs12WithoutAliasAndKeyPassword() {
        val outcome = Outcome(settings(TYPE_PKCS12, keyStore("PKCS12")))
        assertEquals(listOf("callback"), outcome.events)
        assertEquals(certificate, signedWith(outcome.signers.single()))
    }

    @Test
    fun loadsJks() {
        val cases = listOf(
            settings(TYPE_JKS, keyStore("JKS", keyPassword = "key"), alias = "Release", key = "key"),
            settings(TYPE_JKS, keyStore("JKS"), alias = "release"),
            // The first entry is only a certificate: skipped without an alias.
            settings(TYPE_JKS, keyStore("JKS", trusted = true)),
        )
        for (case in cases) {
            val outcome = Outcome(case)
            assertEquals(listOf("callback"), outcome.events)
            assertEquals(certificate, signedWith(outcome.signers.single()))
        }
    }

    @Test
    fun loadsPk8() {
        val (key, cert) = pk8()
        val log = RecordingLog()
        val outcome = Outcome(settings(TYPE_PK8, key, alias = cert.path, store = null))
        assertEquals(listOf("callback"), outcome.events)
        assertEquals(certificate, signedWith(outcome.signers.single(), log))
        assertEquals(emptyList<String>(), log.of(Level.WARNING))
    }

    @Test
    fun reportsKeysThatCannotBeUsed() {
        val jks = keyStore("JKS", keyPassword = "key", trusted = true)
        val (key, cert) = pk8()
        val garbage = folder.newFile().apply { writeText("garbage") }
        // Starts like a JKS file, then claims a key of two billion bytes.
        val hugeEntry = folder.newFile().apply {
            writeBytes(byteArrayOf(0xfe.toByte(), 0xed.toByte(), 0xfe.toByte(), 0xed.toByte(), 0, 0, 0, 2, 0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 97) + ByteArray(8) + byteArrayOf(0x7f, 0xff.toByte(), 0xff.toByte(), 0xff.toByte()))
        }
        val cases = mapOf(
            "wrong store password" to settings(TYPE_JKS, jks, store = "wrong"),
            "wrong key password" to settings(TYPE_JKS, jks, alias = "release", key = "wrong"),
            "no such alias" to settings(TYPE_JKS, jks, alias = "other", key = "key"),
            "alias of a certificate" to settings(TYPE_JKS, jks, alias = "a-certificate", key = "key"),
            "wrong format" to settings(TYPE_JKS, keyStore("PKCS12")),
            "damaged" to settings(TYPE_PKCS12, garbage),
            "damaged length" to settings(TYPE_JKS, hugeEntry),
            "folder" to settings(TYPE_JKS, folder.newFolder()),
            "damaged pk8" to settings(TYPE_PK8, garbage, alias = cert.path),
            "damaged certificate" to settings(TYPE_PK8, key, alias = garbage.path),
            "unknown type" to settings(7, jks),
            "no certificate path" to settings(TYPE_PK8, key, alias = ""),
        )
        for ((name, environment) in cases) {
            val path = environment.customKey()!!.keyPath
            assertEquals(name, listOf(failure(R.string.load_signature_file_fail, path)), Outcome(environment).events)
        }
        val noPath = TestEnvironment(KeySettings(TYPE_JKS, "", "", "store", ""))
        assertEquals(listOf(failure(R.string.load_signature_file_fail, "")), Outcome(noPath).events)
    }

    @Test
    fun reportsMissingPassword() {
        val file = folder.newFile("key.bks")
        assertEquals(
            listOf(failure(R.string.build_sign_key_password_required, file.path)),
            Outcome(settings(TYPE_BKS, file, store = null)).events,
        )
    }

    /** The password dialog passes on what the user typed, even if that is nothing. */
    @Test
    fun acceptsEnteredPasswords() {
        val file = keyStore("JKS", keyPassword = "key")
        val unknown = KeySettings(TYPE_JKS, file.path, "", null, "")
        assertTrue(unknown.load() is KeySettings.Result.PasswordNeeded)
        assertTrue(unknown.withPasswords("store", "key").load() is KeySettings.Result.Loaded)
        assertTrue(unknown.withPasswords("", "").load() is KeySettings.Result.Unusable)
        val samePassword = KeySettings(TYPE_JKS, keyStore("JKS").path, "", null, "")
        assertTrue(samePassword.withPasswords("store", "").load() is KeySettings.Result.Loaded)
    }

    @Test
    fun namesTheFileThatIsMissing() {
        val (key, cert) = pk8()
        assertTrue(cert.delete())
        val environment = settings(TYPE_PK8, key, alias = cert.path)
        val outcome = Outcome(environment)
        assertEquals(listOf("warning: " + environment.text(R.string.sign_key_missing_warning, cert.path), "callback"), outcome.events)

        val log = RecordingLog()
        assertEquals(testCertificate, signedWith(outcome.signers.single(), log))
        assertEquals(Level.WARNING to environment.text(R.string.signature_file_missing, cert.path), log.lines.first())

        assertTrue(key.delete())
        assertEquals("warning: " + environment.text(R.string.sign_key_missing_warning, key.path), Outcome(environment).events.first())
    }

    @Test
    fun reportsUnreadableTestKey() {
        for (custom in listOf(null, KeySettings(TYPE_JKS, "/missing.jks", "", "store", ""))) {
            val environment = object : SigningEnvironment by TestEnvironment(custom) {
                override fun testKey(): SigningKey = throw FileNotFoundException("no assets")
            }
            assertEquals(listOf(failure(R.string.load_signature_file_fail, SigningEnvironment.TEST_KEY)), Outcome(environment).events)
        }
    }

    @Test
    fun leavesExceptionsOfTheCallbackAlone() {
        val (key, cert) = pk8()
        for (environment in listOf(settings(TYPE_PK8, key, alias = cert.path), TestEnvironment())) {
            var failed = false
            val receiver = BackgroundKeyReceiver(
                environment, callback = { throw IllegalStateException("mine") }, onFailure = { failed = true }, onWarning = null,
            )
            val thrown = assertThrows(IllegalStateException::class.java) { SignUtil.loadKey(environment, receiver) }
            assertEquals("mine", thrown.message)
            assertFalse(failed)
        }
    }

    @Test
    fun jobsDoNotShareTheirWarnings() {
        val missing = TestEnvironment(KeySettings(TYPE_JKS, "/missing.jks", "", "store", ""))
        val fine = settings(TYPE_PKCS12, keyStore("PKCS12"))
        val barrier = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val logs = listOf(missing, fine).map { environment ->
                pool.submit(
                    Callable {
                        barrier.await()
                        val signer = Outcome(environment).signers.single()
                        barrier.await()
                        RecordingLog().also { signedWith(signer, it) }
                    },
                )
            }.map { it.get() }
            assertEquals(missing.text(R.string.signature_file_missing, "/missing.jks"), logs[0].of(Level.WARNING).single())
            assertEquals(emptyList<String>(), logs[1].of(Level.WARNING))
        } finally {
            pool.shutdownNow()
        }
    }

    private companion object {
        const val TYPE_JKS = 0
        const val TYPE_PKCS12 = 1
        const val TYPE_BKS = 2
        const val TYPE_PK8 = 3
    }
}
