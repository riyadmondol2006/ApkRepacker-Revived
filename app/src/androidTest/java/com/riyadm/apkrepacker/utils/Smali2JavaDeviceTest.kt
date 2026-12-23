package com.riyadm.apkrepacker.utils

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** jadx on Android's runtime; the details are in the JVM test. The editor offers it from Android 8 on. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 26)
class Smali2JavaDeviceTest {

    private val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    private fun translate(content: String): String {
        val file = File(cache, "translate-test.smali").apply { writeText(content) }
        return try {
            Smali2Java.translate(file)
        } finally {
            file.delete()
        }
    }

    @Test
    fun translatesOnAndroid() {
        val before = cache.list().orEmpty().toSet()
        val method = ".super Ljava/lang/Object;\n.method public static f()I\n.registers 1\nconst/4 v0, 0x5\nreturn v0\n.end method\n"
        val source = translate(".class public La/B;\n$method")
        for (part in listOf("package a;", "class B", "return 5;")) assertTrue(source, part in source)
        assertTrue("return 5;" in translate(".class public La/B\$C;\n$method"))
        assertThrows(Exception::class.java) { translate("hello") }
        assertEquals(emptySet<String>(), cache.list().orEmpty().toSet() - before)
    }
}
