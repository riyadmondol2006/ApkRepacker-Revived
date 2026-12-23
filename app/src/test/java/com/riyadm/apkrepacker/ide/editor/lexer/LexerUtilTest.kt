package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.NonProgLexTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class LexerUtilTest {

    @Test
    fun fileNameDecidesTheLanguage() {
        val languages = mapOf(
            "Foo.smali" to "Smali",
            "AndroidManifest.xml" to "Xml",
            "A.XML" to "Xml",
            "x.h" to "C++",
            "x.c" to "C++",
            "x.cc" to "C++",
            "x.cpp" to "C++",
            "x.cxx" to "C++",
            "index.htm" to "Html",
            "index.html" to "Html",
            "Foo.smali123.java" to "Java",
            "a.js" to "Js",
            "a.json" to "Json",
            "a.css" to "Css",
        )
        for ((name, language) in languages) assertEquals(name, language, LexerUtil.createLexer(name, null).languageType)
    }

    @Test
    fun otherFilesArePlainText() {
        for (name in listOf("apktool.yml", "README", "xml", "", "a.xml.bak")) {
            assertSame(name, NonProgLexTask.instance, LexerUtil.createLexer(name, null))
        }
        assertEquals("None", NonProgLexTask.instance.languageType)
    }

    @Test
    fun everyEditorGetsATaskOfItsOwn() {
        assertNotSame(LexerUtil.createLexer("a.xml", null), LexerUtil.createLexer("a.xml", null))
    }
}
