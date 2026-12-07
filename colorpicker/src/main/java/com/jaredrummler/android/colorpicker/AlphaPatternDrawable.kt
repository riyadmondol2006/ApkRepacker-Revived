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

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/** Checkerboard that makes translucent colours readable. */
class AlphaPatternDrawable(private val cellSizePx: Int) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = DrawingUtils.alphaShader(cellSizePx)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRect(bounds, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java", ReplaceWith("PixelFormat.TRANSLUCENT"))
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
