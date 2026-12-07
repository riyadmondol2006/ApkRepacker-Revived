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

package com.riyadm.apkrepacker.ui.filemanager.storage.operation.argument

import com.riyadm.apkrepacker.fragment.base.BaseFilesFragment
import com.riyadm.apkrepacker.ui.filemanager.holder.FileHolder
import com.riyadm.apkrepacker.ui.filemanager.storage.operation.FileOperation
import java.io.File
import java.util.Arrays

class DeleteArguments private constructor(parentDirectory: File, fragment: BaseFilesFragment?, vararg victims: FileHolder) : FileOperation.Arguments(parentDirectory) {
    private val victims: MutableList<FileHolder> = ArrayList()
    private val mFragment: BaseFilesFragment? = fragment

    init {
        this.victims.addAll(Arrays.asList(*victims))
    }

    fun getVictims(): MutableList<FileHolder> {
        return victims
    }

    fun getBaseFragment(): BaseFilesFragment? {
        return mFragment
    }

    fun clear() {
        victims.clear()
    }

    companion object {
        @JvmStatic
        fun deleteArgs(parentDirectory: File, fragment: BaseFilesFragment?, vararg victims: FileHolder): DeleteArguments {
            return DeleteArguments(parentDirectory, fragment, *victims)
        }
    }
}
