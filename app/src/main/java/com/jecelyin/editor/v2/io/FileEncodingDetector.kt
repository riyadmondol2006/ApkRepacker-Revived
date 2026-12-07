/*
 * Apk Repacker Revived third-party notice:
 * Based on 920 Text Editor (com.jecelyin editor and common code), https://github.com/jecelyin/920-text-editor-v2
 * Copyright notices of that project:
 *   Copyright 2018 Mr Duy
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin (most files) and changed.
 * The changes are recorded in the git history of this repository.
 */
/*
 * Copyright (C) 2016 Jecelyin Peng <jecelyin@gmail.com>
 *
 * This file is part of 920 Text Editor.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jecelyin.editor.v2.io

import android.text.TextUtils
import com.jecelyin.common.utils.DLog
import com.riyadm.apkrepacker.ide.editor.text.CharsetDetector
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream

/**
 * @author Jecelyin Peng <jecelyin@gmail.com>
 */
object FileEncodingDetector {
    const val DEFAULT_ENCODING = "UTF-8"

    @JvmStatic
    fun detectEncoding(file: File?): String {
        var encoding: String? = null
        try {
            val bufferedInputStream = BufferedInputStream(FileInputStream(file))
            encoding = CharsetDetector.detect(bufferedInputStream)
            bufferedInputStream.close()
        } catch (e: Exception) {
            DLog.e(e)
        }
        if (TextUtils.isEmpty(encoding)) {
            encoding = DEFAULT_ENCODING
        }

        return encoding!!
    }
}
