package com.riyadm.apkrepacker.task

import android.content.Context
import android.os.SystemClock
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.apktool.ApktoolEngine
import com.riyadm.apkrepacker.apktool.ApktoolException
import com.riyadm.apkrepacker.apktool.ApktoolLogListener
import com.riyadm.apkrepacker.apktool.DecodeOptions
import com.riyadm.apkrepacker.apktool.ProjectMeta
import com.riyadm.apkrepacker.task.base.CoroutinesAsyncTask
import com.riyadm.apkrepacker.ui.preferences.PreferenceHelper
import com.riyadm.apkrepacker.utils.common.DLog
import java.io.File
import java.util.Locale
import java.util.logging.Level

/** Follows a [DecodeTask]. Everything is called on the main thread. */
interface DecodeSink {
    /** The next line of the log, such as `I: Decoding...`. */
    fun onDecodeLog(line: CharSequence)

    /** The end, after the last line: the project folder, or null if there is none. Called once. */
    fun onDecodeFinished(result: File?)
}

/**
 * Decompiles one APK into a new project folder in the background. Start it with `execute(apk)`.
 *
 * @param name the label of the app, for the folder and the project list; null if it isn't known.
 */
class DecodeTask(
    context: Context,
    private val options: DecodeOptions,
    private val name: String?,
    private val sink: DecodeSink,
) : CoroutinesAsyncTask<File, CharSequence, Boolean>() {

    private val context: Context = context.applicationContext
    private var project: File? = null

    override fun doInBackground(vararg params: File?): Boolean = try {
        project = decode(requireNotNull(params.single()))
        true
    } catch (e: ApktoolException) {
        // Made for the user, with a hint on a line of its own at times.
        fail(e, e.message.orEmpty())
        false
    } catch (t: Throwable) {
        fail(t, ApktoolEngine.describe(t))
        false
    }

    private fun decode(apk: File): File {
        val start = SystemClock.elapsedRealtime()
        val folder = ProjectFolders.choose(projectsFolder(), ProjectFolders.baseName(name, apk), options.force)
        val info = ApktoolEngine.decode(context, apk, folder, options, ::log)
        ProjectMeta.write(context, apk, folder, name, info)
        val seconds = (SystemClock.elapsedRealtime() - start) / 1000.0
        log(Level.INFO, String.format(Locale.US, "Decompiled in %.1f s: %s", seconds, folder.path))
        return folder
    }

    private fun projectsFolder(): File {
        val folder = PreferenceHelper.getInstance(context).projectsDir // creates it
        val problem = when {
            !folder.exists() -> R.string.output_directory_not_extsts
            !folder.isDirectory -> R.string.not_directory
            else -> return folder
        }
        throw ApktoolException(context.getString(problem, folder.path))
    }

    private fun fail(cause: Throwable, reason: String) {
        DLog.e(LOG_TAG, reason, cause)
        reason.lines().filter { it.isNotBlank() }.forEach { log(Level.SEVERE, it) }
    }

    /** Called by apktool's worker threads too. */
    private fun log(level: Level, message: String) {
        val line = ApktoolLogListener.format(level, message)
        DLog.d(LOG_TAG, line)
        publishProgress(line)
    }

    override fun onProgressUpdate(vararg values: CharSequence?) {
        values.forEach { if (it != null) sink.onDecodeLog(it) }
    }

    override fun onPostExecute(result: Boolean?) {
        sink.onDecodeFinished(project.takeIf { result == true })
    }

    private companion object {
        const val LOG_TAG = "DecodeTask"
    }
}
