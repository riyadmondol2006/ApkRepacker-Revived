package com.riyadm.apkrepacker.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.android.material.chip.Chip
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.databinding.FragmentBatchRenameBinding
import com.riyadm.apkrepacker.ui.filemanager.rename.RenamePattern

/** Batch rename form: a filename pattern with insertable variables, find & replace and numbering. */
class BatchRenameFragment : Fragment() {

    private var binding: FragmentBatchRenameBinding? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return FragmentBatchRenameBinding.inflate(inflater, container, false).also { binding = it }.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        b.buttonPreview.setOnClickListener { showPreview() }
        b.buttonRename.setOnClickListener { rename() }
        addVariableChips()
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

    private fun showPreview() {
    }

    private fun rename() {
    }
}
