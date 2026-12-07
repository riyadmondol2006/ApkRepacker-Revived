/*
 * Apk Repacker Revived third-party notice:
 * Based on Apktool on Android (4455jkjh/Apktool-android), https://github.com/4455jkjh/Apktool-android
 * Licensed under the GNU General Public License, version 2. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin and changed.
 * The changes are recorded in the git history of this repository.
 */
package com.jecelyin.editor.v2.manager

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.viewpager.widget.ViewPager

class EditorPager : ViewPager {

    constructor(context: Context) : super(context) {
        isFocusable = true
    }

    constructor(context: Context, attributes: AttributeSet?) : super(context, attributes) {
        isFocusable = true
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        return false
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        return false
    }
}
