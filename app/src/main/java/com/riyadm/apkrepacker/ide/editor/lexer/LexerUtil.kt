package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.LexTask
import com.riyadm.codeeditor.util.NonProgLexTask
import java.io.File

object LexerUtil {

    /** A new task for the language that the file name [name] stands for. The file itself does not matter. */
    fun createLexer(name: String, @Suppress("UNUSED_PARAMETER") item: File?): LexTask =
        when (name.substringAfterLast('.', "").lowercase()) {
            "c", "h", "cc", "cpp", "cxx" -> CppLexTask()
            "java" -> JavaLexTask()
            "smali" -> SmaliLexTask()
            "html", "htm" -> HtmlLexTask()
            "json" -> JsonLexTask()
            "xml" -> XmlLexTask()
            "css" -> CssLexTask()
            "js" -> JavascriptLexTask()
            else -> NonProgLexTask.instance
        }
}
