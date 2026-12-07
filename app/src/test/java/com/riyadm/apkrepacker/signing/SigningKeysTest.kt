package com.riyadm.apkrepacker.signing

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Provider
import java.security.UnrecoverableKeyException
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.TimeUnit

/** Checks the app's JKS and certificate code against the JDK's own JKS implementation (SUN provider). */
class SigningKeysTest {

    private val provider = object : Provider("TestJKS", 1.0, "test") {
        init {
            put("KeyStore.JKS", JavaKeyStoreSpi::class.java.name)
        }
    }

    private val keyPair: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun certificate(name: SelfSignedCertificate.Name = SelfSignedCertificate.Name("Test Key", "Dev", "Org", "City", "State", "BD")) =
        SelfSignedCertificate.create(
            keyPair, name, Date(), Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365L * 30)), BigInteger.valueOf(12345),
        )

    @Test
    fun certificateIsValidAndSelfSigned() {
        val cert = certificate()
        cert.verify(keyPair.public)
        cert.checkValidity()
        assertEquals(3, cert.version)
        assertEquals(cert.subjectX500Principal, cert.issuerX500Principal)
        assertEquals("CN=Test Key,OU=Dev,O=Org,L=City,ST=State,C=BD", cert.subjectX500Principal.name)
        assertEquals("SHA512withRSA", cert.sigAlgName)
        assertTrue(cert.getExtensionValue("2.5.29.14") != null) // Subject Key Identifier
        assertTrue(cert.getExtensionValue("2.5.29.16") != null) // Private Key Usage Period
    }

    @Test
    fun certificateValidBeyond2049UsesGeneralizedTime() {
        val cert = SelfSignedCertificate.create(
            keyPair, SelfSignedCertificate.Name("Long"), Date(), Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365L * 60)),
            BigInteger.ONE,
        )
        cert.verify(keyPair.public)
        assertTrue(cert.notAfter.after(Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365L * 59))))
    }

    @Test
    fun pkcs8KeyRoundTrip() {
        val decoded = PrivateKeys.fromPkcs8(keyPair.private.encoded)
        assertEquals("RSA", decoded.algorithm)
        assertArrayEquals(keyPair.private.encoded, decoded.encoded)
    }

    @Test
    fun jdkReadsWhatTheAppWrites() {
        val cert = certificate()
        val ours = KeyStore.getInstance("JKS", provider).apply { load(null, null) }
        ours.setKeyEntry("MyAlias", keyPair.private, "keypass".toCharArray(), arrayOf(cert))
        ours.setCertificateEntry("trusted", cert)
        val bytes = ByteArrayOutputStream().also { ours.store(it, "storepass".toCharArray()) }.toByteArray()

        val jdk = KeyStore.getInstance("JKS", "SUN")
        jdk.load(ByteArrayInputStream(bytes), "storepass".toCharArray())
        assertTrue(jdk.isKeyEntry("myalias"))
        assertTrue(jdk.isCertificateEntry("trusted"))
        assertArrayEquals(keyPair.private.encoded, jdk.getKey("myalias", "keypass".toCharArray()).encoded)
        assertEquals(cert, jdk.getCertificate("myalias") as X509Certificate)
    }

    @Test
    fun appReadsWhatTheJdkWrites() {
        val cert = certificate()
        val jdk = KeyStore.getInstance("JKS", "SUN").apply { load(null, null) }
        jdk.setKeyEntry("release", keyPair.private, "keypass".toCharArray(), arrayOf(cert))
        val bytes = ByteArrayOutputStream().also { jdk.store(it, "storepass".toCharArray()) }.toByteArray()

        val ours = KeyStore.getInstance("JKS", provider)
        ours.load(ByteArrayInputStream(bytes), "storepass".toCharArray())
        assertEquals(listOf("release"), ours.aliases().toList())
        assertArrayEquals(keyPair.private.encoded, ours.getKey("RELEASE", "keypass".toCharArray()).encoded)
        assertEquals(cert, ours.getCertificate("release"))
        assertEquals(1, ours.getCertificateChain("release").size)
    }

    @Test(expected = IOException::class)
    fun wrongStorePasswordIsRejected() {
        val ours = KeyStore.getInstance("JKS", provider).apply { load(null, null) }
        ours.setKeyEntry("a", keyPair.private, "keypass".toCharArray(), arrayOf(certificate()))
        val bytes = ByteArrayOutputStream().also { ours.store(it, "storepass".toCharArray()) }.toByteArray()
        KeyStore.getInstance("JKS", provider).load(ByteArrayInputStream(bytes), "wrong".toCharArray())
    }

    @Test(expected = UnrecoverableKeyException::class)
    fun wrongKeyPasswordIsRejected() {
        val ours = KeyStore.getInstance("JKS", provider).apply { load(null, null) }
        ours.setKeyEntry("a", keyPair.private, "keypass".toCharArray(), arrayOf(certificate()))
        ours.getKey("a", "wrong".toCharArray())
    }
}
