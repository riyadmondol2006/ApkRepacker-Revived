package com.riyadm.patchengine

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.interfaces.IPatchContext

/**
 * Ends a rule with exactly one error line, e.g. for a missing TARGET. The checks throw it instead
 * of logging, so that rules sharing one pass can log it later, below their own header.
 */
internal class RuleProblem(private val resourceId: Int, private vararg val arguments: Any) : Exception() {

    fun report(context: IPatchContext) = context.error(resourceId, *arguments)

    companion object {
        fun other(text: String) = RuleProblem(R.string.general_error, text)

        fun unsafeTarget(path: String) = other(unsafeTargetText(path))
    }
}

internal fun unsafeTargetText(path: String) = "Unsafe TARGET skipped: $path"

/** What to tell the user about a failure; some (StackOverflowError) have no message. */
internal fun Throwable.describe(): String = message ?: javaClass.name

/** Without leading and trailing spaces, tabs and other characters up to U+0020, as the format defines it. */
internal fun String.trimBlanks(): String = trim { it <= ' ' }
