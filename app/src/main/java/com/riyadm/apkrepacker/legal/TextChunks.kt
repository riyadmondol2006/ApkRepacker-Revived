package com.riyadm.apkrepacker.legal

/** Long texts cut into pieces for a RecyclerView, so even notices of hundreds of KB scroll smoothly. */
object TextChunks {
    private const val CHUNK = 2000

    /**
     * Splits [text] at line ends into pieces of about [CHUNK] characters, preferring the blank
     * line between two paragraphs. Shown one under the other, the pieces read exactly like the
     * original: a piece cut at a blank line ends with a line break, which a TextView draws as
     * that empty line.
     */
    fun split(text: String): List<String> {
        val result = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            val lineEnd = text.indexOf('\n', start + CHUNK)
            if (lineEnd < 0) {
                result += text.substring(start)
                break
            }
            val blank = text.lastIndexOf("\n\n", lineEnd).takeIf { it >= start + CHUNK / 2 }
            if (blank != null) {
                result += text.substring(start, blank) + "\n"
                start = blank + 2
            } else {
                result += text.substring(start, lineEnd)
                start = lineEnd + 1
            }
        }
        return result
    }
}
