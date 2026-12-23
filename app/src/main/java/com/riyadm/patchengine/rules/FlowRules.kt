package com.riyadm.patchengine.rules

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.search.Search

/** `[DUMMY]`: a place to jump to. */
internal class DummyRule(startLine: Int, name: String?) : PatchRule(startLine, name) {

    override fun isSmaliNeeded(): Boolean = false

    override fun run(run: RuleRun): String? = null
}

/** `[GOTO]`: always continues with the rule named [destination], one of [names]. */
internal class GotoRule(
    startLine: Int,
    name: String?,
    private val destination: String?,
    private val names: Set<String>,
) : PatchRule(startLine, name) {

    override val canJump: Boolean get() = true

    override fun isSmaliNeeded(): Boolean = false

    override fun run(run: RuleRun): String = checkedDestination(destination, names)
}

/** `[MATCH_GOTO]`: continues with the rule named [destination] when a target file has a match. */
internal class MatchGotoRule(
    startLine: Int,
    name: String?,
    private val search: Search,
    private val destination: String?,
    private val names: Set<String>,
) : PatchRule(startLine, name) {

    override val canJump: Boolean get() = true

    override fun isSmaliNeeded(): Boolean = search.isSmaliNeeded()

    override fun run(run: RuleRun): String? {
        val target = search.resolveTarget(run) ?: return null
        val checked = checkedDestination(destination, names)
        return checked.takeIf { search.firstMatch(run, target) != null }
    }
}

private fun checkedDestination(destination: String?, names: Set<String>): String {
    if (destination == null) throw RuleProblem(R.string.patch_error_no_goto_target)
    if (destination !in names) throw RuleProblem(R.string.patch_error_goto_target_notfound, destination)
    return destination
}
