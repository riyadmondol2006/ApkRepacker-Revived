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

import android.content.Context
import android.os.Bundle
import com.riyadm.apkrepacker.activity.BaseActivity
import com.riyadm.apkrepacker.ui.filemanager.FileAdapter
import com.riyadm.apkrepacker.utils.FileUtil
import com.sdsmdg.harjot.vectormaster.VectorMasterView
import java.io.File

class ImageViewerActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, ImageViewerFragment.newInstance(paths.orEmpty(), position), FRAGMENT_TAG)
                .commit()
        }
    }

    companion object {
        private const val FRAGMENT_TAG = "ImageViewerFragment"

        private var paths: List<String>? = null
        private var position = 0

        /** Collects the images (and vector XMLs) of the listed folder and remembers which one was opened. */
        @JvmStatic
        fun setViewerData(context: Context?, adapter: FileAdapter, path: File) {
            val shown = (0 until adapter.itemCount).mapNotNull { index ->
                val file = adapter.get(index).file
                val type = FileUtil.FileType.getFileType(file)
                val isVector = type == FileUtil.FileType.XML && VectorMasterView(context, file).isVector
                file.absolutePath.takeIf { type == FileUtil.FileType.IMAGE || it == path.path || isVector }
            }
            val index = shown.indexOf(path.path)
            if (index == -1) return
            paths = shown
            position = index
        }
    }
}
