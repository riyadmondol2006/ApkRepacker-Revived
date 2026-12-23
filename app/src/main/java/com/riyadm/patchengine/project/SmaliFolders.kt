package com.riyadm.patchengine.project

/** The folders apktool decodes an app's dex files to: smali, smali_classes2, smali_assets, … */
internal object SmaliFolders {

    private val CLASSES = Regex("smali_classes([0-9]{1,9})")

    fun isOne(folder: String): Boolean = folder == "smali" || folder.startsWith("smali_")

    /** Whether a path from a patch is inside one of the folders (the folder itself is not). */
    fun contain(path: String): Boolean =
        isOne(path.replace('\\', '/').trimStart('/').substringBefore('/', missingDelimiterValue = ""))

    /**
     * Names in plain order, but the smali folders in the order of the dex files (`smali`,
     * `smali_classes2`, …, `smali_classes10`), then those of other dex files by name. They all
     * stand where `smali` belongs.
     */
    val ORDER: Comparator<String> = compareBy({ if (isOne(it)) "smali" else it }, ::dexNumber, { it })

    private fun dexNumber(folder: String): Int = when (folder) {
        "smali" -> -1
        else -> CLASSES.matchEntire(folder)?.groupValues?.get(1)?.toInt() ?: Int.MAX_VALUE
    }
}
