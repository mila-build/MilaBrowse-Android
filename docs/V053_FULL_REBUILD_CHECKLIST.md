# Mila Browse — Full v0.53 rebuild checklist

**Branch:** `feature/v053-visual-system`  
**Baseline:** merged PR #42 (v0.51.0), open PR #47 (v0.52.0), and the current v0.53 visual-system branch.  
**Status:** active; no item is complete merely because a control or partial implementation already exists.

## What MUST means

**MUST = required work in the Mila Browse Android application, followed by a pass/fail verification.** These are implementation and acceptance requirements for this repository. They are not instructions for another AI, a prompt, or a list of optional suggestions. A box may be checked only after the code is present and its verification evidence is recorded. A source-only inspection does not count as an Android build or device test.

## 0. Review the real baseline before changing it

- [ ] MUST — review every relevant file and behavior merged in PR #42; preserve working features and repair regressions rather than reimplementing blindly.
- [ ] MUST — review PR #47 and the current v0.53 branch together; identify duplicate, conflicting, unfinished, or stale UI paths.
- [ ] MUST — audit the complete screen inventory below; no screen may be left with the old hierarchy while only one screen receives the new design.
- [ ] MUST — keep the release branch untouched until the v0.53 work passes all release gates.
- [ ] MUST — record each feature as implemented, tested, blocked, or not started; never mark a feature complete from a code comment or a UI-only mock.

## 1. Rebuild the visual system and hierarchy globally

- [ ] MUST — define one consistent Mila design system for spacing, typography, icon sizes, touch targets, surfaces, borders, elevation, selected states, focus, motion, and empty/loading/error states.
- [ ] MUST — rebuild the hierarchy from the app shell downward: screen title/action row → compact section/action row → content; remove nested cards and repeated headings that do not add meaning.
- [ ] MUST — make the interface icon-first. Use small secondary labels only where an icon alone is ambiguous; remove oversized captions and redundant explanatory text.
- [ ] MUST — keep accessible names, state descriptions, roles, and TalkBack order even when visual labels are hidden or reduced.
- [ ] MUST — keep icon artwork visually small while preserving usable Android touch targets (normally at least 48dp).
- [ ] MUST — standardize the same component behavior across every screen instead of creating unrelated card, pill, arrow, and button styles screen by screen.
- [ ] MUST — keep motion restrained and honor the reduced-motion setting.
- [ ] MUST — make every visual-language setting effective across all affected screens, not just the preview control.
- [ ] MUST — put the visual configuration in **Settings → Appearance**, including density, label mode, icon/control sizing, toolbar layout, toolbar placement, surfaces, corner/shape treatment, palette/accent, gradients, tab layout/preview sizing, and motion. Remove duplicate appearance controls from unrelated settings pages.
- [ ] MUST — test the hierarchy at 360dp, 393dp, and tablet widths; prevent clipping, horizontal overflow, awkward wrapping, oversized whitespace, and nested rounded surfaces.

## 2. Rebuild every screen and state (not just the browser toolbar)

- [ ] MUST — rebuild Browser Home / New Tab, including its header, search entry, bookmarks/quick links, recent sites, empty state, and private-mode variant.
- [ ] MUST — rebuild the in-page browser shell, page title/identity row, address field, navigation actions, overflow, and bottom/top/split toolbar layouts.
- [ ] MUST — rebuild the Tabs manager, tab grid/list, profile strip, group filters, selection mode, recently closed, bulk actions, and all empty/loading states.
- [ ] MUST — rebuild the profile picker, profile avatars, profile editor, icon picker, palette picker, create/rename/delete confirmation, and profile-specific empty states.
- [ ] MUST — rebuild the Settings landing page, category rows, search results, every settings detail page, help surfaces, reset confirmation, and no-results state.
- [ ] MUST — rebuild More Tools, all five expandable categories, their inline actions, help state, and action destinations.
- [ ] MUST — rebuild Bookmarks, bookmark folders, import/export, edit/move dialogs, History, Reading List, and all empty states.
- [ ] MUST — rebuild Downloads, download queue, filters/sort, per-download actions, progress/paused/failed/completed rows, and empty/error states.
- [ ] MUST — rebuild User Scripts list, editor, import/export, script permissions, save/unsaved-change states, and errors.
- [ ] MUST — rebuild Reader, reading controls, article-unavailable state, and reader empty/error states.
- [ ] MUST — rebuild Site Information, per-site permissions, permission prompts, context menus, link/image/video actions, and confirmation dialogs.
- [ ] MUST — rebuild all modal sheets, menus, popups, confirmation dialogs, snackbars, loading indicators, error banners, and transient feedback using the same visual system.
- [ ] MUST — verify light, dark, system, dynamic palette, every named palette, and Soft/Medium/Strong appearance across the full screen inventory.

