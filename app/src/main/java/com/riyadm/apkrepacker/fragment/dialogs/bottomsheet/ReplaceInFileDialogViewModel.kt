package com.riyadm.apkrepacker.fragment.dialogs.bottomsheet

import androidx.lifecycle.ViewModel
import java.io.File

/**
 * Hands the files of a search result to the replace sheet; scoped to the activity. There can be
 * thousands, too many for the sheet's arguments: those are saved with the activity, which fails
 * above 1 MB.
 */
class ReplaceInFileDialogViewModel : ViewModel() {

    /** Null after the process was restarted. */
    var files: List<File>? = null
}
