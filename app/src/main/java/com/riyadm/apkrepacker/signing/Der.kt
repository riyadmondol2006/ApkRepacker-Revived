package com.riyadm.apkrepacker.signing

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Just enough ASN.1 DER for what the app does with keys: building self-signed X.509 certificates,
 * reading the algorithm of PKCS#8 keys and the key protection of JKS key stores. Definite-length
 * encodings only, as DER requires.
 */
internal object Der {
    const val BOOLEAN = 0x01
    const val INTEGER = 0x02
    const val BIT_STRING = 0x03
    const val OCTET_STRING = 0x04
    const val NULL = 0x05
    const val OBJECT_IDENTIFIER = 0x06
    const val UTF8_STRING = 0x0c
    const val PRINTABLE_STRING = 0x13
    const val UTC_TIME = 0x17
    const val GENERALIZED_TIME = 0x18
    const val SEQUENCE = 0x30
    const val SET = 0x31

    fun tlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(content.size + 6)
        out.write(tag)
        val length = content.size
        if (length < 0x80) {
            out.write(length)
        } else {
            val bytes = BigInteger.valueOf(length.toLong()).toByteArray().dropWhile { it == 0.toByte() }
            out.write(0x80 or bytes.size)
            bytes.forEach { out.write(it.toInt()) }
        }
        out.write(content)
        return out.toByteArray()
    }

    fun sequence(vararg parts: ByteArray): ByteArray = tlv(SEQUENCE, concat(parts.asList()))

    fun sequence(parts: List<ByteArray>): ByteArray = tlv(SEQUENCE, concat(parts))

    fun set(vararg parts: ByteArray): ByteArray = tlv(SET, concat(parts.asList()))

    fun integer(value: BigInteger): ByteArray = tlv(INTEGER, value.toByteArray())

    fun integer(value: Long): ByteArray = integer(BigInteger.valueOf(value))

    fun nullValue(): ByteArray = byteArrayOf(NULL.toByte(), 0)

    fun octetString(bytes: ByteArray): ByteArray = tlv(OCTET_STRING, bytes)

    /** A BIT STRING of whole bytes (no unused bits). */
    fun bitString(bytes: ByteArray): ByteArray = tlv(BIT_STRING, byteArrayOf(0) + bytes)

    fun utf8String(value: String): ByteArray = tlv(UTF8_STRING, value.toByteArray(Charsets.UTF_8))

    fun printableString(value: String): ByteArray = tlv(PRINTABLE_STRING, value.toByteArray(Charsets.US_ASCII))

    /** `[n] EXPLICIT`: wraps a complete encoding. */
    fun explicit(tagNumber: Int, encoding: ByteArray): ByteArray = tlv(0xa0 or tagNumber, encoding)

    /** `[n] IMPLICIT` for a primitive type: replaces the tag of [encoding]. */
    fun implicitPrimitive(tagNumber: Int, encoding: ByteArray): ByteArray =
        tlv(0x80 or tagNumber, parse(encoding).content)

    fun objectIdentifier(dotted: String): ByteArray {
        val arcs = dotted.split('.').map { BigInteger(it) }
        require(arcs.size >= 2) { "Bad object identifier $dotted" }
        val out = ByteArrayOutputStream()
        writeBase128(out, arcs[0].multiply(BigInteger.valueOf(40)).add(arcs[1]))
        arcs.drop(2).forEach { writeBase128(out, it) }
        return tlv(OBJECT_IDENTIFIER, out.toByteArray())
    }

    /** UTCTime for 1950-2049 and GeneralizedTime otherwise, as RFC 5280 requires for validity dates. */
    fun time(date: Date): ByteArray {
        val year = utcFormat("yyyy").format(date).toInt()
        return if (year in 1950..2049) {
            tlv(UTC_TIME, utcFormat("yyMMddHHmmss'Z'").format(date).toByteArray(Charsets.US_ASCII))
        } else {
            generalizedTime(date)
        }
    }

    fun generalizedTime(date: Date): ByteArray =
        tlv(GENERALIZED_TIME, utcFormat("yyyyMMddHHmmss'Z'").format(date).toByteArray(Charsets.US_ASCII))

    private fun utcFormat(pattern: String) = SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }

    private fun writeBase128(out: ByteArrayOutputStream, value: BigInteger) {
        val groups = ArrayList<Int>()
        var rest = value
        do {
            groups += rest.toInt() and 0x7f
            rest = rest.shiftRight(7)
        } while (rest.signum() > 0)
        for (i in groups.indices.reversed()) out.write(groups[i] or if (i > 0) 0x80 else 0)
    }

    private fun concat(parts: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream(parts.sumOf { it.size })
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }

    /** One decoded element: its tag, its content and its complete encoding. */
    class Element(val tag: Int, val content: ByteArray, val encoded: ByteArray) {
        /** The elements inside a constructed element (SEQUENCE, SET, explicit tags). */
        fun children(): List<Element> {
            val list = ArrayList<Element>()
            var offset = 0
            while (offset < content.size) {
                val (element, next) = read(content, offset)
                list += element
                offset = next
            }
            return list
        }

        fun objectIdentifier(): String {
            if (tag != OBJECT_IDENTIFIER) throw IOException("Expected an OBJECT IDENTIFIER, found tag $tag")
            val arcs = ArrayList<BigInteger>()
            var value = BigInteger.ZERO
            for (b in content) {
                value = value.shiftLeft(7).or(BigInteger.valueOf((b.toInt() and 0x7f).toLong()))
                if (b.toInt() and 0x80 == 0) {
                    if (arcs.isEmpty()) {
                        val first = if (value < BigInteger.valueOf(80)) value.divide(BigInteger.valueOf(40)) else BigInteger.valueOf(2)
                        arcs += first
                        arcs += value.subtract(first.multiply(BigInteger.valueOf(40)))
                    } else {
                        arcs += value
                    }
                    value = BigInteger.ZERO
                }
            }
            return arcs.joinToString(".")
        }
    }

    /** Decodes the single element [bytes] holds (trailing bytes are an error). */
    fun parse(bytes: ByteArray): Element {
        val (element, end) = read(bytes, 0)
        if (end != bytes.size) throw IOException("Unexpected data after the DER element")
        return element
    }

    private fun read(bytes: ByteArray, start: Int): Pair<Element, Int> {
        if (start + 2 > bytes.size) throw IOException("Truncated DER element")
        val tag = bytes[start].toInt() and 0xff
        if (tag and 0x1f == 0x1f) throw IOException("High tag numbers are not supported")
        var offset = start + 1
        val first = bytes[offset++].toInt() and 0xff
        val length = if (first < 0x80) {
            first
        } else {
            val count = first and 0x7f
            if (count == 0 || count > 4 || offset + count > bytes.size) throw IOException("Bad DER length")
            var value = 0L
            repeat(count) { value = (value shl 8) or (bytes[offset++].toLong() and 0xff) }
            if (value > Int.MAX_VALUE) throw IOException("DER element too long")
            value.toInt()
        }
        val end = offset + length
        if (length < 0 || end > bytes.size) throw IOException("Truncated DER element")
        return Element(tag, bytes.copyOfRange(offset, end), bytes.copyOfRange(start, end)) to end
    }
}
