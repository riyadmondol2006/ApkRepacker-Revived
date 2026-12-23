package com.riyadm.apkrepacker.utils

import android.content.ContentValues
import android.net.Uri
import android.provider.OpenableColumns
import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileNotFoundException

/** The app's FileProvider through the ContentResolver, as another app would use it. */
@RunWith(AndroidJUnit4::class)
class FileProviderDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private val external = File(checkNotNull(context.getExternalFilesDir(null)), "providertest")
    private val secret = File(context.applicationInfo.dataDir, "shared_prefs/provider-test.xml")

    @Before
    fun setUp() {
        external.mkdirs()
        secret.parentFile?.mkdirs()
        secret.writeText("<map/>")
    }

    @After
    fun tearDown() {
        external.deleteRecursively()
        secret.delete()
    }

    private fun uri(file: File): Uri = FileProvider.getUriForFile(context, file)

    private fun raw(path: String): Uri = Uri.parse("content://${context.packageName}.fileprovider$path")

    private fun read(uri: Uri): ByteArray = checkNotNull(resolver.openInputStream(uri)).use { it.readBytes() }

    private fun assertRefused(uri: Uri, path: String? = null) {
        val error = assertThrows(uri.toString(), FileNotFoundException::class.java) { resolver.openFileDescriptor(uri, "r") }
        if (path != null) assertFalse(error.message.orEmpty(), path in error.message.orEmpty())
        resolver.query(uri, null, null, null, null).use { assertEquals(uri.toString(), 0, checkNotNull(it).count) }
        assertEquals(uri.toString(), "application/octet-stream", resolver.getType(uri))
    }

    @Test
    fun servesASharedFile() {
        val file = File(external, "A b/Größe#.APK").apply { parentFile!!.mkdirs(); writeText("12345") }
        val uri = uri(file)
        assertEquals("${context.packageName}.fileprovider", uri.authority)
        assertEquals(2, uri.pathSegments.size)
        assertEquals("Größe#.APK", uri.lastPathSegment)
        checkNotNull(resolver.query(uri, null, null, null, null)).use {
            assertEquals(listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), it.columnNames.toList())
            assertEquals(1, it.count)
            assertTrue(it.moveToFirst())
            assertEquals("Größe#.APK", it.getString(0))
            assertEquals(5, it.getLong(1))
        }
        checkNotNull(resolver.query(uri, arrayOf(OpenableColumns.SIZE, "foo", OpenableColumns.DISPLAY_NAME), null, null, null)).use {
            assertEquals(listOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME), it.columnNames.toList())
            assertTrue(it.moveToFirst())
            assertEquals(5, it.getLong(0))
        }
        assertEquals("application/vnd.android.package-archive", resolver.getType(uri))
        assertArrayEquals("12345".toByteArray(), read(uri))
    }

    @Test
    fun servesTheCacheAndSystemFiles() {
        val cached = File(context.cacheDir, "provider-test.png").apply { writeText("x") }
        try {
            assertArrayEquals("x".toByteArray(), read(uri(cached)))
            assertEquals("image/png", resolver.getType(uri(cached)))
        } finally {
            cached.delete()
        }
        val ownApk = InstalledApk.baseApk(context, context.packageName)
        resolver.openFileDescriptor(uri(ownApk), "r").use { assertEquals(ownApk.length(), checkNotNull(it).statSize) }
    }

    @Test
    fun keepsAppDataPrivate() {
        assertTrue(secret.isFile)
        val up = "/..".repeat(external.path.count { it == '/' })
        val files = listOf(
            secret,
            File("/data/data/${context.packageName}/shared_prefs/${secret.name}"),
            File("/data/user/0/${context.packageName}/shared_prefs/${secret.name}"),
            File(external.path + up + secret.path),
            File(context.cacheDir, "../shared_prefs/${secret.name}"),
            File("/proc/self/maps"),
            File("/proc/self/root${secret.path}"),
        )
        for (file in files) assertRefused(uri(file), file.path)
    }

    @Test
    fun doesNotFollowLinksToAppData() {
        // Shared storage can't hold a link on most devices, the cache folder always can.
        for (dir in listOf(external, context.cacheDir)) {
            val link = File(dir, "provider-link.xml")
            link.delete()
            if (runCatching { Os.symlink(secret.path, link.path) }.isFailure) continue
            try {
                assertRefused(uri(link), secret.path)
            } finally {
                link.delete()
            }
        }
    }

    @Test
    fun isReadOnly() {
        val file = File(external, "a.txt").apply { writeText("12345") }
        val uri = uri(file)
        for (mode in listOf("w", "rw", "rwt", "wa")) {
            assertThrows(mode, FileNotFoundException::class.java) { resolver.openFileDescriptor(uri, mode) }
        }
        assertThrows(UnsupportedOperationException::class.java) { resolver.delete(uri, null, null) }
        assertThrows(UnsupportedOperationException::class.java) { resolver.insert(uri, null) }
        assertThrows(UnsupportedOperationException::class.java) { resolver.update(uri, ContentValues(), null, null) }
        assertEquals("12345", file.readText())
    }

    @Test
    fun refusesMalformedUris() {
        for (path in listOf("", "/", "/%%%", "/AAAA", "/_w", "/AAAA/x.apk", "/%00")) assertRefused(raw(path))
        assertRefused(uri(external))
        assertRefused(uri(File("/")))
        assertRefused(uri(File(external, "missing.apk")), external.path)
    }

    @Test
    fun typeOfUnknownFiles() {
        for (name in listOf("noextension", "x.qqq", "x.")) {
            assertEquals(name, "application/octet-stream", resolver.getType(uri(File(external, name).apply { writeText("x") })))
        }
    }
}
