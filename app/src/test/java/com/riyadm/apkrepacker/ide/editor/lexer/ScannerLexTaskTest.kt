package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.LexTask
import com.riyadm.codeeditor.util.Lexer
import com.riyadm.codeeditor.util.NonProgLexTask
import com.riyadm.codeeditor.util.Pair
import com.riyadm.codeeditor.util.lex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.management.ManagementFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

/** What holds for every language and every text. */
class ScannerLexTaskTest {

    private val texts = (SPECIFIED_CASES + MORE_CASES).map { it.text }

    private fun tasks(): List<LexTask> = listOf(
        SmaliLexTask(), JavaLexTask(), CppLexTask(), JavascriptLexTask(), CssLexTask(), XmlLexTask(), HtmlLexTask(),
        JsonLexTask(),
    )

    @Test
    fun emptyTextHasNoSpans() {
        for (task in tasks() + NonProgLexTask.instance) assertTrue(task.languageType, task.lex("").isEmpty())
    }

    @Test
    fun plainTextIsOneSpan() {
        val span = NonProgLexTask.instance.lex("a\nb").single()
        assertEquals(2, span.first)
        assertEquals(Lexer.NORMAL, span.second)
    }

    @Test
    fun languagesColourAndListNoKeywords() {
        for (task in tasks()) {
            assertTrue(task.languageType, task.language.isProgLang)
            assertEquals(task.languageType, 0, task.language.keywords.size)
        }
    }

    /** G1, also with the line breaks of Windows. */
    @Test
    fun anyPrefixIsCovered() {
        for (task in tasks()) {
            for (text in texts + texts.map { it.replace("\n", "\r\n") }) {
                for (end in 0..text.length) {
                    val prefix = text.substring(0, end)
                    assertCovers(prefix, task.lex(prefix))
                }
            }
        }
    }

    @Test
    fun junkIsCovered() {
        val random = Random(1)
        val fragments = texts.flatMap { it.split(Regex("(?<=\\W)|(?=\\W)")) }.distinct()
        for (task in tasks()) {
            repeat(3000) {
                val text = buildString { repeat(random.nextInt(30)) { append(fragments.random(random)) } }
                assertCovers(text, task.lex(text))
            }
            repeat(300) {
                val text = randomChars(random, random.nextInt(100))
                assertCovers(text, task.lex(text))
            }
        }
    }

    /** G2. Quadratic time would mean hours. */
    @Test(timeout = 600_000)
    fun largeTextsTakeLinearTime() {
        val samples = listOf("a \"b\n", "/* ").map { it.repeat(LARGE / it.length) } + randomChars(Random(2), LARGE)
        for (task in tasks()) {
            for (text in samples) assertLinearTime(task, text, maxSeconds = 10)
        }
    }

    /** Beginnings of things that never end, which invite a scanner to look for the end again and again. */
    @Test(timeout = 600_000)
    fun unfinishedConstructsTakeLinearTime() {
        val beginnings = listOf(
            // literals and comments
            "\"", "'", "`", "\"\\\n", "\\\"", "\\'", "'\\\n", "\"\"\"\n", "R\"", "R\"(", "R\"a(", "u8'", "/*/", "//", "'a:",
            "/[", "/", "=/[", "`\${", "`\${'", "\\", "\\u", "\\\\", "a\\", "url(", "url(\"", "url( ",
            // markup
            "<!--", "<?", "<![CDATA[", "<!DOCTYPE \"", "<!DOCTYPE [", "<a ", "<a b=\"", "<a b='<a b=\"", "<a b=\"\n<a b='",
            "<script>", "</", "</script", "</a",
            // directives
            "#/*", "#/**/", "\n#/**/\\\n", "#\"", ".end ", ".end", "import a", "package;", "@", "@a ", "!", "! ",
            // brackets, types, names and numbers
            "{", "[", "(", "(I", "([I", "[I", "(II[x", "La/", "(La/", "L", "I", "a ", "a(", "a:", ":", ":not", "{\"a\":", ",",
            "-", "->", "->1", "1.", "1e", "0x", "0x1.", "U+", ".", "..", " ", "\r", "\ud83d", "\ude00",
        )
        for (task in tasks()) {
            for (beginning in beginnings) assertLinearTime(task, beginning.repeat(LARGE / 20 / beginning.length), maxSeconds = 1)
        }
    }

    /** The limit is for the time on the processor, because others may keep the machine busy. */
    private fun assertLinearTime(task: LexTask, text: String, maxSeconds: Int) {
        val threads = ManagementFactory.getThreadMXBean()
        val start = threads.currentThreadCpuTime
        val spans = task.lex(text)
        val seconds = (threads.currentThreadCpuTime - start) / 1e9
        assertCovers(text, spans)
        assertTrue("${task.languageType} took $seconds s for ${text.take(20)}", seconds < maxSeconds)
    }

    /** G3 */
    @Test
    fun abortStopsARunAtOnce() {
        val line = "<a b=\"c\">d</a> 1;\n" // many spans in any language
        val text = line.repeat(LARGE / line.length)
        for (task in tasks()) {
            // the machine may be busy elsewhere when the abort comes, so take the best of some attempts
            val delays = generateSequence { nanosToAbort(task, text) }.take(20)
            assertTrue(task.languageType, delays.any { it < TimeUnit.MILLISECONDS.toNanos(50) })

            val sample = texts.joinToString("\n")
            assertEquals(typeLetters(tasks().first { it.languageType == task.languageType }.lex(sample)), typeLetters(task.lex(sample)))
        }
    }

    /** Time from the abort, which comes from another thread in the middle of a run, to the end of that run. */
    private fun nanosToAbort(task: LexTask, text: String): Long {
        val isRunning = CountDownLatch(1)
        var abortedAt = 0L
        val aborter = thread(isDaemon = true) {
            isRunning.await()
            abortedAt = System.nanoTime()
            task.abort()
        }
        val spans = object : ArrayList<Pair>() {
            override fun add(element: Pair): Boolean {
                if (size == 1000) isRunning.countDown()
                return super.add(element)
            }
        }
        task.lex(text, spans)
        val endedAt = System.nanoTime()
        assertTrue("${task.languageType} finds only ${spans.size} spans", spans.size > 1000)
        aborter.join()
        assertTrue("${task.languageType} was not aborted", spans.last().first < text.length - 1)
        return endedAt - abortedAt
    }

    /** All kinds of chars, half of them ASCII; surrogates come without their partner. */
    private fun randomChars(random: Random, length: Int) =
        String(CharArray(length) { random.nextInt(if (random.nextBoolean()) 0x80 else 0x10000).toChar() })

    private companion object {
        const val LARGE = 5 * 1024 * 1024
    }
}
