package com.riyadm.apkrepacker.signing

import java.io.InputStream
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** A private key and the certificate that goes into the APKs it signs. */
internal class SigningKey(val privateKey: PrivateKey, val certificate: X509Certificate) {

    companion object {
        /** Reads a DER `.pk8` key and its X.509 certificate (PEM or DER). */
        fun fromPkcs8(key: InputStream, certificate: InputStream) = SigningKey(
            PrivateKeys.fromPkcs8(key.readBytes()),
            CertificateFactory.getInstance("X.509").generateCertificate(certificate) as X509Certificate,
        )
    }
}