## 3. Toolbar — follow the uploaded reference structure

- [ ] MUST — use the uploaded toolbar reference as the layout reference: one compact horizontal pill with the primary navigation/action affordances clearly separated from the address/search content and overflow.
- [ ] MUST — keep the reference's pill proportions, spacing, alignment, and icon-first composition; do not replace it with a different toolbar concept.
- [ ] MUST — remove the permanent Google “G” mark from the address toolbar. Do not imply Google branding when the user has not selected or submitted Google search.
- [ ] MUST — use a neutral magnifier/search affordance while entering a search, and the actual page favicon/security identity only when it represents the loaded website.
- [ ] MUST — make search-provider selection a deliberate menu action, not a permanent provider logo inside the omnibox.
- [ ] MUST — keep Home, Back, Reload/Stop, Tabs count, and More actions in the configured positions; do not label the toolbar “Tabs” or move the Tabs manager into a toolbar redesign.
- [ ] MUST — implement Top, Bottom, and Split placements without overlap with the keyboard, system bars, page content, or gesture navigation.
- [ ] MUST — make the Appearance settings for toolbar placement, density, actions, address display, labels, and gradient update the actual rendered toolbar immediately and persist after restart.

## 4. Tabs manager and tab previews

- [ ] MUST — keep the Tabs manager as its own tab-management surface; do not conflate it with the browser toolbar.
- [ ] MUST — show only a magnifier action initially. Reveal the tab-search field only after tapping the magnifier; close/collapse it with the close/back action and clear its query predictably.
- [ ] MUST — remove any always-visible, wide, empty, or oversized tab search box from the Tabs surface.
- [ ] MUST — rebuild tab cards with a strong thumbnail-first hierarchy, compact metadata, consistent dimensions, and clear selected/current state.
- [ ] MUST — display the latest real page thumbnail when available; decode off the main thread and avoid stretching or cropping away the useful part of the page.
- [ ] MUST — remove the fake miniature browser/new-tab page drawn inside blank tab previews (including fake search bars and duplicate browser chrome); use a restrained logo-only or neutral placeholder.
- [ ] MUST — provide a deliberate fallback for missing, private, stale, or failed thumbnails; never show a broken image or stale page as if it were current.
- [ ] MUST — show the page title as the primary small label and hostname/domain as secondary metadata; provide favicon/site identity where available.
- [ ] MUST — preserve close, select, pin, group, drag-reorder, duplicate, restore, bulk-close, and recently-closed behavior with clear icon-only actions and accessible names.
- [ ] MUST — ensure switching tabs and opening/closing the Tabs manager does not reload or discard a live page unnecessarily.
- [ ] MUST — verify thumbnail freshness, private-tab screenshot exclusion, and cleanup on close, profile deletion, clear-data, and eviction.

## 5. Profiles and the 20-icon system

- [ ] MUST — redesign the profile selector/avatar strip, not just the icon picker buried inside Profile Editor.
- [ ] MUST — display all 20 distinct profile glyph choices in a compact, balanced, responsive grid; each option must map to a visibly different glyph and a persistent key.
- [ ] MUST — verify that all 20 icons are actually rendered (not just listed in data), selectable, selected-state visible, and correctly restored after app restart.
- [ ] MUST — retain per-profile accent color and distinguish profiles that use similar colors through their glyph and accessible name.
- [ ] MUST — make the current profile obvious without using oversized profile cards, large repeated labels, or redundant actions.
- [ ] MUST — make profile creation, switching, rename, delete, icon change, and accent change update tabs and all profile-scoped data correctly.
- [ ] MUST — verify profile isolation and fail closed when the installed WebView provider cannot provide the required profile isolation.

## 5A. Shared headers, list rows, and saved-item screens

