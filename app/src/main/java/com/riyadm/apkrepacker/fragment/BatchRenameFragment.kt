package com.riyadm.apkrepacker.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.databinding.FragmentBatchRenameBinding
import com.riyadm.apkrepacker.ui.filemanager.holder.FileHolder
import com.riyadm.apkrepacker.ui.filemanager.rename.RenamePattern
import com.riyadm.apkrepacker.ui.filemanager.storage.DocumentFileUtils
import com.riyadm.apkrepacker.ui.filemanager.utils.MediaScannerUtils
import com.riyadm.apkrepacker.utils.FragmentUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.regex.PatternSyntaxException

/**
 * Batch rename of the files selected in a file browser: a name pattern with insertable variables,
 * find & replace (optionally a regular expression) and a sequence number, with a live preview of
 * every new name. Renaming goes through temporary names, so names can be swapped (a -> b, b -> a),
 * and is undone if any step fails. The result reaches the browser under the request key given to [show].
 */
class BatchRenameFragment : Fragment() {

    private var binding: FragmentBatchRenameBinding? = null
    private val files: List<File> by lazy {
        requireArguments().getStringArrayList(ARG_PATHS).orEmpty().map(::File)
    }

    /** The current plan: each file and its new name, or why it can't be applied. */
    private var plan: Plan? = null

    private sealed interface Plan {
        data class Ok(val renames: List<Pair<File, String>>) : Plan
        data class Problem(val message: String, val renames: List<Pair<File, String>>) : Plan
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FragmentBatchRenameBinding.inflate(inflater, container, false).also { binding = it }.root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        b.toolbar.title = resources.getQuantityString(R.plurals.batch_rename_title, files.size, files.size)
        b.toolbar.setNavigationOnClickListener { FragmentUtils.remove(this) }
        b.buttonRename.setOnClickListener { rename() }
        addVariableChips()
        listOf(b.pattern, b.replaceText, b.replaceWith, b.numberingStart).forEach { it.doAfterTextChanged { updatePreview() } }
        b.cbRegex.setOnCheckedChangeListener { _, _ -> updatePreview() }
        updatePreview()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun addVariableChips() {
        val b = binding ?: return
        for (token in RenamePattern.Token.entries) {
            val chip = layoutInflater.inflate(R.layout.item_variable_chip_e, b.patternHelp, false) as Chip
            chip.text = "${token.text} - ${getString(token.label)}"
            chip.setOnClickListener { insertIntoPattern(token.text) }
            b.patternHelp.addView(chip)
        }
    }

    private fun insertIntoPattern(token: String) {
        val field = binding?.pattern ?: return
        val text = field.text ?: return
        val at = field.selectionStart.let { if (it < 0) text.length else it }
        text.insert(at, token)
    }

    private fun numberingStart(): Int = binding?.numberingStart?.text?.toString()?.toIntOrNull() ?: 0

    /** The rename pattern of the form, or null when there is nothing to do. */
    fun createProcessor(): RenamePattern? {
        val b = binding ?: return null
        val pattern = b.pattern.text?.toString().orEmpty()
        val replaceText = b.replaceText.text?.toString().orEmpty()
        if (pattern.isEmpty() && replaceText.isEmpty()) return null

        val replaceWith = b.replaceWith.text?.toString().orEmpty()
        val processor = RenamePattern(pattern, numberingStart())
        if (replaceText.isNotEmpty()) {
            processor.replace(replaceText, replaceWith, b.cbRegex.isChecked)
        }
        return processor
    }

    /** Works out every new name and checks them, then shows the result. */
    private fun updatePreview() {
        val b = binding ?: return
        val context = requireContext()
        val newPlan = try {
            val processor = createProcessor()
            if (processor == null) null else check(files.map { it to processor.apply(FileHolder(it, context), context) }, context)
        } catch (e: PatternSyntaxException) {
            Plan.Problem(getString(R.string.batch_rename_bad_regex, e.description), emptyList())
        }
        plan = newPlan

        val renames = when (newPlan) {
            is Plan.Ok -> newPlan.renames
            is Plan.Problem -> newPlan.renames
            null -> files.map { it to it.name }
        }
        b.previewList.text = buildString {
            renames.take(MAX_PREVIEW).forEachIndexed { index, (file, name) ->
                if (index > 0) append('\n')
                append(file.name)
                if (name != file.name) append("  →  ").append(name)
            }
            if (renames.size > MAX_PREVIEW) append('\n').append(getString(R.string.batch_rename_more, renames.size - MAX_PREVIEW))
        }
        b.previewProblem.isVisible = newPlan is Plan.Problem
        b.previewProblem.text = (newPlan as? Plan.Problem)?.message
        b.buttonRename.isEnabled = newPlan is Plan.Ok && newPlan.renames.any { (file, name) -> file.name != name }
    }

