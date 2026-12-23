package com.riyadm.patchengine

import com.riyadm.patchengine.interfaces.IPatchContext
import java.util.zip.ZipFile

/** One rule of a patch, complete and unchangeable once patch.txt is read. */
abstract class PatchRule internal constructor(
    /** The line of the rule's opening tag, counted from 1. */
    val startLine: Int,
    /** The rule's NAME, which GOTO and MATCH_GOTO jump to. */
    internal val name: String?,
) {

    /** True when the rule works on smali code, so the project has to be decompiled to it first. */
    abstract fun isSmaliNeeded(): Boolean

    /** True for a rule that can make another one run next, so the rules don't simply run in order. */
    internal open val canJump: Boolean get() = false

    /**
     * Runs the rule. Whatever stops it as described by the format (a missing value, a missing file)
     * goes to the log; only unexpected failures are thrown.
     *
     * @return the name of the rule to continue with, or null for the next one
     */
    fun executeRule(projectHelper: ProjectHelper, zipFile: ZipFile, iPatchContext: IPatchContext): String? =
        try {
            run(RuleRun(projectHelper, zipFile, iPatchContext))
        } catch (problem: RuleProblem) {
            problem.report(iPatchContext)
            null
        }

    /** The rule's work; see [executeRule] for the result. */
    internal abstract fun run(run: RuleRun): String?

    companion object {

        private val SPACED_TAG_END = Regex(" +/>")

        /**
         * The regex a MATCH line stands for: [raw] without the spaces around it, and with ` />`
         * matching `/>` too. Patches are written against manifests with `<tag />`, but apktool
         * writes `<tag/>`.
         */
        @JvmStatic
        fun regexSource(raw: String): String = raw.trimBlanks().replace(SPACED_TAG_END) { "\\s*/>" }
    }
}