- [ ] MUST — use the same compact ScreenHeader hierarchy on every settings, library, activity and editor screen; back and trailing actions retain 48dp hit areas while the visible glyph stays small.
- [ ] MUST — use icon-only header actions for Export, Clear, Edit and other common actions; do not render large text buttons in the header.
- [ ] MUST — remove nested rounded cards from History, Bookmarks, Reading List, Site Permissions and other repeated page rows; use a flat compact row with small icon, short title and quieter domain metadata.
- [ ] MUST — provide a 48dp target for delete/share/edit actions while keeping the glyph approximately 16–18dp.
- [ ] MUST — hide Bookmarks and History search inputs behind a magnifier; reveal only on tap and collapse/clear predictably.
- [ ] MUST — show Bookmark New Folder, Import and Export through compact accessible icon actions, not large outlined text buttons.
- [ ] MUST — move long reading-list/platform caveats behind the contextual guide rather than displaying paragraphs in the screen header.
- [ ] MUST — test the common header/list design across Bookmarks, History, Reading List, Site Permissions, Scripts, Downloads, Reader, Appearance and all dialogs.

## 11A. WebView background timers and download notifications

- [ ] MUST — call WebView global pauseTimers only when the browser Activity actually backgrounds; resumeTimers when it returns, without reloading documents.
- [ ] MUST — verify JavaScript timers stop while backgrounded and resume in the same page after foreground return.
- [ ] MUST — request Android 13+ POST_NOTIFICATIONS contextually on the first regular download; explain where to enable notifications after a denial and do not repeatedly prompt.
- [ ] MUST — verify Fetch progress notifications and pause/resume/cancel actions on API 31 and API 36, including denied and granted notification permission states.

## 6. Settings search and full Settings hierarchy

- [ ] MUST — keep Settings search as a magnifier action in the header; show the search field only after tapping it.
- [ ] MUST — remove the permanently visible wide search field and any large duplicated search card.
- [ ] MUST — build a compact Settings category hub with one clear row per category and focused detail pages.
- [ ] MUST — keep Appearance as the single home for visual language and layout configuration.
- [ ] MUST — make expandable Settings controls expand inline; opening an expander must not unexpectedly navigate to another screen.
- [ ] MUST — ensure a category action navigates only when the user taps the actual action/row, not when they expand or collapse a category.
- [ ] MUST — implement search results, category navigation, nested settings Back behavior, reset confirmation, persistence, and restored values.
- [ ] MUST — remove fake switches or options that do not map to a real engine/platform behavior; explain a real WebView limitation rather than presenting a nonfunctional toggle.

## 7. More Tools pill expandables and arrows

- [ ] MUST — make Sites, Scripts, Privacy, Saved, and Activity real inline expand/collapse pills.
- [ ] MUST — show a clear directional chevron on every expandable pill: down when closed, up when open; animate rotation only if motion is enabled.
- [ ] MUST — tapping a pill must expand/collapse its content in the same surface and must never navigate to another screen.
- [ ] MUST — show the category's compact action icons/buttons only after expansion.
- [ ] MUST — tapping an action inside an expanded category may navigate to that action's destination.
- [ ] MUST — preserve the selected/expanded state, dismiss help independently, and handle Back consistently.
- [ ] MUST — verify that all five categories expand and collapse on touch, keyboard, and TalkBack without accidental navigation.

## 8. Visible, cancellable pull-to-refresh

- [ ] MUST — replace the current MOVE-triggered immediate reload with a visible drag-linked refresh indicator.
- [ ] MUST — begin tracking only when the WebView is at the top of the page and vertical motion is dominant.
- [ ] MUST — increase indicator progress as the finger moves down; show a clear threshold/ready state.
- [ ] MUST — trigger reload only on ACTION_UP after the threshold is crossed.
- [ ] MUST — cancel and animate back when the finger reverses above the threshold, releases below threshold, or ACTION_CANCEL occurs.
- [ ] MUST — do not reload during ACTION_MOVE.
- [ ] MUST — do not steal ordinary WebView scrolling, horizontal swipes, text selection, link clicks, or page gestures.
- [ ] MUST — debounce repeated refreshes, disable while a refresh/navigation is already active where appropriate, and respect the Appearance/refresh setting.
- [ ] MUST — test drag below threshold, past threshold, reverse-to-cancel, cancel by system gesture, diagonal drag, scroll-not-at-top, and successful release.

