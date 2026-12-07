/*
 * Apk Repacker Revived third-party notice:
 * Based on jEdit IntegerArray, https://www.jedit.org/
 * Copyright notices of that project:
 *   Copyright (C) 2001 Slava Pestov
 * Licensed under the GNU General Public License, version 2 or later. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin and simplified.
 * The changes are recorded in the git history of this repository.
 */
package com.riyadm.apkrepacker.utils

/**
 * A simple collection that stores integers and grows automatically.
 */
class IntegerArray @JvmOverloads constructor(initialSize: Int = 2000) {

    var array: IntArray = IntArray(initialSize)
        private set

    /** number of stored elements (Java: getSize()/setSize()) */
    var size = 0


    fun add(num: Int) {
        if (size >= array.size) {
            val arrayN = IntArray(size * 2)
            System.arraycopy(array, 0, arrayN, 0, size)
            array = arrayN
        }

        array[size++] = num
    }


    fun get(index: Int): Int {
        return array[index]
    }


    fun clear() {
        size = 0
    }

}
