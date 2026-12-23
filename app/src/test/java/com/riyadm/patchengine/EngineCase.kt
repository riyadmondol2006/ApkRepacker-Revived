package com.riyadm.patchengine

import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.utils.common.DLog
import com.riyadm.patchengine.interfaces.IPatchContext
import com.riyadm.patchengine.interfaces.IRulesInfo
import com.riyadm.patchengine.rules.PatchRuleMatchReplace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A patch run on a small project in a temporary folder. [apply] does it twice on fresh copies, with
 * and without shared passes, and checks what must hold for every run: the same files and log both
 * ways, all calls on the calling thread, nothing left in the cache, nothing changed next to the project.
 */
internal class EngineCase(vararg files: Pair<String, String>) {

    val project = files.associateTo(LinkedHashMap()) { (path, text) -> path to text.toByteArray() }

    /** Files next to the project folder. */
    val outside = LinkedHashMap<String, String>()

    /** Files of the patch apart from patch.txt. */
    val inPatch = LinkedHashMap<String, ByteArray>()

    val variables = HashMap<String, String>()
    var application: String? = null
    var activities: List<String>? = null
    var launchers: (File) -> List<String>? = { null }
    var packageName: String? = "com.app"

    /** An APK's content; null for a project without a known APK. */
    var apk: ByteArray? = null

    /** Changes to the files on disk that content alone can't express. */
    var prepare: (File) -> Unit = {}

    /** The zip's name of patch.txt; null leaves it out. */
    var patchTxtName: String? = "patch.txt"

    fun apply(patchTxt: String, times: Int = 1): EngineResult {
        val shared = run(patchTxt, times, batching = true)
        val single = run(patchTxt, times, batching = false)
        assertEquals("log with and without shared passes", single.calls, shared.calls)
        assertEquals("progress with and without shared passes", single.progress, shared.progress)
        assertEquals("files with and without shared passes", single.texts, shared.texts)
        assertEquals(single.variables, shared.variables)
        return shared
    }

    private fun run(patchTxt: String, times: Int, batching: Boolean): EngineResult {
        val base = Files.createTempDirectory("engine").toRealPath().toFile()
        try {
            val root = File(base, "project").apply { mkdir() }
            val cache = File(base, "cache").apply { mkdir() }
            project.forEach { (path, bytes) -> File(root, path).apply { parentFile!!.mkdirs() }.writeBytes(bytes) }
            outside.forEach { (path, text) -> File(base, path).writeText(text) }
            val zip = File(base, "p.zip")
            zip.writeBytes(zipOfBytes(listOfNotNull(patchTxtName?.let { it to patchTxt.toByteArray() }) + inPatch.toList()))
            prepare(root)

            // Without a device there is no android.util.Log.
            DLog.ANDROID = false
            val host = Host(root, base)
            val helper = ProjectHelper().apply {
                mProject = root.path
                mCache = cache
                mApkPackage = packageName
                mApkPath = apk?.let { bytes -> File(base, "app.apk").apply { writeBytes(bytes) }.path }
            }
            PatchRuleMatchReplace.batchingEnabled = batching
            repeat(times) {
                val executor = PatchExecutor(helper, zip.path, host, host)
                executor.applyPatch()
                host.names = executor.getRuleNames()
            }

            assertEquals("left in the cache", emptyList<String>(), cache.list().orEmpty().toList())
            outside.forEach { (path, text) -> assertEquals(path, text, File(base, path).readText()) }
            val expected = setOf("project", "cache", "p.zip") + outside.keys + setOfNotNull("app.apk".takeIf { apk != null })
            assertEquals("next to the project", expected, base.list().orEmpty().toSet())
            return EngineResult(host.calls, host.progress, readTree(root), host.variables, host.names)
        } finally {
            PatchRuleMatchReplace.batchingEnabled = true
            delete(base)
        }
    }

