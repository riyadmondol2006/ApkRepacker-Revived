package com.riyadm.apkrepacker.search

import com.riyadm.apkrepacker.ide.editor.text.CharsetDetector
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** The text of a file, with what is needed to write a changed text back in the same form. */
internal class DecodedText(val text: String, private val charset: Charset, private val bom: ByteArray) {

    /**
     * The file content for [newText], byte order mark included.
     *
     * @throws CharacterCodingException if the charset can't express [newText]
     */
    fun encode(newText: String): ByteArray {
        val encoded = charset.newEncoder().encode(CharBuffer.wrap(newText))
        return bom.copyOf(bom.size + encoded.remaining()).also { encoded.get(it, bom.size, encoded.remaining()) }
    }
}

/**
 * How search and replace read a file as text: its byte order mark decides, then strict UTF-8, then
 * the charset detector's guess if it holds up, and at last ISO-8859-1, which maps every byte. No
 * choice ever loses a byte: a charset is only taken when the whole file decodes without errors.
 */
internal object TextDecoding {

    private class ByteOrderMark(val charset: Charset, vararg bytes: Int) {
        val bytes = ByteArray(bytes.size) { bytes[it].toByte() }

        fun startsFile(head: ByteArray) = head.size >= bytes.size && bytes.indices.all { head[it] == bytes[it] }
    }

    private val BYTE_ORDER_MARKS = listOf(
        ByteOrderMark(Charsets.UTF_8, 0xEF, 0xBB, 0xBF),
        ByteOrderMark(Charsets.UTF_16LE, 0xFF, 0xFE),
        ByteOrderMark(Charsets.UTF_16BE, 0xFE, 0xFF),
    )
    private val NO_MARK = ByteOrderMark(Charsets.UTF_8)

    private fun markOf(head: ByteArray) = BYTE_ORDER_MARKS.find { it.startsFile(head) } ?: NO_MARK

    fun decode(content: ByteArray): DecodedText {
        // By far the most common case, and much cheaper than a strict decoder.
        if (content.all { it >= 0 }) return DecodedText(String(content, Charsets.ISO_8859_1), Charsets.UTF_8, NO_MARK.bytes)

        val mark = markOf(content)
        val start = mark.bytes.size
        val length = content.size - start

        fun decodeAs(charset: Charset): String? = try {
            charset.newDecoder().decode(ByteBuffer.wrap(content, start, length)).toString()
        } catch (e: CharacterCodingException) {
            null
        }

        fun DecodedText.givesSameBytes() = try {
            encode(text).contentEquals(content)
        } catch (e: CharacterCodingException) {
            false
        }

        decodeAs(mark.charset)?.let { return DecodedText(it, mark.charset, mark.bytes) }
        guessCharset(ByteArrayInputStream(content, start, length))?.let { guess ->
            decodeAs(guess)?.let { DecodedText(it, guess, mark.bytes) }?.takeIf { it.givesSameBytes() }?.let { return it }
        }
        return DecodedText(String(content, start, length, Charsets.ISO_8859_1), Charsets.ISO_8859_1, mark.bytes)
    }

    /**
     * Runs [read] on the text of a file too big to load, choosing the charset as [decode] does. A
     * wrong charset only shows while reading, so [read] may run again from the start with the next
     * one; the result of the last run counts.
     */
    fun <T : Any> readLarge(file: File, head: ByteArray, read: (BufferedReader) -> T): T {
        val mark = markOf(head)

        fun open() = FileInputStream(file).apply { channel.position(mark.bytes.size.toLong()) }

        fun readAs(charset: Charset): T? = try {
            InputStreamReader(open(), charset.newDecoder()).buffered().use(read)
        } catch (e: CharacterCodingException) {
            null
        }

        return readAs(mark.charset)
            ?: open().use(::guessCharset)?.let(::readAs)
            ?: open().bufferedReader(Charsets.ISO_8859_1).use(read)
    }

    /**
     * The detector's guess, or null if this device has no such charset or can't write it. UTF-16 is
     * never believed: without a byte order mark the detector sees it in short texts of one-byte
     * charsets, and nearly every file of an even size decodes as UTF-16 without an error.
     */
    private fun guessCharset(content: InputStream): Charset? = try {
        // One at a time: every detector fills the same static tables again when it's created.
        val name = synchronized(CharsetDetector) { CharsetDetector.detect(content.buffered()) }
        Charset.forName(name).takeIf { it.canEncode() && !it.name().startsWith("UTF-16") && !it.name().startsWith("UTF-32") }
    } catch (e: RuntimeException) {
        null
    }
}
