package com.riyadm.patchengine.parser

import com.riyadm.patchengine.trimBlanks
import java.io.InputStream

/** A line of patch.txt with its number, counted from 1. */
internal class PatchLine(val number: Int, val raw: String) {

    val text: String = raw.trimBlanks()

    val isBlank: Boolean get() = text.isEmpty()

    /** Only where the format allows comments: `#` is ordinary text in values and blocks. */
    val isComment: Boolean get() = text.startsWith("#")
}

/** The lines of patch.txt (UTF-8, ended by LF, CR LF or CR), read one after the other with a look ahead. */
internal class PatchLines(input: InputStream) {

    private val lines: List<PatchLine> = input.bufferedReader().readLines()
        .mapIndexed { index, line -> PatchLine(index + 1, if (index == 0) line.removePrefix(BOM) else line) }

    private var position = 0

    /** The next line, which stays the next one; null at the end of the file. */
    fun peek(): PatchLine? = lines.getOrNull(position)

    fun next(): PatchLine? = peek()?.also { position++ }

    /** Skips the lines that match [condition] and returns the first one that doesn't, as [peek] does. */
    fun skipWhile(condition: (PatchLine) -> Boolean): PatchLine? {
        while (peek()?.let(condition) == true) position++
        return peek()
    }

    private companion object {
        const val BOM = "\uFEFF"
    }
}
