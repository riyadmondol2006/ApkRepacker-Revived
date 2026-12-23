package com.riyadm.codeeditor.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The rows of a [Document]. Here rather than in the codeeditor module to run with the other JVM tests. */
class DocumentTest {

    /** Every char is one unit wide. Counts how many it had to measure. */
    private class Metrics(var width: Int, private val advance: Int = 1) : Document.TextFieldMetrics {
        var measured = 0

        override fun getAdvance(c: Char): Int {
            measured++
            return advance
        }

        override fun getRowWidth() = width
    }

    private fun document(text: String, width: Int? = null) = Document(width?.let { Metrics(it) }).apply {
        setWordWrap(width != null)
        setText(text)
    }

    /** `offset[size]` of each row. */
    private fun rowsOf(document: Document) =
        (0 until document.rowCount).joinToString(" ") { "${document.getRowOffset(it)}[${document.getRowSize(it)}]" }

    private fun assertRows(want: String, document: Document) = assertEquals(want, rowsOf(document))

    @Test
    fun rowsAreLinesWithoutWordWrap() {
        assertRows("0[1]", document("")) // D1
        assertRows("0[3] 3[3]", document("ab\ncd")) // D2
        assertRows("0[3] 3[1]", document("ab\n")) // D3
        assertRows("0[1] 1[1] 2[1]", document("\n\n"))
    }

    @Test
    fun wordsWrap() {
        assertRows("0[10] 10[5] 15[1]", document("aaaa bbbb cccc\n", 10)) // D4
        assertRows("0[8] 8[6] 14[5]", document("one two three four", 8)) // D5
        assertRows("0[8] 8[6] 14[5]", document("one\ttwo\tthree\tfour", 8))
    }

    @Test
    fun wordsWiderThanARowAreSplit() {
        val word = "a".repeat(12)
        assertRows("0[10] 10[5]", document("$word b", 10)) // D6
        assertRows("0[3] 3[10] 13[5]", document("ab $word c", 10)) // D7
        assertRows("0[10] 10[3] 13[10] 23[3]", document("$word\n$word", 10))
        assertRows("0[10] 10[10] 20[1]", document("a".repeat(20), 10))
    }

    @Test
    fun surrogatePairsStayTogether() {
        assertRows("0[3] 3[3]", document("abc\ud83d\ude00", 4)) // D8
        assertRows("0[4] 4[5]", document("\ud83d\ude00".repeat(4), 5))
        // halves without a partner are chars like others
        assertRows("0[4] 4[2]", document("\ude00\ud83d\ud83da\ud83d", 4))
    }

    /** A char can be wider than the whole row, such as a tab. It still gets a row. */
    @Test
    fun rowsHaveAtLeastOneChar() {
        val metrics = object : Document.TextFieldMetrics {
            override fun getAdvance(c: Char) = if (c == '\t') 9 else 1
            override fun getRowWidth() = 4
        }
        val document = Document(metrics)
        document.setWordWrap(true)
        document.setText("a\t\tb")
        assertRows("0[1] 1[1] 2[1] 3[2]", document)
    }

    @Test
    fun withoutUsableWidthRowsAreLines() {
        for (width in listOf(0, -5, 1)) assertRows("0[3] 3[3]", document("ab\ncd", width)) // D9
        assertRows("0[2] 2[1] 3[2] 5[1]", document("ab\ncd", 2))
    }

    @Test
    fun rowQueries() { // D10
        val document = document("ab\ncd")
        assertEquals("ab\n", document.getRow(0))
        assertEquals("cd\uffff", document.getRow(1))
        assertEquals(listOf(-1, 0, 0, 1, 1, -1), listOf(-1, 0, 2, 3, 5, 6).map { document.findRowNumber(it) })
        for (row in listOf(-1, 2)) {
            assertEquals(-1, document.getRowOffset(row))
            assertEquals(0, document.getRowSize(row))
            assertEquals("", document.getRow(row))
        }
    }

    @Test
    fun rowsFollowEditsAndUndo() { // D11
        val document = document("one two three four", 8)
        document.delete(8, 6, 0, true)
        assertRows("0[8] 8[5]", document)
        document.undo()
        assertRows("0[8] 8[6] 14[5]", document)
        document.redo()
        assertRows("0[8] 8[5]", document)
    }

