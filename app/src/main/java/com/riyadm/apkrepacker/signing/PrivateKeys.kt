package com.riyadm.apkrepacker.signing

import java.security.KeyFactory
import java.security.NoSuchAlgorithmException
import java.security.PrivateKey
import java.security.spec.PKCS8EncodedKeySpec

/** Private keys in PKCS#8 form (`.pk8` files, JKS entries), decoded with the platform's key factories. */
object PrivateKeys {

    private val ALGORITHMS = mapOf(
        "1.2.840.113549.1.1.1" to "RSA",
        "1.2.840.10045.2.1" to "EC",
        "1.2.840.10040.4.1" to "DSA",
        "1.3.101.112" to "Ed25519",
    )

    /** Decodes a DER PrivateKeyInfo; the key algorithm is read from the key itself. */
    @JvmStatic
    fun fromPkcs8(encoded: ByteArray): PrivateKey {
        val algorithm = algorithmOf(encoded)
        return KeyFactory.getInstance(algorithm).generatePrivate(PKCS8EncodedKeySpec(encoded))
    }

    /** The JCA name of the algorithm of a DER PrivateKeyInfo (RSA, EC, DSA...). */
    @JvmStatic
    fun algorithmOf(encoded: ByteArray): String {
        // PrivateKeyInfo ::= SEQUENCE { version INTEGER, privateKeyAlgorithm AlgorithmIdentifier, privateKey OCTET STRING, ... }
        val oid = Der.parse(encoded).children()[1].children()[0].objectIdentifier()
        return ALGORITHMS[oid] ?: throw NoSuchAlgorithmException("Unsupported private key algorithm $oid")
    }
}
