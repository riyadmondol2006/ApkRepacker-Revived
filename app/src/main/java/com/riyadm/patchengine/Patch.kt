package com.riyadm.patchengine

/** A parsed patch.txt. */
class Patch internal constructor(
    val author: String?,
    /** The app the patch was made for: a package name, `*` or `ALL`; null when patch.txt doesn't say. */
    val packagename: String?,
    /** The engine version the patch asks for, 0 when it doesn't. */
    val requiredEngine: Int,
    val rules: List<PatchRule>,
)
