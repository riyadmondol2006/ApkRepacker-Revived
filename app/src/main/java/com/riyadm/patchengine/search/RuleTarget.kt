package com.riyadm.patchengine.search

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.interfaces.IPatchContext
import com.riyadm.patchengine.project.SmaliFolders

/** Which files a TARGET means. */
internal sealed interface Target {

    /** One path as written; it may not exist, or lead out of the project. */
    class ExactPath(val path: String) : Target

    class Matching(val wildcard: Wildcard) : Target

    /** The smali files of these classes. */
    class Classes(val names: List<String>) : Target

    /** A selector that doesn't exist. */
    class Unknown(val selector: String) : Target

    companion object {

        private val SELECTOR = Regex("\\[([^\\[\\]]*)\\]")

        fun of(text: String, components: AppComponents): Target = when {
            text.startsWith("[") && text.endsWith("]") -> selected(text, components)
            '*' in text -> Matching(Wildcard(text))
            else -> ExactPath(text)
        }

        /** The classes that every selector in [text] has, in the order of the first one. */
        private fun selected(text: String, components: AppComponents): Target {
            val words = SELECTOR.findAll(text).map { it.groupValues[1] }.toList()
            if (words.isEmpty()) return Unknown(text)
            val lists = words.map { components.selectedBy(it) ?: return Unknown(it.ifEmpty { text }) }
            return Classes(lists.reduce { common, list -> common.filter(list.toSet()::contains) }.distinct())
        }
    }
}

/** The classes selectors stand for. Each list is asked for once, since the host reads the manifest for it. */
internal class AppComponents(private val context: IPatchContext) {

    private val application by lazy { listOfNotNull(context.getApplicationManifest()) }
    private val activities by lazy { context.getActivities().orEmpty() }
    private val launchers by lazy { context.getLauncherActivities().orEmpty() }

    /** The classes of a selector, or null when there is no such selector. */
    fun selectedBy(selector: String): List<String>? = when (selector) {
        "APPLICATION" -> application
        "ACTIVITIES" -> activities
        "LAUNCHER_ACTIVITIES" -> launchers
        else -> null
    }
}

/**
 * The TARGET of a MATCH_* rule. Without a variable it is settled while patch.txt is read, so that
 * `[LAUNCHER_ACTIVITIES]` is the app's launcher before the patch changes the manifest. With one it
 * is settled each time the rule runs, because an earlier rule may set the variable.
 */
internal class RuleTarget(
    val text: String,
    private val line: Int,
    context: IPatchContext,
    components: AppComponents,
) {
    private val settled: Target? = if (Template.hasReferences(text)) null else Target.of(text, components)

    /** True for an unknown selector, which has been reported: the rule never does anything. */
    val isUnusable: Boolean get() = settled is Target.Unknown

    init {
        if (settled is Target.Unknown) invalid(settled).report(context)
    }

    /** What the target means now; null when it [isUnusable]. */
    fun resolve(run: RuleRun): Target? {
        if (settled != null) return settled.takeUnless { isUnusable }
        val path = run.expand(text)
        if (path.isEmpty()) throw RuleProblem(R.string.patch_error_no_target_file)
        val target = Target.of(path, AppComponents(run.context))
        if (target is Target.Unknown) throw invalid(target)
        return target
    }

    /** Judged by the text as written: this is asked before anything runs. */
    fun isSmali(): Boolean = when (settled) {
        is Target.Classes -> true
        is Target.Unknown -> false
        else -> if ('*' in text) text.startsWith("smali") || text.endsWith(".smali") else SmaliFolders.contain(text)
    }

    private fun invalid(target: Target.Unknown) =
        RuleProblem(R.string.patch_error_invalid_target, line, target.selector)
}
