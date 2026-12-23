package com.riyadm.patchengine.interfaces

/** Progress of one patch, counted in rules. */
interface IRulesInfo {

    /** How many rules the patch has; called once, before the first rule. */
    fun allRules(count: Int)

    /** The index of the rule that starts now (a jump may go back), and the number of rules at the end. */
    fun currentRules(count: Int)
}
