package com.riyadm.apkrepacker.task

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadm.apkrepacker.apktool.DecodeMode
import com.riyadm.apkrepacker.apktool.DecodeOptions
import com.riyadm.apkrepacker.ui.preferences.PreferenceHelper
import com.riyadm.apkrepacker.utils.InstalledApk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Decompiles into the app's real projects folder, under a name no project has. */
@RunWith(AndroidJUnit4::class)
class DecodeTaskDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val project = File(PreferenceHelper.getInstance(context).projectsDir, NAME)

    @Before
    @After
    fun cleanUp() {
        project.deleteRecursively()
    }

    private class Recorder : DecodeSink {
        val lines = ArrayList<String>()
        val results = ArrayList<File?>()
        val finished = CountDownLatch(1)
        var offMainThread = false
        var lineAfterEnd = false

        override fun onDecodeLog(line: CharSequence) {
            offMainThread = offMainThread || Looper.myLooper() != Looper.getMainLooper()
            lineAfterEnd = lineAfterEnd || results.isNotEmpty()
            lines += line.toString()
        }

        override fun onDecodeFinished(result: File?) {
            offMainThread = offMainThread || Looper.myLooper() != Looper.getMainLooper()
            results += result
            finished.countDown()
        }
    }

    private fun decode(apk: File, options: DecodeOptions): Recorder {
        val recorder = Recorder()
        DecodeTask(context, options, NAME, recorder).execute(apk)
        assertTrue("timed out", recorder.finished.await(5, TimeUnit.MINUTES))
        // A second call or a late line would be in the queue of the main thread by now.
        instrumentation.waitForIdleSync()
        assertEquals("finished once", 1, recorder.results.size)
        assertTrue("called off the main thread", !recorder.offMainThread)
        assertTrue("a line after the end", !recorder.lineAfterEnd)
        return recorder
    }

    @Test
    fun reportsAFileThatIsNoApk() {
        val file = File(context.cacheDir, "decode-test.apk").apply { writeText("not an APK") }
        try {
            val recorder = decode(file, DecodeOptions())
            assertNull(recorder.results.single())
            assertTrue(recorder.lines.toString(), recorder.lines.any { it.startsWith("E: ") })
            assertTrue("a project folder is left", !project.exists())
        } finally {
            file.delete()
        }
    }

    @Test
    fun decodesAnApk() {
        val apk = InstalledApk.baseApk(context, context.packageName)
        // Only unpacks: this is about the task, not about apktool.
        val recorder = decode(apk, DecodeOptions(mode = DecodeMode.NONE))
        assertEquals(recorder.lines.toString(), project, recorder.results.single())
        val last = recorder.lines.last()
        assertTrue(last, Regex("I: .*[0-9]+\\.[0-9] .*").matches(last) && last.endsWith(project.path))
        assertTrue(File(project, "apktool.json").isFile)

        // Without "force" the old project stays and the next one gets a number.
        val second = File(project.parentFile, "$NAME(1)")
        try {
            assertEquals(second, decode(apk, DecodeOptions(mode = DecodeMode.NONE, force = false)).results.single())
            assertTrue(File(project, "apktool.json").isFile)
        } finally {
            second.deleteRecursively()
        }
    }

    private companion object {
        const val NAME = "decode-task-device-test"
    }
}
