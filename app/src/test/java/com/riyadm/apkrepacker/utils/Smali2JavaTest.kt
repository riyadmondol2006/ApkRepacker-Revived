package com.riyadm.apkrepacker.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class Smali2JavaTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun smali(content: String, name: String = "B.smali") = File(folder.root, name).apply { writeText(content) }

    private fun classWithMethod(type: String, method: String = "const/4 v0, 0x5\n    return v0") = """
        .class public $type
        .super Ljava/lang/Object;
        .method public static f()I
            .registers 1
            $method
        .end method
    """.trimIndent()

    private fun temporaryFolders() = File(System.getProperty("java.io.tmpdir")!!).list().orEmpty()
        .filter { it.startsWith("jadx") || it.startsWith("smali2java") }.toSet()

    @Test
    fun translatesAClass() {
        val source = Smali2Java.translate(smali(classWithMethod("La/B;")))
        for (part in listOf("package a;", "class B", "return 5;")) assertTrue(source, part in source)
    }

    @Test
    fun translatesAnInnerClassOnItsOwn() {
        val source = Smali2Java.translate(smali(classWithMethod("La/B\$C;")))
        assertTrue(source, Regex("class \\S*C\\b").containsMatchIn(source))
        assertTrue(source, "return 5;" in source)
    }

    @Test
    fun ignoresTheCaseOfTheExtension() {
        assertTrue("return 5;" in Smali2Java.translate(smali(classWithMethod("La/B;"), "B.SMALI")))
    }

    /** Method handles came with Android 9. jadx has no Java for them, but shows the rest of the class. */
    @Test
    fun acceptsNewInstructions() {
        val method = "const-method-handle v0, invoke-static@La/B;->f()I\n    const/4 v0, 0x5\n    return v0"
        val source = Smali2Java.translate(smali(classWithMethod("La/B;", method)))
        for (part in listOf("class B", "f()", "r0 = 5")) assertTrue(source, part in source)
    }

    /** Reads a register that was never written. */
    @Test
    fun showsCodeThatMakesNoSense() {
        val source = Smali2Java.translate(smali(classWithMethod("La/B;", "add-int/lit8 v0, v0, 0x1\n    return v0")))
        assertTrue(source, "f()" in source)
    }

    @Test
    fun throwsWithAReason() {
        assertThrows(Exception::class.java) { Smali2Java.translate(null) }
        assertThrows(Exception::class.java) { Smali2Java.translate(File(folder.root, "missing.smali")) }
        assertThrows(Exception::class.java) { Smali2Java.translate(smali("")) }
        assertThrows(Exception::class.java) { Smali2Java.translate(smali("hello")) }
        val error = assertThrows(Exception::class.java) { Smali2Java.translate(smali(classWithMethod("La/B;", "no-such-instruction v0"))) }
        assertTrue(error.toString(), "B.smali[5," in error.message!!)
    }

    @Test
    fun leavesNoTemporaryFiles() {
        val before = temporaryFolders()
        Smali2Java.translate(smali(classWithMethod("La/B;")))
        assertThrows(Exception::class.java) { Smali2Java.translate(smali("hello")) }
        assertEquals(emptySet<String>(), temporaryFolders() - before)
    }
}
