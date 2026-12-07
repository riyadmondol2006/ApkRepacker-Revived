/*
 * Apk Repacker Revived third-party notice:
 * Based on Apktool on Android (4455jkjh/Apktool-android), https://github.com/4455jkjh/Apktool-android
 * Licensed under the GNU General Public License, version 2. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin and changed.
 * The changes are recorded in the git history of this repository.
 */
package com.riyadm.apkrepacker.ui.keydialog

import android.content.Context
import android.util.AttributeSet
import androidx.preference.DialogPreference
import com.riyadm.apkrepacker.R

/**
 * Preference that opens [GenKeystoreDialogFragment] (the hosting preference fragment shows it
 * from onDisplayPreferenceDialog). Declared in res/xml/peference.xml when key creation is offered.
 */
class GenKeystorePreference(context: Context, attrs: AttributeSet?) : DialogPreference(context, attrs) {
    init {
        dialogLayoutResource = R.layout.dialog_generate_key
    }
}
