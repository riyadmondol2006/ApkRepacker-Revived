package com.riyadm.patchengine.utils

import java.io.Closeable
import java.io.File
import java.io.IOException

/** Kept free when a file is written, for what other threads write at the same time. */
private const val SPARE_BYTES = 4L * 1024 * 1024

/**
 * Overwrites an existing file. Writing empties it first, so on a full storage it would be lost:
 * then it is left alone and the call fails.
 */
@Throws(IOException::class)
internal fun File.replaceContent(bytes: ByteArray) {
    // A storage that doesn't tell its size says 0 for both.
    if (totalSpace > 0 && usableSpace < bytes.size + SPARE_BYTES) throw IOException("No space left")
    writeBytes(bytes)
}

object IOUtil {

    /** For cleaning up after reading, when a failure to close no longer matters. */
    @JvmStatic
    fun closeQuietly(c: Closeable?) {
        try {
            c?.close()
        } catch (_: IOException) {
            // Everything that was needed has been read.
        }
    }
}
