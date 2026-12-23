package com.riyadm.patchengine

import com.riyadm.patchengine.interfaces.IPatchContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** Opening a patch and its header: cases Z1 to Z4 of the engine's specification. */
class ZipAndPackageCasesTest {

    @Test
    fun z1_patchTxtInAFolder() {
        val result = EngineCase().apply {
            patchTxtName = "My/PATCH.TXT"
            inPatch["My/F"] = "1".toByteArray()
        }.apply(lines("[ADD_FILES] | SOURCE: | F | TARGET: | b | [/ADD_FILES]"))
        assertEquals("Using My/PATCH.TXT (not at the root of the zip)", result.calls.first())
        result.assertFiles("b" to "1")
        result.assertLog(
            "Using My/PATCH.TXT (not at the root of the zip)", "H 1", "Start Adding new files/folder",
            "Copying files from <tmp>/cache/patch_copy.zip to <tmp>/project/b", "Finish Adding new files/folder",
        )
    }

    @Test
    fun z2_noPatchTxt() {
        val result = EngineCase().apply { patchTxtName = null; inPatch["x"] = ByteArray(1) }.apply("")
        assertEquals(listOf("E no_entry(\"patch.txt\")"), result.calls)
        assertEquals(emptyList<Int>(), result.progress)
    }

    @Test
    fun z3_madeForAnotherApp() {
        fun run(wanted: String, actual: String?) =
            EngineCase().apply { packageName = actual }.apply(lines("[PACKAGE] | $wanted | [DUMMY] | [/DUMMY]"))
        run("com.other", "com.app").assertLog("Note: this patch was made for com.other (this app is com.app)", "H 3")
        for (wanted in listOf("*", "ALL", "all", "com.app")) run(wanted, "com.app").assertLog("H 3")
        run("com.other", null).assertLog("H 3")
    }

    @Test
    fun z4_missingZip() {
        val calls = ArrayList<String>()
        val host = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IPatchContext::class.java)) { _, method, args ->
            calls += method.name + (args.getOrNull(1) as? Array<*>)?.joinToString()
            null
        } as IPatchContext
        for (path in listOf("/nowhere/p.zip", null)) {
            calls.clear()
            PatchExecutor(ProjectHelper(), path, null, host).applyPatch()
            assertEquals(calls.toString(), 1, calls.size)
            assertTrue(calls[0], calls[0].startsWith("error"))
        }
    }
}
