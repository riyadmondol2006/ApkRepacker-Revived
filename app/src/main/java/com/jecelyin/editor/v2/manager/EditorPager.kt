package com.jecelyin.editor.v2.manager

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.viewpager.widget.ViewPager

/**
 * One page per open file. The page changes through [setCurrentItem] only, never by touch: swiping
 * belongs to the editor, which scrolls and selects with it, and to the drawers at the edges.
 */
class EditorPager(context: Context, attrs: AttributeSet?) : ViewPager(context, attrs) {

    constructor(context: Context) : this(context, null)

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = false

    @SuppressLint("ClickableViewAccessibility") // There is nothing to click on.
    override fun onTouchEvent(event: MotionEvent): Boolean = false
}
