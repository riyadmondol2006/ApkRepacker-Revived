package com.riyadm.apkrepacker.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

/** Which files the app's FileProvider gives away. */
class SharedFilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var data: File
    private lateinit var shared: File
    private lateinit var work: File
    private lateinit var policy: SharedFilePolicy

    @Before
    fun setUp() {
        val root = folder.root.canonicalFile
        data = File(root, "data/app")
        shared = File(root, "storage")
        work = shared
        policy = SharedFilePolicy("com.example.app", listOf(data, File(root, "protected/app")), File(data, "cache")) { work }
    }

    private fun file(dir: File, path: String) = File(dir, path).apply { parentFile!!.mkdirs(); writeText("secret") }

    @Test
    fun pathsSurviveTheUri() {
        val paths = listOf("/storage/emulated/0/A b/Größe#.APK", "/a/%2F?&", "/", "/\uD83D\uDE00/~~x==/base.apk", "/" + "long/".repeat(100))
        for (path in paths) {
            val segment = SharedFilePath.encode(File(path))
            assertTrue(segment, segment.all { it.isLetterOrDigit() || it in "-_" })
            assertEquals(File(path), SharedFilePath.decode(segment))
        }
    }

    @Test
    fun malformedPathsLeadNowhere() {
        // "AAAA" is three zero bytes, "_w" not UTF-8, the last one a relative path.
        for (segment in listOf("", "%%%", "A", "AAAA", "_w", "a b", "ä", "ZGF0YS9h")) {
            assertNull(segment, SharedFilePath.decode(segment)?.let(policy::resolve))
        }
        assertNull(policy.resolve(File("/a\u0000b")))
    }

    @Test
    fun servesWhatIsNotTheAppsOwn() {
        val apk = file(shared, "A b/Größe#.APK")
        assertEquals(apk, policy.resolve(apk))
        assertEquals(apk, policy.resolve(File(shared, "x/../A b/./Größe#.APK").also { File(shared, "x").mkdirs() }))
        // A neighbour of the data folder with a similar name.
        val neighbour = file(data.parentFile!!, "app2/base.apk")
        assertEquals(neighbour, policy.resolve(neighbour))
    }

    @Test
    fun servesOnlyFiles() {
        assertNull(policy.resolve(shared.apply { mkdirs() }))
        assertNull(policy.resolve(File(shared, "missing")))
        assertNull(policy.resolve(File("/")))
    }

    @Test
    fun keepsAppDataPrivate() {
        val secret = file(data, "shared_prefs/x.xml")
        assertNull(policy.resolve(secret))
        assertNull(policy.resolve(File(shared.apply { mkdirs() }, "../data/app/shared_prefs/x.xml")))
        val link = File(shared, "link.xml")
        Files.createSymbolicLink(link.toPath(), secret.toPath())
        assertNull(policy.resolve(link))
        val linkedDir = File(shared, "dir")
        Files.createSymbolicLink(linkedDir.toPath(), data.toPath())
        assertNull(policy.resolve(File(linkedDir, "shared_prefs/x.xml")))
        assertNull(policy.resolve(file(data, "files/x")))
        assertNull(policy.resolve(file(folder.root.canonicalFile, "protected/app/files/x")))
        // Out of the cache and back in again.
        assertNull(policy.resolve(File(data, "cache/../shared_prefs/x.xml").also { File(data, "cache").mkdirs() }))
        assertNull(policy.resolve(file(data, "cache2/x")))
    }

    @Test
    fun servesTheCache() {
        val apk = file(data, "cache/updates/app.apk")
        assertEquals(apk, policy.resolve(apk))
    }

    @Test
    fun servesAWorkFolderInsideTheData() {
        val output = file(data, "files/output/a.apk")
        assertNull(policy.resolve(output))
        work = File(data, "files")
        assertEquals(output, policy.resolve(output))
        assertNull(policy.resolve(file(data, "databases/x.db")))
        assertNull(policy.resolve(file(data, "shared_prefs/x.xml")))
    }

    @Test
    fun aWorkFolderNeverOpensThePreferences() {
        val secret = file(data, "shared_prefs/x.xml")
        val database = file(data, "databases/x.db")
        for (folder in listOf(data, data.parentFile!!, File(data, "shared_prefs"), File("/"), File(""))) {
            work = folder
            assertNull("$folder", policy.resolve(secret))
            assertNull("$folder", policy.resolve(database))
        }
    }

    @Test
    fun knowsTheOtherNamesOfTheDataFolder() {
        val own = listOf(
            "/data/data/com.example.app", "/data/data/com.example.app/shared_prefs/x.xml",
            "/data/user/0/com.example.app/files/x", "/data/user/12/com.example.app/files/x", "/data/user_de/0/com.example.app/x",
        )
        for (path in own) assertTrue(path, policy.isAppData(File(path)))
        val other = listOf(
            "/data/app/~~a==/com.example.app-b==/base.apk", "/data/data/com.example.app2/x", "/data/data/comXexample.app/x",
            "/storage/emulated/0/Android/data/com.example.app/files/x", "/data/local/tmp/com.example.app/x",
        )
        for (path in other) assertFalse(path, policy.isAppData(File(path)))
    }

    @Test
    fun refusesSystemInterfaces() {
        for (path in listOf("/proc/self/maps", "/proc/version", "/dev/null", "/sys/kernel/uevent_seqnum")) {
            assertNull(path, policy.resolve(File(path)))
        }
        val link = File(shared.apply { mkdirs() }, "maps")
        Files.createSymbolicLink(link.toPath(), File("/proc/self/maps").toPath())
        assertNull(policy.resolve(link))
    }
}
