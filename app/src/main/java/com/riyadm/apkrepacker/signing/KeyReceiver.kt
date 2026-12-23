package com.riyadm.apkrepacker.signing

import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.utils.SignUtil

/** Learns how loading a signing key ended: exactly one of the functions is called, once. */
internal interface KeyReceiver {
    fun onLoaded(signer: SignUtil)

    /** The file at [path] belongs to the user's key and is gone. [testKey] can sign in its place. */
    fun onFileMissing(path: String, testKey: SignUtil)

    /** The password of [key] isn't saved. */
    fun onPasswordNeeded(key: KeySettings)

    /** The key at [path] can't be used. */
    fun onFailed(path: String)
}

/** For jobs without a screen: every outcome is final, and a missing key only a warning. */
internal class BackgroundKeyReceiver(
    private val environment: SigningEnvironment,
    private val callback: SignUtil.LoadKeyCallback,
    private val onFailure: SignUtil.LoadKeyFailure,
    private val onWarning: SignUtil.LoadKeyFailure?,
) : KeyReceiver {

    override fun onLoaded(signer: SignUtil) = callback.call(signer)

    override fun onFileMissing(path: String, testKey: SignUtil) {
        onWarning?.call(environment.text(R.string.sign_key_missing_warning, path))
        callback.call(testKey)
    }

    override fun onPasswordNeeded(key: KeySettings) =
        onFailure.call(environment.text(R.string.build_sign_key_password_required, key.keyPath))

    override fun onFailed(path: String) =
        onFailure.call(environment.text(R.string.load_signature_file_fail, path))
}
