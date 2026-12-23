package com.riyadm.apkrepacker.fragment

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.activity.CodeEditorActivity
import com.riyadm.apkrepacker.databinding.FragmentFindListBinding
import com.riyadm.apkrepacker.fragment.dialogs.bottomsheet.FindFileOptionDialogFragment
import com.riyadm.apkrepacker.fragment.dialogs.bottomsheet.ReplaceInFileDialogFragment
import com.riyadm.apkrepacker.fragment.dialogs.bottomsheet.ReplaceInFileDialogViewModel
import com.riyadm.apkrepacker.model.SearchFinder
import com.riyadm.apkrepacker.search.TextSearch
import com.riyadm.apkrepacker.ui.filemanager.holder.FileHolder
import com.riyadm.apkrepacker.ui.filemanager.holder.FileListViewHolder
import com.riyadm.apkrepacker.ui.findresult.FoundStringsAdapter
import com.riyadm.apkrepacker.ui.findresult.MatchRows
import com.riyadm.apkrepacker.ui.findresult.ParentData
import com.riyadm.apkrepacker.ui.findresult.ParentViewHolder
import com.riyadm.apkrepacker.ui.findresult.files.SearchListAdapter
import com.riyadm.apkrepacker.ui.motion.applyExpressiveMotion
import com.riyadm.apkrepacker.ui.motion.springIn
import com.riyadm.apkrepacker.ui.motion.springOut
import com.riyadm.apkrepacker.utils.FileUtil
import com.riyadm.apkrepacker.utils.FragmentUtils
import com.riyadm.apkrepacker.utils.IntentUtils
import com.riyadm.apkrepacker.utils.StringUtils
import com.riyadm.apkrepacker.utils.common.DLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.fastscroll.FastScrollerBuilder
import java.io.File

