package com.riyadm.apkrepacker.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset

/** Line breaks and charsets, also of files that are streamed for their size. */
class SearchEncodingTest : SearchTestBase() {

    private val gbk = Charset.forName("GBK")
    private val chinese = "<string>设置 语言 应用程序</string>"

    @Test // Case 25
    fun allLineBreaks() {
        file("a.txt", "one\rtwo\r\nthree\n")
        assertMatch(search("two"), 2, 0, 3)
        assertMatch(search("three"), 3, 0, 5)
        assertEquals(listOf(1, 2, 3), search(TextQuery("^", regex = true)).lineNumbers())
        file("a.txt", "")
        assertNothing(search(TextQuery("^", regex = true)))
    }

    @Test // Case 26
    fun byteOrderMarkIsNotPartOfTheText() {
        file("a.xml", "\uFEFF<?xml version=\"1.0\"?>")
        val match = assertMatch(search(TextQuery("^<\\?xml", regex = true)), 1, 0, 5)
        assertEquals("<?xml version=\"1.0\"?>", match.line)
    }

    @Test // Case 27
    fun utf16() {
        file("a.txt", "\uFEFFa\nhello\n", Charsets.UTF_16LE)
        assertMatch(search("hello"), 2, 0, 5)
        file("a.txt", "\uFEFFa\nпривет\n", Charsets.UTF_16BE)
        assertMatch(search("привет"), 2, 0, 6)
    }

    @Test // Case 28
    fun detectedCharset() {
        file("a.xml", chinese, gbk)
        assertEquals(chinese, assertMatch(search("语言"), 1, 11, 13).line)
    }

    @Test // Case 29
    fun fallsBackToLatin1() {
        file("a.txt", "über premium", Charsets.ISO_8859_1)
        assertEquals("über premium", assertMatch(search("premium"), 1, 5, 12).line)
    }

    @Test
    fun detectionDoesNotDependOnThreads() {
        repeat(300) { file("f$it.xml", chinese, gbk) }
        assertEquals(300, search("语言").total)
    }

    @Test
    fun brokenTextAfterAByteOrderMark() {
        val broken = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hello é".toByteArray(Charsets.ISO_8859_1)
        file("a.txt", broken)
        assertEquals("hello é", assertMatch(search(TextQuery("^hello", regex = true)), 1, 0, 5).line)
    }

    /** A text over the 32 MB from which files are streamed: [filler] lines, then [last] without a line break. */
    private fun bigFile(name: String, filler: String, last: String, charset: Charset, start: String = ""): Int {
        val line = "$filler\n".toByteArray(charset)
        val block = ByteArray(line.size * 1000) { line[it % line.size] }
        val blocks = 33 * 1024 * 1024 / block.size + 1
        File(root, name).outputStream().use { out ->
            out.write(start.toByteArray(charset))
            repeat(blocks) { out.write(block) }
            out.write(last.toByteArray(charset))
        }
        return blocks * 1000 + 1
    }

    @Test
    fun bigFilesAreStreamed() {
        val filler = "    const-string v0, \"some text that is not looked for\""
        val lastUtf8 = bigFile("a.smali", filler, "  привет", Charsets.UTF_8)
        assertMatch(search("ПРИВЕТ"), lastUtf8, 2, 8)
        assertEquals(lastUtf8, search(TextQuery("text|привет", regex = true), maxMatches = 3).total)
        val lastUtf16 = bigFile("a.smali", filler, "  привет", Charsets.UTF_16LE, start = "\uFEFF")
        assertMatch(search("ПРИВЕТ"), lastUtf16, 2, 8)
        assertMatch(search(TextQuery("^    const.*", regex = true), maxMatches = 1).firstOnly(), 1, 0, filler.length)
    }

    private fun SearchOutcome.firstOnly() = SearchOutcome(matches, matches.size, files)

    @Test
    fun bigFilesInOtherCharsets() {
        val filler = "    <string name=\"some_name\">some text that is not looked for</string>"
        val lastGbk = bigFile("a.xml", filler, chinese, gbk)
        assertEquals(chinese, assertMatch(search("语言"), lastGbk, 11, 13).line)
        val lastLatin = bigFile("a.xml", filler, "über premium", Charsets.ISO_8859_1)
        assertEquals("über premium", assertMatch(search("premium"), lastLatin, 5, 12).line)
    }

    @Test
    fun bigBinaryFilesAreSkipped() {
        bigFile("a.txt", "some text of no interest", "", Charsets.ISO_8859_1, start = "PK\u0003\u0004")
        assertNothing(search("text"))
        assertTrue(File(root, "a.txt").length() > 32 * 1024 * 1024)
    }

    /** The detector takes many short texts in an old Cyrillic charset for UTF-16. */
    @Test
    fun oldCyrillicTextIsNotUtf16() {
        val charset = Charset.forName("windows-1251")
        val words = "Удалить Открыть файл Отмена Настройки Готово Поиск Ошибка".split(' ')
        for (first in words) for (second in words) {
            val text = "item_0=$first\r\nitem_1=$second\r\n"
            val file = file("a.txt", text, charset)
            assertEquals(listOf(1, 2), search("item_").lineNumbers())
            replace(TextQuery("^", regex = true), "# ", file)
            assertEquals("# item_0=$first\r\n# item_1=$second\r\n", file.readBytes().toString(charset))
        }
    }
}
