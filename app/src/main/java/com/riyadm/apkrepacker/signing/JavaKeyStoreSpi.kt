package com.riyadm.apkrepacker.signing

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.Key
import java.security.KeyStoreException
import java.security.KeyStoreSpi
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.Locale

/**
 * The JKS key store format, the default of `keytool` before Java 9, which Android's runtime can't
 * read or write. Registered as `KeyStore.JKS` by [JksSupport][com.riyadm.apkrepacker.utils.JksSupport].
 *
 * Layout: magic 0xFEEDFEED, version 2, the entry count, then each entry (1 = private key with its
 * certificate chain, 2 = trusted certificate) with its alias and creation date, and finally a
 * SHA-1 integrity digest over the password, the phrase "Mighty Aphrodite" and everything before
 * it. A private key is stored as an EncryptedPrivateKeyInfo whose data is the PKCS#8 key XORed
 * with a SHA-1 key stream of the password and a random salt, followed by a SHA-1 check value.
 * Aliases are case-insensitive (kept in lower case), as in every JKS implementation.
 */
class JavaKeyStoreSpi : KeyStoreSpi() {

    private sealed class Entry(val date: Date)

    private class KeyEntry(date: Date, val protectedKey: ByteArray, val chain: Array<Certificate>) : Entry(date)

    private class TrustedCertEntry(date: Date, val certificate: Certificate) : Entry(date)

    private val entries = LinkedHashMap<String, Entry>()

    private fun key(alias: String) = alias.lowercase(Locale.ENGLISH)

    override fun engineGetKey(alias: String, password: CharArray?): Key? {
        val entry = synchronized(entries) { entries[key(alias)] } as? KeyEntry ?: return null
        if (password == null) throw UnrecoverableKeyException("A password is needed to recover the key")
        return KeyProtector.recover(entry.protectedKey, password)
    }

    override fun engineGetCertificateChain(alias: String): Array<Certificate>? =
        (synchronized(entries) { entries[key(alias)] } as? KeyEntry)?.chain?.clone()

    override fun engineGetCertificate(alias: String): Certificate? = when (val entry = synchronized(entries) { entries[key(alias)] }) {
        is KeyEntry -> entry.chain.firstOrNull()
        is TrustedCertEntry -> entry.certificate
        null -> null
    }

    override fun engineGetCreationDate(alias: String): Date? = synchronized(entries) { entries[key(alias)] }?.date?.let { Date(it.time) }

