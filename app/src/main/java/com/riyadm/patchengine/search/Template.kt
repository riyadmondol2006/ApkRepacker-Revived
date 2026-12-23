package com.riyadm.patchengine.search

/**
 * A text with `${NAME}` parts, taken apart once. Values are put in as they are and never looked at
 * again, so a captured text that happens to contain `${GROUP1}` stays what it was.
 */
internal class Template private constructor(private val parts: List<Part>) {

    private sealed interface Part
    private class Text(val text: String) : Part
    private class Group(val number: Int) : Part

    /** Adds the text to [out], with the groups of [match]. */
    fun appendTo(out: StringBuilder, match: TextMatch) {
        for (part in parts) {
            when (part) {
                is Text -> out.append(part.text)
                is Group -> out.append(match.group(part.number))
            }
        }
    }

    fun fill(match: TextMatch): String = StringBuilder().also { appendTo(it, match) }.toString()

    /** The text of a template without groups. */
    override fun toString(): String = parts.joinToString("") { if (it is Text) it.text else "" }

    companion object {

        private const val START = "\${"
        private const val END = '}'
        private val GROUP = Regex("GROUP([1-9][0-9]{0,8})")

        /**
         * Splits [text] at its references. A name that [variable] knows is a variable, `GROUPn` up
         * to [groupCount] is a group of the match; anything else is ordinary text.
         */
        fun parse(text: String, groupCount: Int, variable: (String) -> String?): Template {
            val parts = ArrayList<Part>()
            var done = 0
            while (true) {
                val first = text.indexOf(START, done)
                val end = if (first < 0) -1 else text.indexOf(END, first)
                if (end < 0) break
                // The innermost one: in code like `${m[${GROUP1}]}`, or after a lone `${`, the outer one is just text.
                val start = text.lastIndexOf(START, end)
                val name = text.substring(start + START.length, end)
                val reference = variable(name)?.let(::Text) ?: groupNamed(name, groupCount)
                if (reference != null) {
                    parts += Text(text.substring(done, start))
                    parts += reference
                } else {
                    parts += Text(text.substring(done, end + 1))
                }
                done = end + 1
            }
            parts += Text(text.substring(done))
            return Template(parts)
        }

        private fun groupNamed(name: String, groupCount: Int): Group? =
            GROUP.matchEntire(name)?.groupValues?.get(1)?.toInt()?.takeIf { it <= groupCount }?.let(::Group)

        /** Whether [text] can change when variables get a value. */
        fun hasReferences(text: String): Boolean = START in text
    }
}
