package com.riyadm.patchengine.rules

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.search.Search
import com.riyadm.patchengine.search.Template
import com.riyadm.patchengine.trimBlanks

/** `[MATCH_ASSIGN]`: sets variables from the first match in the first file that has one. */
internal class MatchAssignRule(
    startLine: Int,
    name: String?,
    private val search: Search,
    assignments: List<String>,
) : PatchRule(startLine, name) {

    /** Variable names and what they are set to; lines of another form are ignored. */
    private val assignments: List<Pair<String, String>> = assignments
        .filter { '=' in it && !it.startsWith("#") }
        .map { it.substringBefore('=').trimBlanks() to it.substringAfter('=').trimBlanks() }

    override fun isSmaliNeeded(): Boolean = search.isSmaliNeeded()

    override fun run(run: RuleRun): String? {
        val target = search.resolveTarget(run) ?: return null
        if (!search.isRegex) throw RuleProblem(R.string.patch_error_regex_not_true)
        val match = search.firstMatch(run, target) ?: return null
        for ((variable, text) in assignments) {
            // Taken apart only now: a line can use what the line before it has set.
            val value = Template.parse(text, match.groupCount, run.context::getVariableValue).fill(match)
            run.context.setVariableValue(variable, value)
            run.context.info("$variable=\"$value\"", false)
        }
        return null
    }
}
