package com.riyadm.apkrepacker.legal

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.riyadm.apkrepacker.BuildConfig
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.databinding.FragmentLicensesBinding
import com.riyadm.apkrepacker.databinding.ItemLicenseComponentBinding
import com.riyadm.apkrepacker.databinding.ItemLicenseFooterBinding
import com.riyadm.apkrepacker.databinding.ItemLicenseProjectBinding
import com.riyadm.apkrepacker.databinding.ItemLicenseSectionBinding
import com.riyadm.apkrepacker.legal.ThirdPartyNotices.Component
import com.riyadm.apkrepacker.legal.ThirdPartyNotices.Kind
import com.riyadm.apkrepacker.utils.FragmentUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Licenses & legal notices: the app's own license (GPL-3.0) with its copyright, warranty and
 * modification notices and links to the source code, then every third-party component the APK
 * contains (libraries, copied source code, native binaries, assets, toolchain runtime code), each
 * with its copyright lines and a clearly labelled "Show Full License" button that opens the
 * complete, unmodified license text.
 */
class LicensesFragment : Fragment() {

    private var binding: FragmentLicensesBinding? = null
    private var notices: ThirdPartyNotices? = null
    private val adapter = Adapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FragmentLicensesBinding.inflate(inflater, container, false).also { binding = it }.root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ui = checkNotNull(binding)
        ui.toolbar.setNavigationOnClickListener { FragmentUtils.remove(this) }
        ui.recyclerLicenses.layoutManager = LinearLayoutManager(requireContext())
        ui.recyclerLicenses.adapter = adapter
        ui.search.doAfterTextChanged { showRows() }

        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { ThirdPartyNotices.load(context) } }
            val b = binding ?: return@launch
            b.progress.isVisible = false
            loaded.onSuccess {
                notices = it
                showRows()
            }.onFailure {
                b.empty.text = getString(R.string.legal_load_failed, it.message ?: it.javaClass.simpleName)
                b.empty.isVisible = true
            }
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun showRows() {
        val ui = binding ?: return
        val all = notices ?: return
        val query = ui.search.text?.toString()?.trim().orEmpty()
        val matching = all.components.filter { it.matches(query) }

        val rows = ArrayList<Row>()
        if (query.isEmpty()) rows += Row.ProjectRow(all.project)
        Kind.entries.forEach { kind ->
            val inKind = matching.filter { it.kind == kind }.sortedBy { it.name.lowercase(Locale.ROOT) }
            if (inKind.isNotEmpty()) {
                rows += Row.Section(kind, inKind.size)
                inKind.mapTo(rows) { Row.ComponentRow(it) }
            }
        }
        if (query.isEmpty()) rows += Row.Footer

        adapter.submit(rows)
        ui.empty.isVisible = rows.isEmpty()
        if (rows.isEmpty()) ui.empty.text = getString(R.string.legal_no_results, query)
    }

    private fun Component.matches(query: String): Boolean {
        if (query.isEmpty()) return true
        val haystack = sequenceOf(name, version, licenseNote) + copyright.asSequence() +
            licenses.asSequence().flatMap { sequenceOf(it.name, it.spdx) }
        return haystack.any { it?.contains(query, ignoreCase = true) == true }
    }

    private fun showText(title: String, subtitle: String, file: String) {
        FragmentUtils.add(
            LicenseTextFragment.newInstance(title, subtitle, file),
            requireActivity().supportFragmentManager,
            android.R.id.content,
        )
    }

    private fun openLink(url: String?) {
        if (url.isNullOrEmpty()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            binding?.let { Snackbar.make(it.root, url, Snackbar.LENGTH_LONG).show() }
        }
    }

    private sealed interface Row {
        data class ProjectRow(val project: ThirdPartyNotices.Project) : Row
        data class Section(val kind: Kind, val count: Int) : Row
        data class ComponentRow(val component: Component) : Row
        data object Footer : Row
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var rows: List<Row> = emptyList()

        @android.annotation.SuppressLint("NotifyDataSetChanged")
        fun submit(newRows: List<Row>) {
            rows = newRows
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = when (rows[position]) {
            is Row.ProjectRow -> TYPE_PROJECT
            is Row.Section -> TYPE_SECTION
            is Row.ComponentRow -> TYPE_COMPONENT
            Row.Footer -> TYPE_FOOTER
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_PROJECT -> Holder(ItemLicenseProjectBinding.inflate(inflater, parent, false))
                TYPE_SECTION -> Holder(ItemLicenseSectionBinding.inflate(inflater, parent, false))
                TYPE_FOOTER -> Holder(ItemLicenseFooterBinding.inflate(inflater, parent, false))
                else -> Holder(ItemLicenseComponentBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val binding = (holder as Holder<*>).binding
            when (val row = rows[position]) {
                is Row.ProjectRow -> bindProject(binding as ItemLicenseProjectBinding, row.project)
                is Row.Section -> bindSection(binding as ItemLicenseSectionBinding, row)
                is Row.ComponentRow -> bindComponent(binding as ItemLicenseComponentBinding, row.component)
                Row.Footer -> bindFooter(binding as ItemLicenseFooterBinding)
            }
        }

        private fun bindProject(ui: ItemLicenseProjectBinding, project: ThirdPartyNotices.Project) {
            ui.projectName.text = project.name
            ui.projectVersion.text = getString(R.string.legal_version, BuildConfig.VERSION_NAME)
            ui.projectLicense.text = getString(R.string.legal_license_label, project.license.name)
            ui.projectCopyright.text = project.copyright.joinToString("\n")
            ui.projectNotice.text = project.notice
            ui.projectModified.text = project.modified
            ui.projectModified.isVisible = !project.modified.isNullOrEmpty()
            ui.btnProjectLicense.setOnClickListener { showText(project.license.name, project.name, project.license.file) }
            ui.btnProjectSource.setOnClickListener { openLink(appSourceUrl(project.repository)) }
            ui.btnProjectThirdPartySource.setOnClickListener { openLink(releaseUrl(project.repository)) }
        }

        private fun bindSection(ui: ItemLicenseSectionBinding, section: Row.Section) {
            val (title, description) = when (section.kind) {
                Kind.LIBRARY -> R.string.legal_section_library to R.string.legal_section_library_desc
                Kind.SOURCE -> R.string.legal_section_source to R.string.legal_section_source_desc
                Kind.NATIVE -> R.string.legal_section_native to R.string.legal_section_native_desc
                Kind.ASSET -> R.string.legal_section_asset to R.string.legal_section_asset_desc
                Kind.TOOLCHAIN -> R.string.legal_section_toolchain to R.string.legal_section_toolchain_desc
            }
            ui.sectionTitle.text = getString(R.string.legal_section_title, getString(title), section.count)
            ui.sectionDescription.setText(description)
        }

        private fun bindComponent(ui: ItemLicenseComponentBinding, component: Component) {
            val context = ui.root.context
            ui.componentName.text = component.name
            ui.componentVersion.text = component.version?.let { getString(R.string.legal_version, it) }
            ui.componentVersion.isVisible = component.version != null
            ui.componentLicense.text = getString(
                if (component.licenses.size > 1) R.string.legal_licenses_label else R.string.legal_license_label,
                component.licenses.joinToString(" · ") { it.name },
            )
            ui.componentCopyright.text = component.copyright.joinToString("\n")
            ui.componentCopyright.isVisible = component.copyright.isNotEmpty()

            val notes = listOfNotNull(
                component.licenseNote,
                component.modified?.let { getString(R.string.legal_modified, it) },
                component.obligations,
            )
            ui.componentNotes.text = notes.joinToString("\n\n")
            ui.componentNotes.isVisible = notes.isNotEmpty()

            // Each license gets its own prominent, explicitly labelled button.
            ui.licenseButtons.removeAllViews()
            component.licenses.forEach { license ->
                val button = LayoutInflater.from(context)
                    .inflate(R.layout.item_license_button, ui.licenseButtons, false) as Button
                button.text = if (component.licenses.size > 1) {
                    getString(R.string.legal_show_full_license_named, license.name)
                } else {
                    getString(R.string.legal_show_full_license)
                }
                button.contentDescription = getString(R.string.legal_show_full_license_for, license.name, component.name)
                button.setOnClickListener { showText(license.name, component.name, license.file) }
                ui.licenseButtons.addView(button)
            }

            component.notices.forEach { notice ->
                val button = LayoutInflater.from(context)
                    .inflate(R.layout.item_license_notice_button, ui.licenseButtons, false) as Button
                button.text = if (component.notices.size > 1) {
                    getString(R.string.legal_show_notice_named, notice.name)
                } else {
                    getString(R.string.legal_show_notice)
                }
                button.setOnClickListener { showText(notice.name, component.name, notice.file) }
                ui.licenseButtons.addView(button)
            }
            ui.btnWebsite.isVisible = !component.url.isNullOrEmpty()
            ui.btnWebsite.setOnClickListener { openLink(component.url) }
            ui.btnSource.isVisible = !component.sourceUrl.isNullOrEmpty() && component.sourceUrl != component.url
            ui.btnSource.setOnClickListener { openLink(component.sourceUrl) }
        }

        private fun bindFooter(ui: ItemLicenseFooterBinding) {
            val repository = notices?.project?.repository.orEmpty()
            ui.footerText.text = getString(R.string.legal_source_offer, releaseUrl(repository), "$repository/issues")
            ui.btnFooterReleases.setOnClickListener { openLink(releaseUrl(repository)) }
        }
    }

    private class Holder<T : androidx.viewbinding.ViewBinding>(val binding: T) : RecyclerView.ViewHolder(binding.root)

    companion object {
        const val TAG = "LicensesFragment"

        private const val TYPE_PROJECT = 0
        private const val TYPE_SECTION = 1
        private const val TYPE_COMPONENT = 2
        private const val TYPE_FOOTER = 3

        /** The exact source this build was made from: the release tag, else the commit. */
        fun appSourceUrl(repository: String): String = when {
            BuildConfig.RELEASE_TAG.isNotEmpty() -> "$repository/tree/${BuildConfig.RELEASE_TAG}"
            BuildConfig.SOURCE_COMMIT.isNotEmpty() -> "$repository/tree/${BuildConfig.SOURCE_COMMIT}"
            else -> repository
        }

        /** The GitHub release of this build: the APK, its source code and the third-party source archive. */
        fun releaseUrl(repository: String): String =
            if (BuildConfig.RELEASE_TAG.isNotEmpty()) "$repository/releases/tag/${BuildConfig.RELEASE_TAG}" else "$repository/releases"

        /** Opens the screen full size over the activity (also from a bottom-navigation tab). */
        @JvmStatic
        fun show(fragment: Fragment) {
            FragmentUtils.add(LicensesFragment(), fragment.requireActivity().supportFragmentManager, android.R.id.content, TAG)
        }
    }
}
