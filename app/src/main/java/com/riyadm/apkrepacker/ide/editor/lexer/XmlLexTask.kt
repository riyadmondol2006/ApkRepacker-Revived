package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Pair

class XmlLexTask : ScannerLexTask("Xml") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = MarkupScanner(text, out, isHtml = false)
}