## 9. Undo and safe destructive actions

- [ ] MUST — provide an Undo snackbar for every dismiss/swipe action that removes a tab, bookmark, history item, reading-list item, download entry, script, or other recoverable object.
- [ ] MUST — store the complete prior object and necessary related state until Undo expires; Undo must restore the same item, position, profile, and relevant metadata.
- [ ] MUST — ensure the Undo action cannot restore an item into the wrong profile or duplicate an existing item.
- [ ] MUST — require confirmation for irreversible actions and bulk destructive operations where recovery is not possible.
- [ ] MUST — make Android Back dismiss the top confirmation/sheet before applying any underlying browser navigation.
- [ ] MUST — test Undo after rapid successive actions, navigation, profile switching, app backgrounding, and expired snackbar.

## 10. Built-in Advanced Download Manager (ADM-style)

- [ ] MUST — replace the regular-profile DownloadManager-only path with a real in-app transfer engine that exposes app-controlled queue and transfer state.
- [ ] MUST — integrate and pin a maintained Android transfer library or a tested first-party engine; current candidate research is Fetch 3.5.3, subject to dependency resolution, API verification, licensing review, and a clean Android build.
- [ ] MUST — do not treat the separate commercial Advanced Download Manager app as an SDK or bundle its proprietary application; build the download manager natively into Mila Browse.
- [ ] MUST — provide multiple simultaneous transfers with a configurable global concurrency limit and a persistent queue.
- [ ] MUST — provide true Pause, Resume, Retry, Cancel, Remove, and Clear-completed controls for regular profiles as well as Private Mode where applicable.
- [ ] MUST — implement resumable partial files with HTTP Range and validators (ETag/Last-Modified); detect servers that do not support resuming and report that limitation instead of corrupting a file.
- [ ] MUST — support safe retry after interruption, process death, network change, and app restart; persist queue metadata and recover partial state.
- [ ] MUST — display live progress, downloaded/total size, transfer speed, remaining-time estimate, status, and failure reason.
- [ ] MUST — preserve the original server filename as the visible queue title while using collision-safe per-profile storage filenames internally.
- [ ] MUST — support priority, queued/running/paused/failed/completed filters, sorting, search, and concurrency controls.
- [ ] MUST — support request headers, WebView cookies, user agent, redirects, content disposition, MIME type, safe filename, and profile-specific destination.
- [ ] MUST — support background execution/notifications with correct Android foreground-service and notification permission behavior for the target API.

- [ ] MUST — on Android 13 and newer, request POST_NOTIFICATIONS at a user-meaningful point when download notifications are relevant; do not request it at browser launch.
- [ ] MUST — distinguish a denied runtime POST_NOTIFICATIONS permission from notifications disabled in app/system settings; direct the latter case to the app's notification settings page.
- [ ] MUST — keep the in-app Downloads queue fully usable when OS notifications are denied or disabled; notification denial must not pause, cancel, or hide transfers.
- [ ] MUST — refresh notification permission state when returning from Android system Settings and test grant, deny, deny-then-settings, and app-notification-toggle-off paths on API 33+.
- [ ] MUST — preserve regular-profile isolation and keep private-download metadata/files ephemeral; clean them when the private session ends as specified.
- [ ] MUST — support opening and sharing completed files safely, including unavailable-file and missing-permission cases.
- [ ] MUST — test concurrent downloads, pause/resume, Range fallback, ETag change, redirect, cookie-protected download, duplicate filename, low storage, process death, restart recovery, and Private Mode cleanup.
- [ ] MUST — do not advertise 16-part acceleration unless the engine actually implements and passes a per-file segmented-download test; concurrent files and segmented parts are different capabilities.

## 11. WebView freezing, pausing, and restoration

- [ ] MUST — audit Activity, Window, Compose sheet, tab switch, and WebView lifecycle paths together.
- [ ] MUST — use correct onPause/onResume and timer behavior; avoid pausing the selected WebView permanently after dismissing an overlay or returning from Settings.
- [ ] MUST — preserve the actual WebView instance, current page, scroll position, form state, history, media state, and renderer when switching to/from overlays where supported.
- [ ] MUST — do not reload a page simply to make a frozen or black surface repaint.
- [ ] MUST — explicitly destroy discarded WebViews and release their bitmap/renderer resources; do not retain hidden WebViews indefinitely.
- [ ] MUST — recover cleanly from onRenderProcessGone without binding stale views or losing the wrong tab.
- [ ] MUST — verify app background/foreground, screen off/on, tab switching, sheet open/close, Settings round-trip, keyboard open/close, memory pressure, renderer death, and long-duration idle.
- [ ] MUST — record page render completion, crashes/ANRs, WebView renderer memory, and frame-jank evidence; do not call a repaint or invalidation alone a freeze fix.

