package com.riyadm.apkrepacker.legal

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.databinding.FragmentLicenseTextBinding
import com.riyadm.apkrepacker.utils.FragmentUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The complete, unmodified text of one license or notice file from `assets/third_party/`. */
class LicenseTextFragment : Fragment() {

    private var binding: FragmentLicenseTextBinding? = null
    private var text: String? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FragmentLicenseTextBinding.inflate(inflater, container, false).also { binding = it }.root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ui = checkNotNull(binding)
        val args = requireArguments()
        ui.toolbar.title = args.getString(ARG_TITLE)
        ui.toolbar.subtitle = args.getString(ARG_SUBTITLE)
        ui.toolbar.setNavigationOnClickListener { FragmentUtils.remove(this) }
        ui.toolbar.inflateMenu(R.menu.menu_license_text)
        ui.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_copy_license) copyText()
            item.itemId == R.id.action_copy_license
        }

        ui.licenseText.layoutManager = LinearLayoutManager(requireContext())
        val file = args.getString(ARG_FILE).orEmpty()
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { ThirdPartyNotices.readText(context, file).let { it to TextChunks.split(it) } }
            }
            val b = binding ?: return@launch
            b.progress.isVisible = false
            loaded.onSuccess { (full, parts) ->
                text = full
                b.licenseText.adapter = ChunkAdapter(parts)
            }.onFailure {
                b.licenseText.adapter = ChunkAdapter(listOf(getString(R.string.legal_load_failed, it.message ?: it.javaClass.simpleName)))
            }
        }
    }

    private class ChunkAdapter(private val chunks: List<String>) : RecyclerView.Adapter<ChunkAdapter.Holder>() {
        class Holder(val view: TextView) : RecyclerView.ViewHolder(view)

        override fun getItemCount() = chunks.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_license_text, parent, false) as TextView)

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.view.text = chunks[position]
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun copyText() {
        val content = text ?: return
        val clipboard = requireContext().getSystemService<ClipboardManager>() ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(requireArguments().getString(ARG_TITLE), content))
        binding?.let { Snackbar.make(it.root, R.string.legal_text_copied, Snackbar.LENGTH_SHORT).show() }
    }

    companion object {
        private const val ARG_TITLE = "title"
        private const val ARG_SUBTITLE = "subtitle"
        private const val ARG_FILE = "file"

        fun newInstance(title: String, subtitle: String, file: String) = LicenseTextFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_TITLE, title)
                putString(ARG_SUBTITLE, subtitle)
                putString(ARG_FILE, file)
            }
        }
    }
}
