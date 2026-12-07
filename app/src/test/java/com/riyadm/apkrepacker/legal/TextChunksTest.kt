package com.riyadm.apkrepacker.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The pieces must read exactly like the original license text, with no line lost or added. */
class TextChunksTest {

    private fun assertRoundTrip(text: String) {
        val pieces = TextChunks.split(text)
        assertEquals(text.removeSuffix("\n"), pieces.joinToString("\n").removeSuffix("\n"))
        assertTrue(pieces.all { it.length < 20_000 })
    }

    @Test
    fun shortTextIsOnePiece() {
        assertEquals(listOf("MIT License\n\nCopyright"), TextChunks.split("MIT License\n\nCopyright"))
    }

    @Test
    fun longParagraphsRoundTrip() {
        val paragraph = (1..40).joinToString("\n") { "line $it of a paragraph with some words in it" }
        assertRoundTrip((1..30).joinToString("\n\n") { "Section $it\n$paragraph" })
        assertRoundTrip((1..30).joinToString("\n\n\n") { paragraph })
    }

    @Test
    fun everyLicenseFileRoundTrips() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "third_party").isDirectory }
        val files = File(root, "third_party").walk().filter { it.isFile && it.extension == "txt" }.toList()
        assertTrue(files.isNotEmpty())
        files.forEach { assertRoundTrip(it.readText()) }
    }
}
