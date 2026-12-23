package com.riyadm.apkrepacker.ide.editor.lexer

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.HiddenApiRestriction
import com.android.tools.smali.dexlib2.MethodHandleType
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.VerificationError
import com.riyadm.apkrepacker.ide.editor.lexer.WordTable.Companion.words
import com.riyadm.codeeditor.util.Pair

class SmaliLexTask : ScannerLexTask("Smali") {
    override fun createScanner(text: String, out: MutableList<Pair>): Scanner = SmaliScanner(text, out)
}

/**
 * Reads whole words and decides by their place what they are. Smali has no reserved words, and obfuscated
 * code does call its methods `move` and its fields `I`.
 */
private class SmaliScanner(text: String, out: MutableList<Pair>) : Scanner(text, out) {

    // What the current line has had so far. Nothing in smali code depends on earlier lines.
    private var isLineStart = true
    private var declaresMember = false
    private var openParentheses = 0

    /** Right behind `->`. */
    private var isAfterArrow = false

    override fun scanToken() {
        val c = text[pos]
        if (isSpace(c)) {
            val end = spaceEnd(pos)
            if (hasLineBreak(pos, end)) startLine()
            emitTo(end, NORMAL)
            return
        }
        val isArrow = lookingAt("->")
        when {
            c == '#' -> emitTo(lineEnd(pos), COMMENT)
            c == '"' || c == '\'' -> scanQuoted()
            isArrow || lookingAt("..") -> emitTo(pos + 2, OPERATOR)
            c == '.' -> if (numberEnd() > pos) emitTo(numberEnd(), LITERAL) else scanDirective()
            c == ':' -> scanColon()
            c == '[' -> scanArrayType()
            c in "@,=" -> emitTo(pos + 1, OPERATOR)
            c in "{}()" -> scanBracket(c)
            c == '<' && isSpecialName() -> emitTo(wordEnd(pos + 1) + 1, NORMAL)
            wordEnd(pos) > pos -> scanWord(wordEnd(pos))
            else -> emitTo(pos + 1, ERROR)
        }
        isLineStart = false
        isAfterArrow = isArrow
    }

    private fun startLine() {
        isLineStart = true
        declaresMember = false
        openParentheses = 0
        isAfterArrow = false
    }

    private fun scanBracket(c: Char) {
        if (c == '(') openParentheses++
        if (c == ')' && openParentheses > 0) openParentheses--
        emitTo(pos + 1, SEPARATOR)
    }

    /** `<init>`, `<clinit>` */
    private fun isSpecialName(): Boolean {
        val end = wordEnd(pos + 1)
        return end > pos + 1 && charAt(end) == '>'
    }

    /** `.end` and `.restart` belong to the word behind them. Smali wants exactly one space there. */
    private fun scanDirective() {
        var end = wordEnd(pos + 1)
        if (isWord(".method", end) || isWord(".field", end)) declaresMember = true
        if ((isWord(".end", end) || isWord(".restart", end)) && charAt(end) == ' ') {
            val secondEnd = wordEnd(end + 1)
            if (DIRECTIVES.typeOf(text, pos + 1, secondEnd, other = ERROR) == PACKAGE) end = secondEnd
        }
        emitTo(end, DIRECTIVES.typeOf(text, pos + 1, end, other = ERROR))
    }

    /** Starts a label, or separates the name of a member from its type. */
    private fun scanColon() {
        val isLabel = pos == 0 || isSpace(text[pos - 1]) || text[pos - 1] == '{'
        emitTo(if (isLabel) wordEnd(pos + 1) else pos + 1, OPERATOR)
    }

    private fun scanWord(end: Int) {
        val next = charAt(endOfRun(end) { it == ' ' || it == '\t' })
        val isName = isAfterArrow || next == '(' ||
            declaresMember && charAt(end) == ':' ||
            isLineStart && next == '=' // annotation element
        when {
            isName -> emitTo(end, NORMAL)
            pos > 0 && text[pos - 1] in ":)[" -> scanType(end, other = ERROR)
            scanKnownWord(end) -> return
            else -> scanType(end, other = if (openParentheses > 0) ERROR else NORMAL)
        }
    }

