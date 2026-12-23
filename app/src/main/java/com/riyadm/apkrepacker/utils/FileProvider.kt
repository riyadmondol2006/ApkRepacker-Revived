package com.riyadm.apkrepacker.utils

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.riyadm.apkrepacker.ui.preferences.PreferenceHelper
import java.io.File
import java.io.FileNotFoundException

/**
 * Lets another app read a file the user chose to open, share or install. Read-only.
 *
 * The provider isn't exported: an app can only use a Uri that this one granted to it. Which files
 * a Uri may lead to is checked all the same, see [SharedFilePolicy].
 */
class FileProvider : ContentProvider() {

    /** The file behind a Uri: its [name] as the user knows it, and where it really is. */
    private class SharedFile(val name: String, val location: File)

    private val policy by lazy { createPolicy(checkNotNull(context)) }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val columns = (projection ?: COLUMNS).filter { it in COLUMNS }
        val cursor = MatrixCursor(columns.toTypedArray(), 1)
        val file = find(uri) ?: return cursor
        cursor.addRow(columns.map { if (it == OpenableColumns.SIZE) file.location.length() else file.name })
        return cursor
    }

    override fun getType(uri: Uri): String {
        val name = find(uri)?.name ?: return UNKNOWN_TYPE
        val extension = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: UNKNOWN_TYPE
    }

    /** Android 14+ asks this on behalf of apps without a grant: don't tell them which files exist. */
    override fun getTypeAnonymous(uri: Uri): String = UNKNOWN_TYPE

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Shared files are read-only")
        val file = find(uri) ?: throw FileNotFoundException("There is no such shared file")
        return try {
            ParcelFileDescriptor.open(file.location, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (_: FileNotFoundException) {
            // The original message has the path in it, which is not the other app's business.
            throw FileNotFoundException("The shared file can't be read")
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = readOnly()

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = readOnly()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = readOnly()

    private fun readOnly(): Nothing = throw UnsupportedOperationException("Shared files are read-only")

    /** The file [uri] leads to, or null if there is none or it must not be served. */
    private fun find(uri: Uri): SharedFile? {
        val requested = uri.pathSegments.firstOrNull()?.let(SharedFilePath::decode) ?: return null
        return policy.resolve(requested)?.let { SharedFile(requested.name, it) }
    }

    private fun createPolicy(context: Context): SharedFilePolicy {
        val app = context.applicationInfo
        val protectedDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) app.deviceProtectedDataDir else null
        return SharedFilePolicy(
            packageName = context.packageName,
            dataDirs = listOfNotNull(app.dataDir, protectedDir).map(::File),
            cacheDir = context.cacheDir,
            workDir = { File(PreferenceHelper.getInstance(context).decodingPath) },
        )
    }

    companion object {
        private const val AUTHORITY_SUFFIX = ".fileprovider"
        private const val UNKNOWN_TYPE = "application/octet-stream"
        private val COLUMNS = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)

        /**
         * A Uri for [file] to put into an intent, together with `FLAG_GRANT_READ_URI_PERMISSION`.
         * Doesn't touch the file. The plain file name at the end is for receivers that take name
         * and extension from there.
         */
        fun getUriForFile(context: Context, file: File): Uri = Uri.Builder()
            .scheme("content")
            .authority(context.packageName + AUTHORITY_SUFFIX)
            .appendPath(SharedFilePath.encode(file))
            .appendPath(file.name)
            .build()
    }
}
