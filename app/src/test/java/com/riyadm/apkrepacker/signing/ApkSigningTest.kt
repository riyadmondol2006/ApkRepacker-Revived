package com.riyadm.apkrepacker.signing

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.android.apksig.KeyConfig
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.utils.SignUtil
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.util.Date
import java.util.logging.Level
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Signs small APKs with the test key and checks them with apksig's verifier. */
class ApkSigningTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val environment = TestEnvironment()
    private val signer = SignUtil(environment.testKey(), environment)
    private val log = RecordingLog()
    private val out get() = File(folder.root, "out.apk")
    private val signature get() = SignUtil.v4SignatureFile(out)

    private fun verify(apk: File, v4: File? = null): ApkVerifier.Result =
        ApkVerifier.Builder(apk).apply { v4?.let(::setV4SignatureFile) }.build().verify()

    private fun assertVerifies(apk: File, vararg schemes: String) {
        val result = verify(apk)
        assertTrue(result.allErrors.toString(), result.isVerified)
        val used = listOf(
            "v1" to result.isVerifiedUsingV1Scheme, "v2" to result.isVerifiedUsingV2Scheme, "v3" to result.isVerifiedUsingV3Scheme,
        )
        assertEquals(schemes.toList(), used.filter { it.second }.map { it.first })
        assertEquals(listOf(environment.testKey().certificate), result.signerCertificates)
    }

    @Test
    fun choosesSchemes() {
        // v1 v2 v3 v4, minSdk, targetSdk, schemes, what the only note is about (or null)
        val table = listOf(
            Case("on on on off", 21, 34, "v1 + v2 + v3", null),
            Case("off off off off", 21, 34, "v1 + v2", "all off"),
            Case("on off off off", 21, 34, "v1 + v2", "targets SDK 34"),
            Case("on off off off", 21, 29, "v1", null),
            Case("on off off on", 21, 29, "v1 + v2 + v4", "v4"),
            Case("off off off on", 21, 29, "v1 + v2 + v4", "all off"),
            Case("off on on off", 21, 34, "v2 + v3", "API 24"),
            Case("off off on off", 26, 34, "v3", "API 28"),
            Case("off off on off", 28, 34, "v3", null),
            Case("off on off off", 24, 34, "v2", null),
        )
        for (case in table) {
            val (v1, v2, v3, v4) = case.switches.split(" ").map { it == "on" }
            // Once from the switches in the settings, once from the properties of the signer.
            val apk = TestApks.create(File(folder.root, "in.apk"), case.minSdk, case.targetSdk)
            environment.switches = SchemeSwitches(v1, v2, v3, v4)
            val fromSettings = signer.schemesFor(apk, 14)
            environment.switches = SchemeSwitches(!v1, !v2, !v3, !v4)
            val fromProperties = SignUtil(environment.testKey(), environment).run {
                v1SigningEnabled = v1
                v2SigningEnabled = v2
                v3SigningEnabled = v3
                v4SigningEnabled = v4
                schemesFor(apk, 14)
            }
            assertEquals(fromSettings, fromProperties)
            assertEquals("$case", case.result, fromSettings.describe())
            assertEquals(case.minSdk, fromSettings.minSdk)
            assertEquals(case.targetSdk, fromSettings.targetSdk)
            assertEquals("$case ${fromSettings.notes}", if (case.note == null) 0 else 1, fromSettings.notes.size)
            case.note?.let { assertTrue("$case ${fromSettings.notes}", it in fromSettings.notes.single()) }
        }
    }

    private data class Case(val switches: String, val minSdk: Int, val targetSdk: Int, val result: String, val note: String?)

    @Test
    fun unreadableApkFallsBack() {
        val noApk = folder.newFile().apply { writeText("not an APK") }
        val damagedManifest = File(folder.root, "damaged.apk").also { apk ->
            ZipOutputStream(apk.outputStream()).use {
                it.putNextEntry(ZipEntry("AndroidManifest.xml"))
                it.write("not a manifest".toByteArray())
            }
        }
        for (apk in listOf(noApk, damagedManifest, File(folder.root, "missing.apk"))) {
            val schemes = signer.schemesFor(apk, 14)
            assertEquals(14, schemes.minSdk)
            assertNull(schemes.targetSdk)
            assertEquals("v1 + v2 + v3", schemes.describe())
        }
    }

    @Test
    fun signsAndAligns() {
        val input = TestApks.create(File(folder.root, "in.apk"))
        out.writeText("old")
        signature.writeText("old")

        assertTrue(signer.sign(input, out, 14, log))

        assertVerifies(out, "v1", "v2", "v3")
        assertEquals(0, TestApks.dataOffset(out, "lib/arm64-v8a/libx.so") % 16384)
        assertEquals(0, TestApks.dataOffset(out, "resources.arsc") % 4)
        assertFalse(signature.exists())
        assertEquals(environment.text(R.string.sign_done), log.of(Level.INFO).last())
        assertEquals(emptyList<String>(), log.of(Level.WARNING))
        ZipFile(out).use { zip ->
            assertArrayEquals(TestApks.LIBRARY, zip.getInputStream(zip.getEntry("lib/arm64-v8a/libx.so")).readBytes())
            assertArrayEquals(TestApks.LIBRARY, zip.getInputStream(zip.getEntry("lib/arm64-v8a/libpacked.so")).readBytes())
            assertArrayEquals(TestApks.RESOURCES, zip.getInputStream(zip.getEntry("resources.arsc")).readBytes())
            assertEquals(ZipEntry.DEFLATED, zip.getEntry("lib/arm64-v8a/libpacked.so").method)
            val signatureFile = zip.getInputStream(zip.getEntry("META-INF/CERT.SF")).reader().readText()
            assertTrue(signatureFile, "Created-By: Apk Repacker Revived" in signatureFile)
            assertTrue(signatureFile, "SHA-256-Digest" in signatureFile)
        }
    }

    /** What an older apksigner leaves behind: a 4 KB multiple in the library's alignment field. */
    @Test
    fun realignsLibrariesOfApksSignedBefore() {
        val key = environment.testKey()
        val old = File(folder.root, "old.apk")
        ApkSigner.Builder(listOf(ApkSigner.SignerConfig.Builder("OLD", KeyConfig.Jca(key.privateKey), listOf(key.certificate)).build()))
            .setInputApk(TestApks.create(File(folder.root, "in.apk")))
            .setOutputApk(old)
            .setLibraryPageAlignmentBytes(4096)
            .build().sign()
        assertTrue("the test needs a library off the 16 KB boundary", TestApks.dataOffset(old, "lib/arm64-v8a/libx.so") % 16384 != 0)
        val before = old.readBytes()

        assertTrue(signer.sign(old, out, 14))

        assertVerifies(out, "v1", "v2", "v3")
        assertEquals(0, TestApks.dataOffset(out, "lib/arm64-v8a/libx.so") % 16384)
        assertEquals(0, TestApks.dataOffset(out, "resources.arsc") % 4)
        ZipFile(out).use { zip ->
            assertArrayEquals(TestApks.LIBRARY, zip.getInputStream(zip.getEntry("lib/arm64-v8a/libx.so")).readBytes())
            assertNull("the old signature stayed", zip.getEntry("META-INF/OLD.SF"))
        }
        assertArrayEquals("the input was changed", before, old.readBytes())
    }

    @Test
    fun ignoresDamagedAlignmentFields() {
        // Another field first, then an alignment field with a multiple of zero, and one that is cut short.
        val fields = listOf(
            byteArrayOf(0x11, 0x22, 2, 0, 9, 9, 0x35, 0xd9.toByte(), 2, 0, 0, 0),
            byteArrayOf(0x11, 0x22, 1, 0, 9, 0x35, 0xd9.toByte(), 1, 0, 7),
        )
        for (extra in fields) {
            assertTrue(signer.sign(TestApks.create(File(folder.root, "in.apk"), libraryExtra = extra), out, 14))
            assertVerifies(out, "v1", "v2", "v3")
            assertEquals(0, TestApks.dataOffset(out, "lib/arm64-v8a/libx.so") % 16384)
        }
    }

    /** Android older than 4.3 (API 18) doesn't know SHA-256 in v1 signatures. */
    @Test
    fun usesSha1ForOldAndroid() {
        assertTrue(signer.sign(TestApks.create(File(folder.root, "in.apk"), minSdk = 16, targetSdk = 28), out, 21, log))
        assertVerifies(out, "v1", "v2", "v3")
        ZipFile(out).use { zip ->
            assertTrue("SHA1-Digest" in zip.getInputStream(zip.getEntry("META-INF/CERT.SF")).reader().readText())
        }
    }

    @Test
    fun writesV4Signature() {
        signer.v4SigningEnabled = true
        assertTrue(signer.sign(TestApks.create(File(folder.root, "in.apk")), out, 14, log))
        assertTrue(signature.isFile)
        val result = verify(out, signature)
        assertTrue(result.allErrors.toString(), result.isVerified && result.isVerifiedUsingV4Scheme)
        assertTrue(log.of(Level.INFO).any { signature.path in it })
        assertEquals(environment.text(R.string.sign_done), log.of(Level.INFO).last())
    }

    /** Only installing over adb uses it, so the APK is still delivered. */
    @Test
    fun signsWithoutAV4SignatureThatCannotBeWritten() {
        signer.v4SigningEnabled = true
        Files.createSymbolicLink(signature.toPath(), File(folder.root, "missing/x").toPath())
        assertTrue(signer.sign(TestApks.create(File(folder.root, "in.apk")), out, 14, log))
        assertVerifies(out, "v1", "v2", "v3")
        assertFalse(Files.exists(signature.toPath(), LinkOption.NOFOLLOW_LINKS))
        val warning = log.of(Level.WARNING).single()
        assertTrue(warning, warning.startsWith("No v4 signature: "))
        assertTrue(log.of(Level.INFO).none { signature.path in it })
    }

    @Test
    fun obeysTheSwitches() {
        val input = TestApks.create(File(folder.root, "in.apk"), minSdk = 28)
        signer.v1SigningEnabled = false
        signer.v2SigningEnabled = false
        assertTrue(signer.sign(input, out, 14, log))
        assertVerifies(out, "v3")
        ZipFile(out).use { assertNull(it.getEntry("META-INF/CERT.SF")) }
    }

    @Test
    fun reportsWhyItFailed() {
        val input = folder.newFile("in.apk").apply { writeText("a text file") }
        out.writeText("old")
        signature.writeText("old")
        assertFalse(signer.sign(input, out, 14, log))
        val warning = log.of(Level.WARNING).single()
        assertTrue(warning, warning.substringAfter(": ").isNotBlank())
        assertFalse(out.exists())
        assertFalse(signature.exists())
    }

    /** A known limit: Android before 4.3 has no EC signatures in v1. */
    @Test
    fun ecKeyNeedsAndroid43ForV1() {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        // The app only creates RSA certificates. Who signed the certificate of the EC key doesn't matter here.
        val certificate = SelfSignedCertificate.create(
            KeyPair(pair.public, environment.testKey().privateKey),
            SelfSignedCertificate.Name("EC"), Date(), Date(System.currentTimeMillis() + 1_000_000_000L), BigInteger.ONE,
        )
        val ecSigner = SignUtil(SigningKey(pair.private, certificate), environment)
        assertFalse(ecSigner.sign(TestApks.create(File(folder.root, "old.apk"), minSdk = 16), out, 14, log))
        assertEquals(1, log.of(Level.WARNING).size)
        assertTrue(ecSigner.sign(TestApks.create(File(folder.root, "new.apk"), minSdk = 21), out, 14))
        assertTrue(verify(out).isVerified)
    }

    @Test
    fun neverOverwritesItsInput() {
        val input = TestApks.create(File(folder.root, "in.apk"))
        val digest = MessageDigest.getInstance("SHA-256").digest(input.readBytes())
        val link = File(folder.root, "link.apk").also { Files.createSymbolicLink(it.toPath(), input.toPath()) }
        val hardLink = File(folder.root, "hard.apk").also { Files.createLink(it.toPath(), input.toPath()) }
        val otherSpelling = File(folder.root, "../${folder.root.name}/in.apk")
        for (same in listOf(input, link, hardLink, otherSpelling)) {
            assertThrows(IOException::class.java) { signer.sign(input, same, 14) }
            assertArrayEquals(digest, MessageDigest.getInstance("SHA-256").digest(input.readBytes()))
        }
    }

    @Test
    fun throwsIfTheOutputCannotBeReplaced() {
        val occupied = folder.newFolder("busy.apk")
        File(occupied, "file").writeText("x")
        assertThrows(IOException::class.java) { signer.sign(TestApks.create(File(folder.root, "in.apk")), occupied, 14) }
        assertTrue(File(occupied, "file").exists())
    }
}
