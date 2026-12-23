package com.riyadm.apkrepacker.signing

import com.android.apksig.apk.ApkUtils
import com.android.apksig.util.DataSink
import com.android.apksig.util.DataSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.NavigableMap
import java.util.TreeMap

/**
 * An APK as apksig should see it, so that every uncompressed entry gets the alignment asked for.
 *
 * apksig aligns an uncompressed entry to the multiple noted in the entry's own alignment field, and
 * uses the multiple set in `ApkSigner.Builder` only if there is no such field. An APK that an older
 * apksigner signed before notes 4 KB for its native libraries: signed again as it is, they would
 * miss the 16 KB boundaries that devices with 16 KB pages need. So this source shows a sufficient
 * multiple in place of a wrong one. The input file itself stays as it is.
 */
internal class RealignedApk private constructor(
    private val apk: DataSource,
    /** The bytes that differ from [apk], by offset. */
    private val changes: NavigableMap<Long, Byte>,
) : DataSource {

    override fun size(): Long = apk.size()

    override fun copyTo(offset: Long, size: Int, dest: ByteBuffer) {
        val start = dest.position()
        apk.copyTo(offset, size, dest)
        changes.subMap(offset, offset + size).forEach { (position, value) ->
            dest.put(start + (position - offset).toInt(), value)
        }
    }

    override fun getByteBuffer(offset: Long, size: Int): ByteBuffer {
        val buffer = ByteBuffer.allocate(size)
        copyTo(offset, size, buffer)
        buffer.flip()
        return buffer
    }

    override fun feed(offset: Long, size: Long, sink: DataSink) {
        val buffer = ByteBuffer.allocate(minOf(size, CHUNK_SIZE).toInt())
        var position = offset
        while (position < offset + size) {
            val count = minOf(offset + size - position, CHUNK_SIZE).toInt()
            buffer.clear()
            copyTo(position, count, buffer)
            buffer.flip()
            sink.consume(buffer)
            position += count
        }
    }

    override fun slice(offset: Long, size: Long): DataSource = RealignedApk(
        apk.slice(offset, size),
        changes.subMap(offset, offset + size).mapKeysTo(TreeMap()) { (position, _) -> position - offset },
    )

    companion object {
        private const val CHUNK_SIZE = 64 * 1024L

        /** Alignment of every uncompressed entry that isn't a native library. */
        private const val DEFAULT_ALIGNMENT = 4

        private const val ALIGNMENT_FIELD_ID = 0xd935
        private const val METHOD_STORED = 0
        private const val CENTRAL_HEADER_SIZE = 46
        private const val LOCAL_HEADER_SIZE = 30

        /** [apk] with the `.so` files at multiples of [libraryAlignment] bytes once apksig has written it. */
        fun of(apk: DataSource, libraryAlignment: Int): DataSource {
            val changes = try {
                findChanges(apk, libraryAlignment)
            } catch (_: Exception) {
                // Not a sound zip file. apksig says so in better words than this class could.
                return apk
            }
            return if (changes.isEmpty()) apk else RealignedApk(apk, changes)
        }

        private fun findChanges(apk: DataSource, libraryAlignment: Int): TreeMap<Long, Byte> {
            val changes = TreeMap<Long, Byte>()
            val sections = ApkUtils.findZipSections(apk)
            val directory = apk.read(sections.zipCentralDirectoryOffset, sections.zipCentralDirectorySizeBytes.toInt())
            repeat(sections.zipCentralDirectoryRecordCount) {
                val record = directory.position()
                val nameLength = directory.uint16(record + 28)
                if (directory.uint16(record + 10) == METHOD_STORED) {
                    val name = ByteArray(nameLength) { directory.get(record + CENTRAL_HEADER_SIZE + it) }.decodeToString()
                    val alignment = if (name.endsWith(".so")) libraryAlignment else DEFAULT_ALIGNMENT
                    val localHeader = directory.getInt(record + 42).toLong() and 0xffffffffL
                    findTooSmallMultiple(apk, localHeader, alignment)?.let { position ->
                        changes[position] = alignment.toByte()
                        changes[position + 1] = (alignment shr 8).toByte()
                    }
                }
                val extraAndComment = directory.uint16(record + 30) + directory.uint16(record + 32)
                directory.position(record + CENTRAL_HEADER_SIZE + nameLength + extraAndComment)
            }
            return changes
        }

        /** Offset of the multiple in the entry's alignment field, if there is one that [alignment] doesn't divide. */
        private fun findTooSmallMultiple(apk: DataSource, localHeader: Long, alignment: Int): Long? {
            val header = apk.read(localHeader, LOCAL_HEADER_SIZE)
            val extraStart = localHeader + LOCAL_HEADER_SIZE + header.uint16(26)
            val extra = apk.read(extraStart, header.uint16(28))
            // A sequence of fields: 16 bit id, 16 bit size, data. The data of the alignment field
            // starts with the multiple.
            var field = 0
            while (field + 4 <= extra.limit()) {
                val size = extra.uint16(field + 2)
                if (field + 4 + size > extra.limit()) return null
                if (extra.uint16(field) == ALIGNMENT_FIELD_ID) {
                    if (size < 2) return null
                    val multiple = extra.uint16(field + 4)
                    val sufficient = multiple != 0 && multiple % alignment == 0
                    return if (sufficient) null else extraStart + field + 4
                }
                field += 4 + size
            }
            return null
        }

        private fun DataSource.read(offset: Long, size: Int): ByteBuffer =
            getByteBuffer(offset, size).order(ByteOrder.LITTLE_ENDIAN)

        private fun ByteBuffer.uint16(index: Int): Int = getShort(index).toInt() and 0xffff
    }
}
