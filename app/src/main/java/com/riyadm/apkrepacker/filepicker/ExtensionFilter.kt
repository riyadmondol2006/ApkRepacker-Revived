/*
 * Apk Repacker Revived third-party notice:
 * Based on android-filepicker (Angad Singh), https://github.com/Angads25/android-filepicker
 * Copyright notices of that project:
 *   Copyright (C) 2016 Angad Singh
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin and rewritten in large parts.
 * The changes are recorded in the git history of this repository.
 */
package com.riyadm.apkrepacker.filepicker

import java.io.File
import java.io.FileFilter
import java.util.Locale

/** Hides dot-files and keeps only the entries a picker of the given type may show. */
class ExtensionFilter(private val selectType: Int, extensions: Array<String>?) : FileFilter {

    private val validExtensions: List<String> =
        (extensions ?: arrayOf("")).map { it.lowercase(Locale.getDefault()) }

    override fun accept(file: File): Boolean = when {
        file.name.startsWith(".") -> false
        // Directories are always listed so they can be navigated into.
        file.isDirectory -> file.canRead()
        // A folder picker still shows plain files (greyed out by the adapter) for context.
        selectType == FilePickerDialog.TYPE_DIR -> true
        else -> {
            val name = file.name.lowercase(Locale.getDefault())
            validExtensions.any { name.endsWith(it) }
        }
    }
}
