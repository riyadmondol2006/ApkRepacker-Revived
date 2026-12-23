package com.riyadm.patchengine.utils

import java.io.Closeable
import java.io.IOException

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
