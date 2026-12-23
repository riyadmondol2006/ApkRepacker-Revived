package com.riyadm.apkrepacker.fragment.dialogs.bottomsheet

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.snackbar.Snackbar
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.databinding.BottomSheetDialogSearchReplaceBinding
import com.riyadm.apkrepacker.search.ReplaceReport
import com.riyadm.apkrepacker.search.TextQuery
import com.riyadm.apkrepacker.search.TextReplacer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.regex.PatternSyntaxException

/**
 * Bottom sheet that replaces text in one file or, in multi mode, in every file of a search result.
 * The work runs on the host activity's scope so it survives the sheet being dismissed.
 */
class ReplaceInFileDialogFragment : BottomSheetDialogFragment() {

    private val viewModel: ReplaceInFileDialogViewModel by activityViewModels()

    private var binding: BottomSheetDialogSearchReplaceBinding? = null
    private var onReplaced: OnReplacedInterface? = null

    /** The file to work on; null in multi mode, where the files come from [viewModel]. */
    private val singleFile: File? get() = arguments?.getString(FILE)?.let(::File)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return BottomSheetDialogSearchReplaceBinding.inflate(inflater, container, false).also { binding = it }.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        if (singleFile == null) {
            if (viewModel.files == null) {
                dismissAllowingStateLoss()
                return
            }
            b.titleTextView.setText(R.string.replace_in_files_title)
        }
        if (savedInstanceState == null) b.searchText.setText(arguments?.getString(SEARCH_TEXT))
        b.searchText.doAfterTextChanged { b.searchTextLayout.error = null }
        b.replaceText.doAfterTextChanged { b.replaceTextLayout.error = null }
        b.buttonBottomSheetDialogBaseOk.setOnClickListener { startReplace(b) }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    fun setItemClickListener(listener: OnReplacedInterface?) {
        onReplaced = listener
    }

    private fun startReplace(b: BottomSheetDialogSearchReplaceBinding) {
        val multi = singleFile == null
        val files = singleFile?.let(::listOf) ?: viewModel.files ?: return
        val replacer = createReplacer(b) ?: return
        val host = requireActivity()
        val callback = onReplaced

        host.lifecycleScope.launch {
            // Once started it finishes, even if a rotation ends this scope meanwhile.
            val report = withContext(NonCancellable) { replacer.replaceIn(files) }
            ensureActive()
            if (!multi && report.replaced.isNotEmpty()) callback?.onReplaced()
            val root = host.findViewById<View>(android.R.id.content)
            Snackbar.make(root, message(host, report, multi), Snackbar.LENGTH_LONG).show()
        }
        dismiss()
    }

    /** Null, with an error on the field to correct, if the input can't be used. */
    private fun createReplacer(b: BottomSheetDialogSearchReplaceBinding): TextReplacer? {
        b.searchTextLayout.error = null
        b.replaceTextLayout.error = null
        val findText = b.searchText.text?.toString().orEmpty()
        if (findText.isEmpty()) {
            b.searchTextLayout.error = getString(R.string.cannot_be_empty)
            return null
        }
        val query = try {
            TextQuery(
                text = findText,
                regex = b.regularExpCb.isChecked,
                matchCase = b.ignoreCaseCb.isChecked, // Labelled "Case sensitive", unlike its id.
                wholeWords = b.wholeWordsOnlyCb.isChecked,
            )
        } catch (e: PatternSyntaxException) {
            b.searchTextLayout.error = getString(R.string.batch_rename_bad_regex, e.description)
            return null
        }
        return try {
            TextReplacer(query, b.replaceText.text?.toString().orEmpty())
        } catch (e: IllegalArgumentException) {
            b.replaceTextLayout.error = getString(R.string.use_regex_to_find_tip)
            null
        }
    }

    private fun message(context: Context, report: ReplaceReport, multi: Boolean): String = when {
        report.failed.isNotEmpty() -> {
            val error = context.getString(R.string.error)
            if (multi) "$error: ${report.failed.joinToString { it.name }}" else error
        }
        report.replaced.isEmpty() -> context.getString(R.string.find_not_found)
        multi -> context.getString(R.string.toast_replace_in_files, report.replaced.size)
        else -> context.getString(R.string.replaced_successful)
    }

    fun interface OnReplacedInterface {
        fun onReplaced()
    }

    companion object {
        const val TAG = "ReplaceInFileDialogFragment"
        private const val FILE = "file"
        private const val SEARCH_TEXT = "search_text"

        /** Replaces in [file] only. */
        fun newInstance(searchText: String?, file: File) = ReplaceInFileDialogFragment().apply {
            arguments = Bundle().apply {
                putString(SEARCH_TEXT, searchText)
                putString(FILE, file.absolutePath)
            }
        }

        /** Replaces in all files that the activity's [ReplaceInFileDialogViewModel] holds. */
        fun newInstanceForFiles(searchText: String?) = ReplaceInFileDialogFragment().apply {
            arguments = Bundle().apply { putString(SEARCH_TEXT, searchText) }
        }
    }
}
