package com.riyadm.patchengine.rules

import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.search.Search
import com.riyadm.patchengine.search.Target
import com.riyadm.patchengine.search.Template

/** `[MATCH_REPLACE]`: replaces every match in the target's files. The work itself is a [ReplacePass]. */
class PatchRuleMatchReplace internal constructor(
    startLine: Int,
    name: String?,
    private val search: Search,
    private val replacement: String,
) : PatchRule(startLine, name) {

    internal val targetText: String get() = search.targetText

    override fun isSmaliNeeded(): Boolean = search.isSmaliNeeded()

    /**
     * Consecutive rules with the same key can share one pass over the files. It is the TARGET as
     * written, or null for a rule that has to run on its own: plain mode, or incomplete.
     */
    internal fun batchKey(): String? = if (search.isRegex && search.isComplete) search.targetText else null

    override fun run(run: RuleRun): String? {
        val pass = ReplacePass(listOf(this), run)
        pass.execute()
        pass.report(0)
        return null
    }

    /** Null when the target is known to be invalid. */
    internal fun resolveTarget(run: RuleRun): Target? = search.resolveTarget(run)

    /** The replacement with the present values of the variables, compiled once for all files. */
    internal fun edit(run: RuleRun): FileEdit {
        val pattern = search.pattern(run)
        return FileEdit(pattern, Template.parse(replacement, pattern.groupCount, run.context::getVariableValue))
    }

    companion object {

        /** False makes every rule read and write the files on its own. The result is the same, only slower. */
        @Volatile
        internal var batchingEnabled: Boolean = true
    }
}
