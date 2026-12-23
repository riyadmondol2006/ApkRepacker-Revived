package com.riyadm.apkrepacker.search

import java.io.File

/** The matching lines of one file: how many, and the first ones. */
internal class FileMatches(val count: Int, val first: List<LineMatch>)

/**
 * Collects the matches of [files], which finish in any order, into an outcome that doesn't depend on
 * it. Only lines that can still be among the first [maxMatches] are held: a search for a common word
 * can match millions.
 */
internal class MatchCollector(private val files: List<File>, private val maxMatches: Int) {

    private val counts = IntArray(files.size)
    private val lines = arrayOfNulls<List<LineMatch>>(files.size)
    private var held = 0L

    /** The finished files up to this one fill the outcome; later files are only counted. */
    @Volatile
    private var lastShown = files.lastIndex

    /** How many lines of the file at [index] are worth keeping. */
    fun limitFor(index: Int): Int = if (index > lastShown) 0 else maxMatches

    @Synchronized
    fun add(index: Int, matches: FileMatches) {
        counts[index] = matches.count
        if (index > lastShown || matches.first.isEmpty()) return
        lines[index] = matches.first
        held += matches.first.size
        if (held >= maxMatches) dropSurplus()
    }

    /**
     * Moves [lastShown] to the file that fills the outcome and forgets the lines of the files after
     * it. Files are started in order, so only the few being searched right now can still come before
     * it: this runs a handful of times in a search, not once per file.
     */
    private fun dropSurplus() {
        var shown = 0L
        for (index in 0..lastShown) {
            shown += lines[index]?.size ?: 0
            if (shown >= maxMatches) {
                lines.fill(null, index + 1, lastShown + 1)
                lastShown = index
                held = shown
                return
            }
        }
    }

    @Synchronized
    fun outcome() = SearchOutcome(
        matches = lines.asSequence().filterNotNull().flatten().take(maxMatches).toList(),
        total = counts.sum(),
        files = files.filterIndexed { index, _ -> counts[index] > 0 },
    )
}
