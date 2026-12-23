package com.riyadm.apkrepacker.signing

import com.riyadm.apkrepacker.ui.keydialog.KeyGenerator
import java.io.File
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.PrivateKey
import java.security.cert.X509Certificate

/** Where the user's own signing key is. Has no `toString()`, so the passwords can't end up in a log. */
internal class KeySettings(
    /** One of `KeyGenerator.TYPE_*`, the index into `R.array.key_format`. */
    private val type: Int,
    /** The key store, or the `.pk8` file. */
    val keyPath: String,
    /** The alias in the key store (empty: its first private key), or the certificate file of a `.pk8` key. */
    private val aliasOrCertificate: String,
    /** Null if it isn't saved and the user has to be asked for it. */
    private val storePassword: String?,
    /** Empty if it is the same as [storePassword]. */
    private val keyPassword: String,
) {

    /** What came out of [load]. */
    sealed interface Result {
        class Loaded(val key: SigningKey) : Result

        /** There is no file at [path], which belongs to the key. */
        class FileMissing(val path: String) : Result

        data object PasswordNeeded : Result

        /** Wrong password, damaged file, no such alias and the like. */
        class Unusable(val cause: Throwable) : Result
    }

    fun withPasswords(store: String, key: String) = KeySettings(type, keyPath, aliasOrCertificate, store, key)

    /** Opens the key; never throws. */
    fun load(): Result = try {
        when (type) {
            KeyGenerator.TYPE_JKS -> loadFromKeyStore("JKS")
            KeyGenerator.TYPE_PKCS12 -> loadFromKeyStore("PKCS12")
            KeyGenerator.TYPE_BKS -> loadFromKeyStore("BKS")
            KeyGenerator.TYPE_PK8 -> loadFromFiles()
            else -> throw KeyStoreException("Unknown key type $type")
        }
    } catch (e: Exception) {
        Result.Unusable(e)
    } catch (e: OutOfMemoryError) {
        // A damaged key store can claim entries of any length.
        Result.Unusable(e)
    }

    private fun loadFromFiles(): Result {
        missingFile(keyPath, aliasOrCertificate)?.let { return Result.FileMissing(it) }
        return File(keyPath).inputStream().use { key ->
            File(aliasOrCertificate).inputStream().use { Result.Loaded(SigningKey.fromPkcs8(key, it)) }
        }
    }

    private fun loadFromKeyStore(format: String): Result {
        missingFile(keyPath)?.let { return Result.FileMissing(it) }
        val storePassword = storePassword ?: return Result.PasswordNeeded
        val store = KeyStore.getInstance(format)
        File(keyPath).inputStream().buffered().use { store.load(it, storePassword.toCharArray()) }

        val alias = aliasOrCertificate.ifEmpty { store.firstPrivateKeyAlias() }
        val key = store.getKey(alias, keyPassword.ifEmpty { storePassword }.toCharArray()) as? PrivateKey
        val certificate = store.getCertificate(alias) as? X509Certificate
        if (key == null || certificate == null) throw KeyStoreException("'$alias' is not a private key with a certificate")
        return Result.Loaded(SigningKey(key, certificate))
    }

    /** A secret key is a "key entry" too, but only a private key comes with a certificate. */
    private fun KeyStore.firstPrivateKeyAlias(): String =
        aliases().toList().firstOrNull { isKeyEntry(it) && getCertificate(it) != null }
            ?: throw KeyStoreException("The key store has no private key")

    private fun missingFile(vararg paths: String): String? {
        if (paths.any { it.isBlank() }) throw KeyStoreException("No file is chosen for the key")
        return paths.firstOrNull { !File(it).exists() }
    }
}
