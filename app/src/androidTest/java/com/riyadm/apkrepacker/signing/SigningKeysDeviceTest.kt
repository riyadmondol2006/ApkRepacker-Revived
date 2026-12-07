package com.riyadm.apkrepacker.signing

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadm.apkrepacker.ui.keydialog.KeyGenerator
import com.riyadm.apkrepacker.ui.keydialog.KeyParams
import com.riyadm.apkrepacker.utils.JksSupport
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * The app's own key code on Android's crypto providers: JKS key stores (also one written by the
 * JDK's keytool), the bundled pk8 test key, and every key format the key generator writes.
 */
@RunWith(AndroidJUnit4::class)
class SigningKeysDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Before
    fun installJks() = JksSupport.install()

    private fun signsAndVerifies(key: PrivateKey, cert: X509Certificate) {
        val data = "apk".toByteArray()
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(key)
            update(data)
            sign()
        }
        val ok = Signature.getInstance("SHA256withRSA").run {
            initVerify(cert.publicKey)
            update(data)
            verify(signature)
        }
        assertTrue("key and certificate don't match", ok)
    }

    @Test
    fun readsKeytoolJks() {
        val store = KeyStore.getInstance("JKS")
        instrumentation.context.assets.open("keytool-test-jks.bin").use { store.load(it, "storepass".toCharArray()) }
        assertEquals(listOf("release"), store.aliases().toList())
        val key = store.getKey("Release", "keypass".toCharArray()) as PrivateKey
        val cert = store.getCertificate("release") as X509Certificate
        assertEquals("CN=Keytool Test,O=Test", cert.subjectX500Principal.name)
        signsAndVerifies(key, cert)
    }

    @Test
    fun jksRoundTrip() {
        val store = KeyStore.getInstance("JKS")
        instrumentation.context.assets.open("keytool-test-jks.bin").use { store.load(it, "storepass".toCharArray()) }
        val bytes = ByteArrayOutputStream().also { store.store(it, "newpass".toCharArray()) }.toByteArray()
        val reloaded = KeyStore.getInstance("JKS").apply { load(ByteArrayInputStream(bytes), "newpass".toCharArray()) }
        assertArrayEquals(store.getKey("release", "keypass".toCharArray()).encoded, reloaded.getKey("release", "keypass".toCharArray()).encoded)
    }

    @Test
    fun bundledTestKeyLoads() {
        val assets = instrumentation.targetContext.assets
        val key = assets.open("key/testkey.pk8").use { PrivateKeys.fromPkcs8(it.readBytes()) }
        val cert = assets.open("key/testkey.x509.pem").use {
            CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
        }
        assertEquals("RSA", key.algorithm)
        signsAndVerifies(key, cert)
    }

    @Test
    fun generatesEveryKeyFormat() {
        val dir = File(instrumentation.targetContext.cacheDir, "keytest").apply { deleteRecursively(); mkdirs() }
        val formats = listOf(KeyGenerator.TYPE_JKS to "JKS", KeyGenerator.TYPE_PKCS12 to "PKCS12", KeyGenerator.TYPE_BKS to "BKS")
        for ((type, name) in formats) {
            val file = File(dir, "key.$name")
            KeyGenerator.generate(params(type, file.path, "alias"))
            val store = KeyStore.getInstance(name).apply { file.inputStream().use { load(it, "storepass".toCharArray()) } }
            val key = store.getKey("alias", "keypass".toCharArray()) as PrivateKey
            val cert = store.getCertificate("alias") as X509Certificate
            cert.verify(cert.publicKey)
            assertEquals("CN=Device Test,OU=QA,O=Revived,L=Dhaka,ST=Dhaka,C=BD", cert.subjectX500Principal.name)
            signsAndVerifies(key, cert)
        }
        val pk8 = File(dir, "key.pk8")
        val pem = File(dir, "key.x509.pem")
        KeyGenerator.generate(params(KeyGenerator.TYPE_PK8, pk8.path, pem.path))
        val key = PrivateKeys.fromPkcs8(pk8.readBytes())
        val cert = pem.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate }
        signsAndVerifies(key, cert)
        dir.deleteRecursively()
    }

    private fun params(type: Int, path: String, certOrAlias: String) = KeyParams(
        type = type,
        keyPath = path,
        certOrAlias = certOrAlias,
        storePass = "storepass",
        keyPass = "keypass",
        keySize = 2048,
        years = 30,
        commonName = "Device Test",
        organizationUnit = "QA",
        organizationName = "Revived",
        localityName = "Dhaka",
        stateName = "Dhaka",
        country = "BD",
    )
}
