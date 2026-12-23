package com.riyadm.patchengine

import com.riyadm.patchengine.resource.ResourceItem
import com.riyadm.patchengine.utils.HexUtil
import com.riyadm.patchengine.utils.IOUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** SIGNATURE_REVISE, EXECUTE_DEX, the inspector and the helpers: cases X1 to X6 of the engine's specification. */
class SignatureAndHelperCasesTest {

    private val signedApk = zipOfBytes(
        listOf(
            "META-INF/MANIFEST.MF" to byteArrayOf(1),
            "META-INF/sub/A.RSA" to byteArrayOf(2),
            "META-INF/cert.rsa" to byteArrayOf(0x30, 0x82.toByte(), 0x01, 0xAF.toByte()),
        ),
    )
    private val placeholders = "%PACKAGE_NAME% %RSA_DATA% %RSA_DATA%"

    private fun revise(vararg targets: String) =
        lines("[SIGNATURE_REVISE] | " + targets.joinToString("") { "TARGET: | $it | " } + "[/SIGNATURE_REVISE]")

    @Test
    fun x1_signatureFile() {
        val result = EngineCase("smali/F.smali" to placeholders).apply { apk = signedApk }.apply(revise("smali/F.smali"))
        result.assertFiles("smali/F.smali" to "com.app 308201af 308201af")
        result.assertLog("H 1")
    }

    @Test
    fun x2_missingFileAndSeveralTargets() {
        val case = EngineCase("smali/F.smali" to placeholders, "smali/H.smali" to placeholders).apply { apk = signedApk }
        case.apply(revise("smali/G.smali")).assertLog("H 1", "E read_from(\"smali/G.smali\")")
        case.apply(revise("smali/F.smali", "smali/H.smali"))
            .assertFiles("smali/F.smali" to "com.app 308201af 308201af", "smali/H.smali" to "com.app 308201af 308201af")
    }

    @Test
    fun x3_noCertificate() {
        val case = EngineCase("smali/F.smali" to placeholders)
        val failed = case.apply(revise("smali/F.smali"))
        failed.assertLog("H 1", "E general_error(\"No signing certificate found in the APK or in the installed app\")")
        failed.assertUnchanged(case)

        // Neither does an APK that can't be read stop the rule before every place was tried.
        case.apk = "no zip".toByteArray()
        assertEquals(failed.log, case.apply(revise("smali/F.smali")).log)

        val nameOnly = EngineCase("smali/F.smali" to "%PACKAGE_NAME%").apply(revise("smali/F.smali"))
        nameOnly.assertLog("H 1")
        nameOnly.assertFiles("smali/F.smali" to "com.app")
    }

    @Test
    fun x4_executeDexChecks() {
        fun run(vararg values: String) = EngineCase().apply(lines("[EXECUTE_DEX] | " + values.joinToString("") { "$it | " } + "[/EXECUTE_DEX]"))
        val script = "SCRIPT: | x.dex"
        val main = "MAIN_CLASS: | a.B"
        val entrance = "ENTRANCE: | run"
        val rest = "PARAM: | p | SMALI_NEEDED: | false"
        run(script, main, entrance, rest, "INTERFACE_VERSION: | 2")
            .assertLog("H 1", "E general_error(\"Unsupported interface version: 2\")")
        run(script, main, entrance, rest, "INTERFACE_VERSION: | 1").assertLog("H 1", "E no_entry(\"x.dex\")")
        run(main, entrance).assertLog("H 1", "E no_script_name()")
        run(script, entrance).assertLog("H 1", "E no_main_class()")
        run(script, main).assertLog("H 1", "E no_entrance_func()")
    }

    private fun inspect(patchTxt: String): PatchInspector.PatchInfo {
        val zip = Files.createTempFile("inspect", ".zip").toFile()
        try {
            zip.writeBytes(zipOf("patch.txt" to patchTxt))
            return PatchInspector.inspect(zip.path)
        } finally {
            zip.delete()
        }
    }

    @Test
    fun x5_inspector() {
        fun replaceNeedsSmali(target: String) = inspect(mr(target, "x", true, "y")).needsSmali
        for (target in listOf("smali/A.smali", "smali_classes2/*", "*.smali", "[APPLICATION]")) {
            assertEquals(target, true, replaceNeedsSmali(target))
        }
        for (target in listOf("*", "res/*", "smali", "AndroidManifest.xml", "\${V}", "\${V}/A.smali", "[X]")) {
            assertEquals(target, false, replaceNeedsSmali(target))
        }

        fun needsSmali(rule: String) = inspect(lines(rule)).needsSmali
        assertEquals(true, needsSmali("[ADD_FILES] | SOURCE: | x | TARGET: | smali/a | [/ADD_FILES]"))
        assertEquals(true, needsSmali("[ADD_FILES] | SOURCE: | x | TARGET: | /smali/a | [/ADD_FILES]"))
        assertEquals(true, needsSmali("[REMOVE_FILES] | TARGET: | res/a | smali_classes3/x | [/REMOVE_FILES]"))
        assertEquals(true, needsSmali("[MERGE] | [/MERGE]"))
        assertEquals(true, needsSmali("[SIGNATURE_REVISE] | [/SIGNATURE_REVISE]"))
        assertEquals(false, needsSmali("[EXECUTE_DEX] | [/EXECUTE_DEX]"))
        assertEquals(true, needsSmali("[EXECUTE_DEX] | SMALI_NEEDED: | true | [/EXECUTE_DEX]"))
        assertEquals(false, needsSmali("[MATCH_GOTO] | [/MATCH_GOTO]"))

        val info = inspect(lines("[GOTO] | [/GOTO] | [DUMMY] | [/DUMMY] | [FUNCTION_REPLACE] | TARGET: | x | [/FUNCTION_REPLACE]"))
        assertEquals(true, info.valid)
        assertEquals(2, info.ruleCount)
    }

    @Test
    fun x6_helpers() {
        val file = Files.createTempFile("public", ".xml").toFile()
        try {
            file.writeText("<resources><public type='a' name='b' id='0x7f010001'/><public name='c'/></resources>")
            assertEquals(listOf(ResourceItem("a", "b", 0x7f010001), ResourceItem("", "c", 0)), ResourceItem.parseFrom(file))
            file.writeText("<res")
            assertNull(ResourceItem.parseFrom(file))
        } finally {
            file.delete()
        }
        assertNull(ResourceItem.parseFrom(File("/nowhere/public.xml")))
        assertEquals("0x7f0a0001", ResourceItem.id2String(0x7f0a0001))
        assertEquals("0x010a0001", ResourceItem.id2String(0x010a0001))

        assertEquals("0aff", HexUtil.bytesToHexString(byteArrayOf(0x0A, 0xFF.toByte())))
        assertNull(HexUtil.bytesToHexString(null))
        assertNull(HexUtil.bytesToHexString(ByteArray(0)))
        IOUtil.closeQuietly(null)
    }
}
