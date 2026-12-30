package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaPageContextMenuPolicyTest {
    @Test
    fun ordinaryPageTextDoesNotOpenTheFloatingContextMenu() {
        assertFalse(
            shouldUseCustomWebContextMenuForTarget(
                hitTestType = 0,
                hasLink = false,
                hasImage = false,
                hasVideo = false
            )
        )
    }

    @Test
    fun onlyLinksImagesAndVideosOpenTheCustomContextMenu() {
        assertTrue(
            shouldUseCustomWebContextMenuForTarget(
                hitTestType = 0,
                hasLink = true,
                hasImage = false,
                hasVideo = false
            )
        )
        assertTrue(
            shouldUseCustomWebContextMenuForTarget(
                hitTestType = 0,
                hasLink = false,
                hasImage = true,
                hasVideo = false
            )
        )
        assertTrue(
            shouldUseCustomWebContextMenuForTarget(
                hitTestType = 0,
                hasLink = false,
                hasImage = false,
                hasVideo = true
            )
        )
    }

    @Test
    fun editableTargetsAlwaysKeepNativeTextAndFormSelection() {
        assertFalse(
            shouldUseCustomWebContextMenuForTarget(
                hitTestType = 0,
                hasLink = true,
                hasImage = true,
                hasVideo = true,
                isEditableTarget = true
            )
        )
    }

    @Test
    fun phoneEmailAndGeoTargetsKeepNativeWebViewActions() {
        // WebView HitTestResult: PHONE_TYPE=2, GEO_TYPE=3, EMAIL_TYPE=4.
        assertFalse(shouldUseCustomWebContextMenu(2))
        assertFalse(shouldUseCustomWebContextMenu(3))
        assertFalse(shouldUseCustomWebContextMenu(4))
        assertFalse(shouldUseCustomWebContextMenu(9)) // EDIT_TEXT_TYPE
    }

    @Test
    fun floatingMenuPrefersTheSideWithMoreAvailableSpace() {
        assertTrue(shouldOpenMilaContextMenuAbove(520, 300))
        assertFalse(shouldOpenMilaContextMenuAbove(240, 480))
        assertFalse(shouldOpenMilaContextMenuAbove(320, 320))
    }
}