    private fun scanKnownWord(end: Int): Boolean {
        // `const/16`, `invoke-virtual/range`
        val suffixEnd = if (charAt(end) == '/') wordEnd(end + 1) else end
        val typeWithSuffix = WORDS.typeOf(text, pos, suffixEnd, other = NORMAL)
        val type = WORDS.typeOf(text, pos, end, other = NORMAL)
        when {
            typeWithSuffix != NORMAL -> emitTo(suffixEnd, typeWithSuffix)
            type != NORMAL -> emitTo(end, type)
            numberEnd() > pos -> emitTo(numberEnd(), LITERAL)
            isRegister(end) -> emitTo(end, OPERATOR)
            isSpecialNumber(end) -> emitTo(end, LITERAL)
            else -> return false
        }
        return true
    }

    private fun isRegister(end: Int): Boolean =
        text[pos] in "vp" && end > pos + 1 && endOfRun(pos + 1, ::isDigit) == end

    /** `NaN`, `-Infinity`, `infinityf` */
    private fun isSpecialNumber(end: Int): Boolean {
        if (end - pos > MAX_SPECIAL_NUMBER_LENGTH) return false
        return SPECIAL_NUMBERS.any { isWord(it, end, ignoreCase = true) }
    }

    /**
     * Colours the type at the start of the word, or gives the word the type [other]. The types of parameters
     * stand together without a separator, so `IJLa/B;` in parentheses takes more than one step.
     */
    private fun scanType(end: Int, other: Int) {
        val primitivesEnd = endOfRun(pos) { it in PRIMITIVES }
        when {
            text[pos] == 'L' -> scanClassDescriptor(other)
            isWord("V", end) || primitivesEnd == end && end == pos + 1 -> emitTo(end, TYPE)
            openParentheses > 0 && primitivesEnd > pos -> emitTo(primitivesEnd, TYPE)
            else -> emitTo(end, other)
        }
    }

    /** The brackets have the colour of what follows them. */
    private fun scanArrayType() {
        val element = endOfRun(pos) { it == '[' }
        val isPrimitive = charAt(element) in PRIMITIVES && (openParentheses > 0 || wordEnd(element) == element + 1)
        when {
            isPrimitive -> emitTo(element + 1, TYPE)
            charAt(element) == 'L' -> scanClassDescriptor(other = ERROR, nameStart = element)
            else -> emitTo(element, ERROR)
        }
    }

    /**
     * Colours up to the `;` of a class descriptor. Without one, a name with a slash is an unfinished descriptor,
     * and one without a slash is just a word: [other].
     */
    private fun scanClassDescriptor(other: Int, nameStart: Int = pos) {
        var end = wordEnd(nameStart)
        var isComplete = end > nameStart + 1
        var hasSlash = false
        while (isComplete && charAt(end) == '/') {
            hasSlash = true
            val partEnd = wordEnd(end + 1)
            isComplete = partEnd > end + 1
            end = partEnd
        }
        when {
            isComplete && charAt(end) == ';' -> emitTo(end + 1, TYPE)
            hasSlash -> emitTo(end, ERROR)
            else -> emitTo(end, other)
        }
    }

    /** End of the number at [pos], or [pos] if there is none: `1abc` is a name. */
    private fun numberEnd(): Int {
        val start = if (text[pos] == '-') pos + 1 else pos
        val isHex = charAt(start) == '0' && charAt(start + 1).lowercaseChar() == 'x'
        val integerStart = if (isHex) start + 2 else start
        var end = digitsEnd(integerStart, isHex)
        var digits = end - integerStart
        if (charAt(end) == '.' && charAt(end + 1) != '.') {
            val fraction = end + 1
            end = digitsEnd(fraction, isHex)
            digits += end - fraction
        }
        if (digits == 0) return pos
        if (charAt(end).lowercaseChar() == if (isHex) 'p' else 'e') {
            val exponent = if (charAt(end + 1) == '-') end + 2 else end + 1
            if (isDigit(charAt(exponent))) end = digitsEnd(exponent, isHex = false)
        }
        if (charAt(end) in NUMBER_SUFFIXES) end++
        return if (wordEnd(end) == end) end else pos
    }

    private fun digitsEnd(from: Int, isHex: Boolean): Int = endOfRun(from) { isDigit(it) || isHex && isHexDigit(it) }

