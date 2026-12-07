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
package com.riyadm.apkrepacker.ui.filemanager.storage.operation.ui

import android.content.Context
import com.riyadm.apkrepacker.ui.notification.NotificationOperationStatusDisplayer
import java.io.File

object OperationStatusDisplayerInjector {
    private val NO_OP_DISPLAYER: OperationStatusDisplayer = object : OperationStatusDisplayer {
        override fun initChannels() {
        }

        override fun showCopySuccess(operationId: Int, destDir: File) {
        }

        override fun showCopyFailure(operationId: Int, destDir: File) {
        }

        override fun showMoveProgress(operationId: Int, destDir: File, moving: File, progress: Int, max: Int) {
        }

        override fun showMoveSuccess(operationId: Int, destDir: File) {
        }

        override fun showMoveFailure(operationId: Int, destDir: File) {
        }

        override fun showCopyProgress(operationId: Int, destDir: File, copying: File, progress: Int, max: Int) {
        }
    }

    @JvmStatic
    fun operationStatusDisplayer(context: Context): OperationStatusDisplayer {
        return NotificationOperationStatusDisplayer(context)
    }

    @JvmStatic
    fun noOpStatusDisplayer(): OperationStatusDisplayer {
        return NO_OP_DISPLAYER
    }
}
