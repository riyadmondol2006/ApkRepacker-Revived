package com.riyadm.apkrepacker.task

import java.io.File

/** Picks the folder that a decompiled APK goes to. */
internal object ProjectFolders {

    private const val FALLBACK_NAME = "project"

    /** File systems stop at 255 bytes. The rest is for a number and for the user's own additions. */
    private const val MAX_NAME_BYTES = 200

    /**
     * A folder name for a project called [name], or else after its [apk].
     *
     * [name] is the label of the APK, so whoever made the APK chose it. It must not lead out of the
     * projects folder, nor name that folder itself: an existing project folder is deleted first.
     */
    fun baseName(name: String?, apk: File): String {
        val cleaned = (name ?: apk.nameWithoutExtension)
            .map { if (it == '/' || it == '\\' || it.isISOControl()) '_' else it }
            .joinToString("")
            .trim()
        return cut(cleaned).trimEnd().takeUnless { it.isEmpty() || it == "." || it == ".." } ?: FALLBACK_NAME
    }

    /** The folder [baseName] in [parent]; if that exists and [replace] is off, the first free one with a number. */
    fun choose(parent: File, baseName: String, replace: Boolean): File {
        val folder = File(parent, baseName)
        if (replace || !folder.exists()) return folder
        return generateSequence(1) { it + 1 }.map { File(parent, "$baseName($it)") }.first { !it.exists() }
    }

    /** The longest start of [name] that fits, without half a character at the end. */
    private fun cut(name: String): String {
        var bytes = 0
        var end = 0
        while (end < name.length) {
            val next = name.offsetByCodePoints(end, 1)
            bytes += name.substring(end, next).toByteArray().size
            if (bytes > MAX_NAME_BYTES) break
            end = next
        }
        return name.substring(0, end)
    }
}
