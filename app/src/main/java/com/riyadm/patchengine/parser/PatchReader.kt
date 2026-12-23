package com.riyadm.patchengine.parser

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.Patch
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.interfaces.IPatchContext
import java.io.InputStream

/** Turns the lines of one patch.txt into a [Patch]. */
internal class PatchReader(input: InputStream, private val context: IPatchContext) {

    private val lines = PatchLines(input)
    private val surroundings = RuleSurroundings(context)
    private val rules = ArrayList<PatchRule>()

    private var author: String? = null
    private var packageName: String? = null
    private var requiredEngine = 0

    fun read(): Patch {
        context.info(R.string.patch_start_parse, true)
        while (true) {
            val line = lines.next() ?: break
            if (line.isBlank || line.isComment) continue
            val syntax = RuleSyntax.openedBy(line)
            when {
                syntax != null -> readRule(syntax, line)?.let(::add)
                line.text == AUTHOR -> readAuthor()
                line.text == PACKAGE -> headerValue()?.let { packageName = it.text }
                line.text == MIN_ENGINE_VER -> readEngineVersion(line)
                else -> {
                    context.error(R.string.patch_error_unknown_rule, line.number, line.text)
                    skipBodyOf(line.text)
                }
            }
        }
        return Patch(author, packageName, requiredEngine, rules)
    }

    private fun add(rule: PatchRule) {
        rules += rule
        rule.name?.let { surroundings.names += it }
    }

    // region Outside rules

    private fun PatchLine.isIgnored() = isBlank || isComment

    /** The value of a header tag, or null when the next line with text is a tag again. */
    private fun headerValue(): PatchLine? =
        if (lines.skipWhile { it.isIgnored() }?.text?.startsWith("[") == false) lines.next() else null

    /** An author may take several lines, up to the next tag. */
    private fun readAuthor() {
        val names = generateSequence { headerValue() }.map { it.text }.toList()
        if (names.isNotEmpty()) author = names.joinToString(", ")
    }

    private fun readEngineVersion(tag: PatchLine) {
        val value = headerValue()
        val version = value?.text?.toIntOrNull()
        if (version != null) requiredEngine = version else cannotParse(value ?: tag)
    }

    /**
     * Skips the rest of an unsupported rule quietly. If its end tag is missing, whatever this
     * engine does know starts again at the next tag it knows.
     */
    private fun skipBodyOf(tag: String) {
        if (tag.startsWith("[/") || !tag.startsWith("[") || !tag.endsWith("]")) return
        val closing = "[/" + tag.substring(1)
        val end = lines.skipWhile { it.text != closing && !it.opensRule() && it.text !in HEADERS }
        if (end?.text == closing) lines.next()
    }

    // endregion

    // region Inside a rule

    /** True for the opening tag of any rule of the format, which also ends a rule that wasn't closed. */
    private fun PatchLine.opensRule() = text == UNSUPPORTED_RULE || RuleSyntax.openedBy(this) != null

    /** Reads up to the end of the rule; null when it has to be dropped because a value is missing or wrong. */
    private fun readRule(syntax: RuleSyntax, tag: PatchLine): PatchRule? {
        val body = RuleBody(tag.number)
        var dropped = false
        while (true) {
            val line = lines.peek() ?: break
            if (line.opensRule()) {
                context.error(R.string.patch_error_cannot_parse, line.number, "missing ${syntax.closing} before this line")
                break
            }
            lines.next()
            if (line.text == syntax.closing) break
            if (dropped || line.isIgnored()) continue
            val kind = syntax.kindOf(line)
            if (kind == null) cannotParse(line) else dropped = !readValue(syntax, line, kind, body)
        }
        return if (dropped) null else syntax.build(body, surroundings)
    }

    /** Reads what follows [keyword] into [body]; false when the rule can't be used without it. */
    private fun readValue(syntax: RuleSyntax, keyword: PatchLine, kind: ValueKind, body: RuleBody): Boolean {
        val word = keyword.text.removeSuffix(":")
        when (kind) {
            ValueKind.LINE, ValueKind.NUMBER -> {
                val value = singleValue(syntax)
                if (keyword.text == RuleSyntax.NAME) {
                    // Only jumps need the name: without it the rule still works.
                    if (value == null) cannotParse(keyword) else body.name = value.text.ifEmpty { null }
                    return true
                }
                if (value == null || (kind == ValueKind.NUMBER && value.text.toIntOrNull() == null)) {
                    cannotParse(value ?: keyword)
                    return false
                }
                body.open(word) += value
            }
            ValueKind.BLOCK, ValueKind.PATHS -> readBlock(syntax, kind, body.open(word))
        }
        return true
    }

    /**
     * The next line with text. If the rule's next keyword or its end comes first, a blank line before
     * that is an empty value: patches leave a REGEX open to say no, or a TARGET that isn't used.
     * Null when there is no line for a value at all.
     */
    private fun singleValue(syntax: RuleSyntax): PatchLine? {
        val blank = lines.peek()?.takeIf { it.isBlank }
        val line = lines.skipWhile { it.isBlank } ?: return null
        return if (endsValue(syntax, line)) blank else lines.next()
    }

    private fun readBlock(syntax: RuleSyntax, kind: ValueKind, into: MutableList<PatchLine>) {
        val isList = kind == ValueKind.PATHS
        while (true) {
            val line = lines.peek() ?: return
            if (endsValue(syntax, line) || (isList && line.text.startsWith("["))) return
            lines.next()
            if (!isList || !line.isIgnored()) into += line
        }
    }

    /** True at the rule's next keyword and wherever the rule itself ends. */
    private fun endsValue(syntax: RuleSyntax, line: PatchLine) =
        line.text == syntax.closing || line.opensRule() || syntax.kindOf(line) != null

    // endregion

    private fun cannotParse(line: PatchLine) = context.error(R.string.patch_error_cannot_parse, line.number, line.text)

    private companion object {
        const val AUTHOR = "[AUTHOR]"
        const val PACKAGE = "[PACKAGE]"
        const val MIN_ENGINE_VER = "[MIN_ENGINE_VER]"
        val HEADERS = setOf(AUTHOR, PACKAGE, MIN_ENGINE_VER)

        /** A rule of the format that this engine doesn't have. */
        const val UNSUPPORTED_RULE = "[FUNCTION_REPLACE]"
    }
}
