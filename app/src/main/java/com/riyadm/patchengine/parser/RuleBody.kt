package com.riyadm.patchengine.parser

/** The values found between a rule's tags, by keyword. */
internal class RuleBody(val startLine: Int) {

    var name: String? = null

    private val values = HashMap<String, MutableList<PatchLine>>()

    /** Notes that [keyword] is there, even if no value follows. A repeated one keeps its earlier values. */
    fun open(keyword: String): MutableList<PatchLine> = values.getOrPut(keyword) { ArrayList() }

    /** The value of a keyword with one value. If it is given twice, the later one counts. */
    fun value(keyword: String): PatchLine? = values[keyword]?.lastOrNull()

    /** The text of [value]; an empty one counts as missing. */
    fun text(keyword: String): String? = value(keyword)?.text?.ifEmpty { null }

    fun flag(keyword: String): Boolean = text(keyword).equals("true", ignoreCase = true)

    /** Every value or line of [keyword], trimmed and without the blank ones; null when the keyword is absent. */
    fun texts(keyword: String): List<String>? = values[keyword]?.filterNot { it.isBlank }?.map { it.text }

    /** The lines of a block exactly as written. */
    fun rawLines(keyword: String): List<String> = values[keyword].orEmpty().map { it.raw }
}
