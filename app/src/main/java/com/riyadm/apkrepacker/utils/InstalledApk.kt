package com.riyadm.apkrepacker.utils

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.IOException

/** The APK file of an installed app. */
object InstalledApk {

    private const val BUFFER = 256 * 1024

    /** The base APK of [packageName] (for a split app, only its base). */
    @JvmStatic
    fun baseApk(context: Context, packageName: String): File =
        File(context.packageManager.getApplicationInfo(packageName, 0).publicSourceDir)

    /**
     * Copies the APK of [packageName], an app installed as one APK, to [uri] (a document the user
     * created, or a file Uri) and returns its size. Blocking: call off the main thread. On failure
     * a created document is deleted again, so no empty or partial file is left behind.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun copyTo(context: Context, packageName: String, uri: Uri): Long {
        try {
            val apk = baseApk(context, packageName)
            val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write $uri")
            output.use { out -> apk.inputStream().use { it.copyTo(out, BUFFER) } }
            return apk.length()
        } catch (e: Exception) {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            }
            throw if (e is IOException) e else IOException(e.message, e)
        }
    }
}
