package com.riyadm.patchengine.interfaces

/**
 * The host of a patch run: it knows the app being patched, keeps the patches' variables and shows
 * the log. The engine calls it only from the thread that runs the patch.
 */
interface IPatchContext {

    /** Every activity class of the manifest, or null when it can't be read. */
    fun getActivities(): List<String>?

    /** The `<application>` class, or null when the app has none of its own. */
    fun getApplicationManifest(): String?

    /** The project folder; empty when a patch is only inspected. */
    fun getDecodeRootPath(): String?

    /** The activity classes with a MAIN + LAUNCHER intent filter, or null when the manifest can't be read. */
    fun getLauncherActivities(): List<String>?

    /** The names of the running patch's rules. */
    fun getPatchNames(): List<String>?

    fun getSmaliFolders(): List<String>?

    /** The value of a patch variable, or null when no rule has set it. */
    fun getVariableValue(str: String?): String?

    fun setVariableValue(key: String?, value: String?)

    /** Logs a problem. Any call marks the whole run as "finished with errors". */
    fun error(resourceId: Int, vararg objArr: Any?)

    fun info(resourceId: Int, bold: Boolean, vararg objArr: Any?)

    /** Logs [str] as it is, or as a format string when there are arguments. */
    fun info(str: String?, bold: Boolean, vararg objArr: Any?)

    fun patchFinished()
}
