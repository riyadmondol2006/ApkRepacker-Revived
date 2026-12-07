/*
 * Apk Repacker Revived third-party notice:
 * Based on 920 Text Editor (com.jecelyin editor and common code), https://github.com/jecelyin/920-text-editor-v2
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin (most files) and changed.
 * The changes are recorded in the git history of this repository.
 */
/*
 * Copyright 2018 Mr Duy
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jecelyin.editor.v2.dialog

import android.content.Context
import android.content.DialogInterface
import com.riyadm.apkrepacker.R

/**
 * Asks whether to save the changed files before leaving; [callback] gets the pressed button
 * (positive = save, negative = discard, neutral = stay).
 *
 * @author Jecelyin Peng <jecelyin@gmail.com>
 */
class SaveConfirmDialog(
    context: Context,
    private val filename: String?,
    private val callback: DialogInterface.OnClickListener?
) : AbstractDialog(context) {

    override fun show() {
        getBuilder()
            .setTitle(R.string.confirm_save)
            .setMessage(context.getString(R.string.confirm_save_msg, filename))
            .setPositiveButton(R.string.yes, callback)
            .setNegativeButton(R.string.no, callback)
            .setNeutralButton(R.string.cancel, callback)
            .show()
    }
}
