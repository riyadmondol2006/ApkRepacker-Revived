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

import androidx.annotation.ColorInt

interface ColorPickerDialogListener {

    /**
     * Invoked when a colour is selected from the colour picker dialog.
     *
     * @param dialogId The dialog id used to create the dialog instance.
     * @param color The selected colour.
     */
    fun onColorSelected(dialogId: Int, @ColorInt color: Int)

    /**
     * Invoked when the colour picker dialog was dismissed.
     *
     * @param dialogId The dialog id used to create the dialog instance.
     */
    fun onDialogDismissed(dialogId: Int)
}
