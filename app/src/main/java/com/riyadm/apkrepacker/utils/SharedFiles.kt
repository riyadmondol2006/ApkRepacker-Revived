package com.riyadm.apkrepacker.utils

import java.io.File
import java.io.IOException
import java.util.Base64

/** The path of a file as one segment of a [FileProvider] Uri. */
internal object SharedFilePath {

    fun encode(file: File): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(file.absolutePath.toByteArray())

    /** The file that [segment] stands for, or null if it isn't one that [encode] made. */
    fun decode(segment: String): File? = try {
        File(String(Base64.getUrlDecoder().decode(segment))).takeIf { it.isAbsolute }
    } catch (_: IllegalArgumentException) {
        null
    }
}

/**
 * Decides which files [FileProvider] may give to other apps.
 *
 * The app's own data stays private, whatever a caller passes to the provider: the preferences hold
 * the passwords of the user's signing keys. Only the cache (APKs to install, images to share) and the
 * user's work folder are open. Outside of its own data the app serves whatever it can read itself.
 */
internal class SharedFilePolicy(
    private val packageName: String,
    private val dataDirs: List<File>,
    private val cacheDir: File,
    /** Looked up for every request, because the user can change it. */
    private val workDir: () -> File,
) {
    /**
     * [file] without symbolic links and `..`, if it may be served, else null. Open the returned
     * file and not [file], since only this path has been checked.
     */
    fun resolve(file: File): File? {
        val target = canonical(file) ?: return null
        if (SYSTEM_DIRS.any { target.isIn(it) }) return null
        if (isAppData(target) && !isOpenAppData(target)) return null
        return target.takeIf { it.isFile }
    }

    /** Whether [target], a canonical path, is one of the app's data folders or in one. */
    fun isAppData(target: File): Boolean =
        dataDirs.any { dir -> canonical(dir)?.let { target.isIn(it) } == true } || dataDirAlias.containsMatchIn(target.path)

    private fun isOpenAppData(target: File): Boolean {
        if (canonical(cacheDir)?.let { target.isIn(it) } == true) return true
        // The work folder is among the app's data only if the device has no shared storage.
        val work = canonical(workDir()) ?: return false
        val isWorkFile = isInsideAppData(work) && target.isIn(work)
        return isWorkFile && !holdsPreferences(target)
    }

    /** False for a data folder itself: as a work folder it would open everything the app has. */
    private fun isInsideAppData(dir: File): Boolean = dir.parentFile?.let(::isAppData) == true

    private fun holdsPreferences(target: File): Boolean = generateSequence(target) { it.parentFile }
        .any { it.name == "shared_prefs" && isAppData(it) }

    // The same folder has several names, and which one is canonical depends on the Android version.
    private val dataDirAlias = Regex("^/data/(data|user(_de)?/[0-9]+)/${Regex.escape(packageName)}(/|$)")

    private fun canonical(file: File): File? = try {
        file.canonicalFile
    } catch (_: IOException) {
        null
    }

    private fun File.isIn(dir: File): Boolean = path == dir.path || path.startsWith(dir.path.trimEnd('/') + "/")

    private companion object {
        /** Nothing in there is a document; `/proc/self` even shows the app's own memory. */
        val SYSTEM_DIRS = listOf("/proc", "/sys", "/dev").map(::File)
    }
}
