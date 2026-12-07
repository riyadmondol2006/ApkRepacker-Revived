package com.riyadm.apkrepacker.utils

import com.riyadm.apkrepacker.signing.JavaKeyStoreSpi
import com.riyadm.apkrepacker.utils.common.DLog
import java.security.KeyStore
import java.security.Provider
import java.security.Security

/**
 * Android's runtime has PKCS12 and BKS key stores but no JKS, the format `keytool` created by
 * default before Java 9 and the first choice in this app's keystore dialogs. This registers the
 * app's own implementation ([JavaKeyStoreSpi]) so `KeyStore.getInstance("JKS")` works.
 */
object JksSupport {

    @JvmStatic
    fun install() {
        if (runCatching { KeyStore.getInstance("JKS") }.isSuccess) return
        try {
            Security.addProvider(object : Provider("ApkRepackerJKS", 1.0, "JKS key store support") {
                init {
                    put("KeyStore.JKS", JavaKeyStoreSpi::class.java.name)
                }
            })
        } catch (t: Throwable) {
            DLog.e("JksSupport", t)
        }
    }
}
