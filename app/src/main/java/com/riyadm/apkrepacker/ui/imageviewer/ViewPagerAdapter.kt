/*
 * Apk Repacker Revived third-party notice:
 * Based on Material Files (image viewer, IntentPathUtils), https://github.com/zhanghai/MaterialFiles
 * Copyright notices of that project:
 *   Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 *   Copyright (C) 2018 Hai Zhang
 * Licensed under the GNU General Public License, version 3 or later. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin, moved to ViewPager2 and changed.
 * The changes are recorded in the git history of this repository.
 */
package com.riyadm.apkrepacker.ui.imageviewer

import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

/** Base of the pager adapters here: an immutable list of [T] that diffs itself into the pager. */
abstract class ViewPagerAdapter<T : Any, VH : RecyclerView.ViewHolder> : RecyclerView.Adapter<VH>() {

    protected var items: List<T> = emptyList()
        private set

    init {
        setHasStableIds(true)
    }

    fun replace(newItems: List<T>) {
        val old = items
        val new = newItems.toList()
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = new.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) = old[oldPos] == new[newPos]
            override fun areContentsTheSame(oldPos: Int, newPos: Int) = old[oldPos] == new[newPos]
        })
        items = new
        diff.dispatchUpdatesTo(this)
    }

    override fun getItemCount() = items.size

    override fun getItemId(position: Int) = items[position].hashCode().toLong()
}
