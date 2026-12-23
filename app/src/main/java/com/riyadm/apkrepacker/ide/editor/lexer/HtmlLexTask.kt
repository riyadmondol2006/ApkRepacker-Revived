package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.Pair

class HtmlLexTask : ScannerLexTask("Html") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = MarkupScanner(text, out, isHtml = true)
}
