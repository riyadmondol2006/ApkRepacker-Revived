package com.riyadm.patchengine.resource

/** Resource ids in smali code. */
internal object SmaliIds {

    private const val WIDE = 1
    private const val ID = 2

    /** An app resource id, and in front of it the instruction that can only load numbers ending in 0000. */
    private val USE = Regex("(?:const/high16([ \\t]+[vp][0-9]+[ \\t]*,[ \\t]*))?(0[xX]7[fF][0-9a-fA-F]{6})(?![0-9a-fA-F])")

    /** [code] with every id that [newIds] has replaced, or the same text when there is none. */
    fun replace(code: String, newIds: Map<Int, Int>): String = USE.replace(code) { use ->
        val old = use.groupValues[ID].substring(2).toInt(radix = 16)
        val new = newIds[old]
        when {
            new == null || new == old -> use.value
            else -> (use.groups[WIDE]?.let { "const" + it.value } ?: "") + ResourceItem.id2String(new)
        }
    }
}
