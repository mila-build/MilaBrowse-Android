package com.milagro.browser

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withHint
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.milagro.browser.browser.BrowserActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MilaHomeComposeUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<BrowserActivity>()

    @Test
    fun homeShowsCenteredMilaSearchWithoutBookmarksDashboard() {
        composeRule.onNodeWithText("Mila Browse").assertExists()
        composeRule.onNodeWithContentDescription("More tools").assertExists()
        composeRule.onNodeWithContentDescription("Tabs, 1 open").assertExists()
        composeRule.onNodeWithText("Quick links").assertDoesNotExist()
        composeRule.onNodeWithText("Recently visited").assertDoesNotExist()
        composeRule.onNodeWithText("Bookmarks").assertDoesNotExist()
    }

    @Test
    fun tabsActionOpensNativeProfilesOverlay() {
        composeRule.onNodeWithContentDescription("Tabs, 1 open").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Profiles").assertExists()
    }
}

@RunWith(AndroidJUnit4::class)
class MilaHomeEspressoTest {
    @get:Rule
    val activityRule = ActivityScenarioRule(BrowserActivity::class.java)

    @Test
    fun nativeActivityAndSearchEditorAreDisplayed() {
        Espresso.onView(withId(android.R.id.content)).check(matches(isDisplayed()))
        Espresso.onView(withHint("Search with Mila Browse")).check(matches(isDisplayed()))
    }
}
