package com.riyadm.apkrepacker.fragment.dialogs

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.databinding.DialogApkSignatureBinding
import com.riyadm.apkrepacker.signing.ApkSignatureInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date

/**
 * The signature of an APK: whether it verifies, with which schemes, its signer certificates
 * (with SHA-256 / SHA-1 fingerprints) and whether it would install over the app on this device.
 */
class ApkSignatureDialogFragment : DialogFragment() {

    private var binding: DialogApkSignatureBinding? = null
    private var reportText: CharSequence? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val ui = DialogApkSignatureBinding.inflate(layoutInflater)
        binding = ui
        val apk = File(requireArguments().getString(ARG_PATH).orEmpty())
        ui.signatureFile.text = apk.name

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.signature_info_title)
            .setView(ui.root)
            .setPositiveButton(R.string.close, null)
            .setNeutralButton(R.string.copy, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).apply {
                isEnabled = reportText != null
                setOnClickListener { copyReport() }
            }
        }

        val context = requireContext().applicationContext
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { ApkSignatureInspector.inspect(context, apk) } }
            val b = binding ?: return@launch
            b.signatureProgress.isVisible = false
            val text = result.fold(::format) { getString(R.string.signature_info_failed, it.message ?: it.javaClass.simpleName) }
            reportText = text
            b.signatureReport.text = text
            (this@ApkSignatureDialogFragment.dialog as? AlertDialog)?.getButton(AlertDialog.BUTTON_NEUTRAL)?.isEnabled = true
        }
        return dialog
    }

    override fun onDestroy() {
        binding = null
        super.onDestroy()
    }

    private fun format(report: ApkSignatureInspector.Report): CharSequence {
        val out = SpannableStringBuilder()
        fun heading(text: String) {
            if (out.isNotEmpty()) out.append("\n\n")
            val start = out.length
            out.append(text)
            out.setSpan(StyleSpan(Typeface.BOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        fun line(label: String, value: String, monospace: Boolean = false) {
            out.append('\n').append(label).append(": ")
            val start = out.length
            out.append(value)
            if (monospace) out.setSpan(TypefaceSpan("monospace"), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        heading(getString(if (report.verified) R.string.signature_verified else R.string.signature_not_verified))
        line(getString(R.string.signature_schemes), report.schemes.joinToString(", ").ifEmpty { getString(R.string.signature_none) })
        report.packageName?.let { line(getString(R.string.signature_package), it + (report.versionName?.let { v -> " ($v)" } ?: "")) }
        out.append('\n').append(
            getString(
                when (report.installed) {
                    ApkSignatureInspector.Installed.SAME_SIGNER -> R.string.signature_installed_same
                    ApkSignatureInspector.Installed.DIFFERENT_SIGNER -> R.string.signature_installed_different
                    ApkSignatureInspector.Installed.NOT_INSTALLED -> R.string.signature_installed_none
                    ApkSignatureInspector.Installed.UNKNOWN -> R.string.signature_installed_unknown
                },
            ),
        )

        report.signers.forEachIndexed { index, signer ->
            heading(getString(R.string.signature_signer, index + 1))
            line(getString(R.string.signature_subject), signer.subject)
            if (signer.issuer != signer.subject) line(getString(R.string.signature_issuer), signer.issuer)
            line(getString(R.string.signature_valid), "${date(signer.notBefore)} – ${date(signer.notAfter)}")
            line(getString(R.string.signature_key), "${signer.publicKey}, ${signer.signatureAlgorithm}")
            line(getString(R.string.signature_serial), signer.serialNumber, monospace = true)
            line("SHA-256", signer.sha256, monospace = true)
            line("SHA-1", signer.sha1, monospace = true)
        }
        if (report.errors.isNotEmpty()) {
            heading(getString(R.string.signature_errors))
            report.errors.forEach { out.append("\n• ").append(it) }
        }
        if (report.warnings.isNotEmpty()) {
            heading(getString(R.string.signature_warnings))
            report.warnings.forEach { out.append("\n• ").append(it) }
        }
        return out
    }

    private fun date(date: Date): String = DateFormat.getMediumDateFormat(requireContext()).format(date)

    private fun copyReport() {
        val text = reportText ?: return
        requireContext().getSystemService<ClipboardManager>()
            ?.setPrimaryClip(ClipData.newPlainText(getString(R.string.signature_info_title), text.toString()))
        Toast.makeText(requireContext(), R.string.copied, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val TAG = "ApkSignatureDialog"
        private const val ARG_PATH = "path"

        @JvmStatic
        fun show(fragmentManager: FragmentManager, apk: File) {
            ApkSignatureDialogFragment().apply {
                arguments = Bundle().apply { putString(ARG_PATH, apk.absolutePath) }
            }.show(fragmentManager, TAG)
        }
    }
}