    /** A string, or a char literal of exactly one char. An escape that smali does not know makes it an error. */
    private fun scanQuoted() {
        val quote = text[pos]
        var chars = 0
        var isValid = true
        var i = pos + 1
        while (i < text.length && text[i] != quote && !isLineBreak(text[i])) {
            if (text[i] == '\\') {
                val length = escapeLength(i)
                if (length == 0) isValid = false
                i += maxOf(length, 1)
            } else {
                i++
            }
            chars++
        }
        val isClosed = charAt(i) == quote
        if (isClosed && quote == '\'' && chars != 1) isValid = false
        // one that is still being typed is no error yet
        emitTo(if (isClosed) i + 1 else i, if (isValid || !isClosed) LITERAL else ERROR)
    }

    /** Length of the escape that starts at [backslash], or 0 if it is not valid. */
    private fun escapeLength(backslash: Int): Int {
        val c = charAt(backslash + 1)
        return when {
            c in "btnfr'\"\\" -> 2
            c == 'u' && (2..5).all { isHexDigit(charAt(backslash + it)) } -> 6
            else -> 0
        }
    }

    override fun wordEnd(from: Int): Int {
        var i = from
        while (i < text.length) {
            val length = namePartLength(i)
            if (length == 0) break
            i += length
        }
        return i
    }

    /** A name can contain `-`, but not the one of `->`. In backquotes, it can also contain spaces. */
    private fun namePartLength(at: Int): Int {
        val c = text[at]
        return when {
            c == '-' && charAt(at + 1) == '>' -> 0
            c == '`' -> quotedNameLength(at)
            isNameChar(c) -> 1
            c.isHighSurrogate() && charAt(at + 1).isLowSurrogate() -> 2
            else -> 0
        }
    }

    private fun quotedNameLength(from: Int): Int {
        val end = endOfRun(from + 1) { isNameChar(it) || it.isSurrogate() || Character.isSpaceChar(it) }
        return if (charAt(end) == '`' && end > from + 1) end + 1 - from else 0
    }

    /** The chars of a "SimpleName" in the dex format. */
    private fun isNameChar(c: Char): Boolean = when {
        c.code < 0x80 -> isAsciiLetterOrDigit(c) || c in "$-_"
        else -> c in '\u00a1'..'\u1fff' || c in '\u2010'..'\u2027' || c in '\u2030'..'\ud7ff' || c in '\ue000'..'\uffef'
    }

    private companion object {
        const val PRIMITIVES = "ZBSCIJFD"
        const val NUMBER_SUFFIXES = "LlSsTtFfDd"
        val SPECIAL_NUMBERS = listOf("nan", "infinity", "-infinity").flatMap { listOf(it, it + "f", it + "d") }
        val MAX_SPECIAL_NUMBER_LENGTH = SPECIAL_NUMBERS.maxOf { it.length }

        val DIRECTIVES = WordTable(
            buildMap {
                putAll(
                    words(
                        PACKAGE,
                        """class super implements source field method annotation subannotation enum registers locals
                        local param line prologue epilogue catch catchall packed-switch sparse-switch array-data""",
                    ),
                )
                put("restart local", PACKAGE)
                words(
                    PACKAGE,
                    "field method annotation subannotation local param packed-switch sparse-switch array-data",
                ).forEach { (word, type) -> put("end $word", type) }
            },
        )

        /** Taken from the smali library, so that a new version brings its new instructions along. */
        val WORDS = WordTable(
            buildMap {
                Opcode.values().filterNot { it.format.isPayloadFormat }.forEach { put(it.name, KEYWORD) }
                AccessFlags.values().forEach { put(it.toString(), KEYWORD) }
                HiddenApiRestriction.values().forEach { put(it.toString(), KEYWORD) }
                for (type in MethodHandleType.STATIC_PUT..MethodHandleType.INVOKE_INTERFACE) put(MethodHandleType.toString(type), KEYWORD)
                for (error in VerificationError.GENERIC..VerificationError.INSTANTIATION_ERROR) {
                    VerificationError.getVerificationErrorName(error)?.let { put(it, KEYWORD) }
                }
                putAll(words(KEYWORD, "build runtime system no-error"))
                putAll(words(LITERAL, "true false null"))
            },
        )
    }
}
