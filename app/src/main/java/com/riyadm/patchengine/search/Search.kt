package com.riyadm.patchengine.search

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.describe
import com.riyadm.patchengine.trimBlanks
import com.riyadm.patchengine.unsafeTargetText
import java.io.IOException
import java.util.regex.PatternSyntaxException

/** What the MATCH_* rules have in common: where to look (TARGET) and what for (MATCH, REGEX, DOTALL). */
internal class Search(
    private val target: RuleTarget?,
    private val lines: List<String>,
    val isRegex: Boolean,
    private val dotAll: Boolean,
) {
    /** The TARGET as written in patch.txt. */
    val targetText: String get() = target?.text.orEmpty()

    /** Whether the values needed to search are there, as far as that is known before the rule runs. */
    val isComplete: Boolean get() = target != null && !target.isUnusable && lines.isNotEmpty()

    fun isSmaliNeeded(): Boolean = target?.isSmali() == true

    /** Checks TARGET, then MATCH. Null when the target was found to be invalid before: that isn't reported again. */
    fun resolveTarget(run: RuleRun): Target? {
        if (target == null) throw RuleProblem(R.string.patch_error_no_target_file)
        val resolved = target.resolve(run) ?: return null
        if (lines.isEmpty()) throw noMatchContent()
        return resolved
    }

    /** The pattern with the variables' present values. A regex is only the first MATCH line. */
    fun pattern(run: RuleRun): TextPattern {
        if (!isRegex) {
            // A value may have line breaks or be empty.
            val expanded = lines.flatMap { run.expand(it).split('\n', '\r') }.map { it.trimBlanks() }.filter { it.isNotEmpty() }
            return if (expanded.isEmpty()) throw noMatchContent() else LinesPattern(expanded)
        }
        val source = PatchRule.regexSource(run.expand(lines.first()))
        if (source.isEmpty()) throw noMatchContent()
        return try {
            RegexPattern(source, dotAll)
        } catch (e: PatternSyntaxException) {
            throw RuleProblem(R.string.patch_error_regex_syntax, e.describe())
        }
    }

    /**
     * The first match in the first file that has one, in the order of the log. The files after it
     * aren't read; one that can't be read is reported and counts as a file without a match.
     */
    fun firstMatch(run: RuleRun, target: Target): TextMatch? {
        val pattern = pattern(run)
        val files = run.project.filesOf(target)
        for (path in files.inOrder(pattern)) {
            val file = files.locate(path)
            if (file == null) {
                if (!files.isWildcard) run.context.error(R.string.general_error, unsafeTargetText(path))
                continue
            }
            try {
                pattern.matches(files.read(file)).firstOrNull()?.let { return it }
            } catch (_: IOException) {
                run.context.error(R.string.patch_error_read_from, path)
            } catch (t: Throwable) {
                run.context.error(R.string.general_error, "$path: ${t.describe()}")
            }
        }
        return null
    }

    private fun noMatchContent() = RuleProblem(R.string.patch_error_no_match_content)
}
