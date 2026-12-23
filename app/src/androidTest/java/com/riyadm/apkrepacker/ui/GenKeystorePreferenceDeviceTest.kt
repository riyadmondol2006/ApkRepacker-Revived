package com.riyadm.apkrepacker.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.activity.EditorSettingsActivity
import com.riyadm.apkrepacker.fragment.SettingsFragment
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GenKeystorePreferenceDeviceTest {

    @Test
    fun opensTheKeyGenerator() {
        // Any screen of the app can show the settings; this one has nothing else going on.
        ActivityScenario.launch(EditorSettingsActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.supportFragmentManager.beginTransaction().replace(R.id.content, SettingsFragment()).commitNow()
            }
            openAndClose(scenario)
            // What a rotation does.
            scenario.recreate()
            openAndClose(scenario)
        }
    }

    private fun openAndClose(scenario: ActivityScenario<EditorSettingsActivity>) {
        scenario.onActivity { activity ->
            val settings = activity.supportFragmentManager.fragments.filterIsInstance<SettingsFragment>().single()
            settings.scrollToPreference("gen_key")
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        // On a small screen only a part of the entry may show at the edge by now.
        scenario.onActivity { activity ->
            val list = activity.supportFragmentManager.fragments.filterIsInstance<SettingsFragment>().single().listView
            list.scrollBy(0, list.height / 3)
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        onView(withText(R.string.gen_key_title)).perform(click())
        onView(withText(R.string.create_and_use)).inRoot(isDialog()).check(matches(isDisplayed()))
        pressBack()
        onView(withText(R.string.create_and_use)).check(doesNotExist())
    }
}