## 12. Android Back, gesture navigation, and tab history

- [ ] MUST — make the topmost UI state win first: keyboard/search editor, confirmation/dialog, sheet/overlay, expanded category, Settings detail, then browser navigation.
- [ ] MUST — when on a web page, navigate the active WebView's back-forward history first.
- [ ] MUST — when WebView history is exhausted, return to the popup/opener tab or the last eligible visited tab in the correct profile.
- [ ] MUST — only exit Private Mode or the app after there is no valid page-history, opener, previous-tab, overlay, or nested-screen destination.
- [ ] MUST — make edge-swipe Back follow the same state machine as Android system Back and button Back.
- [ ] MUST — support predictive Back/gesture progress without performing the navigation early or twice.
- [ ] MUST — keep per-profile visit history accurate through tab close, restore, duplicate, pin, group, profile switch, redirects, same-document navigation, and tab reorder.
- [ ] MUST — test multi-page navigation, SPA pushState/replaceState, fragments, redirects, popups/opener return, several tabs, profile switching, nested Settings, modal cancellation, and final app exit.

## 12A. Native webpage long-press, selection, and context actions

- [ ] MUST — preserve Android WebView's native long-press behavior for ordinary page text; do not install a listener that always returns true for every hit.
- [ ] MUST — allow native word selection, selection handles, select-all, copy, and the native action toolbar on ordinary webpage text.
- [ ] MUST — allow long-press selection, caret placement, paste/select-all, and keyboard editing inside input, textarea, contenteditable, password, and other editable controls.
- [ ] MUST — invoke Mila's custom context menu only for documented, positively identified link/image hit types; unknown targets must fall through to WebView.
- [ ] MUST — preserve native behavior for email, telephone, geographic/map links, and unknown targets; do not mistake their hit-test constants for image/video.
- [ ] MUST — resolve image/link URLs and anchor text accurately for the custom Link/Image menu without changing the underlying page selection or intercepting ordinary text.
- [ ] MUST — keep custom context-menu actions anchored to the long-pressed element and inside the visible window/gesture-safe area.
- [ ] MUST — never report video-specific long-press support unless the installed WebView exposes a tested video hit target; unknown/video-like targets must not break native behavior.
- [ ] MUST — test long-press on article text, selectable paragraphs, links, linked images, standalone images, video posters, email/phone/map links, single-line inputs, multiline inputs, contenteditable editors, password fields, and pages with custom selection handlers.
- [ ] MUST — verify text selection still works with keyboard open, after returning from overlays, in light/dark themes, and with TalkBack enabled.


## 12B. Data Saver

- [ ] MUST — provide a visible Settings → Performance → Data Saver control with persistent on/off state and immediate application to active WebViews.
- [ ] MUST — when enabled, use Android WebView's supported network-image blocking setting while keeping normal page navigation, HTML, CSS, JavaScript, downloads, and non-image requests available.
- [ ] MUST — coordinate Data Saver with the independent Load images setting; Data Saver must not accidentally re-enable images when the user has disabled all images.
- [ ] MUST — when Data Saver is turned off, allow WebView to fetch images referenced by the current page again without forcing a full-page reload.
- [ ] MUST — do not call this a compression proxy or claim that it compresses HTML, CSS, JavaScript, fonts, video, or all page traffic; WebView does not expose Chrome Lite-mode page compression.
- [ ] MUST — verify with request instrumentation that enabling Data Saver suppresses new HTTP(S) image requests while preserving document, stylesheet, script, font, fetch/XHR, video and download requests.
- [ ] MUST — test toggling Data Saver on/off while a page is already loaded, during navigation, after app restart, and with Load images independently on/off.
- [ ] MUST — add the Data Saver behavior to automated unit and Android acceptance tests, and record representative bytes/request counts with it on and off.

