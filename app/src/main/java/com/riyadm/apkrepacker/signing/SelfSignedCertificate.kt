package com.riyadm.apkrepacker.signing

import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.MessageDigest
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Date

/**
 * Self-signed X.509 v3 certificates for new signing keys, encoded with the platform's own
 * [Signature] and parsed by its [CertificateFactory]. The certificate carries a Subject Key
 * Identifier and a Private Key Usage Period, like the certificates `keytool` and earlier
 * versions of the app created.
 */
object SelfSignedCertificate {

    /** A distinguished name; empty parts are left out. */
    data class Name(
        val commonName: String,
        val organizationalUnit: String = "",
        val organization: String = "",
        val locality: String = "",
        val state: String = "",
        val country: String = "",
    ) {
        /** RDNs from the most significant (country) to the least (common name), as encoded. */
        internal fun encode(): ByteArray {
            val parts = listOf(
                "2.5.4.6" to country,
                "2.5.4.8" to state,
                "2.5.4.7" to locality,
                "2.5.4.10" to organization,
                "2.5.4.11" to organizationalUnit,
                "2.5.4.3" to commonName,
            ).filter { it.second.isNotBlank() }
                .ifEmpty { listOf("2.5.4.3" to "Android") }
            return Der.sequence(
                parts.map { (oid, value) ->
                    // Country codes are PrintableString (RFC 5280); everything else UTF8String.
                    val encodedValue = if (oid == "2.5.4.6" && value.all { it.isPrintableAscii() }) {
                        Der.printableString(value)
                    } else {
                        Der.utf8String(value)
                    }
                    Der.set(Der.sequence(Der.objectIdentifier(oid), encodedValue))
                },
            )
        }

        private fun Char.isPrintableAscii() = this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9' || this in " '()+,-./:=?"
    }

    private val SIGNATURE_OIDS = mapOf(
        "SHA256withRSA" to "1.2.840.113549.1.1.11",
        "SHA384withRSA" to "1.2.840.113549.1.1.12",
        "SHA512withRSA" to "1.2.840.113549.1.1.13",
    )

    /** Builds and signs the certificate of [keyPair] (an RSA key) for [name], valid from [notBefore] to [notAfter]. */
    @JvmStatic
    fun create(
        keyPair: KeyPair,
        name: Name,
        notBefore: Date,
        notAfter: Date,
        serialNumber: BigInteger,
        signatureAlgorithm: String = "SHA512withRSA",
    ): X509Certificate {
        val signatureOid = SIGNATURE_OIDS[signatureAlgorithm]
            ?: throw IllegalArgumentException("Unsupported signature algorithm $signatureAlgorithm")
        val algorithmIdentifier = Der.sequence(Der.objectIdentifier(signatureOid), Der.nullValue())
        val publicKeyInfo = keyPair.public.encoded
        val issuerAndSubject = name.encode()

        val extensions = Der.explicit(
            3,
            Der.sequence(
                extension("2.5.29.14", Der.octetString(keyIdentifier(publicKeyInfo))),
                extension(
                    "2.5.29.16",
                    Der.sequence(
                        Der.implicitPrimitive(0, Der.generalizedTime(notBefore)),
                        Der.implicitPrimitive(1, Der.generalizedTime(notAfter)),
                    ),
                ),
            ),
        )
        val tbsCertificate = Der.sequence(
            Der.explicit(0, Der.integer(2)), // v3
            Der.integer(serialNumber),
            algorithmIdentifier,
            issuerAndSubject,
            Der.sequence(Der.time(notBefore), Der.time(notAfter)),
            issuerAndSubject,
            publicKeyInfo,
            extensions,
        )
        val signature = Signature.getInstance(signatureAlgorithm).run {
            initSign(keyPair.private)
            update(tbsCertificate)
            sign()
        }
        val certificate = Der.sequence(tbsCertificate, algorithmIdentifier, Der.bitString(signature))
        return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certificate)) as X509Certificate
    }

    private fun extension(oid: String, value: ByteArray): ByteArray =
        Der.sequence(Der.objectIdentifier(oid), Der.octetString(value))

    /** RFC 5280 key identifier, method 1: SHA-1 of the subjectPublicKey bits. */
    private fun keyIdentifier(subjectPublicKeyInfo: ByteArray): ByteArray {
        val bitString = Der.parse(subjectPublicKeyInfo).children()[1]
        val keyBits = bitString.content.copyOfRange(1, bitString.content.size)
        return MessageDigest.getInstance("SHA-1").digest(keyBits)
    }
}