/** Project-wide search: file names or text inside files, with a result list and bulk replace. */
class FindFragment : Fragment(),
    FindFileOptionDialogFragment.ItemClickListener,
    FileListViewHolder.OnItemClickListener,
    ParentViewHolder.ItemClickListener,
    ReplaceInFileDialogFragment.OnReplacedInterface,
    SearchSettingsFragment.ItemClickListener,
    OnBackPressedListener {

    private var binding: FragmentFindListBinding? = null

    private var mHolder: ParentViewHolder? = null
    private var searchText: String? = null
    private var stringFiles: List<File> = emptyList()
    private var selectedFile: File? = null
    private var filesAdapter: SearchListAdapter? = null
    private var stringsAdapter: FoundStringsAdapter? = null
    private var searchJob: Job? = null
    private val replaceViewModel: ReplaceInFileDialogViewModel by activityViewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return FragmentFindListBinding.inflate(inflater, container, false).also { binding = it }.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        // The options sheet of a result is still open after a rotation.
        savedInstanceState?.let { state ->
            selectedFile = state.getString(SELECTED_FILE)?.let(::File)
            searchText = state.getString(SEARCH_TEXT)
        }

        b.actionSearch.setOnClickListener { openSearchSettings() }
        b.actionFindReplace.setOnClickListener { openReplaceInFiles() }
        b.actionClear.setOnClickListener { clearResults() }

        b.findList.apply {
            layoutManager = LinearLayoutManager(requireContext())
            applyExpressiveMotion()
            FastScrollerBuilder(this).useMd2Style().build()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SELECTED_FILE, selectedFile?.path)
        outState.putString(SEARCH_TEXT, searchText)
    }

    override fun onDestroyView() {
        binding = null
        filesAdapter = null
        stringsAdapter = null
        super.onDestroyView()
    }

    private fun setResult(fileList: List<File>) {
        val b = binding ?: return
        b.actionFindReplace.springVisible(false)
        b.findCount(fileList.size)
        if (fileList.isEmpty()) {
            b.findList.adapter = null
            showEmpty(true)
            b.actionClear.springVisible(false)
            notifyNotFound()
            return
        }
        val adapter = SearchListAdapter(this).also { filesAdapter = it }
        stringsAdapter = null
        adapter.notifyDataUpdated(fileList.toMutableList())
        b.findList.adapter = adapter
        showEmpty(false)
        b.actionClear.springVisible(true)
    }

    /**
     * [files] are all files with a match, also those past the shown results: that's what a replace
     * works on. [note] (results not all shown) goes on a second line under the count.
     */
    private fun setStringResult(parentList: List<ParentData>, files: List<File>, note: String?) {
        val b = binding ?: return
        b.findCount(parentList.size)
        if (note != null) b.searchResultCount.append("\n" + note)
        if (parentList.isEmpty()) {
            b.findList.adapter = null
            showEmpty(true)
            b.actionClear.springVisible(false)
            b.actionFindReplace.springVisible(false)
            notifyNotFound()
            return
        }
        stringFiles = files
        val adapter = FoundStringsAdapter(requireContext(), this, parentList).also { stringsAdapter = it }
        filesAdapter = null
        b.findList.adapter = adapter
        showEmpty(false)
        b.actionClear.springVisible(true)
        b.actionFindReplace.springVisible(true)
    }

    /** Shows the indeterminate wait while a search runs. */
    private fun showProgress() {
        binding?.findLoading?.let { overlay ->
            if (!overlay.isVisible) overlay.springIn(fromScale = 0.96f)
        }
    }

    private fun hideProgress() {
        binding?.findLoading?.let { overlay ->
            if (overlay.isVisible) overlay.springOut(toScale = 0.96f) { overlay.visibility = View.GONE }
        }
    }

    private fun FragmentFindListBinding.findCount(count: Int) {
        searchResultCount.text = getString(R.string.search_result, count, searchText)
    }

    private fun showEmpty(empty: Boolean) {
        binding?.findEmpty?.let { if (empty != it.isVisible) it.springVisible(empty) }
    }

    private fun notifyNotFound() = showMessage(R.string.find_not_found)

    private fun showMessage(textRes: Int) {
        view?.let { Snackbar.make(it, textRes, Snackbar.LENGTH_SHORT).show() }
    }

    private fun View.springVisible(visible: Boolean) {
        if (visible) {
            if (!isVisible) springIn()
        } else if (isVisible) {
            springOut { visibility = View.GONE }
        }
    }

    private fun openSearchSettings() {
        FragmentUtils.add(SearchSettingsFragment(), childFragmentManager, R.id.fragment_container, SearchSettingsFragment.TAG)
    }

    private fun openReplaceInFiles() {
        replaceViewModel.files = stringFiles
        ReplaceInFileDialogFragment.newInstanceForFiles(searchText).also {
            it.setItemClickListener(this)
            it.show(parentFragmentManager, ReplaceInFileDialogFragment.TAG)
        }
    }

    private fun clearResults() {
        val b = binding ?: return
        filesAdapter?.clear()
        stringsAdapter?.clearData()
        filesAdapter = null
        stringsAdapter = null
        b.findList.adapter = null
        b.searchResultCount.text = ""
        b.actionClear.springVisible(false)
        b.actionFindReplace.springVisible(false)
        showEmpty(true)
    }

    override fun onFileItemClick(item: Int) {
        val file = selectedFile ?: return
        when (item) {
            R.id.open_with -> IntentUtils.openFileWithIntent(file)?.let { startActivity(it) }
            R.id.open_in_editor -> openInEditor(file)
            R.id.copy_path -> StringUtils.setClipboard(requireContext(), file.absolutePath, true)
            R.id.replace_in_file -> {
                ReplaceInFileDialogFragment.newInstance(searchText, file).also {
                    it.setItemClickListener(this)
                    it.show(parentFragmentManager, ReplaceInFileDialogFragment.TAG)
                }
            }
        }
    }

    override fun onTitleClick(file: String, id: Int, holder: ParentViewHolder) {
        selectedFile = File(file)
        mHolder = holder
        FindFileOptionDialogFragment.newInstance(stringsMode = true).show(childFragmentManager, FindFileOptionDialogFragment.TAG)
    }

    override fun onReplaced() {
        mHolder?.changeTextColor()
    }

    override fun onFileClick(item: FileHolder, position: Int) {
        val file = item.file
        when (FileUtil.FileType.getFileType(file)) {
            FileUtil.FileType.TXT,
            FileUtil.FileType.SMALI,
            FileUtil.FileType.JS,
            FileUtil.FileType.JSON,
            FileUtil.FileType.HTM,
            FileUtil.FileType.HTML,
            FileUtil.FileType.INI,
            FileUtil.FileType.XML -> openInEditor(file)
            else -> IntentUtils.openFileWithIntent(file)?.let { startActivity(it) }
        }
    }

    override fun onLongClick(item: FileHolder, position: Int) {
        selectedFile = item.file
        FindFileOptionDialogFragment.newInstance(stringsMode = false).show(childFragmentManager, FindFileOptionDialogFragment.TAG)
    }

    private fun openInEditor(file: File) {
        startActivity(Intent(requireContext(), CodeEditorActivity::class.java).putExtra("filePath", file.absolutePath))
    }

    override fun onSearchFileNames(folder: File, query: String, extensions: List<String>) = startSearch {
        val finder = SearchFinder().apply {
            currentPath = folder
            this.extensions = extensions
        }
        withContext(Dispatchers.IO) { finder.query(query) }
        searchText = query
        setResult(finder.fileList)
    }

    override fun onSearchText(search: TextSearch) = startSearch {
        val outcome = search.run(MAX_RESULTS)
        val rows = MatchRows(requireContext())
        val groups = withContext(Dispatchers.Default) { rows.groups(outcome.matches) }
        val shown = outcome.matches.size
        val note = if (outcome.total > shown) getString(R.string.search_results_capped, shown, outcome.total) else null
        searchText = search.query.text
        setStringResult(groups, outcome.files, note)
    }

    /** Runs [search], which also shows its result. A search that is still running is given up. */
    private fun startSearch(search: suspend () -> Unit) {
        searchJob?.cancel()
        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            showProgress()
            try {
                search()
            } catch (e: CancellationException) {
                // The view is gone, or the next search has taken over together with the progress.
                throw e
            } catch (e: Exception) {
                searchFailed(e)
            } catch (e: OutOfMemoryError) {
                searchFailed(e)
            }
            hideProgress()
        }
    }

    private fun searchFailed(reason: Throwable) {
        DLog.w(TAG, "Search failed", reason)
        showMessage(R.string.error)
    }

    override fun onBackPressed() {
        if (childFragmentManager.findFragmentByTag(SearchSettingsFragment.TAG) != null) {
            childFragmentManager.popBackStack()
        } else {
            requireActivity().finish()
        }
    }

    companion object {
        private const val TAG = "FindFragment"
        private const val SELECTED_FILE = "selected_file"
        private const val SEARCH_TEXT = "search_text"

        /** Matching lines shown at most; a search for a common word can find millions. */
        private const val MAX_RESULTS = 5000

        @JvmStatic
        fun getInstance(): FindFragment = FindFragment()
    }
}
