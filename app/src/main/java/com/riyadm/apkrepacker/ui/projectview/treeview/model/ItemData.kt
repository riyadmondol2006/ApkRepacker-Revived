/*
 * Apk Repacker Revived third-party notice:
 * Based on TreeRecyclerView (Zheng Haibo), https://github.com/nuptboyzhb/TreeRecyclerView
 * Copyright notices of that project:
 *   Copyright 2014  [Zheng Haibo](https://github.com/nuptboyzhb/)
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin and changed.
 * The changes are recorded in the git history of this repository.
 */
package com.riyadm.apkrepacker.ui.projectview.treeview.model

/** One row of the project tree: a folder ([ITEM_TYPE_PARENT]) or a file ([ITEM_TYPE_CHILD]). */
class ItemData(
    var type: Int = ITEM_TYPE_PARENT,
    var text: String? = null,
    var path: String? = null,
    var uuid: String? = null,
    var treeDepth: Int = 0,
    var children: List<ItemData>? = null,
) : Comparable<ItemData> {

    var isExpand: Boolean = false

    override fun compareTo(other: ItemData): Int =
        text.orEmpty().compareTo(other.text.orEmpty(), ignoreCase = true)

    companion object {
        const val ITEM_TYPE_PARENT = 0
        const val ITEM_TYPE_CHILD = 1
    }
}
