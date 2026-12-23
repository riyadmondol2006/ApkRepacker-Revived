package com.riyadm.apkrepacker.utils

import com.android.tools.smali.smali.SmaliOptions
import jadx.api.JadxArgs
import jadx.api.JadxDecompiler
import jadx.core.plugins.files.SingleDirFilesGetter
import jadx.core.utils.files.FileUtils
import jadx.plugins.input.dex.DexInputPlugin
import jadx.plugins.input.smali.SmaliUtils
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Shows a smali class as Java source, with jadx. Needs Android 8 or newer. */
object Smali2Java {

    /** Knows every instruction and still writes a dex file with a single, plain header. */
    private const val API_LEVEL = 34

    init {
        // jadx makes a temporary folder as soon as its FileUtils class loads, before it looks at the one
        // in JadxArgs, and leaves removing it to the end of the process: never, on Android. The
        // parent of a new temporary folder is the only way to get at it.
        runCatching {
            @Suppress("DEPRECATION")
            FileUtils.createTempDir("probe").parent.toFile().deleteRecursively()
        }
    }

    /**
     * The Java source of the class in [smali]. Blocks, so call it on a worker thread; one class at a
     * time, because jadx keeps its temporary folder in a static field.
     *
     * @throws Exception with the reason if there is no source to show.
     */
    @Synchronized
    fun translate(smali: File?): String {
        if (smali == null || !smali.isFile) throw IOException("There is no smali file to read: $smali")
        return try {
            // Not through jadx's own smali input: that one only logs what is wrong with the file.
            val dex = SmaliUtils.assemble(smali, SmaliOptions().apply { apiLevel = API_LEVEL })
            decompile(dex, smali.name)
        } catch (e: Error) {
            // Too much for jadx, or for the memory of the device. No reason to end the task silently.
            if (e is StackOverflowError || e is OutOfMemoryError || e is LinkageError) {
                throw IOException("Can't decompile ${smali.name}: $e", e)
            }
            throw e
        }
    }

    private fun decompile(dex: ByteArray, name: String): String {
        val workDir = Files.createTempDirectory("smali2java").toFile()
        try {
            val args = JadxArgs().apply {
                outDir = workDir
                filesGetter = SingleDirFilesGetter(workDir.toPath())
                threadsCount = 1
                isSkipResources = true
                // A method that jadx can't handle still appears, with a comment.
                isShowInconsistentCode = true
            }
            return JadxDecompiler(args).use { jadx ->
                jadx.addCustomCodeLoader(DexInputPlugin().loadDex(dex, name))
                jadx.load()
                val source = (jadx.classes + jadx.classesWithInners).firstOrNull()?.code
                if (source.isNullOrBlank()) throw IOException("jadx found no class in $name")
                source
            }
        } finally {
            workDir.deleteRecursively()
        }
    }
}