    @Test
    fun aWordMovesUpWhenItGetsShortEnough() {
        val document = document("one two three", 8)
        assertRows("0[8] 8[6]", document)
        document.setText("one twoo three")
        assertRows("0[4] 4[5] 9[6]", document)
        document.delete(4, 1, 0, true)
        assertRows("0[8] 8[6]", document)
    }

    @Test
    fun settingsTakeEffect() {
        val metrics = Metrics(8)
        val document = Document(metrics)
        assertFalse(document.isWordWrap)
        document.setText("one two three four")
        assertRows("0[19]", document)
        document.setWordWrap(true)
        assertTrue(document.isWordWrap)
        assertRows("0[8] 8[6] 14[5]", document)

        val measured = metrics.measured
        document.setWordWrap(true)
        assertEquals(measured, metrics.measured)

        metrics.width = 14
        document.analyzeWordWrap()
        assertRows("0[14] 14[5]", document)
        document.setMetrics(Metrics(100))
        document.analyzeWordWrap()
        assertRows("0[19]", document)
    }

    @Test
    fun metricsAreOptionalWithoutWordWrap() { // D13
        val document = Document(null)
        assertRows("0[1]", document)
        document.setText("ab\ncd")
        document.insert("x\ny".toCharArray(), 1, 0, true)
        assertEquals("ax\nyb\ncd", document.toString())
        assertRows("0[3] 3[3] 6[3]", document)
        document.delete(1, 3, 0, true)
        assertRows("0[3] 3[3]", document)
        assertEquals(1, document.findRowNumber(3))
        while (document.canUndo()) document.undo()
        assertRows("0[3] 3[3]", document)
    }

    /** D12, with other line lengths and widths, wide chars and surrogates in between. */
    @Test
    fun anyEditGivesTheRowsOfAFreshAnalysis() {
        val random = Random(3)
        repeat(60) { round ->
            val width = if (round % 4 == 0) null else random.nextInt(2, 40)
            val document = document(randomText(random, random.nextInt(400)), width)
            var time = 0L
            repeat(100) { step ->
                time += random.nextLong(2_000_000_000) // some edits are merged into one undo step
                val length = document.textLength - 1
                when (random.nextInt(6)) {
                    0 -> document.undo()
                    1 -> document.redo()
                    2, 3 -> document.insert(randomText(random, random.nextInt(1, 200)).toCharArray(), random.nextInt(length + 1), time, true)
                    else -> if (length > 0) {
                        val offset = random.nextInt(length)
                        document.delete(offset, random.nextInt(1, 201).coerceAtMost(length - offset), time, true)
                    }
                }
                val text = document.subSequence(0, document.textLength - 1).toString()
                assertEquals("round $round, step $step, width $width: $text", rowsOf(document(text, width)), rowsOf(document))
            }
        }
    }

    private fun randomText(random: Random, length: Int) = buildString {
        val lineBreaksIn40 = listOf(0, 3, 12).random(random)
        repeat(length) {
            append(if (random.nextInt(40) < lineBreaksIn40) '\n' else "abcdefgh  \t\ud83d\ude00".random(random))
        }
    }

    @Test
    fun anEditMeasuresOnlyItsLine() {
        // Cyrillic, because the widths of ASCII chars are remembered
        val metrics = Metrics(20)
        val document = Document(metrics)
        document.setWordWrap(true)
        document.setText("слово и слово и слово\n".repeat(1000))
        val lineStart = 500 * 22
        for (edit in listOf<() -> Unit>(
            { document.insert("ы".toCharArray(), lineStart + 3, 0, true) },
            { document.delete(lineStart + 3, 1, 0, true) },
            { document.insert("слово\n".toCharArray(), lineStart, 0, true) },
            { document.delete(lineStart, 6, 0, true) },
        )) {
            metrics.measured = 0
            edit()
            assertTrue("${metrics.measured}", metrics.measured <= 25)
        }
    }

    /** Quadratic time would take minutes. */
    @Test(timeout = 60_000)
    fun largeEditsAreFast() {
        val lines = "some words on a line\n".repeat(100_000)
        for (width in listOf(null, 10)) {
            val document = document("", width)
            repeat(3) {
                document.insert(lines.toCharArray(), 0, it * 2_000_000_000L, true)
                document.delete(0, document.textLength - 1, it * 2_000_000_000L + 1, true)
                assertRows("0[1]", document)
                document.undo()
                assertEquals(if (width == null) 100_001 else 300_001, document.rowCount)
                document.redo()
            }
        }
    }

