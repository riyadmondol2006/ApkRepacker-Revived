package com.riyadm.apkrepacker.search

/** How many bytes from the start of a file [isBinaryFormat] looks at. */
internal const val BINARY_HEAD_SIZE = 12

/**
 * Whether a file starting with [head] is an image, an archive, a dex, a native library, a font or
 * compiled Android XML: the text search skips those and a replace never rewrites them, whatever
 * their name. A file that merely contains NUL bytes is not binary.
 *
 * `is_binary_format` in native/patchscan/src/scan.rs applies the same rule for the native filter;
 * both must stay the same.
 */
internal fun isBinaryFormat(head: ByteArray): Boolean = when {
    head.has(0, "RIFF") -> head.has(8, "WEBP")
    head.has(0, "dex\n") -> head.has(7, "\u0000")
    else -> SIGNATURES.any { head.has(0, it) }
}

/** Signatures at the start of a file, one character per byte. */
private val SIGNATURES = listOf(
    "\u0089PNG\r\n\u001A\n",
    "\u00FF\u00D8\u00FF", // JPEG
    "GIF87a",
    "GIF89a",
    "PK\u0003\u0004", // ZIP, APK, JAR
    "\u007FELF",
    "\u0000\u0001\u0000\u0000", // TrueType
    "OTTO", // OpenType
    "wOFF",
    "wOF2",
    "\u0003\u0000\u0008\u0000", // compiled Android XML
    "\u0002\u0000\u000C\u0000", // compiled resource table
)

private fun ByteArray.has(offset: Int, signature: String): Boolean =
    size >= offset + signature.length && signature.indices.all { this[offset + it] == signature[it].code.toByte() }
