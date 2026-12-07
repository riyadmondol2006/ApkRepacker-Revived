/*
 * Apk Repacker Revived third-party notice:
 * Based on Dir file manager (based on OI File Manager), https://github.com/veniosg/Dir
 * Copyright notices of that project:
 *   Copyright (C) 2007-2014 OpenIntents.org
 *   Copyright (C) 2012 OpenIntents.org
 *   Copyright (C) 2007-2008 OpenIntents.org
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: moved to other packages, converted to Kotlin and changed.
 * The changes are recorded in the git history of this repository.
 */
/*
 * Copyright (C) 2018 George Venios
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.riyadm.apkrepacker.ui.filemanager.storage.access

import android.content.Context
import java.io.File

/**
 * Uses the Scoped Directory Access to handle external storage permissions.
 * This provides a much improved UX and interface compared to the Storage Access Framework.
 */
internal class SdaStorageAccessManager(context: Context) : StorageAccessManager {
    // To be implemented as part of #77
    private val context: Context = context.applicationContext

    override fun hasWriteAccess(fileInStorage: File): Boolean {
        return false
    }

    override fun requestWriteAccess(fileInStorage: File, listener: StorageAccessManager.AccessPermissionListener) {

    }

    override fun isSafBased(): Boolean {
        return false
    }
}
