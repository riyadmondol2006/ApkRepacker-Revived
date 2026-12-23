package com.riyadm.patchengine

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.interfaces.IPatchContext
import com.riyadm.patchengine.interfaces.IRulesInfo
import com.riyadm.patchengine.rules.PatchRuleMatchReplace
import com.riyadm.patchengine.rules.ReplacePass
import com.riyadm.patchengine.rules.seconds
import com.riyadm.patchengine.utils.PatchZip
import java.util.zip.ZipFile

/** Applies one patch zip to a project. */
class PatchExecutor(
    private val projectHelper: ProjectHelper,
    private val patchPath: String?,
    private val rulesInfo: IRulesInfo?,
    private val patchContext: IPatchContext,
) {
    @Volatile
    private var rules: List<PatchRule> = emptyList()

    /** The name of every rule in order, null for those without one. Empty until patch.txt is read. */
    fun getRuleNames(): List<String?> = rules.map { it.name }

    /**
     * Runs the whole patch on the calling thread, which is also the only one that calls the host.
     * Never throws: whatever goes wrong ends up in the log.
     */
    fun applyPatch() {
        try {
            val path = patchPath ?: throw RuleProblem.other("No patch file")
            PatchZip.open(path, projectHelper.mCache).use(::applyOpened)
        } catch (problem: RuleProblem) {
            problem.report(patchContext)
        } catch (t: Throwable) {
            patchContext.error(R.string.general_error, t.describe())
        }
    }

    private fun applyOpened(opened: PatchZip.Opened) {
        val entry = opened.patchTxt ?: throw RuleProblem(R.string.patch_error_no_entry, PatchZip.PATCH_TXT)
        opened.normalizedFrom?.let { info("Using $it (not at the root of the zip)") }
        val patch = opened.zip.getInputStream(entry).use { PatchParser.parse(it, patchContext) }
        if (patch.requiredEngine > ENGINE_VERSION) {
            throw RuleProblem.other(
                "this patch needs a newer patch engine (requires version ${patch.requiredEngine}, " +
                    "this app has $ENGINE_VERSION); its rules were not applied",
            )
        }
        noteOtherPackage(patch.packagename)
        rules = patch.rules
        runRules(opened.zip)
        patchContext.info(R.string.all_rules_applied, true)
        patchContext.patchFinished()
    }

    /** Only a note: many patches also work on apps they weren't made for. */
    private fun noteOtherPackage(wanted: String?) {
        val actual = projectHelper.mApkPackage
        if (wanted == null || actual.isNullOrEmpty() || wanted == actual) return
        if (wanted == "*" || wanted.equals("ALL", ignoreCase = true)) return
        info("Note: this patch was made for $wanted (this app is $actual)")
    }

    // region Running the rules

    private fun runRules(zip: ZipFile) {
        rulesInfo?.allRules(rules.size)
        val hasJumps = rules.any { it.canJump }
        var index = 0
        var executed = 0
        while (index < rules.size) {
            if (executed == MAX_EXECUTED) {
                patchContext.error(R.string.general_error, "stopped after $MAX_EXECUTED executed rules (endless GOTO loop?)")
                break
            }
            val group = groupAt(index, hasJumps).take(MAX_EXECUTED - executed)
            val next = if (group.size > 1) runTogether(group, index, zip) else runAlone(index, zip)
            executed += maxOf(group.size, 1)
            index = next
        }
        rulesInfo?.currentRules(rules.size)
    }

    /**
     * The rules from [index] on that can share one pass over their files: MATCH_REPLACE rules with
     * the same target. A rule that something may jump to has to be the first of its group.
     */
    private fun groupAt(index: Int, hasJumps: Boolean): List<PatchRuleMatchReplace> {
        val first = rules[index] as? PatchRuleMatchReplace
        val key = first?.batchKey()
        if (key == null || !PatchRuleMatchReplace.batchingEnabled) return emptyList()
        return rules.subList(index, rules.size).asSequence()
            .takeWhile { it === first || !(hasJumps && it.name != null) }
            .map { it as? PatchRuleMatchReplace }
            .takeWhile { it?.batchKey() == key }
            .filterNotNull()
            .toList()
    }

    /** Runs one rule; the index of the next one. */
    private fun runAlone(index: Int, zip: ZipFile): Int {
        val rule = rules[index]
        rulesInfo?.currentRules(index)
        logStart(rule)
        val start = System.nanoTime()
        var destination: String? = null
        guarded(rule) { destination = rule.executeRule(projectHelper, zip, patchContext) }
        val nanos = System.nanoTime() - start
        if (nanos >= WORTH_TIMING_NANOS) info("Took ${seconds(nanos)} s")
        return destination?.let { name -> rules.indexOfFirst { it.name == name } }?.takeIf { it >= 0 } ?: (index + 1)
    }

    /** Runs a [group] that starts at [index] in one pass, with the log it would have one by one; the index of the next rule. */
    private fun runTogether(group: List<PatchRuleMatchReplace>, index: Int, zip: ZipFile): Int {
        rulesInfo?.currentRules(index)
        val pass = ReplacePass(group, RuleRun(projectHelper, zip, patchContext))
        val failure = try {
            pass.execute()
            null
        } catch (t: Throwable) {
            t
        }
        if (failure == null) pass.summary()?.let(::info)
        group.forEachIndexed { position, rule ->
            if (position > 0) rulesInfo?.currentRules(index + position)
            logStart(rule)
            guarded(rule) { if (failure == null) pass.report(position) else throw failure }
        }
        return index + group.size
    }

    /** A rule that fails unexpectedly doesn't stop the ones after it. */
    private inline fun guarded(rule: PatchRule, action: () -> Unit) {
        try {
            action()
        } catch (problem: RuleProblem) {
            problem.report(patchContext)
        } catch (t: Throwable) {
            patchContext.error(R.string.general_error, "rule at line ${rule.startLine} failed: ${t.describe()}")
        }
    }

    private fun logStart(rule: PatchRule) = patchContext.info(R.string.patch_start_apply, true, rule.startLine)

    // endregion

    /** Finished text, never a format: it may hold a path with a `%`. */
    private fun info(text: String) = patchContext.info(text, false)

    private companion object {

        /** What a patch's MIN_ENGINE_VER is compared with. */
        const val ENGINE_VERSION = 2

        const val MAX_EXECUTED = 100_000

        const val WORTH_TIMING_NANOS = 1_000_000_000L
    }
}
