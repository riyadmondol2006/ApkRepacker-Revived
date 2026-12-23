package com.riyadm.patchengine

import org.junit.Assert.assertEquals
import org.junit.Test

/** MERGE: cases M1 to M6 of the engine's specification. */
class MergeCasesTest {

    private val merge = lines("[MERGE] | SOURCE: | b.zip | [/MERGE]")

    private fun public(type: String, name: String, id: String) = "    <public type=\"$type\" name=\"$name\" id=\"$id\" />\n"

    private fun table(vararg entries: String) =
        "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n" + entries.joinToString("") + "</resources>\n"

    private val projectEntries = arrayOf(
        public("attr", "a", "0x7f010000"), public("string", "app_name", "0x7f0b0003"), public("string", "z", "0x7f0b0001"),
        public("layout", "main", "0x7f040000"), public("drawable", "ic", "0x7f020000"),
    )

    private val strings = "<resources>\n    <string name=\"app_name\">App</string>\n</resources>\n"

    private val bundle = arrayOf(
        "res/values/public.xml" to table(
            public("string", "p1", "0x7f050000"), public("string", "p2", "0x7f050001"), public("anim", "fade", "0x7f040000"),
            public("anim", "fade2", "0x7f040001"), public("string", "app_name", "0x7f050002"),
        ),
        "res/values/strings.xml" to
            "<?xml version=\"1.0\"?>\n<resources>\n    <string name=\"p1\">One</string>\n\n    <string name=\"p2\">Two</string>\n</resources>\n",
        "res/values-ru/strings.xml" to "<resources>\r\n  <string name=\"p1\">Один</string></resources>",
        "res/anim/fade.xml" to "<alpha/>\r\n",
        "assets/x.txt" to "0x7f050000",
        "smali/p/A.smali" to "    const v0, 0x7f050000\r\n    const/high16 v1, 0x7f040000\r\n    const/high16 p1, 0x7f050000\r\n" +
            "    const v2, 0x7f050001 # 0x7f050000 0x7f990000\r\n    const v3, 0x7f050002\r\n",
    )

    private fun project(vararg extra: Pair<String, String>) = EngineCase(
        "res/values/public.xml" to table(*projectEntries), "res/values/strings.xml" to strings, *extra,
    )

    private val mergedTable = table(
        *projectEntries, public("string", "p1", "0x7f0b0004"), public("string", "p2", "0x7f0b0005"),
        public("anim", "fade", "0x7f0c0000"), public("anim", "fade2", "0x7f0c0001"),
    )

    private val mergedSmali = "    const v0, 0x7f0b0004\r\n    const v1, 0x7f0c0000\r\n    const p1, 0x7f0b0004\r\n" +
        "    const v2, 0x7f0b0005 # 0x7f0b0004 0x7f990000\r\n    const v3, 0x7f0b0003\r\n"

    @Test
    fun m1_merge() {
        val case = project("assets/x.txt" to "old").apply { inPatch["b.zip"] = zipOf(*bundle) }
        val result = case.apply(merge)
        result.assertFiles(
            "res/values/public.xml" to mergedTable,
            "res/values/strings.xml" to "<resources>\n    <string name=\"app_name\">App</string>\n" +
                "    <string name=\"p1\">One</string>\n\n    <string name=\"p2\">Two</string>\n</resources>\n",
            bundle[2], bundle[3], bundle[4],
            "smali/p/A.smali" to mergedSmali,
        )
        result.assertLog("H 1")
    }

    @Test
    fun m2_oneLineFileAndTrailingSpace() {
        val tail = "\n\n\n\n\n\n\n"
        val case = EngineCase(
            "res/values/public.xml" to table(public("attr", "a", "0x7f010000")),
            "res/values/colors.xml" to "<resources>\n    <color name=\"a\">#fff</color>\n</resources>$tail",
        )
        case.inPatch["b.zip"] = zipOf(
            "res/values/public.xml" to table(public("drawable", "d", "0x7f020000")),
            "res/values/colors.xml" to "<resources><color name=\"b\">#000</color></resources>",
            "../x" to "",
        )
        val result = case.apply(merge)
        result.assertFiles(
            "res/values/public.xml" to table(public("attr", "a", "0x7f010000"), public("drawable", "d", "0x7f020000")),
            "res/values/colors.xml" to
                "<resources>\n    <color name=\"a\">#fff</color>\n<color name=\"b\">#000</color>\n</resources>$tail",
        )
        result.assertLog("H 1", "E general_error(\"Skipped unsafe entry name: ../x\")")
    }

