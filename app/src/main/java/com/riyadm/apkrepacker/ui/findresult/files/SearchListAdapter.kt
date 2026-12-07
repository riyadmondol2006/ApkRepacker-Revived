/*
 * Apk Repacker Revived third-party notice:
 * Based on Dir file manager (based on OI File Manager), https://github.com/veniosg/Dir
 * Copyright notices of that project:
 *   Copyright (C) 2014-2018 George Venios
 *   Copyright (C) 2007-2014 OpenIntents.org
 *   Copyright (C) 2018 George Venios
 *   Copyright (C) 2014-2016 George Venios
 *   Copyright (C) 2014-2015 George Venios
 *   Copyright (C) 2014 George Venios
 *   Copyright (C) 2017 George Venios
 *   Copyright (C) 2012 OpenIntents.org
 *   Copyright (C) 2007-2008 OpenIntents.org
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: moved to other packages, converted to Kotlin and changed.
 * The changes are recorded in the git history of this repository.
 */
package com.riyadm.apkrepacker.ui.findresult.files

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.riyadm.apkrepacker.ui.filemanager.holder.FileListViewHolder
import com.riyadm.apkrepacker.ui.filemanager.utils.Utils
import java.io.File

/** File-name search results. */
class SearchListAdapter(private val onItemClickListener: FileListViewHolder.OnItemClickListener) :
    RecyclerView.Adapter<SearchListViewHolder>() {

    private var data: MutableList<File> = mutableListOf()

    fun notifyDataUpdated(updatedData: MutableList<File>) {
        val firstUpdatedIndex = Utils.firstDifferentItemIndex(data, updatedData)
        if (firstUpdatedIndex == -1) return // lists are equal
        val oldCount = data.size
        data = updatedData
        if (firstUpdatedIndex == oldCount) {
            notifyItemRangeInserted(firstUpdatedIndex, updatedData.size - oldCount)
        } else {
            notifyDataSetChanged()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SearchListViewHolder = SearchListViewHolder(parent)

    override fun onBindViewHolder(holder: SearchListViewHolder, position: Int) {
        holder.bind(data[position].absoluteFile, position, onItemClickListener, false, true)
    }

    override fun getItemCount(): Int = data.size

    fun clear() {
        val count = data.size
        data = mutableListOf()
        notifyItemRangeRemoved(0, count)
    }
}
