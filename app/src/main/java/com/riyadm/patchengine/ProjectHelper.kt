package com.riyadm.patchengine

import android.content.Context
import java.io.File

/** The project a patch is applied to, as the host describes it. */
class ProjectHelper {

    /** The project folder. */
    var mProject: String? = null

    /** The app's private files folder, with or without a trailing separator. */
    var mDataPath: String? = null

    /** The APK the project was decoded from. */
    var mApkPath: String? = null

    /** The package name of the app in the project. */
    var mApkPackage: String? = null

    /** Where temporary files go. */
    var mCache: File? = null

    /** Null in unit tests: only EXECUTE_DEX, the installed app's certificate and translated texts need it. */
    var mContext: Context? = null

    /** Whether the project has smali code. */
    var mSmaliCliced: Boolean = false

    fun getProjectPath(): String? = mProject

    fun getApkPath(): String? = mApkPath

    /** A folder for temporary files that exists. */
    internal fun tempFolder(): File {
        val folder = mCache
            ?: mDataPath?.takeIf { it.isNotEmpty() }?.let(::File)
            ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        folder.mkdirs()
        return folder
    }
}
