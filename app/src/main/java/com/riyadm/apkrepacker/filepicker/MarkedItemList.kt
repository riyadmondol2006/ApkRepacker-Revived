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

/** Process-wide set of the picker's selected entries, keyed by absolute path. */
object MarkedItemList {

    private val marked = LinkedHashMap<String, FileListItem>()

    @JvmStatic
    fun addMultiItem(item: FileListItem) {
        marked[item.path] = item
    }

    @JvmStatic
    fun removeSelectedItem(key: String?) {
        marked.remove(key)
    }

    @JvmStatic
    fun hasItem(key: String?): Boolean = marked.containsKey(key)

    @JvmStatic
    fun clearSelectionList() {
        marked.clear()
    }

    @JvmStatic
    fun addSingleFile(item: FileListItem) {
        marked.clear()
        marked[item.path] = item
    }

    @JvmStatic
    val selectedPaths: Array<String>
        get() = marked.keys.toTypedArray()

    @JvmStatic
    val fileCount: Int
        get() = marked.size
}
