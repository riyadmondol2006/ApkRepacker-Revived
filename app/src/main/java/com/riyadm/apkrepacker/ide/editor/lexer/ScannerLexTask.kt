package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.lang.Language
import com.riyadm.codeeditor.util.LexTask
import com.riyadm.codeeditor.util.Pair

/**
 * Colours a text with a hand-written [Scanner].
 *
 * Generated lexers fit the editor badly: they leave gaps for what they skip, and they read a text full
 * of unclosed quotes or comments again from each of them. While someone types, such text is normal.
 */
abstract class ScannerLexTask(private val languageType: String) : LexTask(SourceLanguage()) {

    final override fun getLanguageType(): String = languageType

    final override fun tokenize(out: MutableList<Pair>, text: String) {
        val scanner = createScanner(text, out)
        do {
            val hasMore = scanner.scanNext()
        } while (hasMore && !abort)
    }

    /** Each run gets a scanner of its own, so nothing is left over from an earlier or aborted run. */
    internal abstract fun createScanner(text: String, out: MutableList<Pair>): Scanner

    /** Only tells the view that there are colours; it completes no words, so it lists no keywords. */
    private class SourceLanguage : Language() {
        init {
            setKeywords(emptyArray())
        }
    }
}
