/*
 * Apk Repacker Revived third-party notice:
 * Based on axml (Android binary XML/ARSC reader-writer), https://github.com/pxb1988/axml
 * Copyright notices of that project:
 *   Copyright (c) 2009-2013 Panxiaobo
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin and changed.
 * The changes are recorded in the git history of this repository.
 */
package pxb.android.axml

class ValueWrapper private constructor(
    @JvmField val type: Int,
    @JvmField val ref: Int,
    @JvmField val raw: String?
) {

    fun replaceRaw(raw: String?): ValueWrapper {
        return ValueWrapper(type, ref, raw)
    }

    companion object {
        const val ID = 1
        const val STYLE = 2
        const val CLASS = 3

        @JvmStatic
        fun wrapId(ref: Int, raw: String?): ValueWrapper {
            return ValueWrapper(ID, ref, raw)
        }

        @JvmStatic
        fun wrapStyle(ref: Int, raw: String?): ValueWrapper {
            return ValueWrapper(STYLE, ref, raw)
        }

        @JvmStatic
        fun wrapClass(ref: Int, raw: String?): ValueWrapper {
            return ValueWrapper(CLASS, ref, raw)
        }
    }
}
