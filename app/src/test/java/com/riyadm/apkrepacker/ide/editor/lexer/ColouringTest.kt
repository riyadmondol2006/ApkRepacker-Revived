package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.lex
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
internal class ColouringTest(private val case: ColouringCase) {

    @Test
    fun colours() {
        val spans = case.createTask().lex(case.text)
        assertCovers(case.text, spans)

        val got = typeLetters(spans)
        val want = case.want
        assertEquals("the case itself is wrong", case.text.length, want.length)
        // a dot stands for whitespace of any type; the line breaks of want are such whitespace, too
        val masked = String(CharArray(got.length) { if (want[it] == '.' || want[it] == '\n') want[it] else got[it] })
        assertEquals(case.text, want, masked)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<ColouringCase> = SPECIFIED_CASES + MORE_CASES
    }
}