    private fun readTree(root: File): Map<String, ByteArray> =
        root.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) }.filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }
            .associate { it.relativeTo(root).path to it.readBytes() }.toSortedMap()

    private fun delete(file: File) {
        if (!Files.isSymbolicLink(file.toPath())) file.listFiles()?.forEach(::delete)
        file.delete()
    }

    /** Records every call in the notation of the acceptance cases. */
    private inner class Host(private val root: File, private val base: File) : IPatchContext, IRulesInfo {
        val calls = ArrayList<String>()
        val progress = ArrayList<Int>()
        val variables = HashMap(this@EngineCase.variables)
        var names: List<String?> = emptyList()
        private val thread = Thread.currentThread()

        private fun onCaller() = assertSame("called on another thread", thread, Thread.currentThread())

        override fun getActivities(): List<String>? = onCaller().let { activities }
        override fun getApplicationManifest(): String? = onCaller().let { application }
        override fun getDecodeRootPath(): String = root.path
        override fun getLauncherActivities(): List<String>? = onCaller().let { launchers(root) }
        override fun getPatchNames(): List<String>? = null
        override fun getSmaliFolders(): List<String>? = null
        override fun getVariableValue(str: String?): String? = onCaller().let { variables[str] }
        override fun setVariableValue(key: String?, value: String?) {
            onCaller()
            variables[key!!] = value!!
        }

        override fun error(resourceId: Int, vararg objArr: Any?) {
            onCaller()
            calls += "E " + call(resourceId, objArr)
        }

        override fun info(resourceId: Int, bold: Boolean, vararg objArr: Any?) {
            onCaller()
            assertEquals(resourceId != R.string.patch_info_no_match_any, bold)
            calls += if (resourceId == R.string.patch_start_apply) "H ${objArr.single() as Int}" else "I " + call(resourceId, objArr)
        }

        override fun info(str: String?, bold: Boolean, vararg objArr: Any?) {
            onCaller()
            assertEquals(str == "Executing dex..", bold)
            val text = if (objArr.isEmpty()) str!! else String.format(str!!, *objArr)
            if (!text.startsWith("Took ") && !text.startsWith("Applied ")) calls += masked(text)
        }

        override fun patchFinished() {
            onCaller()
            calls += "patchFinished()"
        }

        override fun allRules(count: Int) {
            onCaller()
            progress += count
        }

        override fun currentRules(count: Int) {
            onCaller()
            progress += count
        }

        /** Without what is different in every run: the temporary folder and the name of a normalized copy of the patch. */
        private fun masked(text: String) = text.replace(base.path, "<tmp>").replace(NORMALIZED_COPY, "patch_copy.zip")

        private fun call(resourceId: Int, args: Array<out Any?>): String {
            val name = STRING_NAMES.getValue(resourceId).removePrefix("patch_error_").removePrefix("patch_info_")
            return name + args.joinToString(", ", "(", ")") { if (it is String) "\"${masked(it)}\"" else it.toString() }
        }
    }

    private companion object {
        val NORMALIZED_COPY = Regex("patch_[0-9]+\\.zip")
        val STRING_NAMES: Map<Int, String> = R.string::class.java.fields.associate { it.getInt(null) to it.name }
    }
}

internal class EngineResult(
    val calls: List<String>,
    /** The number of rules, then each step. */
    val progress: List<Int>,
    val files: Map<String, ByteArray>,
    val variables: Map<String, String>,
    val names: List<String?>,
) {
    val texts: Map<String, String> = files.mapValues { it.value.decodeToString() }

    /** The log of a run that reached its end, without the lines every such run has. */
    val log: List<String>
        get() {
            assertEquals(START, calls.first { it == START || !it.startsWith("Using ") })
            assertEquals(listOf("I all_rules_applied()", "patchFinished()"), calls.takeLast(2))
            return calls.dropLast(2) - START
        }

    /** The log; an expected line ending with `…` only has to be the start of the real one. */
    fun assertLog(vararg expected: String) {
        val log = log
        val same = log.size == expected.size && log.zip(expected).all { (line, wanted) ->
            if (wanted.endsWith("…")) line.startsWith(wanted.dropLast(1)) else line == wanted
        }
        if (!same) assertEquals(expected.joinToString("\n"), log.joinToString("\n"))
    }

    /** All files of the project, by path and text. */
    fun assertFiles(vararg expected: Pair<String, String>) = assertEquals(expected.toMap().toSortedMap(), texts)

    fun assertUnchanged(case: EngineCase) = assertEquals(case.project.mapValues { it.value.decodeToString() }.toSortedMap(), texts)

    private companion object {
        const val START = "I patch_start_parse()"
    }
}

/** A patch.txt parsed for a host that knows nothing and shows nothing. */
internal fun parsed(patchTxt: String): Patch {
    val silent = Proxy.newProxyInstance(EngineCase::class.java.classLoader, arrayOf(IPatchContext::class.java)) { _, _, _ -> null }
    return PatchParser.parse(patchTxt.byteInputStream(), silent as IPatchContext)
}

/** Lines written with ` | ` between them; `||` stands for an empty line in between. */
internal fun lines(text: String): String = text.replace(" || ", " |  | ").split(" | ").joinToString("\n")

/** A patch.txt of several parts. */
internal fun patch(vararg parts: String): String = parts.joinToString("\n")

/** A MATCH_REPLACE rule of ten lines (when no value has a line break). */
internal fun mr(target: String, match: String, regex: Boolean, replace: String): String = patch(
    "[MATCH_REPLACE]", "TARGET:", target, "MATCH:", match, "REGEX:", regex.toString(), "REPLACE:", replace, "[/MATCH_REPLACE]",
)

/** The line for [count] replacements in [path]. */
internal fun replaced(path: String, count: Int = 1): String = "$path: $count match(es) replaced."

internal fun zipOf(vararg files: Pair<String, String>): ByteArray = zipOfBytes(files.map { (name, text) -> name to text.toByteArray() })

internal fun zipOfBytes(files: List<Pair<String, ByteArray>>): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        for ((name, content) in files) {
            zip.putNextEntry(ZipEntry(name))
            if (!name.endsWith("/")) zip.write(content)
            zip.closeEntry()
        }
    }
    return bytes.toByteArray()
}
