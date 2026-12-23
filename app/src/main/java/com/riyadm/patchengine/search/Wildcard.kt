package com.riyadm.patchengine.search

/** A path where `*` stands for any run of characters, `/` included; everything else is meant literally. */
internal class Wildcard(text: String) {

    private val parts = text.split('*')
    private val prefix = parts.first()
    private val suffix = parts.last()

    fun matches(path: String): Boolean {
        val end = path.length - suffix.length
        if (end < prefix.length || !path.startsWith(prefix) || !path.endsWith(suffix)) return false
        // Taking the first place for each part in between leaves the most room for the next ones.
        var done = prefix.length
        for (part in parts.subList(1, parts.size - 1)) {
            val found = path.indexOf(part, done)
            if (found < 0 || found + part.length > end) return false
            done = found + part.length
        }
        return true
    }

    /** Whether something below [folder] (ending with `/`, or empty for the top) can match at all. */
    fun canMatchBelow(folder: String): Boolean = folder.startsWith(prefix) || prefix.startsWith(folder)
}
