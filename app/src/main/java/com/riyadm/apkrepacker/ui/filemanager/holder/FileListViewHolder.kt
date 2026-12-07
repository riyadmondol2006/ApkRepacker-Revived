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
package com.riyadm.apkrepacker.ui.filemanager.holder

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.listitem.ListItemViewHolder
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.databinding.ListItemFileBinding
import com.riyadm.apkrepacker.ui.filemanager.FileTone
import com.riyadm.apkrepacker.ui.filemanager.misc.ThumbnailHelper
import com.riyadm.apkrepacker.ui.motion.pressSpring
import java.io.File

/**
 * Expressive file row: a segmented list item with a tonal leading tile that morphs into a check
 * while the row is selected. Subclasses may override [bind] to change the supporting text.
 */
open class FileListViewHolder private constructor(private val binding: ListItemFileBinding) :
    ListItemViewHolder(binding.root) {

    constructor(parent: ViewGroup) : this(ListItemFileBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    @JvmField
    var mFileSize: TextView = binding.listItemSize

    init {
        binding.fileRow.pressSpring(0.98f)
        // The tile is a touch shortcut for the row's long-press; keep it out of TalkBack as an unlabeled button.
        binding.listItemImage.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    open fun bind(filePath: File, position: Int, listener: OnItemClickListener, selected: Boolean, projectMode: Boolean) {
        bind(FileHolder(filePath, itemView.context), position, listener, selected, projectMode)
    }

    /** Binds [item] from its cached attributes ([FileHolder.loadAttributes]); no disk access here. */
    fun bind(item: FileHolder, position: Int, listener: OnItemClickListener, selected: Boolean, projectMode: Boolean) {
        val context = itemView.context
        val type = item.fileType
        val isDirectory = item.isDirectory

        val tile = binding.listItemImage
        val tone = FileTone.of(type)
        tile.setTone(tone.container, tone.onContainer)
        tile.setIconRes(FileTone.iconOf(type))
        ThumbnailHelper.requestIcon(item, tile.iconView, projectMode)

        binding.listItemName.text = item.name
        binding.listItemSize.text = if (isDirectory) context.getString(R.string.directory) else item.getFormattedSize(context, false)
        binding.listItemDate.text = item.getFormattedModificationDate(context)
        binding.listItemChevron.isVisible = isDirectory

        bindSelection(selected, animate = false)

        fun currentPosition() = bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION } ?: position
        binding.fileRow.setOnClickListener { listener.onFileClick(item, currentPosition()) }
        binding.fileRow.setOnLongClickListener {
            listener.onLongClick(item, currentPosition())
            true
        }
        tile.setOnClickListener { listener.onLongClick(item, currentPosition()) }
        binding.fileRow.contentDescription = if (selected) {
            context.getString(R.string.files_item_selected, item.name)
        } else {
            null
        }
    }

    /** Applies only the selection look; used for payload-only rebinds so the morph can animate. */
    fun bindSelection(selected: Boolean, animate: Boolean) {
        binding.fileRow.isChecked = selected
        binding.listItemImage.setTileSelected(selected, animate)
    }

    interface OnItemClickListener {
        fun onFileClick(item: FileHolder, position: Int)

        fun onLongClick(item: FileHolder, position: Int)
    }
}