    @Test
    fun m3_newTypesAndTokens() {
        val existing = arrayOf(
            public("attr", "a", "0x7f010000"), public("string", "s", "0x7f050007"),
            public("drawable", "i", "0x7f020007"), public("layout", "l", "0x7f030000"),
        )
        val case = EngineCase("res/values/public.xml" to table(*existing))
        case.inPatch["b.zip"] = zipOf(
            "res/values/public.xml" to table(
                public("xml", "d", "0x7f020000"), public("menu", "m", "0x7f030000"), public("xml", "e", "0x7f020001"),
                "    <public type=\"id\" name=\"noid\" />\n",
            ),
            "smali/R.smali" to "a:I = 0x7f020000\nb:I = 0x7F020001\nc = 0x7f030000ffL\n",
        )
        case.apply(merge).assertFiles(
            "res/values/public.xml" to table(
                *existing, public("xml", "d", "0x7f060000"), public("menu", "m", "0x7f070000"),
                public("xml", "e", "0x7f060001"), public("id", "noid", "0x7f080000"),
            ),
            "smali/R.smali" to "a:I = 0x7f060000\nb:I = 0x7f060001\nc = 0x7f030000ffL\n",
        )
    }

    @Test
    fun m4_whatStopsAMerge() {
        val withoutTable = project().apply { inPatch["b.zip"] = zipOf("smali/A.smali" to "x") }
        withoutTable.apply(merge).also { it.assertLog("H 1", "E publicxml_notfound()") }.assertUnchanged(withoutTable)

        val bareProject = EngineCase("a" to "x").apply { inPatch["b.zip"] = zipOf(*bundle) }
        bareProject.apply(merge).also { it.assertLog("H 1", "E publicxml_notfound()") }.assertUnchanged(bareProject)

        val noZip = project().apply { inPatch["b.zip"] = "no zip".toByteArray() }
        noZip.apply(merge).also { it.assertLog("H 1", "E general_error(…") }.assertUnchanged(noZip)

        project().apply(lines("[MERGE] | SOURCE: | c.zip | [/MERGE]")).assertLog("H 1", "E no_entry(\"c.zip\")")
    }

    @Test
    fun m5_mergeTwice() {
        val result = project().apply { inPatch["b.zip"] = zipOf(*bundle) }.apply(merge, times = 2)
        assertEquals(mergedTable, result.texts["res/values/public.xml"])
        assertEquals(mergedSmali, result.texts["smali/p/A.smali"])
        // aapt2 refuses a second <string name="p1">.
        assertEquals(project().apply { inPatch["b.zip"] = zipOf(*bundle) }.apply(merge).texts, result.texts)
    }

    @Test
    fun m6_backslashesInEntryNames() {
        val withSlashes = project().apply { inPatch["b.zip"] = zipOf(*bundle) }.apply(merge)
        val windowsNames = bundle.map { (name, text) -> name.replace('/', '\\') to text }.toTypedArray()
        val withBackslashes = project().apply { inPatch["b.zip"] = zipOf(*windowsNames) }.apply(merge)
        assertEquals(withSlashes.texts, withBackslashes.texts)
        withBackslashes.assertLog("H 1")
    }

    // Beyond the specification's cases: forms of values files that section 10 names.

    private fun joined(project: String, bundle: String): String? {
        val case = EngineCase("res/values/public.xml" to table(public("attr", "a", "0x7f010000")), "res/values/s.xml" to project)
        case.inPatch["b.zip"] = zipOf("res/values/public.xml" to table(), "res/values/s.xml" to bundle)
        return case.apply(merge).also { it.assertLog("H 1") }.texts["res/values/s.xml"]
    }

    @Test
    fun valuesFilesOfOtherForms() {
        assertEquals("<resources>\n<a/>\n</resources>", joined("<resources/>", "<resources><a/></resources>"))
        assertEquals("<resources><b/>\n<a/>\n</resources>", joined("<resources><b/></resources>", "<resources>\n<a/>\n</resources>"))
        assertEquals("<resources>\n  </resources>", joined("<resources>\n  </resources>", "<resources/>"))
        assertEquals("<resources>\n  <a/>\n  </resources>", joined("<resources>\n  </resources>", "<resources>\n  <a/>\n</resources>"))
        assertEquals(
            "<!-- <resources> -->\n<resources x=\"/>\" xmlns:t=\"u\" xmlns:q='v'>\n<a/>\n</resources>\n",
            joined(
                "<!-- <resources> -->\n<resources x=\"/>\" xmlns:t=\"u\">\n</resources>\n",
                "<resources xmlns:t=\"u\" xmlns:q='v'><a/></resources>",
            ),
        )
    }

