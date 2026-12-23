package com.riyadm.apkrepacker.ui

import android.annotation.SuppressLint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.PagerAdapter
import com.jecelyin.editor.v2.manager.EditorPager
import com.riyadm.apkrepacker.activity.EditorSettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorPagerDeviceTest {

    /** Counts the touch events and takes them, as an editor does; or lets them through. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class Page(pager: ViewGroup, private val takesTouch: Boolean) : View(pager.context) {
        var touches = 0

        override fun onTouchEvent(event: MotionEvent): Boolean {
            touches++
            return takesTouch
        }
    }

    private class Pages(private val takeTouch: Boolean) : PagerAdapter() {
        val views = HashMap<Int, Page>()

        override fun getCount() = 3
        override fun isViewFromObject(view: View, item: Any) = view === item
        override fun instantiateItem(container: ViewGroup, position: Int): Any =
            Page(container, takeTouch).also { container.addView(it); views[position] = it }
        override fun destroyItem(container: ViewGroup, position: Int, item: Any) = container.removeView(item as View)
    }

    private fun EditorPager.swipeLeft(): Boolean {
        val start = SystemClock.uptimeMillis()
        var taken = false
        fun send(action: Int, x: Float, time: Long) {
            val event = MotionEvent.obtain(start, start + time, action, x, SIZE / 2f, 0)
            taken = dispatchTouchEvent(event) || taken
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, SIZE - 10f, 0)
        for (step in 1..9) send(MotionEvent.ACTION_MOVE, SIZE - 10f - step * 50, step * 10L)
        send(MotionEvent.ACTION_UP, 10f, 100)
        return taken
    }

    @Test
    fun onlyCodeChangesThePage() {
        for (takeTouch in listOf(true, false)) {
            // A ViewPager has no pages until it is in a window.
            ActivityScenario.launch(EditorSettingsActivity::class.java).use { scenario ->
                val pages = Pages(takeTouch)
                lateinit var pager: EditorPager
                scenario.onActivity {
                    pager = EditorPager(it)
                    pager.adapter = pages
                    it.setContentView(pager, ViewGroup.LayoutParams(SIZE, SIZE))
                }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity {
                    assertTrue(pager.isFocusable)

                    // The pager itself takes nothing, so the drawers get what the page leaves.
                    assertEquals(takeTouch, pager.swipeLeft())
                    assertEquals(0, pager.currentItem)
                    assertEquals(0, pager.scrollX)
                    assertEquals(if (takeTouch) 11 else 1, pages.views.getValue(0).touches)

                    pager.currentItem = 1
                    assertEquals(1, pager.currentItem)
                }
            }
        }
    }

    private companion object {
        const val SIZE = 500
    }
}
