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
package com.riyadm.apkrepacker.ui.projectview.treeview.viewholder

import android.view.View
import androidx.recyclerview.widget.RecyclerView

open class BaseViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

    /** Horizontal padding that indents a row by its depth in the tree. */
    protected fun indentFor(depth: Int): Int {
        val res = itemView.resources
        return res.getDimensionPixelSize(com.riyadm.apkrepacker.R.dimen.space_2) +
            depth * res.getDimensionPixelSize(com.riyadm.apkrepacker.R.dimen.space_3)
    }
}
