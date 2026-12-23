package com.riyadm.apkrepacker.signing

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.utils.PermissionsUtils
import com.riyadm.apkrepacker.utils.SignUtil

/** For the screens: asks for what is missing and tells the user what went wrong. */
internal class KeyDialogs(
    context: Context,
    private val environment: SigningEnvironment,
    private val callback: SignUtil.LoadKeyCallback,
) : KeyReceiver {

    private val activity = PermissionsUtils.findActivity(context)

    override fun onLoaded(signer: SignUtil) = callback.call(signer)

    override fun onFileMissing(path: String, testKey: SignUtil) {
        val message = environment.text(R.string.sign_key_missing_warning, path)
        if (activity == null) {
            Log.w(TAG, message)
            callback.call(testKey)
            return
        }
        showDialog {
            setIcon(R.drawable.ic_m3_error_circle)
            setTitle(R.string.sign_key_missing_title)
            setMessage(message)
            setPositiveButton(R.string.sign_key_use_test_key) { _, _ -> callback.call(testKey) }
            setNegativeButton(android.R.string.cancel, null)
        }
    }

    override fun onPasswordNeeded(key: KeySettings) = showDialog {
        val form = LayoutInflater.from(context).inflate(R.layout.dialog_key_password, null)
        val margin = context.resources.getDimensionPixelSize(R.dimen.space_6)
        form.setPadding(margin, 0, margin, 0)
        form.findViewById<TextView>(R.id.msg).apply {
            text = key.keyPath
            visibility = View.VISIBLE
        }
        fun entered(id: Int) = form.findViewById<EditText>(id).text.toString()

        setTitle(R.string.enter_password)
        setView(form)
        setPositiveButton(android.R.string.ok) { _, _ ->
            val complete = key.withPasswords(store = entered(R.id.storePass), key = entered(R.id.keyPass))
            SignUtil.loadCustomKey(environment, complete, this@KeyDialogs)
        }
        setNegativeButton(android.R.string.cancel, null)
    }

    override fun onFailed(path: String) = showDialog {
        setTitle(R.string.error)
        setMessage(environment.text(R.string.load_signature_file_fail, path))
        setPositiveButton(R.string.ok, null)
    }

    private fun showDialog(content: MaterialAlertDialogBuilder.() -> Unit) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        MaterialAlertDialogBuilder(activity).apply(content).show()
    }

    private companion object {
        const val TAG = "SignUtil"
    }
}
