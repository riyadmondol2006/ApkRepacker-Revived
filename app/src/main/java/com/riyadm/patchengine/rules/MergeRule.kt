package com.riyadm.patchengine.rules

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.RuleRun
import com.riyadm.patchengine.resource.BundleMerge

/** `[MERGE]`: adds a bundle of resources and the smali code that uses them; see [BundleMerge]. */
internal class MergeRule(startLine: Int, name: String?, private val source: String?) : PatchRule(startLine, name) {

    override fun isSmaliNeeded(): Boolean = true

    override fun run(run: RuleRun): String? {
        if (source == null) throw RuleProblem(R.string.patch_error_no_source_file)
        val entry = run.patchEntry(run.expand(source))
        run.withNestedZip(entry) { bundle -> BundleMerge(run.project, run.context, bundle).merge() }
        return null
    }
}
