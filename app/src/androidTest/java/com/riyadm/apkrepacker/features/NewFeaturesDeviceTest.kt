package com.riyadm.apkrepacker.features

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadm.apkrepacker.signing.ApkSignatureInspector
import com.riyadm.apkrepacker.ui.filemanager.holder.FileHolder
import com.riyadm.apkrepacker.ui.filemanager.rename.RenamePattern
import com.riyadm.apkrepacker.utils.InstalledApk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/** Save APK, signature info and batch rename patterns, on a real device. */
@RunWith(AndroidJUnit4::class)
class NewFeaturesDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sha256(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes())

    @Test
    fun savesInstalledApkUnchanged() {
        val target = File(context.cacheDir, "saved.apk").apply { delete() }
        val size = InstalledApk.copyTo(context, context.packageName, Uri.fromFile(target))
        val original = InstalledApk.baseApk(context, context.packageName)
        assertEquals(original.length(), size)
        assertArrayEquals(sha256(original), sha256(target))
        target.delete()
    }

    @Test
    fun inspectsOwnSignature() {
        val report = ApkSignatureInspector.inspect(context, InstalledApk.baseApk(context, context.packageName))
        assertTrue(report.errors.toString(), report.verified)
        assertTrue(report.schemes.toString(), "v2" in report.schemes)
        assertEquals(context.packageName, report.packageName)
        assertEquals(ApkSignatureInspector.Installed.SAME_SIGNER, report.installed)
        assertEquals(1, report.signers.size)
        assertEquals(95, report.signers[0].sha256.length) // 32 bytes as AA:BB:...
    }

    @Test
    fun renamePatternTokens() {
        val dir = File(context.cacheDir, "rename").apply { deleteRecursively(); mkdirs() }
        val files = listOf("Photo One.jpg", "notes.txt", "README").map { File(dir, it).apply { writeText("x") } }
        fun names(pattern: RenamePattern) = files.map { pattern.apply(FileHolder(it, context), context) }

        assertEquals(listOf("file_01.jpg", "file_02.txt", "file_03."), names(RenamePattern("file_##.%E", 1)))
        assertEquals(listOf("Photo One-0", "notes-1", "README-2"), names(RenamePattern("%n-#")))
        assertEquals(listOf("Photo One.jpg", "notes.txt", "README"), names(RenamePattern("%N")))
        assertEquals(
            listOf("Photo_One.jpg", "notes.txt", "README"),
            names(RenamePattern("").apply { replace(" ", "_", regex = false) }),
        )
        assertEquals(
            listOf("img-Photo One.jpg", "notes.txt", "README"),
            names(RenamePattern("").apply { replace("^(.*\\.jpg)$", "img-$1", regex = true) }),
        )
        // Plain text find & replace treats $ and \ literally.
        assertEquals(listOf("Photo One.jpg", "notes.txt", "READ\$1E"), names(RenamePattern("").apply { replace("M", "\$1", regex = false) }))
        dir.deleteRecursively()
    }
}
