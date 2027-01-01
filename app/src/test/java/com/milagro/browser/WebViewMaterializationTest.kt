package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewMaterializationTest {
    @Test
    fun reloadAfterStoppingBeforeFirstCommitLoadsTheRequestedUrl() {
        assertTrue(
            shouldLoadStoppedPendingNavigation(
                wasStoppedBeforeCommit = true,
                currentWebViewUrl = "about:blank",
                requestedUrl = "https://example.com/"
            )
        )
    }

    @Test
    fun ordinaryReloadDoesNotUseThePendingInitialLoadPath() {
        assertFalse(
            shouldLoadStoppedPendingNavigation(
                wasStoppedBeforeCommit = false,
                currentWebViewUrl = "https://example.com/",
                requestedUrl = "https://example.com/"
            )
        )
        assertFalse(
            shouldLoadStoppedPendingNavigation(
                wasStoppedBeforeCommit = true,
                currentWebViewUrl = "https://example.com/",
                requestedUrl = "https://example.com/"
            )
        )
        assertFalse(
            shouldLoadStoppedPendingNavigation(
                wasStoppedBeforeCommit = true,
                currentWebViewUrl = "about:blank",
                requestedUrl = "about:blank"
            )
        )
    }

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
    fun inactiveRetainedWebViewsDetachWithoutDestroyingTheirDocuments() {
        assertTrue(shouldDetachInactiveWebViewFromHost("background-tab", "active-tab"))
        assertFalse(shouldDetachInactiveWebViewFromHost("active-tab", "active-tab"))
        assertFalse(shouldDetachInactiveWebViewFromHost("", "active-tab"))
        assertTrue(shouldDetachInactiveWebViewFromHost("background-tab", ""))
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
    fun tabPreviewPixelCopyRequiresTheUnobscuredActivePage() {
        assertTrue(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true, sameWebView = true, browserScreenVisible = true,
                activityResumed = true, latestCapture = true, isActiveTab = true,
                noOverlay = true, viewAttached = true, viewVisible = true
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true, sameWebView = true, browserScreenVisible = true,
                activityResumed = true, latestCapture = true, isActiveTab = false,
                noOverlay = true, viewAttached = true, viewVisible = true
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true, sameWebView = true, browserScreenVisible = true,
                activityResumed = true, latestCapture = true, isActiveTab = true,
                noOverlay = false, viewAttached = true, viewVisible = true
            )
        )
        assertFalse(
            shouldAcceptTabPreviewCopy(
                tabStillExists = true, sameWebView = true, browserScreenVisible = true,
                activityResumed = true, latestCapture = false, isActiveTab = true,
                noOverlay = true, viewAttached = true, viewVisible = true
            )
        )
    }

    @Test
    fun pullRefreshAllowsTheNativeBoundaryBeforeTheProbeReportArrives() {
        assertFalse(
            shouldBlockMilaPullRefresh(
                childCanScrollUp = false, javascriptEnabled = true,
                pageProbeAvailable = false, pageAllowsRefresh = false
            )
        )
        assertTrue(
            shouldBlockMilaPullRefresh(
                childCanScrollUp = false, javascriptEnabled = true,
                pageProbeAvailable = true, pageAllowsRefresh = false
            )
        )
        assertFalse(
            shouldBlockMilaPullRefresh(
                childCanScrollUp = false, javascriptEnabled = true,
                pageProbeAvailable = true, pageAllowsRefresh = true
            )
        )
    }

    @Test
    fun pullRefreshUsesNativeScrollBoundaryWhenJavascriptIsDisabled() {
        assertFalse(
            shouldBlockMilaPullRefresh(
                childCanScrollUp = false, javascriptEnabled = false,
                pageProbeAvailable = false, pageAllowsRefresh = false
            )
        )
        assertTrue(
            shouldBlockMilaPullRefresh(
                childCanScrollUp = true, javascriptEnabled = false,
                pageProbeAvailable = false, pageAllowsRefresh = false
            )
        )
    }

    @Test
    fun recentlyConsumedPageScrollTemporarilyBlocksRefresh() {
        assertTrue(
            shouldBlockMilaPullRefresh(
                childCanScrollUp = false,
                javascriptEnabled = true,
                pageProbeAvailable = true,
                pageAllowsRefresh = true,
                recentPageScroll = true
            )
        )
        assertFalse(
            shouldBlockMilaPullRefresh(
                childCanScrollUp = false,
                javascriptEnabled = true,
                pageProbeAvailable = true,
                pageAllowsRefresh = true,
                recentPageScroll = false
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
