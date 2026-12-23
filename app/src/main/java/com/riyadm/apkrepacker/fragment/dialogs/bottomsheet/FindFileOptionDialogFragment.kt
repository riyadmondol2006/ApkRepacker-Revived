package com.riyadm.apkrepacker.fragment.dialogs.bottomsheet

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.riyadm.apkrepacker.databinding.BottomSheetFindFileOptionsBinding

/**
 * Actions for a search result: open with, open in editor, copy path and (for string results) replace.
 * Tells its parent fragment, an [ItemClickListener], what was chosen.
 */
class FindFileOptionDialogFragment : BottomSheetDialogFragment() {

    private var binding: BottomSheetFindFileOptionsBinding? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return BottomSheetFindFileOptionsBinding.inflate(inflater, container, false).also { binding = it }.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        b.replaceInFile.isVisible = arguments?.getBoolean(STRINGS_MODE) == true
        listOf(b.openWith, b.openInEditor, b.copyPath, b.replaceInFile).forEach { action ->
            action.setOnClickListener {
                (parentFragment as? ItemClickListener)?.onFileItemClick(it.id)
                dismiss()
            }
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    fun interface ItemClickListener {
        fun onFileItemClick(@IdRes item: Int)
    }

    companion object {
        const val TAG = "FindFileOptionDialogFragment"

        private const val STRINGS_MODE = "strings_mode"

        /** [stringsMode] is for the results of a text search. */
        fun newInstance(stringsMode: Boolean) = FindFileOptionDialogFragment().apply {
            arguments = Bundle().apply { putBoolean(STRINGS_MODE, stringsMode) }
        }
    }
}
