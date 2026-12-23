package com.riyadm.apkrepacker.signing

import android.content.Context
import androidx.annotation.StringRes
import androidx.preference.PreferenceManager
import com.riyadm.apkrepacker.ui.preferences.PreferenceHelper
import com.riyadm.apkrepacker.ui.preferences.PreferenceKeys

/** The signature schemes to use; the switches in the settings, for a start. */
internal data class SchemeSwitches(val v1: Boolean, val v2: Boolean, val v3: Boolean, val v4: Boolean)

/** Everything signing takes from Android, in one place so that the rest runs in plain JVM tests. */
internal interface SigningEnvironment {
    fun schemeSwitches(): SchemeSwitches

    /** The user's own key, or null while it is switched off. */
    fun customKey(): KeySettings?

    /** The key that comes with the app; throws if it can't be read. */
    fun testKey(): SigningKey

    fun text(@StringRes id: Int, vararg args: Any): String

    companion object {
        const val TEST_KEY = "key/testkey.pk8"
        const val TEST_CERTIFICATE = "key/testkey.x509.pem"
    }
}

/** Holds only the application context: a signer may outlive the screen that loaded it. */
internal class AndroidSigningEnvironment(context: Context) : SigningEnvironment {

    private val context: Context = context.applicationContext ?: context

    override fun schemeSwitches(): SchemeSwitches {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        return SchemeSwitches(
            v1 = preferences.getBoolean(PreferenceKeys.KEY_SIGN_V1, true),
            v2 = preferences.getBoolean(PreferenceKeys.KEY_USE_V2_SIGNATURE, true),
            v3 = preferences.getBoolean(PreferenceKeys.KEY_SIGN_V3, true),
            v4 = preferences.getBoolean(PreferenceKeys.KEY_SIGN_V4, false),
        )
    }

    override fun customKey(): KeySettings? {
        val preferences = PreferenceHelper.getInstance(context)
        if (!preferences.isCustomSign) return null
        return KeySettings(
            type = preferences.keyType ?: 0,
            keyPath = preferences.privateKeyPath.orEmpty(),
            aliasOrCertificate = preferences.certPath.orEmpty(),
            storePassword = preferences.storeKey?.ifEmpty { null },
            keyPassword = preferences.privateKey.orEmpty(),
        )
    }

    override fun testKey(): SigningKey = context.assets.open(SigningEnvironment.TEST_KEY).use { key ->
        context.assets.open(SigningEnvironment.TEST_CERTIFICATE).use { SigningKey.fromPkcs8(key, it) }
    }

    override fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
}
