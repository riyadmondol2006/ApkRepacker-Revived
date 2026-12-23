package com.riyadm.apkrepacker.ui.keydialog

import android.content.Context
import android.util.AttributeSet
import androidx.preference.DialogPreference

/**
 * The "create a key file" entry in the settings. Only an entry to tap: `SettingsFragment` opens
 * [GenKeystoreDialogFragment] for it.
 */
class GenKeystorePreference(context: Context, attrs: AttributeSet?) : DialogPreference(context, attrs) {
    init {
        isPersistent = false
    }
}
