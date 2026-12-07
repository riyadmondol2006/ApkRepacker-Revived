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
import com.riyadm.apkrepacker.ui.filemanager.holder.FileListViewHolder
import com.riyadm.apkrepacker.utils.ProjectUtils
import java.io.File

/** A file row that shows the path relative to the project instead of the file size. */
class SearchListViewHolder internal constructor(parent: ViewGroup) : FileListViewHolder(parent) {

    override fun bind(filePath: File, position: Int, listener: OnItemClickListener, selected: Boolean, projectMode: Boolean) {
        super.bind(filePath, position, listener, selected, projectMode)
        mFileSize.text = filePath.absolutePath.removePrefix(ProjectUtils.getProjectPath() + "/")
    }
}
