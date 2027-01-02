package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSettingsTest {
    @Test
    fun settingsCategoryAccordionExpandsAnotherCategoryAndCollapsesWhenSelectedAgain() {
        assertEquals("Privacy & security", toggleSettingsCategory(null, "Privacy & security"))
        assertEquals("Browsing & websites", toggleSettingsCategory("Privacy & security", "Browsing & websites"))
        assertEquals(null, toggleSettingsCategory("Browsing & websites", "Browsing & websites"))
    }

    @Test
    fun addressEditingHidesNavigationChromeWithoutChangingNormalToolbarVisibility() {
        assertTrue(shouldShowAddressToolbarNavigationActions(showNavigationActions = true, editingAddress = false))
        assertFalse(shouldShowAddressToolbarNavigationActions(showNavigationActions = true, editingAddress = true))
        assertFalse(shouldShowAddressToolbarNavigationActions(showNavigationActions = false, editingAddress = false))
    }

    @Test
    fun actionLabelsDefaultToIconsOnlyAndSmallLabelsAreAnExplicitChoice() {
        assertEquals("Icons only", DEFAULT_ACTION_LABEL_MODE)
        assertEquals("Icons only", normalizeActionLabelMode(null))
        assertEquals("Icons only", normalizeActionLabelMode("unexpected"))
        assertEquals("Icons only", normalizeActionLabelMode("Icons only"))
        assertEquals("Small labels", normalizeActionLabelMode("Small labels"))
    }

    @Test
    fun exitingToolsReturnsToTheOriginOnlyWhenOpenedFromProfiles() {
        assertEquals(MilaSheet.PROFILES, toolsExitDestination(MilaSheet.PROFILE_TOOLS))
        assertEquals(MilaSheet.NONE, toolsExitDestination(MilaSheet.BROWSER_MENU))
        assertEquals(MilaSheet.NONE, toolsExitDestination(MilaSheet.PROFILES))
    }

    @Test
    fun tabPreviewCanvasPreservesTheActualViewportAspectRatio() {
        assertEquals(360 to 699, tabPreviewBitmapDimensions(412, 800))
        assertEquals(360 to 160, tabPreviewBitmapDimensions(1080, 480))
        assertEquals(360 to 360, tabPreviewBitmapDimensions(360, 360))
    }

    @Test
    fun tabPreviewCanvasNeverCreatesAnEmptyDimension() {
        assertEquals(360 to 1, tabPreviewBitmapDimensions(400, 1))
        assertEquals(1 to 1, tabPreviewBitmapDimensions(0, 0, targetWidth = 0))
    }

    @Test
    fun tabGridPreviewAndNewTabCardsShareStableDpDimensions() {
        assertEquals(108, tabGridCardHeightDp("Compact"))
        assertEquals(120, tabGridCardHeightDp("Comfortable"))
        assertEquals(132, tabGridCardHeightDp("Spacious"))
        assertEquals(100, tabGridPreviewHeightDp("Compact"))
        assertEquals(112, tabGridPreviewHeightDp("Comfortable"))
        assertEquals(124, tabGridPreviewHeightDp("Spacious"))

        listOf("Compact", "Comfortable", "Spacious", "unknown").forEach { size ->
            assertEquals(
                tabGridCardHeightDp(size),
                tabGridPreviewHeightDp(size) + 8
            )
        }
    }

    @Test
    fun pageTextSizeIsClampedToSupportedBounds() {
        assertEquals(80, normalizePageTextSize(10))
        assertEquals(80, normalizePageTextSize(80))
        assertEquals(100, normalizePageTextSize(100))
        assertEquals(150, normalizePageTextSize(150))
        assertEquals(150, normalizePageTextSize(240))
    }

    @Test
    fun popupWindowsFollowTheUserSettingEvenForScriptCreatedWindows() {
        assertEquals(true, shouldAllowPopupWindows(true))
        assertEquals(false, shouldAllowPopupWindows(false))
    }

    @Test
    fun clickedTargetBlankLinksOpenEvenWhenAutomaticPopupsAreDisabled() {
        assertTrue(shouldOpenWindowInNewTab(popupsEnabled = false, isUserGesture = true))
    }

    @Test
    fun scriptCreatedWindowsStillRespectTheAutomaticPopupSetting() {
        assertTrue(shouldOpenWindowInNewTab(popupsEnabled = true, isUserGesture = false))
        assertFalse(shouldOpenWindowInNewTab(popupsEnabled = false, isUserGesture = false))
    }

    @Test
    fun pendingChooserAndPermissionCallbacksBelongOnlyToTheirOriginatingTab() {
        assertTrue(isCallbackOwnedByTab("tab-a", "tab-a"))
        assertFalse(isCallbackOwnedByTab("tab-a", "tab-b"))
        assertFalse(isCallbackOwnedByTab(null, "tab-a"))
    }

    @Test
    fun lateRuntimePermissionResultsCannotResolveAReplacedRequest() {
        assertTrue(isCurrentPermissionRequestResult(7420, 7420))
        assertFalse(isCurrentPermissionRequestResult(7421, 7420))
        assertFalse(isCurrentPermissionRequestResult(null, 7420))
    }

    @Test
    fun toolbarPreferencesCanUpdateATransientPrivateProfileWithoutMutatingTheOriginal() {
        val privateProfile = BrowserProfile(
            id = "private",
            name = "Private",
            accent = 0xFF7C75D8.toInt(),
            webProfileName = "private"
        )
        val updated = privateProfile.withToolbarPreferences(
            gradientIndex = 999,
            showBack = false,
            showPageIcon = false,
            showReload = false
        )

        assertEquals(milaGradients.lastIndex, updated.toolbarGradientIndex)
        assertEquals(false, updated.toolbarShowBack)
        assertEquals(false, updated.toolbarShowPageIcon)
        assertEquals(false, updated.toolbarShowReload)
        assertEquals(-1, privateProfile.toolbarGradientIndex)
        assertEquals(null, privateProfile.toolbarShowBack)
        assertEquals(null, privateProfile.toolbarShowPageIcon)
        assertEquals(null, privateProfile.toolbarShowReload)
    }

    @Test
    fun freshInstallUsesSystemThemeWhileLegacyUsersKeepTheirSavedPreference() {
        assertEquals("System", initialMilaThemeMode(storedThemeMode = null, legacyDarkMode = null))
        assertEquals("Light", initialMilaThemeMode(storedThemeMode = null, legacyDarkMode = false))
        assertEquals("Dark", initialMilaThemeMode(storedThemeMode = null, legacyDarkMode = true))
        assertEquals("AMOLED", initialMilaThemeMode(storedThemeMode = "AMOLED", legacyDarkMode = false))
        assertEquals("System", initialMilaThemeMode(storedThemeMode = "invalid", legacyDarkMode = null))
    }

    @Test
    fun matchingSettingsCategoriesPrefersExactMultiWordSettingNames() {
        val groups = listOf(
            "Appearance" to listOf(
                "theme mode system light dark amoled oled black",
                "dynamic palette mila palette accent strength",
                "interface density action labels icon size corner style",
                "floating toolbar toolbar placement address label toolbar size visible toolbar actions back button home button tabs button reload button website icon app animations reduce page blur restore appearance browser layout defaults"
            ),
            "Search & home" to listOf(
                "search engine google bing duckduckgo brave provider",
                "address suggestions",
                "quick links saved pages recently visited new tab density"
            ),
            "Browsing & websites" to listOf(
                "javascript pop up windows load images",
                "tabs tab card size tab previews confirm closing tabs swipe to refresh",
                "open links in apps external apps default browser make mila browse browser app http https",
                "webpage text size reader text size reader line spacing reader theme light dark"
            ),
            "Privacy & security" to listOf(
                "safe browsing protection",
                "third party cookies",
                "site permissions profile access",
                "clear browsing data history cookies cache site data downloaded files offline reading list"
            ),
            "Performance" to listOf(
                "data saver data saving image requests",
                "page cache resource reuse",
                "ad blocker easylist easyprivacy trackers do not track dnt tracking preference"
            )
        )

        assertEquals(listOf("Appearance"), matchingSettingsCategories("AMOLED", groups))
        assertEquals(listOf("Appearance"), matchingSettingsCategories("OLED", groups))
        assertEquals(listOf("Browsing & websites"), matchingSettingsCategories("tab previews", groups))
        assertEquals(listOf("Appearance", "Browsing & websites"), matchingSettingsCategories("Dark", groups))
        assertEquals(listOf("Privacy & security"), matchingSettingsCategories("third-party cookies", groups))
        assertEquals(listOf("Search & home"), matchingSettingsCategories("search engine", groups))
        assertEquals(listOf("Search & home"), matchingSettingsCategories("Quick links", groups))
        assertEquals(listOf("Search & home"), matchingSettingsCategories("New Tab density", groups))
        assertEquals(listOf("Performance"), matchingSettingsCategories("Page cache", groups))
        assertEquals(listOf("Appearance"), matchingSettingsCategories("Website icon", groups))
        assertEquals(emptyList<String>(), matchingSettingsCategories("Pill gradient", groups))
        assertEquals(listOf("Appearance"), matchingSettingsCategories("Mila palette & accent", groups))
        assertEquals(listOf("Appearance"), matchingSettingsCategories("Restore appearance & browser layout defaults", groups))
        assertEquals(listOf("Browsing & websites"), matchingSettingsCategories("Reader theme", groups))
        assertEquals(listOf("Browsing & websites"), matchingSettingsCategories("Default browser", groups))
        assertEquals(listOf("Performance"), matchingSettingsCategories("Do Not Track", groups))
        assertEquals(listOf("Privacy & security"), matchingSettingsCategories("Downloaded files", groups))
        assertEquals(listOf("Privacy & security"), matchingSettingsCategories("Offline reading list", groups))
        assertEquals(listOf("Privacy & security", "Performance"), matchingSettingsCategories("cache", groups))
        assertEquals(groups.map { it.first }, matchingSettingsCategories("", groups))
    }

    @Test
    fun themeModeResolvesLightDarkAndSystemWithoutBreakingLegacyValues() {
        assertFalse(resolveMilaDarkMode("Light", systemIsDark = false))
        assertFalse(resolveMilaDarkMode("Light", systemIsDark = true))
        assertTrue(resolveMilaDarkMode("Dark", systemIsDark = false))
        assertTrue(resolveMilaDarkMode("Dark", systemIsDark = true))
        assertTrue(resolveMilaDarkMode("AMOLED", systemIsDark = false))
        assertTrue(resolveMilaDarkMode("AMOLED", systemIsDark = true))
        assertFalse(resolveMilaDarkMode("System", systemIsDark = false))
        assertTrue(resolveMilaDarkMode("System", systemIsDark = true))
        assertFalse(resolveMilaDarkMode("unknown", systemIsDark = false))
        assertTrue(resolveMilaDarkMode("unknown", systemIsDark = true))
    }

    @Test
    fun amoledThemeResolvesToDarkModeAndPureBlackSurfaces() {
        assertEquals(listOf("System", "Light", "Dark", "AMOLED"), milaThemeModeOptions)
        assertEquals("AMOLED", normalizeMilaThemeMode("AMOLED"))
        assertEquals("Dark", normalizeMilaThemeMode("invalid", fallback = "Dark"))
        assertEquals("Light", normalizeMilaThemeMode("invalid"))

        assertTrue(resolveMilaDarkMode("AMOLED", systemIsDark = false))
        assertTrue(resolveMilaDarkMode("AMOLED", systemIsDark = true))
        assertFalse(resolveMilaDarkMode("Light", systemIsDark = true))
        assertTrue(resolveMilaDarkMode("Dark", systemIsDark = false))

        assertEquals(0xFF000000.toInt(), resolveMilaSurfaceColor("AMOLED", systemIsDark = false))
        assertEquals(0xFF111512.toInt(), resolveMilaSurfaceColor("Dark", systemIsDark = false))
        assertEquals(0xFFF8FAF8.toInt(), resolveMilaSurfaceColor("Light", systemIsDark = true))
        assertEquals(0xFF111512.toInt(), resolveMilaSurfaceColor("System", systemIsDark = true))
        assertEquals(0xFFF8FAF8.toInt(), resolveMilaSurfaceColor("System", systemIsDark = false))
    }

    @Test
    fun settingsSearchFindsSettingLabelsInsideTheCorrectCategory() {
        assertTrue(settingsCategoryMatches("AMOLED", "Appearance", listOf("theme", "amoled", "palette")))
        assertTrue(settingsCategoryMatches("page cache", "Performance", listOf("data saver", "page cache", "trackers")))
        assertTrue(settingsCategoryMatches("third-party cookies", "Privacy & security", listOf("third party cookies", "site permissions")))
        assertTrue(settingsCategoryMatches("tab previews", "Browsing & websites", listOf("tabs", "previews", "swipe to refresh")))
        assertTrue(settingsCategoryMatches("search engine", "Search & home", listOf("search engine provider", "suggestions")))
        assertFalse(settingsCategoryMatches("AMOLED", "Performance", listOf("cache", "data saver")))
        assertTrue(settingsCategoryMatches("", "About", emptyList()))
    }

    @Test
    fun globalIconSizeAndCornerChoicesMapToStableScaleFactors() {
        assertEquals(0.88f, milaIconScaleForMode("Small"), 0.001f)
        assertEquals(1f, milaIconScaleForMode("Standard"), 0.001f)
        assertEquals(1.12f, milaIconScaleForMode("Large"), 0.001f)
        assertEquals(1.25f, milaCornerScaleForStyle("Soft"), 0.001f)
        assertEquals(1f, milaCornerScaleForStyle("Rounded"), 0.001f)
        assertEquals(0f, milaCornerScaleForStyle("Square"), 0.001f)
        assertEquals(0.88f, milaIconScaleForMode("unknown"), 0.001f)
        assertEquals(1f, milaCornerScaleForStyle("unknown"), 0.001f)
    }

    @Test
    fun expandedToolbarGradientsKeepExistingIndexesAndUniqueNames() {
        val names = milaGradients.map { it.name }
        assertTrue(names.containsAll(listOf("Soft white", "Ocean", "Sunset", "Midnight", "Glacier", "Black", "Cotton Candy", "Desert", "Peacock", "Graphite")))
        assertEquals(names.size, names.toSet().size)
        assertEquals("Soft white", milaGradients[0].name)
        assertEquals("Ocean", milaGradients[1].name)
        assertEquals("Black", milaGradients[9].name)
        assertEquals(14, milaGradients.size)
    }

    @Test
    fun accentStrengthLevelsAreOrderedAndHaveDistinctSoftening() {
        assertEquals(listOf("Subtle", "Soft", "Medium", "Strong"), accentStrengthOptions)
        assertEquals(0.40f, accentStrengthSoftening("Subtle"), 0f)
        assertEquals(0.25f, accentStrengthSoftening("Soft"), 0f)
        assertEquals(0.12f, accentStrengthSoftening("Medium"), 0f)
        assertEquals(0f, accentStrengthSoftening("Strong"), 0f)
        assertEquals(0f, accentStrengthSoftening("unknown"), 0f)
    }

    @Test
    fun accentStrengthChangesTheRenderedAccentWithoutChangingTheStoredPaletteColor() {
        val baseAccent = 0xFF4285F4.toInt()

        assertEquals(baseAccent, accentColorForStrength(baseAccent, "Strong"))
        assertEquals(0xFF5994F5.toInt(), accentColorForStrength(baseAccent, "Medium"))
        assertEquals(0xFF71A4F7.toInt(), accentColorForStrength(baseAccent, "Soft"))
        assertEquals(0xFF8EB6F8.toInt(), accentColorForStrength(baseAccent, "Subtle"))
        assertEquals(baseAccent, accentColorForStrength(baseAccent, "unknown"))
    }

    @Test
    fun newTabSavedPagesAreProfileScopedNewestFirstAndLimited() {
        val items = listOf(
            MilaBookmark("one", "personal", "One", "https://one.example"),
            MilaBookmark("work", "work", "Work", "https://work.example"),
            MilaBookmark("two", "personal", "Two", "https://two.example"),
            MilaBookmark("three", "personal", "Three", "https://three.example"),
            MilaBookmark("four", "personal", "Four", "https://four.example")
        )

        assertEquals(
            listOf("one", "two", "three"),
            newTabSavedPages(items, "personal").map { it.id }
        )
        assertEquals(listOf("work"), newTabSavedPages(items, "work").map { it.id })
        assertEquals(emptyList<String>(), newTabSavedPages(items, "personal", limit = 0).map { it.id })
    }

    @Test
    fun newTabRecentPagesAreProfileScopedSortedNewestFirstAndLimited() {
        val items = listOf(
            MilaHistoryItem("old", "personal", "Old", "https://old.example", 10L),
            MilaHistoryItem("work", "work", "Work", "https://work.example", 100L),
            MilaHistoryItem("newest", "personal", "Newest", "https://newest.example", 30L),
            MilaHistoryItem("middle", "personal", "Middle", "https://middle.example", 20L),
            MilaHistoryItem("latest", "personal", "Latest", "https://latest.example", 40L)
        )

        assertEquals(
            listOf("latest", "newest", "middle"),
            newTabRecentPages(items, "personal").map { it.id }
        )
        assertEquals(listOf("work"), newTabRecentPages(items, "work").map { it.id })
        assertEquals(emptyList<String>(), newTabRecentPages(items, "personal", limit = 0).map { it.id })
    }

    @Test
    fun adBlockNetworkRulesRespectHostExceptionsTypesAndThirdPartyScope() {
        val rules = AdBlockRuleSet.fromFilterLists(
            listOf(
                """
                [Adblock Plus 2.0]
                ||ads.example.com^
                @@||trusted.ads.example.com^
                ||tracker.example.net^${'$'}xmlhttprequest,third-party
                ||cdn.example.org/banner.js${'$'}script
                ||api.example.net^/v1/ads.js${'$'}xmlhttprequest
                """.trimIndent()
            )
        )

        assertTrue(rules.ruleCount > 30)
        assertTrue(
            rules.shouldBlock(
                "https://ads.example.com/creative.js",
                "https://news.example.org/",
                AdBlockResourceType.SCRIPT
            )
        )
        assertTrue(
            rules.shouldBlock(
                "https://sub.ads.example.com/creative.js",
                "https://news.example.org/",
                AdBlockResourceType.SCRIPT
            )
        )
        assertFalse(
            rules.shouldBlock(
                "https://trusted.ads.example.com/creative.js",
                "https://news.example.org/",
                AdBlockResourceType.SCRIPT
            )
        )
        assertTrue(
            rules.shouldBlock(
                "https://tracker.example.net/collect",
                "https://news.example.org/",
                AdBlockResourceType.XMLHTTPREQUEST
            )
        )
        assertFalse(
            rules.shouldBlock(
                "https://tracker.example.net/collect",
                "https://shop.tracker.example.net/",
                AdBlockResourceType.XMLHTTPREQUEST
            )
        )
        assertFalse(
            rules.shouldBlock(
                "https://tracker.example.net/collect",
                "https://news.example.org/",
                AdBlockResourceType.IMAGE
            )
        )
        assertTrue(
            rules.shouldBlock(
                "https://cdn.example.org/banner.js",
                "https://news.example.org/",
                AdBlockResourceType.SCRIPT
            )
        )
        assertFalse(
            rules.shouldBlock(
                "https://cdn.example.org/banner.js",
                "https://news.example.org/",
                AdBlockResourceType.IMAGE
            )
        )
        assertTrue(
            rules.shouldBlock(
                "https://api.example.net/v1/ads.js",
                "https://news.example.org/",
                AdBlockResourceType.XMLHTTPREQUEST
            )
        )
    }

    @Test
    fun adBlockCosmeticRulesAreScopedAndHonorElementHidingExceptions() {
        val rules = AdBlockRuleSet.fromFilterLists(
            listOf(
                """
                [Adblock Plus 2.0]
                ##.generic-ad
                example.org##.ad-slot
                example.org#@#.ad-slot
                other.example##.other-ad
                """.trimIndent()
            )
        )

        val exampleCss = rules.cosmeticCssForPage("https://shop.example.org/article")
        assertTrue(exampleCss.contains(".generic-ad"))
        assertFalse(exampleCss.contains(".ad-slot"))
        assertFalse(exampleCss.contains(".other-ad"))

        val otherCss = rules.cosmeticCssForPage("https://news.other.example/article")
        assertTrue(otherCss.contains(".generic-ad"))
        assertTrue(otherCss.contains(".other-ad"))
        assertFalse(otherCss.contains(".ad-slot"))
    }

    @Test
    fun adBlockRequestTypeDetectionUsesWebRequestHeadersBeforeFileFallbacks() {
        assertEquals(
            AdBlockResourceType.IMAGE,
            AdBlockResourceType.fromRequest(mapOf("Sec-Fetch-Dest" to "image"), "https://cdn.example/image.bin")
        )
        assertEquals(
            AdBlockResourceType.XMLHTTPREQUEST,
            AdBlockResourceType.fromRequest(
                mapOf("Accept" to "application/json"),
                "https://api.example/endpoint"
            )
        )
        assertEquals(
            AdBlockResourceType.SCRIPT,
            AdBlockResourceType.fromRequest(emptyMap(), "https://cdn.example/app.js")
        )
    }

    @Test
    fun externalAppLinkModesAreNormalizedAndKeepWebSchemesInsideMila() {
        assertEquals(
            listOf("Allow supported apps", "Ask every time", "Block app links"),
            externalAppLinkModeOptions
        )
        assertEquals("Ask every time", DEFAULT_EXTERNAL_APP_LINK_MODE)
        assertEquals("Ask every time", normalizeExternalAppLinkMode("unknown"))
        assertTrue(shouldAskBeforeOpeningExternalApp("Ask every time"))
        assertFalse(shouldAskBeforeOpeningExternalApp("Allow supported apps"))
        assertTrue(shouldBlockExternalAppLinks("Block app links"))
        assertFalse(shouldBlockExternalAppLinks("Ask every time"))

        assertTrue(isExternalAppLinkScheme("intent"))
        assertTrue(isExternalAppLinkScheme("mailto"))
        assertTrue(isExternalAppLinkScheme("tel"))
        assertFalse(isExternalAppLinkScheme("https"))
        assertFalse(isExternalAppLinkScheme("http"))
        assertFalse(isExternalAppLinkScheme("javascript"))
        assertFalse(isExternalAppLinkScheme("blob"))
        assertFalse(isExternalAppLinkScheme("data"))
    }

    @Test
    fun doNotTrackUsesTheStandardOptOutHeaderAndDefaultBrowserCheckIsPackageExact() {
        assertTrue(DEFAULT_DO_NOT_TRACK_ENABLED)
        assertEquals(mapOf("DNT" to "1"), doNotTrackRequestHeaders(enabled = true))
        assertTrue(doNotTrackRequestHeaders(enabled = false).isEmpty())
        assertTrue(DO_NOT_TRACK_DOCUMENT_START_SCRIPT.contains("Navigator"))
        assertTrue(DO_NOT_TRACK_DOCUMENT_START_SCRIPT.contains("\"1\""))
        assertFalse(DO_NOT_TRACK_DISABLED_SCRIPT.contains("\"1\""))

        assertTrue(isDefaultBrowserPackage("com.milagro.browser", "com.milagro.browser"))
        assertFalse(isDefaultBrowserPackage("com.android.chrome", "com.milagro.browser"))
        assertFalse(isDefaultBrowserPackage(null, "com.milagro.browser"))
        assertFalse(isDefaultBrowserPackage("com.milagro.browser", ""))
    }

    @Test
    fun paletteColorSelectionIsClampedAndMatchesTheDisplayedSwatch() {
        assertEquals(milaPalettes.first().color.toInt(), paletteColorAt(-1))
        assertEquals(milaPalettes[4].color.toInt(), paletteColorAt(4))
        assertEquals(milaPalettes.last().color.toInt(), paletteColorAt(999))
    }
    @Test
    fun customLongPressMenuOnlyHandlesLinksImagesAndVideos() {
        assertFalse(shouldUseCustomWebContextMenuForTarget(0, false, false, false))
        assertFalse(shouldUseCustomWebContextMenuForTarget(0, false, false, false, isEditableTarget = true))
        assertTrue(shouldUseCustomWebContextMenuForTarget(0, hasLink = true, hasImage = false, hasVideo = false))
        assertTrue(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = true, hasVideo = false))
        assertTrue(shouldUseCustomWebContextMenuForTarget(0, hasLink = false, hasImage = false, hasVideo = true))
        assertFalse(shouldUseCustomWebContextMenuForTarget(0, hasLink = true, hasImage = true, hasVideo = true, isEditableTarget = true))
    }

    @Test
    fun addressEditorSwipeDoesNotDismissTheUnderlyingViewport() {
        assertTrue(shouldDismissAddressEditorOnGesture(maximumMovePx = 1f, touchSlopPx = 8f))
        assertFalse(shouldDismissAddressEditorOnGesture(maximumMovePx = 24f, touchSlopPx = 8f))
    }

    @Test
    fun smoothScreenTransitionsAreEnabledByDefaultUnlessTheUserChoosesReducedMotion() {
        assertFalse(MilaTokens.Motion.reduceMotionByDefault)
    }

    @Test
    fun interactionFeedbackDefaultsAreEnabledAndSearchUnderBrowsingSettings() {
        assertTrue(DEFAULT_HAPTIC_FEEDBACK_ENABLED)
        assertTrue(DEFAULT_PROFILE_SWITCH_SOUND_ENABLED)
        val groups = listOf(
            "Browsing & websites" to listOf("interaction feedback haptic vibration sound profile switch")
        )
        assertEquals(listOf("Browsing & websites"), matchingSettingsCategories("vibration", groups))
        assertEquals(listOf("Browsing & websites"), matchingSettingsCategories("profile switch sound", groups))
    }


    @Test
    fun pageLoadingStyleMigratesLegacyLabelsToPillGradient() {
        assertEquals(listOf("Pill gradient"), pageLoadingStyleOptions)
        assertEquals("Pill gradient", DEFAULT_PAGE_LOADING_STYLE)
        assertEquals("Pill gradient", normalizePageLoadingStyle("Google shapes"))
        assertEquals("Pill gradient", normalizePageLoadingStyle(null))
        assertEquals("Pill gradient", normalizePageLoadingStyle("Mila accent"))
        assertEquals("Pill gradient", normalizePageLoadingStyle("Minimal"))
    }

    @Test
    fun pillGradientChoiceIsStoredIndependentlyOnEachProfile() {
        val personal = BrowserProfile("personal", "Personal", 0xFF6C4CE8.toInt(), "web-personal")
            .copy(toolbarGradientIndex = 0)
        val work = BrowserProfile("work", "Work", 0xFF087CA7.toInt(), "web-work")
            .copy(toolbarGradientIndex = 4)
        assertEquals(0, personal.toolbarGradientIndex)
        assertEquals(4, work.toolbarGradientIndex)
        assertEquals(0, personal.copy(name = "Personal edited").toolbarGradientIndex)
    }


    @Test
    fun omniboxLoadingStyleIsStoredIndependentlyPerProfile() {
        val personal = BrowserProfile(
            "personal", "Personal", 0xFF6C4CE8.toInt(), "web-personal",
            omniboxLoadingStyle = "Pill gradient"
        )
        val work = BrowserProfile(
            "work", "Work", 0xFF087CA7.toInt(), "web-work",
            omniboxLoadingStyle = "Minimal"
        )
        assertEquals("Pill gradient", personal.omniboxLoadingStyle)
        // Model type keeps the stored string, while controller/profile fields
        // normalize legacy values to the gradient-only choice.
        assertEquals("Minimal", work.omniboxLoadingStyle)
        assertEquals("Pill gradient", personal.copy(name = "Personal edited").omniboxLoadingStyle)
    }

}