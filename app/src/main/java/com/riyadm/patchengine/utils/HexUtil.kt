package com.riyadm.patchengine.utils

object HexUtil {

    private const val DIGITS = "0123456789abcdef"

    /** Two lower-case digits per byte; null when there are no bytes. */
    @JvmStatic
    fun bytesToHexString(src: ByteArray?): String? {
        if (src == null || src.isEmpty()) return null
        val hex = StringBuilder(src.size * 2)
        for (byte in src) {
            val value = byte.toInt()
            hex.append(DIGITS[value shr 4 and 0xf]).append(DIGITS[value and 0xf])
        }
        return hex.toString()
    }
}