    override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) {
        if (key !is PrivateKey) throw KeyStoreException("JKS can only store private keys, not ${key.javaClass.name}")
        if (password == null) throw KeyStoreException("A password is needed to protect the key")
        if (chain.isNullOrEmpty()) throw KeyStoreException("A private key needs its certificate chain")
        val protectedKey = KeyProtector.protect(key, password)
        synchronized(entries) { entries[key(alias)] = KeyEntry(Date(), protectedKey, arrayOf(*chain)) }
    }

    override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) {
        if (chain.isNullOrEmpty()) throw KeyStoreException("A private key needs its certificate chain")
        try {
            KeyProtector.algorithmOf(key) // must be an EncryptedPrivateKeyInfo
        } catch (e: IOException) {
            throw KeyStoreException("The key is not a protected private key", e)
        }
        synchronized(entries) { entries[key(alias)] = KeyEntry(Date(), key.clone(), arrayOf(*chain)) }
    }

    override fun engineSetCertificateEntry(alias: String, cert: Certificate) {
        synchronized(entries) {
            if (entries[key(alias)] is KeyEntry) throw KeyStoreException("Cannot overwrite the certificate of a private key entry")
            entries[key(alias)] = TrustedCertEntry(Date(), cert)
        }
    }

    override fun engineDeleteEntry(alias: String) {
        synchronized(entries) { entries.remove(key(alias)) }
    }

    override fun engineAliases(): Enumeration<String> = Collections.enumeration(synchronized(entries) { entries.keys.toList() })

    override fun engineContainsAlias(alias: String): Boolean = synchronized(entries) { entries.containsKey(key(alias)) }

    override fun engineSize(): Int = synchronized(entries) { entries.size }

    override fun engineIsKeyEntry(alias: String): Boolean = synchronized(entries) { entries[key(alias)] } is KeyEntry

    override fun engineIsCertificateEntry(alias: String): Boolean = synchronized(entries) { entries[key(alias)] } is TrustedCertEntry

    override fun engineGetCertificateAlias(cert: Certificate): String? = synchronized(entries) {
        entries.entries.firstOrNull { (_, entry) ->
            when (entry) {
                is KeyEntry -> entry.chain.firstOrNull() == cert
                is TrustedCertEntry -> entry.certificate == cert
            }
        }?.key
    }

    override fun engineStore(stream: OutputStream, password: CharArray?) {
        if (password == null) throw IllegalArgumentException("A password is needed to store a JKS key store")
        val digest = integrityDigest(password)
        val out = DataOutputStream(DigestOutputStream(stream, digest))
        synchronized(entries) {
            out.writeInt(MAGIC)
            out.writeInt(VERSION_2)
            out.writeInt(entries.size)
            entries.forEach { (alias, entry) ->
                when (entry) {
                    is KeyEntry -> {
                        out.writeInt(TAG_PRIVATE_KEY)
                        out.writeUTF(alias)
                        out.writeLong(entry.date.time)
                        out.writeInt(entry.protectedKey.size)
                        out.write(entry.protectedKey)
                        out.writeInt(entry.chain.size)
                        entry.chain.forEach { writeCertificate(out, it) }
                    }
                    is TrustedCertEntry -> {
                        out.writeInt(TAG_TRUSTED_CERT)
                        out.writeUTF(alias)
                        out.writeLong(entry.date.time)
                        writeCertificate(out, entry.certificate)
                    }
                }
            }
        }
        // The digest itself is not part of what it covers.
        val value = digest.digest()
        out.flush()
        stream.write(value)
        stream.flush()
    }

    override fun engineLoad(stream: InputStream?, password: CharArray?) {
        synchronized(entries) {
            entries.clear()
            if (stream == null) return
            val digest = password?.let { integrityDigest(it) }
            val input = DataInputStream(if (digest != null) DigestInputStream(stream, digest) else stream)
            if (input.readInt() != MAGIC) throw IOException("Not a JKS key store")
            val version = input.readInt()
            if (version != VERSION_1 && version != VERSION_2) throw IOException("Unsupported JKS version $version")
            val factories = HashMap<String, CertificateFactory>()
            val loaded = LinkedHashMap<String, Entry>()
            repeat(input.readInt()) {
                val tag = input.readInt()
                val alias = input.readUTF()
                val date = Date(input.readLong())
                loaded[key(alias)] = when (tag) {
                    TAG_PRIVATE_KEY -> {
                        val protectedKey = ByteArray(input.readInt()).also { input.readFully(it) }
                        val chain = Array(input.readInt()) { readCertificate(input, version, factories) }
                        KeyEntry(date, protectedKey, chain)
                    }
                    TAG_TRUSTED_CERT -> TrustedCertEntry(date, readCertificate(input, version, factories))
                    else -> throw IOException("Unsupported JKS entry type $tag (only JKS, not JCEKS, is supported)")
                }
            }
            if (digest != null) {
                val expected = digest.digest()
                val actual = ByteArray(expected.size).also { DataInputStream(stream).readFully(it) }
                if (!MessageDigest.isEqual(expected, actual)) {
                    throw IOException("Keystore was tampered with, or password was incorrect", UnrecoverableKeyException("Password verification failed"))
                }
            }
            entries.putAll(loaded)
        }
    }

    private fun writeCertificate(out: DataOutputStream, certificate: Certificate) {
        val encoded = certificate.encoded
        out.writeUTF(certificate.type)
        out.writeInt(encoded.size)
        out.write(encoded)
    }

    private fun readCertificate(input: DataInputStream, version: Int, factories: MutableMap<String, CertificateFactory>): Certificate {
        val type = if (version == VERSION_2) input.readUTF() else "X.509"
        val encoded = ByteArray(input.readInt()).also { input.readFully(it) }
        val factory = factories.getOrPut(type) { CertificateFactory.getInstance(type) }
        return factory.generateCertificate(ByteArrayInputStream(encoded))
    }

    private fun integrityDigest(password: CharArray): MessageDigest = MessageDigest.getInstance("SHA-1").apply {
        update(passwordBytes(password))
        update("Mighty Aphrodite".toByteArray(Charsets.UTF_8))
    }

    /** The JKS private key protection (OID 1.3.6.1.4.1.42.2.17.1.1). */
    internal object KeyProtector {
        private const val OID = "1.3.6.1.4.1.42.2.17.1.1"
        private const val SALT_LENGTH = 20
        private const val DIGEST_LENGTH = 20

        fun protect(key: PrivateKey, password: CharArray): ByteArray {
            val plain = key.encoded ?: throw KeyStoreException("The key can't be encoded (${key.algorithm})")
            val passwordBytes = passwordBytes(password)
            val salt = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }
            val stream = keyStream(passwordBytes, salt, plain.size)
            val encrypted = ByteArray(plain.size) { (plain[it].toInt() xor stream[it].toInt()).toByte() }
            val check = MessageDigest.getInstance("SHA-1").run {
                update(passwordBytes)
                digest(plain)
            }
            val data = salt + encrypted + check
            // EncryptedPrivateKeyInfo ::= SEQUENCE { AlgorithmIdentifier, OCTET STRING }
            return Der.sequence(Der.sequence(Der.objectIdentifier(OID), Der.nullValue()), Der.octetString(data))
        }

        fun recover(protectedKey: ByteArray, password: CharArray): PrivateKey {
            val (oid, data) = try {
                algorithmOf(protectedKey) to Der.parse(protectedKey).children()[1].content
            } catch (e: IOException) {
                throw UnrecoverableKeyException("Damaged key entry: ${e.message}")
            }
            if (oid != OID) throw UnrecoverableKeyException("Unsupported key protection algorithm $oid")
            if (data.size < SALT_LENGTH + DIGEST_LENGTH) throw UnrecoverableKeyException("Damaged key entry")
            val passwordBytes = passwordBytes(password)
            val salt = data.copyOfRange(0, SALT_LENGTH)
            val encrypted = data.copyOfRange(SALT_LENGTH, data.size - DIGEST_LENGTH)
            val check = data.copyOfRange(data.size - DIGEST_LENGTH, data.size)
            val stream = keyStream(passwordBytes, salt, encrypted.size)
            val plain = ByteArray(encrypted.size) { (encrypted[it].toInt() xor stream[it].toInt()).toByte() }
            val expected = MessageDigest.getInstance("SHA-1").run {
                update(passwordBytes)
                digest(plain)
            }
            if (!MessageDigest.isEqual(expected, check)) throw UnrecoverableKeyException("Cannot recover key (wrong password?)")
            return try {
                PrivateKeys.fromPkcs8(plain)
            } catch (e: Exception) {
                throw UnrecoverableKeyException("Cannot decode the key: ${e.message}")
            }
        }

        /** The algorithm OID of an EncryptedPrivateKeyInfo. */
        fun algorithmOf(protectedKey: ByteArray): String = Der.parse(protectedKey).children()[0].children()[0].objectIdentifier()

        /** SHA-1(password || previous), starting from the salt, concatenated to [length] bytes. */
        private fun keyStream(passwordBytes: ByteArray, salt: ByteArray, length: Int): ByteArray {
            val sha1 = MessageDigest.getInstance("SHA-1")
            val stream = ByteArray(length)
            var digest = salt
            var offset = 0
            while (offset < length) {
                sha1.update(passwordBytes)
                digest = sha1.digest(digest)
                val count = minOf(DIGEST_LENGTH, length - offset)
                System.arraycopy(digest, 0, stream, offset, count)
                offset += count
            }
            return stream
        }
    }

    private companion object {
        const val MAGIC = 0xfeedfeed.toInt()
        const val VERSION_1 = 1
        const val VERSION_2 = 2
        const val TAG_PRIVATE_KEY = 1
        const val TAG_TRUSTED_CERT = 2

        /** Each password character as two bytes, big-endian, as every JKS implementation does. */
        fun passwordBytes(password: CharArray): ByteArray = ByteArray(password.size * 2).also { bytes ->
            password.forEachIndexed { i, c ->
                bytes[2 * i] = (c.code shr 8).toByte()
                bytes[2 * i + 1] = c.code.toByte()
            }
        }
    }
}