    private fun Document.toText() = subSequence(0, textLength - 1).toString()

    private fun Document.type(text: String, at: Int, time: Long) = insert(text.toCharArray(), at, time, true)

    @Test
    fun undoGivesBackWhatWasThere() {
        val document = document("abcdef")
        document.delete(0, 3, 2 * SECOND, true)
        document.type("x", 0, 4 * SECOND)
        document.undo()
        assertEquals("def", document.toText())
        document.type("y", 0, 6 * SECOND)
        document.undo()
        document.undo()
        assertEquals("abcdef", document.toText())
    }

    @Test
    fun quickDeletionsAreUndoneTogether() {
        val document = document("abcdef")
        for ((step, at) in listOf(5, 4, 3).withIndex()) document.delete(at, 1, SECOND + step, true)
        // Not next to the others.
        document.delete(1, 1, SECOND + 3, true)
        assertEquals("ac", document.toText())
        document.undo()
        assertEquals("abc", document.toText())
        document.undo()
        assertEquals("abcdef", document.toText())
    }

    @Test
    fun linesAreRightAfterAnUndo() {
        val document = document("abc\nd\ne\nf")
        document.delete(0, 3, SECOND, true)
        assertEquals(1, document.getLineOffset(1))
        assertEquals(3, document.getLineOffset(2))
        document.undo()
        assertEquals(4, document.getLineOffset(1))
        assertEquals(6, document.getLineOffset(2))
        assertEquals(2, document.findLineNumber(6))
    }

    /** Edits a second or more apart are steps of their own, which undo and redo go through one by one. */
    @Test
    fun undoAndRedoGoThroughEveryText() = repeat(20_000) { seed ->
        val random = Random(seed)
        val document = document(shortText(random))
        val texts = arrayListOf(document.toText())
        var now = 0
        repeat(12) { step ->
            when (random.nextInt(4)) {
                0 -> if (now > 0) document.undo().also { now-- }
                1 -> if (now < texts.lastIndex) document.redo().also { now++ }
                else -> {
                    edit(document, random, (step + 1) * 2 * SECOND)
                    while (texts.lastIndex > now) texts.removeAt(texts.lastIndex)
                    texts += document.toText()
                    now++
                }
            }
            assertEquals("seed $seed, step $step", texts[now], document.toText())
            assertLines("seed $seed, step $step", document)
        }
    }

    /** Quick edits may be merged into one step, but no step may lose or invent text. */
    @Test
    fun quickEditsCanAllBeUndoneAndRedone() = repeat(20_000) { seed ->
        val random = Random(seed)
        val document = document(shortText(random))
        val before = document.toText()
        var time = SECOND
        repeat(10) {
            if (random.nextInt(4) == 0) document.undo()
            time += if (random.nextInt(3) == 0) 2 * SECOND else 1
            edit(document, random, time)
        }
        val after = document.toText()
        while (document.canUndo()) document.undo()
        assertEquals("seed $seed", before, document.toText())
        while (document.canRedo()) document.redo()
        assertEquals("seed $seed", after, document.toText())
        assertLines("seed $seed", document)
    }

    private fun shortText(random: Random) =
        String(CharArray(3 + random.nextInt(10)) { if (random.nextInt(3) == 0) '\n' else 'a' + it })

    private fun edit(document: Document, random: Random, time: Long) {
        val length = document.textLength - 1
        val at = random.nextInt(length + 1)
        when {
            at == length || random.nextBoolean() -> document.type("x\ny".take(1 + random.nextInt(3)), at, time)
            else -> document.delete(at, 1 + random.nextInt(minOf(3, length - at)), time, true)
        }
    }

    private fun assertLines(message: String, document: Document) {
        val text = document.toText()
        val starts = listOf(0) + text.indices.filter { text[it] == '\n' }.map { it + 1 }
        assertEquals(message, starts, starts.indices.map { document.getLineOffset(it) })
        for (offset in 0..text.length) assertEquals(message, starts.count { it <= offset } - 1, document.findLineNumber(offset))
    }

    private companion object {
        const val SECOND = 1_000_000_000L
    }
}