    @Test
    fun tableWithADoctypeIsRefused() {
        val case = project()
        case.inPatch["b.zip"] = zipOf(
            "res/values/public.xml" to "<!DOCTYPE r [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><resources>&e;</resources>",
        )
        case.apply(merge).also { it.assertLog("H 1", "E general_error(…") }.assertUnchanged(case)
    }

    @Test
    fun resourcesTheProjectHasAreLeftOut() {
        val case = EngineCase(
            "res/values/public.xml" to table(public("string", "app_name", "0x7f010000")),
            "res/values/strings.xml" to strings,
            "res/values/arrays.xml" to "<resources>\n    <string-array name=\"l\">\n        <item>1</item>\n    </string-array>\n</resources>\n",
        )
        case.inPatch["b.zip"] = zipOf(
            "res/values/public.xml" to table(public("string", "app_name", "0x7f050000"), public("string", "p", "0x7f050001")),
            "res/values/strings.xml" to "<resources>\n    <!-- one -->\n    <string name=\"app_name\">Not <b>this</b></string>\n" +
                "    <string name=\"p\">P</string>\n</resources>",
            // In a file of its own it would be double as well.
            "res/values/more.xml" to "<resources>\n    <item type=\"string\" name=\"p\">P</item>\n    <array name=\"l\"/>\n" +
                "    <bool name=\"l\">true</bool>\n</resources>\n",
            // Another language is another resource.
            "res/values-ru/strings.xml" to "<resources><string name=\"app_name\">Имя</string></resources>",
        )
        val result = case.apply(merge)
        result.assertFiles(
            "res/values/public.xml" to table(public("string", "app_name", "0x7f010000"), public("string", "p", "0x7f010001")),
            "res/values/strings.xml" to "<resources>\n    <string name=\"app_name\">App</string>\n    <!-- one -->\n" +
                "    <string name=\"p\">P</string>\n</resources>\n",
            "res/values/arrays.xml" to case.project.getValue("res/values/arrays.xml").decodeToString(),
            "res/values/more.xml" to "<resources>\n    <bool name=\"l\">true</bool>\n</resources>\n",
            "res/values-ru/strings.xml" to "<resources><string name=\"app_name\">Имя</string></resources>",
        )
        result.assertLog(
            "H 1", "res/values/strings.xml: kept the project's string/app_name",
            "res/values/more.xml: kept the project's array/l, string/p",
        )
    }

    @Test
    fun commentsAndCDataAreNoTags() {
        val comment = "<!-- </resources> -->"
        assertEquals("<resources>\n<a/>\n</resources>\n$comment", joined("<resources>\n</resources>\n$comment", "<resources><a/></resources>"))
        assertEquals("<resources>\n<a/>\n</resources>", joined("<resources>\n</resources>", "<resources><a/></resources>\n$comment"))
        val text = "<string name=\"s\"><![CDATA[</resources><string name=\"t\">]]></string>"
        assertEquals("<resources>\n$text\n</resources>", joined("<resources>\n</resources>", "<resources>$text</resources>"))
    }

    @Test
    fun newIdsStayInTheAppsPackage() {
        fun ids(vararg existing: String): String? {
            val case = EngineCase("res/values/public.xml" to table(*existing))
            case.inPatch["b.zip"] = zipOf(
                "res/values/public.xml" to table(public("string", "n", "0x7f050000"), public("anim", "f", "0x7f060000")),
            )
            return case.apply(merge).texts["res/values/public.xml"]
        }
        val app = public("string", "a", "0x7f0b0003")
        val split = public("string", "b", "0x80010001")
        assertEquals(table(app, split, public("string", "n", "0x7f0b0004"), public("anim", "f", "0x7f0c0000")), ids(app, split))
        val library = public("string", "a", "0x02010000")
        assertEquals(table(library, public("string", "n", "0x02010001"), public("anim", "f", "0x02020000")), ids(library))
    }
}
