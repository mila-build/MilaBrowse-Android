package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserBacklogModelTest {
    @Test
    fun toolbarPlacementUsesConciseSplitLabelWithoutChangingStoredMode() {
        assertEquals("Top", normalizeToolbarPosition("Top"))
        assertEquals("Bottom", normalizeToolbarPosition("Bottom"))
        assertEquals("Split floating", normalizeToolbarPosition("Split"))
        assertEquals("Split floating", normalizeToolbarPosition("Split floating"))
        assertEquals("Top", normalizeToolbarPosition("unexpected"))
    }

    @Test
    fun toolbarHomeAndTabsVisibilityPreferencesStayProfileScoped() {
        val profile = BrowserProfile(
            id = "qa",
            name = "QA",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_qa"
        )
        val hidden = profile.withToolbarPreferences(showHome = false, showTabs = false)
        assertEquals(false, hidden.toolbarShowHome)
        assertEquals(false, hidden.toolbarShowTabs)
        assertEquals(null, profile.toolbarShowHome)
        assertEquals(null, profile.toolbarShowTabs)
        val restored = hidden.withToolbarPreferences(showHome = true, showTabs = true)
        assertEquals(true, restored.toolbarShowHome)
        assertEquals(true, restored.toolbarShowTabs)
    }

    @Test
    fun profileReorderKeepsPersonalPinnedAndPersistsNamedOrder() {
        val profiles = listOf(
            BrowserProfile("personal", "Personal", 1, "personal", isDefault = true),
            BrowserProfile("work", "Work", 2, "work"),
            BrowserProfile("study", "Study", 3, "study")
        )

        val moved = reorderProfiles(profiles, draggedId = "study", targetId = "work")

        assertEquals(listOf("personal", "study", "work"), moved.map { it.id })
        assertEquals(moved, reorderProfiles(moved, "missing", "work"))
    }

    @Test
    fun defaultProfileCannotBeDraggedBelowOtherProfiles() {
        val profiles = listOf(
            BrowserProfile("personal", "Personal", 1, "personal", isDefault = true),
            BrowserProfile("work", "Work", 2, "work")
        )

        assertEquals(profiles, reorderProfiles(profiles, "personal", "work"))
        assertEquals(
            listOf("personal", "work"),
            reorderProfiles(profiles, "work", "personal").map { it.id }
        )
    }

    @Test
    fun tabReorderStaysInsideOwningProfile() {
        val tabs = listOf(
            BrowserTab("a1", "a", "a"),
            BrowserTab("b1", "b", "b"),
            BrowserTab("a2", "a", "a"),
            BrowserTab("b2", "b", "b")
        )

        val moved = reorderTabsWithinProfile(tabs, "a", "a1", "a2")

        assertEquals(listOf("b1", "a2", "a1", "b2"), moved.map { it.id })
        assertEquals(tabs, reorderTabsWithinProfile(tabs, "a", "b1", "a2"))
    }

    @Test
    fun scriptImportAcceptsSupportedTextExtensionsButNotBinaryArchives() {
        listOf(
            "custom.js", "module.mjs", "legacy.cjs", "script.user.js",
            "script.javascript", "script.txt", "module.ts", "module.tsx",
            "page.html", "theme.css", "data.json", "guide.md", "config.yaml",
            "config.toml", "source.kt"
        ).forEach { assertTrue(isSupportedUserScriptFileName(it)) }
        assertTrue(isTextMimeType("text/plain"))
        assertTrue(isTextMimeType("application/json"))
        assertTrue(isTextMimeType("application/vnd.example+json"))
        assertFalse(isTextMimeType("application/pdf"))
        assertFalse(isSupportedUserScriptFileName("script.zip"))
        assertFalse(isSupportedUserScriptFileName("photo.png"))
    }

    @Test
    fun userscriptHeaderIsPreservedAndMetadataIsReadWithoutASetupWizard() {
        val source = """
            // ==UserScript==
            // @name        Reader helper
            // @match       https://example.com/*
            // @grant       none
            // ==/UserScript==
            document.documentElement.dataset.mila = "ready";
        """.trimIndent()

        val parsed = parseUserScriptImportMetadata(source, "reader.txt")

        assertEquals("Reader helper", parsed.name)
        assertEquals("https://example.com/*", parsed.matchPattern)
        assertTrue(parsed.header.contains("@grant       none"))
        assertTrue(parsed.header.endsWith("// ==/UserScript=="))
    }

    @Test
    fun scriptWithoutHeaderGetsSafeDisabledImportDefaults() {
        val parsed = parseUserScriptImportMetadata("console.log('hello')", "hello.js")
        assertEquals("hello", parsed.name)
        assertEquals(null, parsed.matchPattern)
        assertEquals("", parsed.header)
    }

    @Test
    fun downloadEngineRequestsUpToSixteenParallelByteRangeParts() {
        assertEquals(1, milaDownloadParallelPartCount(0L))
        assertEquals(1, milaDownloadParallelPartCount(1L))
        assertEquals(1, milaDownloadParallelPartCount(64L * 1024L))
        assertEquals(2, milaDownloadParallelPartCount(64L * 1024L + 1L))
        assertEquals(8, milaDownloadParallelPartCount(512L * 1024L))
        assertEquals(16, milaDownloadParallelPartCount(1024L * 1024L))
        assertEquals(16, milaDownloadParallelPartCount(2L * 1024L * 1024L * 1024L))
        assertEquals(16, MILA_DOWNLOAD_MAX_PARALLEL_PARTS)
    }

    @Test
    fun backPrefersPopupOpenerThenMostRecentlyVisitedTab() {
        val tabs = listOf(
            BrowserTab("older", "personal", "personal"),
            BrowserTab("opener", "personal", "personal"),
            BrowserTab("current", "personal", "personal")
        )
        assertEquals("opener", resolveBackTabId(
            tabs, "current", "personal", false, "opener", listOf("older", "opener")
        ))
        assertEquals("opener", resolveBackTabId(
            tabs, "current", "personal", false, null, listOf("older", "opener")
        ))
    }

    @Test
    fun selectingAnOlderTabMovesItToTheTopInsteadOfLeavingItAsItsOwnBackTarget() {
        val tabs = listOf(
            BrowserTab("a", "personal", "personal"),
            BrowserTab("b", "personal", "personal"),
            BrowserTab("c", "personal", "personal")
        )
        // Selecting an older tab moves the outgoing tab to the top of visit history
        // and removes the newly selected tab from its former stack position.
        assertEquals(
            listOf("older", "a"),
            updateTabVisitHistoryForSelection(
                history = listOf("older", "a", "b"),
                currentTabId = "a",
                selectedTabId = "b"
            )
        )
        assertEquals(
            listOf("c", "a"),
            updateTabVisitHistoryForSelection(
                history = listOf("c", "a", "b"),
                currentTabId = "a",
                selectedTabId = "b"
            )
        )
        assertEquals(
            listOf("a"),
            updateTabVisitHistoryForSelection(
                history = listOf("a", "b"),
                currentTabId = "a",
                selectedTabId = "b"
            )
        )
    }

    @Test
    fun backSkipsClosedTabsAndNeverCrossesProfileOrPrivateBoundaries() {
        val tabs = listOf(
            BrowserTab("older", "personal", "personal"),
            BrowserTab("recent", "personal", "personal"),
            BrowserTab("work", "work", "work"),
            BrowserTab("private", "private", "private", isPrivate = true),
            BrowserTab("current", "personal", "personal")
        )
        assertEquals("recent", resolveBackTabId(
            tabs, "current", "personal", false, null,
            listOf("older", "missing", "work", "private", "recent")
        ))
        assertEquals("older", resolveBackTabId(
            tabs, "recent", "personal", false, null, listOf("older", "work", "private")
        ))
        assertNull(resolveBackTabId(
            tabs, "current", "personal", false, null, listOf("work", "private")
        ))
    }

    @Test
    fun explicitPopupIntentRemainsIndependentOfNormalSameTabLinks() {
        assertTrue(shouldOpenWindowInNewTab(popupsEnabled = false, isUserGesture = true))
        assertFalse(shouldOpenWindowInNewTab(popupsEnabled = false, isUserGesture = false))
        assertTrue(shouldOpenWindowInNewTab(popupsEnabled = true, isUserGesture = false))
    }

    @Test
    fun contextMenuReportsOnlyAvailableActionGroups() {
        val link = MilaPageContextMenu("tab", linkUrl = "https://example.com")
        val linkedImage = MilaPageContextMenu(
            "tab", linkUrl = "https://example.com/page",
            imageUrl = "https://example.com/image.png"
        )
        val video = MilaPageContextMenu("tab", videoUrl = "https://example.com/video.mp4")

        assertTrue(link.hasLink)
        assertFalse(link.hasImage)
        assertFalse(link.hasVideo)
        assertTrue(linkedImage.hasLink)
        assertTrue(linkedImage.hasImage)
        assertTrue(video.hasVideo)
    }

    @Test
    fun downloadProgressIsBoundedAndUnknownWhenLengthIsUnavailable() {
        assertEquals(50, downloadProgressPercent(50, 100))
        assertEquals(100, downloadProgressPercent(150, 100))
        assertEquals(0, downloadProgressPercent(-10, 100))
        assertEquals(null, downloadProgressPercent(20, -1))
        assertEquals(null, downloadProgressPercent(20, 0))
    }

    @Test
    fun downloadFileNamePrefersRfc5987AndFallsBackSafely() {
        assertEquals(
            "quarterly report.pdf",
            downloadFileNameFromDisposition("attachment; filename*=UTF-8''quarterly%20report.pdf", "file.bin")
        )
        assertEquals(
            "picture.png",
            downloadFileNameFromDisposition("attachment; filename=\"picture.png\"", "file.bin")
        )
        assertEquals("file.bin", downloadFileNameFromDisposition(null, "file.bin"))
    }

    @Test
    fun fileChooserReturnsSelectedMultipleUrisAndNeverLeavesCancelledOwnerCallbacksAlive() {
        assertEquals(
            listOf("content://picker/one", "content://picker/two"),
            resolveFileChooserUris(
                ownerTabAlive = true,
                successful = true,
                selectedUris = listOf("content://picker/one", "content://picker/two"),
                cameraUri = "content://camera/output"
            )
        )
        assertEquals(
            listOf("content://camera/output"),
            resolveFileChooserUris<String>(
                ownerTabAlive = true,
                successful = true,
                selectedUris = emptyList(),
                cameraUri = "content://camera/output"
            )
        )
        assertNull(
            resolveFileChooserUris<String>(
                ownerTabAlive = true,
                successful = false,
                selectedUris = listOf("content://picker/one"),
                cameraUri = null
            )
        )
        assertNull(
            resolveFileChooserUris<String>(
                ownerTabAlive = false,
                successful = true,
                selectedUris = listOf("content://picker/one"),
                cameraUri = null
            )
        )
        assertNull(
            resolveFileChooserUris<String>(
                ownerTabAlive = true,
                successful = true,
                selectedUris = emptyList(),
                cameraUri = null
            )
        )
    }

    @Test
    fun downloadAndBulkCloseHelpersRespectProfileAndPrivateBoundaries() {
        val downloads = listOf(
            MilaDownload(1L, "Personal file", "https://example.com/p", "Complete", profileId = "personal"),
            MilaDownload(2L, "Work file", "https://example.com/w", "Complete", profileId = "work")
        )
        assertEquals(listOf(1L), downloadsForProfile(downloads, "personal").map { it.id })
        assertEquals(listOf(2L), downloadsForProfile(downloads, "work").map { it.id })

        val tabs = listOf(
            BrowserTab("p1", "personal", "personal"),
            BrowserTab("p2", "personal", "personal"),
            BrowserTab("w1", "work", "work"),
            BrowserTab("private", "private", "private", isPrivate = true)
        )
        assertEquals(
            listOf("p2"),
            tabIdsToCloseForBulkAction(tabs, "personal", privateMode = false, keepIds = setOf("p1"))
        )
        assertEquals(
            listOf("private"),
            tabIdsToCloseForBulkAction(tabs, "private", privateMode = true)
        )
    }

    @Test
    fun desktopSiteModeIsOwnedByEachTab() {
        val desktop = BrowserTab("desktop", "p", "p", desktopSite = true)
        val mobile = BrowserTab("mobile", "p", "p")
        assertTrue(desktop.desktopSite)
        assertFalse(mobile.desktopSite)
        assertFalse(desktop.copy(desktopSite = false).desktopSite)
    }

    @Test
    fun desktopSiteUserAgentRemovesMobileIdentityAndRetainsChromeVersion() {
        val desktop = desktopSiteUserAgent(
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Mobile Safari/537.36"
        )
        assertTrue(desktop.contains("X11; Linux x86_64"))
        assertTrue(desktop.contains("Chrome/142.0.0.0"))
        assertFalse(desktop.contains("Android"))
        assertFalse(desktop.contains("Mobile"))
    }

    @Test
    fun contentRangeMustBeginAtRequestedOffset() {
        assertEquals(4096L, contentRangeStart("bytes 4096-8191/16384", 4096L))
        assertEquals(0L, contentRangeStart("bytes 0-1023/1024", 0L))
        assertEquals(null, contentRangeStart("bytes */1024", 4096L))
        assertEquals(null, contentRangeStart("bytes 2048-4095/16384", 4096L))
        assertEquals(null, contentRangeStart(null))
    }

    @Test
    fun bookmarkHtmlExportAndImportPreserveFolderAndRejectNonWebUrls() {
        val input = listOf(
            MilaBookmark("1", "personal", "Example & News", "https://example.com/?a=1&b=2", "Reading")
        )
        val html = exportBookmarkHtml(input)
        val imported = parseBookmarkHtml(
            html + """<a href="javascript:alert(1)">unsafe</a><a href="file:///secret">local</a>""",
            "work"
        )
        assertEquals(1, imported.size)
        assertEquals("work", imported.single().profileId)
        assertEquals("Reading", imported.single().folder)
        assertEquals("Example & News", imported.single().title)
        assertEquals("https://example.com/?a=1&b=2", imported.single().url)
    }

    @Test
    fun standardNetscapeBookmarkImportPreservesNestedFoldersAndSelectedProfile() {
        val html = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
              <dt><h3>Work &amp; Admin</h3>
              <DL><p>
                <DT><A HREF="https://example.com/work">Work Home</A>
                <DT><H3>Reports</H3>
                <DL><p>
                  <DT><A HREF="https://example.com/report">Monthly Report</a>
                </DL><p>
              </DL><p>
            </DL><p>
        """.trimIndent()

        val imported = parseBookmarkHtml(html, "work")

        assertEquals(2, imported.size)
        assertEquals(listOf("work", "work"), imported.map { it.profileId })
        assertEquals("Work & Admin", imported.first().folder)
        assertEquals("Work & Admin / Reports", imported.last().folder)
        assertEquals("Monthly Report", imported.last().title)
    }

    @Test
    fun bookmarkImportDeduplicationSkipsExistingAndRepeatedUrlsWithoutChangingSourceOrder() {
        val existing = listOf(
            MilaBookmark("existing", "work", "Already saved", "https://example.com/existing")
        )
        val imported = listOf(
            MilaBookmark("1", "work", "First", "https://example.com/first"),
            MilaBookmark("2", "work", "Existing duplicate", "https://example.com/existing"),
            MilaBookmark("3", "work", "Repeated first", "https://example.com/first"),
            MilaBookmark("4", "work", "Second", "https://example.com/second")
        )

        val unique = uniqueBookmarksForImport(imported, existing)

        assertEquals(listOf("1", "4"), unique.map { it.id })
    }

    @Test
    fun pinnedTabsSortFirstWithoutReorderingOtherProfiles() {
        val tabs = listOf(
            BrowserTab("a1", "a", "a"),
            BrowserTab("b1", "b", "b"),
            BrowserTab("a2", "a", "a", isPinned = true),
            BrowserTab("a3", "a", "a", isPinned = true)
        )
        assertEquals(
            listOf("b1", "a2", "a3", "a1"),
            orderPinnedTabsFirst(tabs, "a").map { it.id }
        )
    }

    @Test
    fun tabSearchAndGroupFilterAreCombinedAndCaseInsensitive() {
        val tabs = listOf(
            BrowserTab("a", "p", "p", title = "News Home", url = "https://news.example", groupName = "Read"),
            BrowserTab("b", "p", "p", title = "Mail", url = "https://mail.example", groupName = "Work"),
            BrowserTab("c", "p", "p", title = "News Archive", url = "https://archive.example", groupName = "Work")
        )
        assertEquals(listOf("a", "c"), filterBrowserTabs(tabs, "news").map { it.id })
        assertEquals(listOf("c"), filterBrowserTabs(tabs, "news", "Work").map { it.id })
        assertEquals("Reading list", normalizeTabGroupName("  Reading   list "))
        assertEquals(null, normalizeTabGroupName("  "))
    }

    @Test
    fun localOmniboxSuggestionRankingIsLocalAndDeduplicated() {
        val bookmarks = listOf(
            MilaBookmark("b1", "p", "Example home", "https://example.com", "General"),
            MilaBookmark("b2", "p", "Example docs", "https://docs.example.com", "General")
        )
        val tabs = listOf(
            BrowserTab("t1", "p", "p", title = "Example home", url = "https://example.com"),
            BrowserTab("t2", "p", "p", title = "Example support", url = "https://support.example.com")
        )
        val results = localOmniboxSuggestions("example", emptyList(), bookmarks, tabs)
        assertEquals(3, results.size)
        assertEquals("Example home", results.first().title)
        assertTrue(results.any { it.source == "Bookmark" })
        assertTrue(results.any { it.source == "Open tab" })
        assertEquals(results.size, results.map { it.url }.distinct().size)
        assertTrue(localOmniboxSuggestions("x", emptyList(), bookmarks, tabs).isEmpty())
    }

    @Test
    fun offlinePageMetadataContainsOnlyProfileOwnedLocalFilePath() {
        val page = MilaOfflinePage(
            id = "offline-1",
            profileId = "work",
            title = "Offline guide",
            url = "https://example.com/guide",
            contentPath = "/app/files/offline_reading/work/offline-1.txt",
            savedAt = 123L
        )
        assertEquals("work", page.profileId)
        assertTrue(page.contentPath.contains("/offline_reading/work/"))
        assertEquals("https://example.com/guide", page.url)
    }

    @Test
    fun userStoppedUidtDownloadJobIsNotAutomaticallyRescheduled() {
        // Android JobParameters.STOP_REASON_USER = 13.
        // Network/constraint and system stops remain eligible for retry.
        assertFalse(shouldRescheduleUserInitiatedDownloadJob(13, 13))
        assertTrue(shouldRescheduleUserInitiatedDownloadJob(5, 13))
        assertTrue(shouldRescheduleUserInitiatedDownloadJob(8, 13))
    }

    @Test
    fun pullToRefreshRequiresDownwardReleaseAtTopAndCanBeCancelled() {
        assertNull(pullToRefreshDragProgress(35f, 0f, 68f, isAtTop = false))
        assertNull(pullToRefreshDragProgress(35f, 60f, 68f, isAtTop = true))
        assertEquals(0f, pullToRefreshDragProgress(-4f, 0f, 68f, isAtTop = true)!!, 0.001f)
        assertEquals(0.5f, pullToRefreshDragProgress(34f, 0f, 68f, isAtTop = true)!!, 0.001f)
        assertEquals(1f, pullToRefreshDragProgress(96f, 0f, 68f, isAtTop = true)!!, 0.001f)
        // Pulling back up cancels the pending refresh. Cancellation is sticky
        // for the remainder of this touch sequence; a new gesture is required.
        assertEquals(27f / 68f, pullToRefreshDragProgress(27f, 0f, 68f, isAtTop = true)!!, 0.001f)
        assertEquals(0f, pullToRefreshDragProgress(-12f, 0f, 68f, isAtTop = true)!!, 0.001f)
        assertEquals(0.75f, pullToRefreshDragProgress(51f, 0f, 68f, isAtTop = true)!!, 0.001f)
        assertFalse(
            shouldCancelPullToRefreshAfterReverse(
                wasArmed = false,
                maximumDragPx = 51f,
                currentDragPx = 51f,
                reverseSlopPx = 8f
            )
        )
        assertFalse(
            shouldCancelPullToRefreshAfterReverse(
                wasArmed = true,
                maximumDragPx = 96f,
                currentDragPx = 96f,
                reverseSlopPx = 8f
            )
        )
        // Tiny finger jitter must not cancel an armed refresh.
        assertFalse(
            shouldCancelPullToRefreshAfterReverse(
                wasArmed = true,
                maximumDragPx = 96f,
                currentDragPx = 95f,
                reverseSlopPx = 8f
            )
        )
        // Falling below the threshold is allowed; another downward pull can
        // re-arm before ACTION_UP. A full reverse-slop movement cancels.
        assertFalse(
            shouldCancelPullToRefreshAfterReverse(
                wasArmed = true,
                maximumDragPx = 96f,
                currentDragPx = 90f,
                reverseSlopPx = 8f
            )
        )
        // A deliberate upward reversal cancels even while the drag remains above threshold.
        assertTrue(
            shouldCancelPullToRefreshAfterReverse(
                wasArmed = true,
                maximumDragPx = 96f,
                currentDragPx = 92f,
                reverseSlopPx = 4f
            )
        )
        assertTrue(
            shouldCancelPullToRefreshAfterReverse(
                wasArmed = true,
                maximumDragPx = 96f,
                currentDragPx = 88f,
                reverseSlopPx = 8f
            )
        )
        assertTrue(
            shouldCancelPullToRefreshAfterReverse(
                wasArmed = true,
                maximumDragPx = 96f,
                currentDragPx = 0f,
                reverseSlopPx = 8f
            )
        )

        // Android can terminate the pointer stream with ACTION_CANCEL after a
        // ready gesture. Keep the cancellation affordance visible in that case.
        assertFalse(shouldExposePullToRefreshCancelledOnCancel(
            isTracking = false, wasArmed = true, wasAlreadyCancelled = true,
            maximumDragPx = 96f, thresholdPx = 68f
        ))
        assertFalse(shouldExposePullToRefreshCancelledOnCancel(
            isTracking = true, wasArmed = false, wasAlreadyCancelled = false,
            maximumDragPx = 24f, thresholdPx = 68f
        ))
        assertTrue(shouldExposePullToRefreshCancelledOnCancel(
            isTracking = true, wasArmed = true, wasAlreadyCancelled = false,
            maximumDragPx = 96f, thresholdPx = 68f
        ))
        assertTrue(shouldExposePullToRefreshCancelledOnCancel(
            isTracking = true, wasArmed = false, wasAlreadyCancelled = true,
            maximumDragPx = 96f, thresholdPx = 68f
        ))
        assertTrue(shouldExposePullToRefreshCancelledOnCancel(
            isTracking = true, wasArmed = false, wasAlreadyCancelled = false,
            maximumDragPx = 80f, thresholdPx = 68f
        ))

        assertFalse(shouldCommitPullToRefresh(1f, enabled = false, isAtTop = true,
            isAlreadyRefreshing = false, elapsedSinceLastRefreshMs = 2_000L))
        assertFalse(shouldCommitPullToRefresh(1f, enabled = true, isAtTop = false,
            isAlreadyRefreshing = false, elapsedSinceLastRefreshMs = 2_000L))
        assertFalse(shouldCommitPullToRefresh(0.6f, enabled = true, isAtTop = true,
            isAlreadyRefreshing = false, elapsedSinceLastRefreshMs = 2_000L))
        assertFalse(shouldCommitPullToRefresh(1f, enabled = true, isAtTop = true,
            isAlreadyRefreshing = true, elapsedSinceLastRefreshMs = 2_000L))
        assertFalse(shouldCommitPullToRefresh(1f, enabled = true, isAtTop = true,
            isAlreadyRefreshing = false, elapsedSinceLastRefreshMs = 1_000L))
        assertTrue(shouldCommitPullToRefresh(1f, enabled = true, isAtTop = true,
            isAlreadyRefreshing = false, elapsedSinceLastRefreshMs = 1_100L))
    }

    @Test
    fun customPageContextMenuDoesNotStealNativeTextSelection() {
        assertFalse(shouldUseCustomWebContextMenu(0)) // unknown/text
        assertFalse(shouldUseCustomWebContextMenu(9)) // editable field
        assertFalse(shouldUseCustomWebContextMenu(4)) // email address: retain native handling
        assertFalse(shouldUseCustomWebContextMenu(2)) // phone number: retain native handling
        assertFalse(shouldUseCustomWebContextMenu(3)) // map address: retain native handling
        assertTrue(shouldUseCustomWebContextMenu(5)) // image
        assertTrue(shouldUseCustomWebContextMenu(7)) // link
        assertTrue(shouldUseCustomWebContextMenu(8)) // linked image
    }

    @Test
    fun dataSaverOnlyBlocksNetworkImagesWhenImageLoadingIsEnabled() {
        assertFalse(shouldBlockNetworkImages(imagesEnabled = false, dataSaverEnabled = false))
        assertFalse(shouldBlockNetworkImages(imagesEnabled = false, dataSaverEnabled = true))
        assertFalse(shouldBlockNetworkImages(imagesEnabled = true, dataSaverEnabled = false))
        assertTrue(shouldBlockNetworkImages(imagesEnabled = true, dataSaverEnabled = true))
    }

    @Test
    fun tabGridUsesCompactRowsWithReadablePageThumbnails() {
        assertEquals(108, tabGridCardHeightDp("Compact"))
        assertEquals(120, tabGridCardHeightDp("Comfortable"))
        assertEquals(132, tabGridCardHeightDp("Spacious"))
        assertEquals(100, tabGridPreviewHeightDp("Compact"))
        assertEquals(112, tabGridPreviewHeightDp("Comfortable"))
        assertEquals(124, tabGridPreviewHeightDp("Spacious"))
        assertEquals(188, tabGridCompactCardHeightDp("Compact"))
        assertEquals(196, tabGridCompactCardHeightDp("Comfortable"))
        assertEquals(204, tabGridCompactCardHeightDp("Spacious"))
    }

    @Test
    fun profileIconCatalogContainsTwentyFiveDistinctChoicesIncludingGroups() {
        assertEquals(25, profileIconKeys.size)
        assertEquals(25, profileIconKeys.distinct().size)
        assertEquals(
            setOf("person", "work", "school", "shopping", "travel", "media", "code", "secure",
                "games", "reading", "fitness", "food", "pets", "photos", "business", "science",
                "world", "favorite", "car", "home", "folder", "bookmark", "tabs", "web", "download"),
            profileIconKeys.toSet()
        )
    }

    @Test
    fun backInOneProfilePreservesOtherProfilesVisitOrder() {
        val history = listOf("work-old", "personal-old", "study-old", "personal-new", "work-new")
        val eligiblePersonalTabs = setOf("personal-old", "personal-new")

        val (previous, remaining) = popMostRecentEligibleTabVisit(history, eligiblePersonalTabs)

        assertEquals("personal-new", previous)
        assertEquals(
            listOf("work-old", "personal-old", "study-old", "work-new"),
            remaining
        )
        val (olderPersonal, remainingAgain) =
            popMostRecentEligibleTabVisit(remaining, eligiblePersonalTabs)
        assertEquals("personal-old", olderPersonal)
        assertEquals(listOf("work-old", "study-old", "work-new"), remainingAgain)
    }

    @Test
    fun backWithNoEligibleTabLeavesEveryOtherProfilesVisitOrderUntouched() {
        val history = listOf("work-old", "study-old")
        val (previous, remaining) = popMostRecentEligibleTabVisit(history, setOf("personal-tab"))
        assertNull(previous)
        assertEquals(history, remaining)
    }

    @Test
    fun downloadDisplayNameKeepsOriginalFileName() {
        assertEquals(
            "mila-download-test.txt",
            downloadDisplayName(
                "12ab34cd-56ef-78ab-90cd-ef1234567890__mila-download-test.txt",
                "mila-download-test.txt"
            )
        )
        assertEquals(
            "report-final-v2.zip",
            downloadDisplayName("random-unique__report-final-v2.zip")
        )
        assertEquals(
            "fallback-name.bin",
            downloadDisplayName("fallback-name.bin", "")
        )
    }

    @Test
    fun profileStoresItsDefaultGroupIconIndependentlyFromTheProfileGlyphAndColor() {
        val profile = BrowserProfile(
            id = "work",
            name = "Work",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_work"
        )
        assertEquals("folder", profile.groupIconKey)
        val updated = profile.copy(groupIconKey = "science")
        assertEquals("science", updated.groupIconKey)
        assertEquals("person", updated.iconKey)
        assertEquals(profile.accent, updated.accent)
    }

    @Test
    fun omniboxPageLoadingStyleOptionsDefaultToPillGradientAndRejectUnknownValues() {
        assertEquals("Pill gradient", DEFAULT_PAGE_LOADING_STYLE)
        assertEquals(listOf("Pill gradient", "Mila accent", "Minimal"), pageLoadingStyleOptions)
        assertEquals("Pill gradient", normalizePageLoadingStyle(null))
        assertEquals("Pill gradient", normalizePageLoadingStyle("Google shapes"))
        assertEquals("Mila accent", normalizePageLoadingStyle("Mila accent"))
        assertEquals("Minimal", normalizePageLoadingStyle("Minimal"))
        assertEquals("Pill gradient", normalizePageLoadingStyle("unknown"))
        assertTrue(DEFAULT_TAB_GROUP_OMNIBOX_ENABLED)
    }

    @Test
    fun customPageLongPressOnlyOpensForLinksImagesAndVideos() {
        assertTrue(shouldUseCustomWebContextMenuForTarget(0, hasLink = true, hasImage = false, hasVideo = false))
        assertTrue(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = true, hasVideo = false))
        assertTrue(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = false, hasVideo = true))
        assertTrue(shouldUseCustomWebContextMenuForTarget(7, hasLink = false, hasImage = false, hasVideo = false))
        assertTrue(shouldUseCustomWebContextMenuForTarget(5, hasLink = false, hasImage = false, hasVideo = false))
        assertTrue(shouldUseCustomWebContextMenuForTarget(8, hasLink = false, hasImage = false, hasVideo = false))

        assertFalse(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = false, hasVideo = false))
        assertFalse(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = false, hasVideo = false, isEditableTarget = true))
        assertFalse(shouldUseCustomWebContextMenuForTarget(0, hasLink = true, hasImage = false, hasVideo = false, isEditableTarget = true))
        assertFalse(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = true, hasVideo = false, isEditableTarget = true))
        assertFalse(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = false, hasVideo = true, isEditableTarget = true))
        assertFalse(shouldUseCustomWebContextMenuForTarget(9, hasLink = false, hasImage = false, hasVideo = false))
    }

    @Test
    fun addressEditorDismissesOnTapButNotOnViewportSwipe() {
        assertTrue(shouldDismissAddressEditorOnGesture(maximumMovePx = 0f, touchSlopPx = 12f))
        assertTrue(shouldDismissAddressEditorOnGesture(maximumMovePx = 11.5f, touchSlopPx = 12f))
        assertTrue(shouldDismissAddressEditorOnGesture(maximumMovePx = 12f, touchSlopPx = 12f))
        assertFalse(shouldDismissAddressEditorOnGesture(maximumMovePx = 12.1f, touchSlopPx = 12f))
        assertFalse(shouldDismissAddressEditorOnGesture(maximumMovePx = Float.NaN, touchSlopPx = 12f))
        assertFalse(shouldDismissAddressEditorOnGesture(maximumMovePx = 2f, touchSlopPx = Float.NaN))
    }

}
