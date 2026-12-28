package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewMaterializationTest {
    @Test
    fun emptyNewTabsDoNotCreateHiddenRenderers() {
        assertFalse(shouldMaterializeWebViewForTab(false, false, "about:blank"))
    }

    @Test
    fun onlyTheSelectedTabReceivesBrowserInput() {
        assertTrue(isSelectedWebView("active-tab", "active-tab"))
        assertFalse(isSelectedWebView("background-tab", "active-tab"))
        assertFalse(isSelectedWebView("", "active-tab"))
    }

    @Test
    fun openedPagesCanCreateTheirRendererWhenSelected() {
        assertTrue(shouldMaterializeWebViewForTab(false, false, "https://example.com/"))
        assertTrue(shouldMaterializeWebViewForTab(false, false, "https://work.example/dashboard"))
    }

    @Test
    fun retainedWebViewsCanBeReattachedWhenTheirTabIsSelected() {
        assertTrue(shouldMaterializeWebViewForTab(true, false, "https://example.com/"))
    }

    @Test
    fun popupMaterializesEvenWhenBlankAndBackgrounded() {
        assertTrue(shouldMaterializeWebViewForTab(false, true, "about:blank"))
    }

    @Test
    fun doNotTrackOnlyReissuesUserInitiatedMainFrameNavigations() {
        assertTrue(
            shouldReissueDoNotTrackNavigation(
                enabled = true,
                isMainFrame = true,
                hasUserGesture = true,
                isPendingProgrammaticLoad = false
            )
        )
        assertFalse(
            shouldReissueDoNotTrackNavigation(
                enabled = false,
                isMainFrame = true,
                hasUserGesture = true,
                isPendingProgrammaticLoad = false
            )
        )
        assertFalse(
            shouldReissueDoNotTrackNavigation(
                enabled = true,
                isMainFrame = false,
                hasUserGesture = true,
                isPendingProgrammaticLoad = false
            )
        )
        assertFalse(
            shouldReissueDoNotTrackNavigation(
                enabled = true,
                isMainFrame = true,
                hasUserGesture = false,
                isPendingProgrammaticLoad = false
            )
        )
    }

    @Test
    fun pendingProgrammaticDoNotTrackLoadIsNeverReissuedRecursively() {
        assertFalse(
            shouldReissueDoNotTrackNavigation(
                enabled = true,
                isMainFrame = true,
                hasUserGesture = true,
                isPendingProgrammaticLoad = true
            )
        )
    }

    @Test
    fun tabPreviewPixelCopyCanFinishAfterTheProfilesSheetOpens() {
        assertTrue(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = true,
                browserScreenVisible = true,
                activityResumed = true,
                latestCapture = true,
                isActiveTab = false,
                noOverlay = false,
                viewAttached = false,
                viewVisible = false,
                allowAfterOverlay = true
            )
        )
    }

    @Test
    fun tabPreviewPixelCopyRejectsStaleOrDestroyedOwners() {
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = false,
                sameWebView = true,
                browserScreenVisible = true,
                activityResumed = true,
                latestCapture = true,
                isActiveTab = false,
                noOverlay = false,
                viewAttached = false,
                viewVisible = false,
                allowAfterOverlay = true
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = false,
                browserScreenVisible = true,
                activityResumed = true,
                latestCapture = true,
                isActiveTab = false,
                noOverlay = false,
                viewAttached = false,
                viewVisible = false,
                allowAfterOverlay = true
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = true,
                browserScreenVisible = false,
                activityResumed = true,
                latestCapture = true,
                isActiveTab = false,
                noOverlay = false,
                viewAttached = false,
                viewVisible = false,
                allowAfterOverlay = true
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = true,
                browserScreenVisible = true,
                activityResumed = false,
                latestCapture = true,
                isActiveTab = false,
                noOverlay = false,
                viewAttached = false,
                viewVisible = false,
                allowAfterOverlay = true
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = true,
                browserScreenVisible = true,
                activityResumed = true,
                latestCapture = false,
                isActiveTab = false,
                noOverlay = false,
                viewAttached = false,
                viewVisible = false,
                allowAfterOverlay = true
            )
        )
    }

    @Test
    fun ordinaryTabPreviewCopyRequiresItsVisibleActiveWebView() {
        assertTrue(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = true,
                browserScreenVisible = true,
                activityResumed = true,
                latestCapture = true,
                isActiveTab = true,
                noOverlay = true,
                viewAttached = true,
                viewVisible = true,
                allowAfterOverlay = false
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = true,
                browserScreenVisible = true,
                activityResumed = true,
                latestCapture = true,
                isActiveTab = false,
                noOverlay = true,
                viewAttached = true,
                viewVisible = true,
                allowAfterOverlay = false
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true,
                sameWebView = true,
                browserScreenVisible = true,
                activityResumed = true,
                latestCapture = true,
                isActiveTab = true,
                noOverlay = false,
                viewAttached = true,
                viewVisible = true,
                allowAfterOverlay = false
            )
        )
    }

    @Test
    fun commonTrackerBlockingIsEnabledByDefault() {
        assertTrue(DEFAULT_TRACKER_BLOCKING_ENABLED)
    }

    @Test
    fun trackerHostMatchingBlocksExactDomainsAndSubdomainsOnly() {
        assertTrue(isKnownTrackerHost("google-analytics.com"))
        assertTrue(isKnownTrackerHost("www.google-analytics.com"))
        assertTrue(isKnownTrackerHost("pagead.googlesyndication.com"))
        assertTrue(isKnownTrackerHost("analytics.tiktok.com"))
        assertFalse(isKnownTrackerHost("notgoogle-analytics.com"))
        assertFalse(isKnownTrackerHost("google-analytics.com.attacker.example"))
        assertFalse(isKnownTrackerHost("cdn.example.com"))
        assertFalse(isKnownTrackerHost(null))
    }
}
