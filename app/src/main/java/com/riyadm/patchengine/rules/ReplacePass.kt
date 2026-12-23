package com.riyadm.patchengine.rules

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.describe
import com.riyadm.patchengine.project.TargetFiles
import com.riyadm.patchengine.search.Replaced
import com.riyadm.patchengine.search.Target
import com.riyadm.patchengine.search.Template
import com.riyadm.patchengine.search.TextPattern
import com.riyadm.patchengine.search.replaceIn
import com.riyadm.patchengine.unsafeTargetText
import com.riyadm.patchengine.utils.mapOnWorkers
import com.riyadm.patchengine.utils.replaceContent
import java.io.File
import java.io.IOException
import java.util.Locale

/** What one rule does to a text. */
internal class FileEdit(val pattern: TextPattern, private val replacement: Template) {
    fun applyTo(text: String): Replaced? = pattern.replaceIn(text, replacement)
}

/**
 * One pass over the files of a target for one MATCH_REPLACE rule, or for several with the same
 * TARGET: each file is read once, goes through the rules in order in memory, and is written once.
 *
 * What the user sees must not depend on that. So [execute] logs nothing, and [report] then gives
 * each rule the lines it would have logged alone.
 */
internal class ReplacePass(private val rules: List<PatchRuleMatchReplace>, private val run: RuleRun) {

    /** What became of one rule in one file. */
    private sealed interface Outcome {
        data object NoMatch : Outcome
        data object Unreadable : Outcome
        data object Unwritable : Outcome
        data object OutsideProject : Outcome
        class Changed(val matches: Int) : Outcome
        class Failed(val reason: String) : Outcome
    }

    private class FileResult(val path: String, val outcomes: List<Outcome>)

    /** Why a rule can't run, by its index. */
    private val problems = HashMap<Int, RuleProblem>()

    /** The rules that do run; their position here is the one in [FileResult.outcomes]. */
    private val running = ArrayList<Int>()
    private val edits = ArrayList<FileEdit>()

    private var files: TargetFiles? = null
    private var results: List<FileResult> = emptyList()

    private var candidateCount = 0
    private var findingNanos = 0L
    private var patchingNanos = 0L

    fun execute() {
        val target = prepare() ?: return
        val start = System.nanoTime()
        val files = run.project.filesOf(target)
        val candidates = files.candidates(edits.map { it.pattern })
        val found = System.nanoTime()
        results = candidates.mapOnWorkers { path ->
            val outcomes = patch(files, path)
            // Tens of thousands of files with nothing to say about them aren't kept.
            if (files.isWildcard && outcomes.all { it == Outcome.NoMatch }) null else FileResult(path, outcomes)
        }.filterNotNull()
        this.files = files
        candidateCount = candidates.size
        findingNanos = found - start
        patchingNanos = System.nanoTime() - found
    }

    /** Compiles the rules; the target they share, or null when none of them can run. */
    private fun prepare(): Target? {
        var target: Target? = null
        rules.forEachIndexed { index, rule ->
            try {
                val resolved = rule.resolveTarget(run) ?: return@forEachIndexed
                edits += rule.edit(run)
                running += index
                target = resolved
            } catch (problem: RuleProblem) {
                problems[index] = problem
            }
        }
        return target
    }

    // region On a worker thread: no calls to the host here

    private fun patch(files: TargetFiles, path: String): List<Outcome> {
        // A wildcard only finds such a file through a link; that is as good as not found.
        val file = files.locate(path)
            ?: return allRules(if (files.isWildcard) Outcome.NoMatch else Outcome.OutsideProject)
        var text = try {
            files.read(file)
        } catch (_: IOException) {
            return allRules(Outcome.Unreadable)
        } catch (t: Throwable) {
            return allRules(Outcome.Failed(t.describe()))
        }
        val outcomes = edits.map { edit ->
            outcomeOf(edit, text) {
                text = it.text
                Outcome.Changed(it.count)
            }
        }
        if (outcomes.none { it is Outcome.Changed }) return outcomes
        return try {
            write(file, text)
            outcomes
        } catch (e: IOException) {
            withoutWriting(files, file, Outcome.Unwritable)
        } catch (t: Throwable) {
            withoutWriting(files, file, Outcome.Failed(t.describe()))
        }
    }

    private fun allRules(outcome: Outcome): List<Outcome> = List(edits.size) { outcome }

    private inline fun outcomeOf(edit: FileEdit, text: String, onChange: (Replaced) -> Outcome): Outcome =
        try {
            edit.applyTo(text)?.let(onChange) ?: Outcome.NoMatch
        } catch (t: Throwable) {
            // E.g. a stack overflow in a deep regex. The file stays as it was before this rule.
            Outcome.Failed(t.describe())
        }

    private fun write(file: File, text: String) {
        // Encoded before the file is opened: running out of memory must not leave half a file.
        val bytes = text.toByteArray()
        file.replaceContent(bytes)
    }

    /**
     * The outcomes for a file that can't be written. Alone, each rule would have found the text no
     * rule before it could change, so that is what they are tried on.
     */
    private fun withoutWriting(files: TargetFiles, file: File, failure: Outcome): List<Outcome> {
        val text = try {
            files.read(file)
        } catch (_: Throwable) {
            return allRules(failure)
        }
        return edits.map { edit -> outcomeOf(edit, text) { failure } }
    }

    // endregion

    /** The line about the shared pass itself; null when there was nothing to do. */
    fun summary(): String? {
        val total = files?.paths?.size ?: return null
        val filtered = if (candidateCount < total) " ($candidateCount could match)" else ""
        return "Applied ${rules.size} rules to $total files$filtered: finding files ${seconds(findingNanos)} s, " +
            "reading and patching ${seconds(patchingNanos)} s"
    }

    /** Logs what the rule at [index] did. */
    fun report(index: Int) {
        problems[index]?.let { return it.report(run.context) }
        val position = running.indexOf(index)
        val files = files
        if (position < 0 || files == null) return
        var changed = false
        for (result in results) {
            val outcome = result.outcomes[position]
            report(result.path, outcome, files.isWildcard)
            if (outcome is Outcome.Changed) changed = true
        }
        if (!changed && (files.isWildcard || files.paths.isEmpty())) {
            run.context.info(R.string.patch_info_no_match_any, false, rules[index].targetText, files.paths.size)
        }
    }

    private fun report(path: String, outcome: Outcome, isWildcard: Boolean) {
        val context = run.context
        when (outcome) {
            Outcome.NoMatch -> if (!isWildcard) context.error(R.string.patch_error_no_match, path)
            Outcome.Unreadable -> context.error(R.string.patch_error_read_from, path)
            Outcome.Unwritable -> context.error(R.string.patch_error_write_to, path)
            Outcome.OutsideProject -> context.error(R.string.general_error, unsafeTargetText(path))
            is Outcome.Failed -> context.error(R.string.general_error, "$path: ${outcome.reason}")
            is Outcome.Changed -> context.info("$path: ${replacedText(outcome.matches)}", false)
        }
    }

    private fun replacedText(count: Int): String =
        run.helper.mContext?.getString(R.string.patch_info_num_replaced, count) ?: "$count match(es) replaced."
}

/** Seconds with one decimal, the same in every language. */
internal fun seconds(nanos: Long): String = String.format(Locale.ROOT, "%.1f", nanos / 1e9)