## 13. Website behavior and other functional regression checks

- [ ] MUST — preserve safe HTTP(S) navigation, redirect validation, TLS failure handling, mixed-content policy, Safe Browsing, and external-scheme restrictions.
- [ ] MUST — verify dynamic page title, URL, favicon, same-document navigation, history, SPA navigation, page loading, error and offline states.
- [ ] MUST — verify file upload (single/multiple), camera capture fallback, permission denial/revocation, fullscreen video, print/PDF, native share, and Add to Home screen.
- [ ] MUST — verify link/image/video context actions and target-new-window behavior.
- [ ] MUST — verify bookmarks, history, reading list, scripts, profile settings, and downloads remain correctly scoped to the active profile.
- [ ] MUST — preserve privacy rules: Private Mode must not write persistent history, tab thumbnails, or normal download history; do not silently share cookies or browser storage across profiles.
- [ ] MUST — retain correct search-provider behavior without injecting a provider logo into the neutral address bar or sending remote suggestions before the configured action.

## 14. Build, accessibility, and device acceptance

- [ ] MUST — run a clean Gradle build from the exact branch head.
- [ ] MUST — run unit tests, Android lint, source-contract tests, and instrumentation/UI tests; retain all reports.
- [ ] MUST — install and launch the built APK on Android API 31 and API 36 emulator/device targets; capture logcat and verify no fatal exception or ANR.
- [ ] MUST — test at 360dp, 393dp, and tablet widths; light/dark/system palettes; compact/comfortable density; font scales 1.0, 1.3, and 1.6; RTL; keyboard; TalkBack; and touch/gesture navigation.
- [ ] MUST — inspect screenshots for every screen in section 2, not only New Tab or toolbar; visually compare against the uploaded toolbar reference.
- [ ] MUST — run the free MyAndroid emulator flow: open its official emulator, upload/install the exact candidate APK through its supported APK/file-manager route, launch Mila Browse, and run the same core smoke checks.
- [ ] MUST — save MyAndroid emulator screenshots and test notes. If its upload extension or free runtime blocks APK installation, record the exact blocker and mark this item BLOCKED; do not substitute a Chrome website session and call it an Android emulator.
- [ ] MUST — test TalkBack labels, 48dp interaction targets, focus order, contrast, font scaling, and reduced-motion behavior.
- [ ] MUST — record APK version/package, file size, SHA-256, signing certificate fingerprint, emulator/device/API, test report links, and screenshots.

## 15. Release gate

- [ ] MUST — merge only after every P0/P1 implementation item and the required automated/device tests pass, or explicitly document a user-approved blocker.
- [ ] MUST — build the signed release APK using the established signing identity; verify APK integrity, package/version, certificate fingerprint, and size ceiling.
- [ ] MUST — verify the GitHub release tag, signed APK asset, checksum, and release notes after publication.
- [ ] MUST — provide the actual release URL and APK link only after GitHub confirms publication.
- [ ] MUST — keep the release status as NOT RELEASED until the tag and signed APK asset are verified.

## Current source findings that triggered this checklist

- PR #42 is merged and contains substantial v0.51.0 browser functionality; its merged PR description is not proof that every visual/behavioral requirement below is complete.
- The current v0.53 source reloads the WebView as soon as a pull crosses the threshold during ACTION_MOVE. It has no release-to-refresh/cancel-on-reverse interaction or visible drag progress.
- Regular-profile downloads still enqueue through Android DownloadManager. In-app pause/resume is only available in the separate Private Mode queue.
- The current blank-tab preview draws a miniature Mila start page/search UI when no screenshot exists; this must be removed from the tab thumbnail.
- The More Tools categories use selectable FilterChips; the actual expandable pills still need a clear directional chevron and explicit inline-expansion acceptance.
- The 20 profile glyph keys exist in Profile Editor; the profile selector/avatar strip and persistence/device verification still require the full redesign and checks.
- The Tabs and Settings magnifier-triggered search pattern exists in the current branch but must be reviewed in the finished redesigned surfaces and tested, not counted as complete based on the presence of state variables.
- The current toolbar still needs a faithful rebuild around the uploaded pill reference while removing the permanent Google mark.
- WebView overlay repaint calls exist, but full lifecycle/freeze recovery is not yet demonstrated by device tests.
