/*
 * Apk Repacker Revived third-party notice:
 * Based on ColorPicker (Jared Rummler), https://github.com/jaredrummler/ColorPicker
 * Copyright notices of that project:
 *   Copyright (C) 2017 Jared Rummler
 *   Copyright (C) 2013 The Android Open Source Project
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin and redesigned for Material 3.
 * The changes are recorded in the git history of this repository.
 */
package com.jaredrummler.android.colorpicker

import androidx.annotation.IntDef

/** Base shape of a colour swatch. Swatches morph towards the opposite shape while pressed or checked. */
object ColorShape {
    const val SQUARE = 0
    const val CIRCLE = 1

    @Retention(AnnotationRetention.SOURCE)
    @IntDef(SQUARE, CIRCLE)
    annotation class Type
}