    private fun check(renames: List<Pair<File, String>>, context: Context): Plan {
        renames.firstOrNull { (_, name) -> name.isBlank() || name == "." || name == ".." }?.let { (file, _) ->
            return Plan.Problem(context.getString(R.string.batch_rename_empty_name, file.name), renames)
        }
        renames.firstOrNull { (_, name) -> name.contains('/') || name.contains('\u0000') }?.let { (_, name) ->
            return Plan.Problem(context.getString(R.string.batch_rename_bad_char, name), renames)
        }
        // Shared storage ignores letter case, so "A.txt" and "a.txt" are the same name there.
        renames.groupBy { (file, name) -> File(file.parentFile, name).path.lowercase(Locale.ROOT) }
            .values.firstOrNull { it.size > 1 }?.let { same ->
                return Plan.Problem(context.getString(R.string.batch_rename_duplicate, same.first().second), renames)
            }
        val renamed = renames.map { it.first.path.lowercase(Locale.ROOT) }.toSet()
        renames.firstOrNull { (file, name) ->
            val target = File(file.parentFile, name)
            name != file.name && target.exists() && target.path.lowercase(Locale.ROOT) !in renamed
        }?.let { (_, name) ->
            return Plan.Problem(context.getString(R.string.batch_rename_exists, name), renames)
        }
        return Plan.Ok(renames)
    }

    private fun rename() {
        val current = plan as? Plan.Ok ?: return
        val renames = current.renames.filter { (file, name) -> file.name != name }
        val b = binding ?: return
        b.buttonRename.isEnabled = false
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            val error = withContext(Dispatchers.IO) { runCatching { renameAll(context, renames) }.exceptionOrNull() }
            val manager = parentFragmentManager
            manager.setFragmentResult(
                requireArguments().getString(ARG_RESULT_KEY, RESULT_KEY),
                bundleOf(RESULT_COUNT to if (error == null) renames.size else 0, RESULT_ERROR to error?.message),
            )
            if (error == null) {
                FragmentUtils.remove(this@BatchRenameFragment)
            } else {
                updatePreview()
            }
        }
    }

    /**
     * Renames in two steps (each file to a temporary name, then to its new name), so that names can
     * be exchanged between the files. Any failure puts every file back under its old name.
     */
    private fun renameAll(context: Context, renames: List<Pair<File, String>>) {
        val tag = System.currentTimeMillis().toString(36)
        val steps = renames.mapIndexed { index, (file, name) ->
            Triple(file, File(file.parentFile, ".rename-$tag-$index"), File(file.parentFile, name))
        }
        val done = ArrayList<Pair<File, File>>() // (now at, originally at)
        try {
            for ((source, temp, _) in steps) {
                move(context, source, temp)
                done += temp to source
            }
            done.clear()
            for ((source, temp, target) in steps) {
                move(context, temp, target)
                done += target to source
            }
        } catch (e: Exception) {
            // Undo what was done: whatever moved goes back to its old name.
            done.asReversed().forEach { (now, original) -> runCatching { move(context, now, original) } }
            steps.forEach { (source, temp, _) -> if (temp.exists() && !source.exists()) runCatching { move(context, temp, source) } }
            throw e
        }
        steps.forEach { (source, _, target) ->
            MediaScannerUtils.informPathsDeleted(context, listOf(source.absolutePath))
            if (target.isFile) MediaScannerUtils.informFileAdded(context, target) else MediaScannerUtils.informFolderAdded(context, target)
        }
    }

    /** Renames [from] to [to] in the same folder: directly, or through the SD card's document tree. */
    private fun move(context: Context, from: File, to: File) {
        if (from.renameTo(to)) return
        val document = DocumentFileUtils.findFile(context, from)
        if (document == null || !document.renameTo(to.name)) {
            throw java.io.IOException(context.getString(R.string.batch_rename_failed_file, from.name, to.name))
        }
    }

    companion object {
        const val TAG = "BatchRenameFragment"
        const val RESULT_KEY = "batch_rename_result"
        const val RESULT_COUNT = "count"
        const val RESULT_ERROR = "error"
        private const val ARG_PATHS = "paths"
        private const val ARG_RESULT_KEY = "result_key"
        private const val MAX_PREVIEW = 300

        /**
         * Opens the batch rename screen over the activity for [files] (all in one folder). The
         * outcome ([RESULT_COUNT] or [RESULT_ERROR]) is set as fragment result [resultKey] on
         * [fragmentManager].
         */
        @JvmStatic
        fun show(fragmentManager: FragmentManager, files: List<File>, resultKey: String = RESULT_KEY) {
            val fragment = BatchRenameFragment().apply {
                arguments = bundleOf(ARG_PATHS to ArrayList(files.map { it.absolutePath }), ARG_RESULT_KEY to resultKey)
            }
            FragmentUtils.add(fragment, fragmentManager, android.R.id.content, TAG)
        }
    }
}
