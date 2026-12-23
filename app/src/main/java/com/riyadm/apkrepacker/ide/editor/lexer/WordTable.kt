package com.riyadm.apkrepacker.ide.editor.lexer

/** Words with their span types. Looks up a part of a text without copying it into a string first. */
internal class WordTable(words: Map<String, Int>) {

    private val mask = Integer.highestOneBit(words.size * 2).let { it * 2 - 1 }
    private val slots = arrayOfNulls<String>(mask + 1)
    private val types = IntArray(mask + 1)
    private val maxLength = words.keys.maxOf { it.length }

    init {
        for ((word, type) in words) {
            var slot = slotOf(word, 0, word.length)
            while (slots[slot] != null) slot = (slot + 1) and mask
            slots[slot] = word
            types[slot] = type
        }
    }

    /** The type of the word from [start] to [end] in [text], or [other] if it is not in the table. */
    fun typeOf(text: String, start: Int, end: Int, other: Int): Int {
        val length = end - start
        if (length > maxLength) return other
        var slot = slotOf(text, start, end)
        while (true) {
            val word = slots[slot] ?: return other
            if (word.length == length && text.startsWith(word, start)) return types[slot]
            slot = (slot + 1) and mask
        }
    }

    private fun slotOf(text: String, start: Int, end: Int): Int {
        var hash = 0
        for (i in start until end) hash = 31 * hash + text[i].code
        return (hash xor (hash ushr 15)) and mask
    }

    companion object {
        /** Gives all words in [list], which are separated by spaces or line breaks, the same [type]. */
        fun words(type: Int, list: String): Map<String, Int> = list.trim().split(Regex("\\s+")).associateWith { type }
    }
}
