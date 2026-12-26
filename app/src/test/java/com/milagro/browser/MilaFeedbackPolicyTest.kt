package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaFeedbackPolicyTest {
    @Test
    fun ordinaryNavigationAndRoutineSavedMessagesStayQuiet() {
        assertFalse(shouldShowMilaFeedback("Settings opened"))
        assertFalse(shouldShowMilaFeedback("Back to browser"))
        assertFalse(shouldShowMilaFeedback("Saved"))
        assertFalse(shouldShowMilaFeedback("Imported"))
    }

    @Test
    fun openingAnotherTabOffersItsSwitchAction() {
        assertTrue(shouldShowMilaFeedback("Opened in new tab", hasAction = true))
        assertTrue(shouldShowMilaFeedback("Opened in background tab", hasAction = true))
    }

    @Test
    fun importantFailuresAndProfileChangesRemainVisible() {
        assertTrue(shouldShowMilaFeedback("This profile is unavailable"))
        assertTrue(shouldShowMilaFeedback("Profile created"))
        assertTrue(shouldShowMilaFeedback("Profile deleted"))
        assertTrue(shouldShowMilaFeedback("Website data cleared"))
        assertTrue(shouldShowMilaFeedback("The download failed"))
    }
}
