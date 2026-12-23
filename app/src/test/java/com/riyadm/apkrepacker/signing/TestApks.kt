package com.riyadm.apkrepacker.signing

import com.riyadm.apkrepacker.apktool.ApktoolLogListener
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.logging.Level
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Small APKs for the signing tests, and a look at the bytes of what came out. */
internal object TestApks {

    val LIBRARY = ByteArray(5000) { (it * 7).toByte() }
    val RESOURCES = ByteArray(333) { it.toByte() }

    /** An APK with an uncompressed library and `resources.arsc`, each at an unaligned offset. */
    fun create(file: File, minSdk: Int = 21, targetSdk: Int? = 34, libraryExtra: ByteArray? = null): File {
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(manifest(minSdk, targetSdk))
            zip.closeEntry()
            zip.store("assets/a", ByteArray(3))
            zip.store("resources.arsc", RESOURCES)
            zip.store("lib/arm64-v8a/libx.so", LIBRARY, libraryExtra)
            zip.putNextEntry(ZipEntry("lib/arm64-v8a/libpacked.so"))
            zip.write(LIBRARY)
            zip.closeEntry()
        }
        return file
    }

    private fun ZipOutputStream.store(name: String, data: ByteArray, extraField: ByteArray? = null) {
        putNextEntry(
            ZipEntry(name).apply {
                method = ZipEntry.STORED
                size = data.size.toLong()
                crc = CRC32().apply { update(data) }.value
                if (extraField != null) extra = extraField
            },
        )
        write(data)
        closeEntry()
    }

    /** Offset of the entry's data in the file, from its local header. */
    fun dataOffset(apk: File, name: String): Int {
        val bytes = ByteBuffer.wrap(apk.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val end = (bytes.limit() - 22 downTo 0).first { bytes.getInt(it) == 0x06054b50 }
        var record = bytes.getInt(end + 16)
        repeat(bytes.getShort(end + 10).toInt()) {
            val nameLength = bytes.getShort(record + 28).toInt()
            if (String(bytes.array(), record + 46, nameLength) == name) {
                val local = bytes.getInt(record + 42)
                return local + 30 + bytes.getShort(local + 26) + bytes.getShort(local + 28)
            }
            record += 46 + nameLength + bytes.getShort(record + 30) + bytes.getShort(record + 32)
        }
        error("no entry $name")
    }

    /** `<manifest><uses-sdk android:minSdkVersion=".." android:targetSdkVersion=".."/></manifest>` in binary form. */
    private fun manifest(minSdk: Int, targetSdk: Int?): ByteArray {
        val strings = listOf("minSdkVersion", "targetSdkVersion", "manifest", "uses-sdk")
        val pool = strings.map { text -> bytes { short(text.length); text.forEach { short(it.code) }; short(0) } }
        val data = pool.reduce(ByteArray::plus).let { it + ByteArray((4 - it.size % 4) % 4) }
        val stringsStart = 28 + 4 * strings.size
        val attributes = listOfNotNull(0 to minSdk, targetSdk?.let { 1 to it })

        val chunks = listOf(
            bytes {
                short(0x0001); short(28); int(stringsStart + data.size)
                int(strings.size); int(0); int(0); int(stringsStart); int(0)
                pool.runningFold(0) { offset, string -> offset + string.size }.dropLast(1).forEach { int(it) }
                write(data)
            },
            bytes { short(0x0180); short(8); int(16); int(0x0101020c); int(0x01010270) },
            startElement(2, emptyList()),
            startElement(3, attributes),
            endElement(3),
            endElement(2),
        )
        return bytes { short(0x0003); short(8); int(8 + chunks.sumOf { it.size }); chunks.forEach { write(it) } }
    }

    private fun startElement(name: Int, attributes: List<Pair<Int, Int>>) = bytes {
        short(0x0102); short(16); int(36 + 20 * attributes.size); int(1); int(-1)
        int(-1); int(name); short(20); short(20); short(attributes.size); short(0); short(0); short(0)
        attributes.forEach { (attribute, value) -> int(-1); int(attribute); int(-1); short(8); short(0x1000); int(value) }
    }

    private fun endElement(name: Int) = bytes { short(0x0103); short(16); int(24); int(1); int(-1); int(-1); int(name) }

    private fun bytes(write: ByteArrayOutputStream.() -> Unit): ByteArray = ByteArrayOutputStream().apply(write).toByteArray()

    private fun ByteArrayOutputStream.short(value: Int) {
        write(value)
        write(value shr 8)
    }

    private fun ByteArrayOutputStream.int(value: Int) {
        short(value)
        short(value shr 16)
    }
}

/** The app's environment without Android: settings as given, the test key from the app's assets. */
internal class TestEnvironment(
    private val custom: KeySettings? = null,
    var switches: SchemeSwitches = SchemeSwitches(v1 = true, v2 = true, v3 = true, v4 = false),
) : SigningEnvironment {

    override fun schemeSwitches() = switches

    override fun customKey() = custom

    override fun testKey(): SigningKey = SigningKey.fromPkcs8(
        File(ASSETS, SigningEnvironment.TEST_KEY).inputStream(),
        File(ASSETS, SigningEnvironment.TEST_CERTIFICATE).inputStream(),
    )

    override fun text(id: Int, vararg args: Any) = "$id ${args.joinToString()}"

    companion object {
        /** Tests run in the root folder or in app/, depending on what starts them. */
        val ASSETS = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    }
}

internal class RecordingLog : ApktoolLogListener {
    val lines = ArrayList<Pair<Level, String>>()

    fun of(level: Level) = lines.filter { it.first == level }.map { it.second }

    override fun onLog(level: Level, message: String) {
        lines += level to message
    }
}
