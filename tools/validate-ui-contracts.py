#!/usr/bin/env python3
"""Static UI/source contracts for Mila Browse.

Run once in the static-validation job. Emulator jobs are reserved for real
interaction, accessibility, persistence, navigation, and screenshot checks.
"""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
source = (ROOT / "app/src/main/java/com/milagro/browser/MilaBrowseUi.kt").read_text(encoding="utf-8")
design_system = (ROOT / "app/src/main/java/com/milagro/browser/MilaDesignSystem.kt").read_text(encoding="utf-8")
component_engine = (ROOT / "app/src/main/java/com/milagro/browser/MilaComponentEngine.kt").read_text(encoding="utf-8")
pull_refresh = (ROOT / "app/src/main/java/com/milagro/browser/MilaPullRefreshLayout.kt").read_text(encoding="utf-8")
controller = (ROOT / "app/src/main/java/com/milagro/browser/BrowserController.kt").read_text(encoding="utf-8")
models = (ROOT / "app/src/main/java/com/milagro/browser/BrowserModels.kt").read_text(encoding="utf-8")
materialization_tests = (ROOT / "app/src/test/java/com/milagro/browser/WebViewMaterializationTest.kt").read_text(encoding="utf-8")
page_context_tests = (ROOT / "app/src/test/java/com/milagro/browser/MilaPageContextMenuPolicyTest.kt").read_text(encoding="utf-8")
ui_policy_tests = (ROOT / "app/src/test/java/com/milagro/browser/MilaBrowserUiPolicyTest.kt").read_text(encoding="utf-8")
settings_tests = (ROOT / "app/src/test/java/com/milagro/browser/BrowserSettingsTest.kt").read_text(encoding="utf-8")
adblocker = (ROOT / "app/src/main/java/com/milagro/browser/AdBlocker.kt").read_text(encoding="utf-8")
smoke_test = (ROOT / "tools/rebuild-v1-smoke-test.sh").read_text(encoding="utf-8")
feature_smoke_test = (ROOT / "tools/feature-ui-smoke-test.sh").read_text(encoding="utf-8")
browser_activity = (ROOT / "app/src/main/java/com/milagro/browser/browser/BrowserActivity.kt").read_text(encoding="utf-8")
colors_xml = (ROOT / "app/src/main/res/values/colors.xml").read_text(encoding="utf-8")
styles_xml = (ROOT / "app/src/main/res/values/styles.xml").read_text(encoding="utf-8")
advanced_download_manager = (ROOT / "download-manager/src/main/java/com/milagro/browser/download/AdvancedDownloadManager.kt").read_text(encoding="utf-8")

def section(start, end):
    left = source.index(start)
    right = source.index(end, left)
    return source[left:right]
def controller_section(start, end):
    left = controller.index(start)
    right = controller.index(end, left)
    return controller[left:right]
if (
    design_system.count("internal object MilaTokens {") != 1
    or "    object Motion {" not in design_system
    or "MilaTokens.Motion.transition" not in source
    or "MilaTokens.Motion.springStiffness" not in source
    or any(old in design_system + source + component_engine for old in (
        "MilaDesignColors", "MilaOrbMetrics", "MilaControlMetrics",
        "MilaLayoutTokens", "MilaDimensions", "MilaTypeScale", "MilaShapeTokens"
    ))
):
    raise SystemExit("All design values must use the one MilaTokens root, including shared motion timings.")
surface_resolver = design_system[design_system.index("internal fun resolveMilaSurfaceColor("):design_system.index("internal val LocalMilaIconScale")]
web_download = controller_section("private fun startDownload(", "private fun startPrivateDownload(")
if (
    "android.app.DownloadManager" in controller
    or "getSystemService(Context.DOWNLOAD_SERVICE)" in controller
    or "DownloadManager.Query()" in controller
    or "view.setDownloadListener(DownloadListener" not in controller
    or "startDownload(tabId, url, userAgent, disposition, mimeType)" not in controller
    or not (
        "createProfileDownloadEngine(profileId)" in web_download
        or "profileDownloadEngines[profileId] ?: resolvedEngine" in web_download
    )
    or "engine.enqueue(url, destination, userAgent, cookies, mimeType, wifiOnlyDownloads)" not in web_download
    or "MilaParallelHttpDownloader" not in advanced_download_manager
    or ".setHttpDownloader(MilaParallelHttpDownloader())" not in advanced_download_manager
    or ".setDownloadConcurrentLimit(" not in advanced_download_manager
):
    raise SystemExit("Browser downloads must use Mila's profile-isolated parallel Advanced Download Manager, never Android DownloadManager.")
if "MilaThemeFactory.colorScheme(" not in surface_resolver or ".background.toArgb()" not in surface_resolver:
    raise SystemExit("Compose and WebView surfaces must use the same dynamic theme factory and resolved background.")
if 'name="mila_default_accent">#FF356FCA' not in colors_xml or "@color/mila_default_accent" not in styles_xml:
    raise SystemExit("The native Android theme accent must use Mila's canonical default accent resource.")
if "#FF" in styles_xml or "@color/mila_splash_light" not in styles_xml or "@color/mila_splash_dark" not in styles_xml:
    raise SystemExit("Native light/dark window fallback colors must resolve through named Mila color resources.")
general = section("private fun BrowserMenuSheet(", "private fun ProfileMoreToolsContent(")
if "GridCells.Adaptive(minSize = MilaTokens.Space.dp160)" not in general:
    raise SystemExit("Page tools must adapt the column count to available width instead of squeezing tiles on narrow devices.")
if "Tab preview outline" not in source or "Tab preview surface" not in source or "animateColorAsState(" not in source:
    raise SystemExit("Tab preview selection/current state must transition with the shared Mila motion token.")
profile = section("private fun ProfileMoreToolsContent(", "private fun ProfileToolActionRow(")
actions = section("private fun ProfileToolActionRow(", "private fun CompactNavigationAction(")
profiles_sheet = section("private fun ProfilesSheet(", "private fun SharedSheetContent(")
tabs_manager = profiles_sheet
if 'item(key = "tool-scripts")' in general or 'ToolIconAction("User scripts"' in general:
    raise SystemExit("General browser More tools still contains User scripts.")
for duplicate_key in (
    'item(key = "tool-site-permissions")',
    'item(key = "tool-bookmark-page")',
    'item(key = "tool-bookmarks")',
    'item(key = "tool-reading-list")',
    'item(key = "tool-downloads")'
):
    if duplicate_key in general:
        raise SystemExit("General More tools duplicates a profile-owned library or activity action: " + duplicate_key)
if 'item(key = "tool-private-downloads")' not in general:
    raise SystemExit("Private Mode must retain its session-only Downloads destination.")
if 'item(key = "tool-clear-cache")' not in general or 'item(key = "tool-clear-data")' not in general:
    raise SystemExit("General More tools must keep adjacent Clear cache and Clear data actions.")
if 'item(key = "tool-stop-loading")' in general:
    raise SystemExit("Stop loading must not be buried in the Page tools grid.")
address_toolbar = section("private fun AddressToolbar(", "private fun TabsCounterButton(")
if "controller.stopCurrentPageLoading()" not in address_toolbar or 'contentDescription = if (tab.loading) "Stop loading" else "Reload"' not in address_toolbar:
    raise SystemExit("Stop loading must replace Reload in the address toolbar while the active page is loading.")
if 'tool-clear-cache-scope' in general:
    raise SystemExit("The Clear cache scope warning must not remain as a separate full-width note.")
if 'helpText = "Clears the shared temporary WebView resource cache across all profiles.' not in general:
    raise SystemExit("Clear cache must expose its shared WebView resource-cache explanation.")
tool_action = section("private fun ToolIconAction(", "private fun TabSelectionOrb(")
if (
    "if (hasHelp)" not in tool_action
    or "MilaCompactDialog(" not in tool_action
    or "helpText.orEmpty()" not in tool_action
    or 'contentDescription = "$label guide"' not in tool_action
):
    raise SystemExit("Tool action explanations must remain available from their Mila-styled compact question-mark dialog.")
if (
    "SettingHelpIcon(title, subtitle)" not in source
    or 'contentDescription = "$title guide"' not in source
    or "Icons.Default.HelpOutline" not in tool_action
):
    raise SystemExit("Screen headers and guided tool actions must retain their accessible question-mark help controls.")
if 'ClearBrowsingDataDialog(controller)' not in general:
    raise SystemExit("General Clear data must reuse the profile-scoped selection and confirmation dialog.")
new_tab_header = profiles_sheet.split('MilaAnimatedVisibility(visible = tabSearchExpanded)', 1)[0]
if (
    "MilaOrbActionButton(" not in new_tab_header
    or new_tab_header.count('MilaOrbActionButton(') < 8
    or '"Edit profile"' not in new_tab_header
    or '"Add profile"' not in new_tab_header
    or '"Delete profile"' not in new_tab_header
    or '"Search tabs"' not in new_tab_header
    or '"Select multiple tabs"' not in new_tab_header
    or '"Show recently closed tabs"' not in new_tab_header
    or '"More tools"' not in new_tab_header
    or '"New tab"' not in new_tab_header
    or 'Modifier.fillMaxWidth().height(MilaTokens.Layout.Profile.selectorRowHeight)' not in new_tab_header
    or "val selectorRowHeight = MilaTokens.Space.dp42" not in design_system
    or 'Modifier.weight(1f).fillMaxHeight()' not in new_tab_header
):
    raise SystemExit("Profiles must keep Edit/Add/Delete/Search/Select/History/More as bordered orb icon actions in the toolbar, with only New tab beside the horizontally scrolling profile chips.")
profile_editor = section("private fun ProfileEditorSheet(", "private fun SettingsCategoryAccordion(")
if (
    '"Group", "Group icon"' in profile_editor
    or 'expandedProfilePicker == "group-icons"' in profile_editor
    or 'profileDraftGroupIconKey =' in profile_editor
    or ".animateContentSize(" not in profile_editor
):
    raise SystemExit("Profile editor must limit profile identity controls to Icon/Color/Gradient and smoothly resize one active picker panel.")
if (
    "val managerActionSize = MilaTokens.Space.dp28" not in design_system
    or "val managerActionGlyphSize = MilaTokens.Space.dp12" not in design_system
    or "val managerActionGap = MilaTokens.Space.dp2" not in design_system
    or "size = MilaTokens.Layout.Profile.managerActionSize" not in new_tab_header
    or "iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize" not in new_tab_header
):
    raise SystemExit("Profile manager Edit/Add/Delete/Select/History/Search/More controls must use compact shared metrics.")
if (
    "MilaAnimatedVisibility(" not in section("private fun SettingsCategoryAccordion(", "@Composable\nprivate fun SettingCheckOption(")
    or "expandVertically(" not in section("private fun SettingsCategoryAccordion(", "@Composable\nprivate fun SettingCheckOption(")
    or "shrinkVertically(" not in section("private fun SettingsCategoryAccordion(", "@Composable\nprivate fun SettingCheckOption(")
    or "categoryContentTopInset" not in design_system
    or "categoryContentGap = MilaTokens.Space.dp9" not in design_system
):
    raise SystemExit("Settings category pills must expand smoothly with consistent content spacing.")
if (
    "controller.updateTabGroupIcon(" not in profiles_sheet
    or "confirmGroupDelete" not in profiles_sheet
    or '"Customize $groupToCustomize"' not in profiles_sheet
):
    raise SystemExit("Tab-group icon customization and confirmed deletion must live together in the group three-dot menu.")
if (
    ".clickable(" not in design_system
    or ".clip(CircleShape).milaButtonAction(" not in source
    or "Modifier.size(MilaTokens.Space.dp46).clip(CircleShape).milaButtonAction(" not in source
    or ".size(MilaTokens.Space.dp40).clip(CircleShape)" not in section("private fun TabSelectionOrb(", "private fun TabSelectionAction(")
):
    raise SystemExit("Shared button feedback must be bounded by the actual control shape, including palette swatches.")
profile_action = section("private fun ProfileManagerActionButton(", "private fun TabSelectionOrb(")
if (
    "compact: Boolean = false" not in profile_action
    or "MilaTokens.Control.compactActionHeight" not in profile_action
    or "MilaTokens.Control.actionHeight" not in profile_action
    or "MilaTokens.Control.compactActionIconSize" not in profile_action
    or "MilaTokens.Control.actionIconSize" not in profile_action
    or "MilaTokens.Control.compactActionHorizontalPadding" not in profile_action
    or "if (compact) MilaTokens.Type.microPlus else MilaTokens.Type.tiny" not in profile_action
):
    raise SystemExit("Profile editor action buttons must resolve their dimensions, typography and rhythm from shared Mila control metrics.")
if not re.search(r'TabSelectionAction\(\s*"Close"\s*,\s*Icons\.Default\.Delete\s*,\s*MaterialTheme\.colorScheme\.error', profiles_sheet):
    raise SystemExit("The selected-tabs destructive action must use the trash/delete glyph.")
if (
    '"Delete profile"' not in profiles_sheet
    or 'Icons.Default.Delete' not in profiles_sheet
    or 'canDeleteProfile(it, controller.profiles.size)' not in profiles_sheet
):
    raise SystemExit("The Profiles manager must retain a labeled Delete profile action, disabled for the permanent profile.")
if 'padding(end = MilaTokens.Space.dp164)' in new_tab_header:
    raise SystemExit("The profile chip row must not reserve a fixed-width overlay for its action controls.")
if 'ToolIconAction("Site information"' not in general:
    raise SystemExit("General More tools must retain current-page Site information.")
browser_screen = section("private fun BrowserScreen(", "private fun TabGroupSwitcher(")
if (
    "class BrowserActivity : ComponentActivity()" not in browser_activity
    or "setContent { MilaBrowseApp(controller = browser, activity = this) }" not in browser_activity
    or "AndroidView(" not in browser_screen
    or "MilaPullRefreshLayout(" not in browser_screen
    or "NewTabPage(" not in browser_screen
    or "SharedSheetContent(" not in source
):
    raise SystemExit("The native Activity/Compose hierarchy must own Mila's app shell; WebView may only render the active browser page inside its dedicated host.")

if (
    source.count("MilaFeedbackHosts(") != 2
    or "feedbackHostContent(Modifier.matchParentSize().zIndex(50f))" not in source
    or "feedbackHostContent(Modifier.fillMaxSize().zIndex(50f))" not in source
    or "if (!keepModalSheetMounted &&" not in source
):
    raise SystemExit("Mila feedback must move one snackbar host between the modal and activity windows without overlapping during sheet exit.")
if "onClick = {}" in source:
    raise SystemExit("The browser UI must not expose an inert click handler.")
page_list_row = section("private fun PageListRow(", "private fun EmptyState(")
if "onClick: (() -> Unit)? = null" not in page_list_row or "onClick?.let" not in page_list_row:
    raise SystemExit("Page list rows must only expose a tap target when an action is provided.")
if "HorizontalDivider(" in page_list_row or "milaCorner(MilaTokens.Space.dp15)" not in page_list_row:
    raise SystemExit("Legacy divider-only page rows must use the current compact Mila card treatment.")
site_permissions = section("private fun SitePermissionsContent(", "private fun SitePermissionsScreen(")
if "onClick =" in site_permissions:
    raise SystemExit("Site permission rows must remain informational; only their explicit Remove action is interactive.")
if (
    'val groups = listOf("Scripts", "Privacy", "Saved", "Activity", "Protection", "Do Not Track")' not in profile
    or 'groups.chunked(2)' not in profile
    or '"Protection" to Icons.Default.Security' not in profile
    or '"Do Not Track" to Icons.Default.VisibilityOff' not in profile
):
    raise SystemExit("Profile More tools must fit six named categories in three two-column rows.")
activity_actions = profile.split('"Activity" -> buildList {', 1)[1].split('"Do Not Track" -> emptyList()', 1)[0]
if (
    'Triple("History", Icons.Default.History)' not in activity_actions
    or 'Triple("Downloads", Icons.Default.Download)' not in activity_actions
    or 'if (controller.activeTab?.loading == true)' not in activity_actions
    or 'Triple("Stop loading", Icons.Default.Pause)' not in activity_actions
    or 'controller.stopCurrentPageLoading()' not in activity_actions
):
    raise SystemExit("Profile More tools must keep History and Downloads in Activity, with Stop loading shown only while the active page is loading.")
if '"Sites"' in profile or 'controller.clearWebViewResourceCache()' in profile:
    raise SystemExit("Profile More tools must not reintroduce the removed Sites category or browser-wide cache action.")
if any(
    unused_action in profiles_sheet
    for unused_action in (
        'TabSelectionAction("Keep"',
        'keepSelectedConfirmation',
        'Text("Keep selected tabs?",'
    )
):
    raise SystemExit("The unused Keep/close-other-tabs action and its confirmation must stay removed.")
for required_label in ("Group", "Save", "Close"):
    if not re.search(r'TabSelectionAction\(\s*"' + required_label + r'"', profiles_sheet):
        raise SystemExit("The selected-tabs toolbar must expose the supported Group, Save and Close actions.")
if re.search(r'TabSelectionAction\(\s*"Share"', profiles_sheet) or "shareableSelectedTabCount" in profiles_sheet:
    raise SystemExit("Bulk Share must not appear in Select Tabs; individual page sharing remains available elsewhere.")
if 'Modifier.longPressReorderTarget(group, groupBounds)' not in profiles_sheet:
    raise SystemExit("Tab groups must support long-press drag-and-drop reordering.")
if not re.search(r'controller\.deleteTabGroup\([^)]+\)', profiles_sheet):
    raise SystemExit("Tab groups must expose a working delete action from their three-dot menu.")
if 'TabSelectionAction("More", Icons.Default.MoreVert' in profiles_sheet or 'bulkMenuExpanded' in profiles_sheet:
    raise SystemExit("The selected-tabs overflow menu must be removed.")
if 'Close all tabs in this profile?' in profiles_sheet or 'bulkCloseAction' in profiles_sheet:
    raise SystemExit("The duplicate Close all operation must be removed from the selected-tabs menu.")
if "tint = profileAccent" not in profile or "horizontalArrangement = Arrangement.Center" not in profile:
    raise SystemExit("Profile More tools categories must center their active-profile-accent icon and label inside each pill.")
if '"Profile tools"' in profile:
    raise SystemExit("The redundant Profile tools label must not appear above the profile name.")
if "Modifier.size(MilaTokens.Space.dp5).background(profileAccent, CircleShape)" not in profile:
    raise SystemExit("The selected Profile More tools category must show its active-profile-accent dot.")
# Cross-cutting Compose lifecycle contracts from the UI audit.
if ".imePadding()" not in source or "import androidx.compose.foundation.layout.imePadding" not in source:
    raise SystemExit("Edge-to-edge app content must consume IME insets so focused Settings/Tabs controls remain visible above the keyboard.")
if (
    "LaunchedEffect(controller.toastText, controller.toastActionLabel, controller.undoVersion)" not in source
    or "if (result == SnackbarResult.ActionPerformed) controller.undoLastAction()" not in source
    or "controller.undoVersion == displayedUndoVersion" not in source
):
    raise SystemExit("Toast and Undo events must share one serialized SnackbarHostState consumer without losing pending undo actions.")
dialog_header = section("private fun MilaCompactDialog(", "@OptIn(ExperimentalMaterial3ExpressiveApi::class)")
if 'contentDescription = "Done"' in dialog_header or "onClick = onDismissRequest" in dialog_header:
    raise SystemExit("Compact dialog headers must not contain a checkmark action that calls the dismiss callback and cancels confirmation.")
if (
    "AddressToolbarLoadingFill(" not in address_toolbar
    or "controller.tabPageProgress(tab.id)" in address_toolbar
    or "addressSubmitHandled" not in address_toolbar
    or "latestBeginAddressEditing" not in address_toolbar
    or "view.setOnEditorActionListener" in address_toolbar
    or "addressInput.post {" in address_toolbar
):
    raise SystemExit("Omnibox progress must be isolated from the toolbar recomposition scope, and native EditText focus/submit listeners must not double-fire or jump the cursor.")
if (
    "withFrameNanos { }" not in section("private fun SettingsScreen(", "private fun AppearanceSettingsContent(")
    or "withFrameNanos { }" not in profiles_sheet
):
    raise SystemExit("Conditional Settings and Tabs search fields must be placed before invoking FocusRequester.")
setting_switch = section("private fun SettingSwitch(", "@Composable\nprivate fun SettingChoice(")
if (
    ".toggleable(" not in setting_switch
    or "interactionSource = null" not in setting_switch
    or "indication = null" not in setting_switch
):
    raise SystemExit("Settings switches must remain tappable without drawing the wide default ripple highlight.")
profile_orb = component_engine[
    component_engine.index("internal fun MilaProfileOrbPreference("):
    component_engine.index("/**", component_engine.index("internal fun MilaProfileOrbPreference("))
]
if "interactionSource = null" not in profile_orb or "indication = null" not in profile_orb:
    raise SystemExit("Profile ORB toggles must suppress the full-control default ripple.")
setting_choice = section("private fun SettingChoice(", "@Composable\nprivate fun SettingAction(")
if "SettingHelpIcon(title, helpText, size = MilaTokens.Space.dp34)" not in setting_choice:
    raise SystemExit("Settings choice rows must retain compact question-mark guides when help text is supplied.")
if (
    ".milaButtonAction(" not in setting_choice
    or '"$title, current value $current. Change $title."' not in setting_choice
):
    raise SystemExit("Settings choice rows must expose the current value and the full-row click as one accessible action.")
action_modifier = design_system[design_system.index("internal fun Modifier.milaButtonAction("):design_system.index("@Composable\ninternal fun milaIconSize(")]
if "semantics(mergeDescendants = true)" not in action_modifier or "onClickLabel = label" not in action_modifier:
    raise SystemExit("Shared UI actions must merge their visible content and explicit click label into one semantic target.")
category_header = section("private fun SettingsCategoryAccordion(", "@Composable\nprivate fun SettingCheckOption(")
if "fontSize = MilaTokens.Type.caption" not in category_header or "lineHeight = MilaTokens.Type.bodySmall" not in category_header:
    raise SystemExit("Settings category summaries must remain legible at the updated compact size.")
if "Icons.Default.Settings" not in general or 'contentDescription = "Settings"' not in general:
    raise SystemExit("General More tools must expose Settings as a header gear.")
if 'item(key = "tool-settings")' in general or 'ToolIconAction("Settings"' in general:
    raise SystemExit("Settings must not be duplicated as a General More tools tile.")
centered_icon_label = section(
    "private fun MilaCenteredIconLabelContent(",
    "@Composable\nprivate fun ProfileToolActionRow("
)
if (
    "horizontalAlignment = Alignment.CenterHorizontally" not in centered_icon_label
    or "padding(horizontal = MilaTokens.Space.dp4, vertical = MilaTokens.Space.dp2)" not in centered_icon_label
    or "Spacer(Modifier.height(MilaTokens.Space.dp2))" not in centered_icon_label
    or "textAlign = androidx.compose.ui.text.style.TextAlign.Center" not in centered_icon_label
    or "MilaIconOrb(" not in centered_icon_label
    or "maxLines = maxLabelLines" not in centered_icon_label
):
    raise SystemExit("Shared action tiles must center their icon and wrap/center labels inside the available width.")
if (
    "MilaCenteredIconLabelContent(" not in actions
    or "height(MilaTokens.Space.dp50)" not in actions
):
    raise SystemExit("Profile More tools action tiles must use the centered icon/label layout and a safe content height.")
orb_renderer = design_system[design_system.index("internal fun MilaIconOrb("):design_system.index("/** Profile identity retains its saved")]
profile_mark = design_system[design_system.index("internal fun ProfileIconMark("):design_system.index("@Composable\ninternal fun MilaOrbActionButton(")]
if (
    "enum class MilaOrbStyle" not in design_system
    or "style = if (orbEnabled) MilaOrbStyle.ORB else MilaOrbStyle.HALO" not in profile_mark
    or "Brush.radialGradient" not in orb_renderer
    or "Brush.sweepGradient" not in orb_renderer
    or ".border(" not in orb_renderer
    or "MilaProfileOrbPreference(" not in source
    or "MilaProfileChip(" not in source
):
    raise SystemExit("Profile and action icons must share one orb engine while preserving per-profile ORB/HALO selection and profile-chip layout.")
if (
    "MilaThemeFactory.colorScheme(" not in source
    or "MilaTokens.Shape.material(" not in source
    or "MilaTokens.Type." not in source
    or "MilaTokens.Space." not in source
    or "Color(0x" in source
    or re.search(r"(?<![A-Za-z0-9_])\d+(?:\.\d+)?\.sp\b", source)
    or "RoundedCornerShape(" in source
    or re.search(r"(?<![A-Za-z0-9_])\d+(?:\.\d+)?\.dp\b", source)
):
    raise SystemExit("Screens must use the centralized Mila theme, color roles, shape, typography and spacing tokens.")
if "Color(0xFFEAF3FF)" in source or "Color(0xFFC6DBFA)" in source:
    raise SystemExit("Search fields must not bypass the active theme with a fixed blue palette.")
dimension_block = design_system[design_system.index("    object Space {"):design_system.index("    object Type {")]
type_block = design_system[design_system.index("    object Type {"):design_system.index("    object Shape {")]
shape_block = design_system[design_system.index("    object Shape {"):design_system.index("internal object MilaThemeFactory")]
palette_block = design_system[design_system.index("    object Colors {"):design_system.index("    object Orb {")]
design_without_dimensions = design_system.replace(dimension_block, "")
if re.search(r"(?<![A-Za-z0-9_])\d+(?:\.\d+)?\.dp\b", design_without_dimensions):
    raise SystemExit("Every shared component size, orb size and corner radius must alias MilaTokens.Space tokens.")
if re.search(r"(?<![A-Za-z0-9_])\d+(?:\.\d+)?\.sp\b", design_system.replace(type_block, "")):
    raise SystemExit("All typography sizes must be declared only in MilaTokens.Type.")
if "RoundedCornerShape(" not in shape_block or "RoundedCornerShape(" in design_system.replace(shape_block, ""):
    raise SystemExit("All Material and component corner shapes must be defined only in MilaTokens.Shape.")
if re.search(r"Color\(0x[0-9A-Fa-f]+\)|Color\.Black|Color\.White", design_system.replace(palette_block, "")):
    raise SystemExit("Semantic ARGB and base colors must be declared only in MilaTokens.Colors.")
dimension_names = set(re.findall(r"\bval (dp[A-Za-z0-9_]+) = [0-9.]+\.dp", design_system))
used_dimension_names = set(re.findall(r"\bMilaTokens.Space\.(dp[A-Za-z0-9_]+)", source + pull_refresh))
missing_dimensions = sorted(used_dimension_names - dimension_names)
if missing_dimensions:
    raise SystemExit("UI references dimension tokens that are not defined: " + ", ".join(missing_dimensions))
type_names = set(re.findall(r"\bval ([A-Za-z][A-Za-z0-9_]*) = [0-9.]+\.sp", type_block))
used_type_names = set(re.findall(r"\bMilaTokens.Type\.([A-Za-z][A-Za-z0-9_]*)", source))
missing_types = sorted(used_type_names - type_names)
if missing_types:
    raise SystemExit("UI references typography tokens that are not defined: " + ", ".join(missing_types))
if (
    "MilaIconOrb(" not in profile
    or "MilaCenteredIconLabelContent(" not in actions
    or ".height(MilaTokens.Space.dp40)" not in profile
    or ".clip(CircleShape)" not in profile
):
    raise SystemExit("Profile categories must remain compact round chips with centered profile icons and labels.")
settings_categories = section("private fun SettingsCategoryAccordion(", "@Composable\nprivate fun SettingCheckOption(")
clear_options = section("private fun SettingCheckOption(", "@Composable\nprivate fun SettingsScreen(")
home_profile = section("private fun ProfileSwitcherButton(", "@Composable\nprivate fun NewTabPage(")
tab_action = section("private fun TabPreviewActionButton(", "@Composable\nprivate fun AddTabCard(")
compact_navigation = section("private fun CompactNavigationAction(", "@Composable\nprivate fun ToolIconAction(")
context_actions = section("private fun ContextMenuActionRow(", "@Composable\nprivate fun SiteInfoSheet(")
site_info = section("private fun SiteInfoSheet(", "@Composable\nprivate fun SitePermissionSheet(")
site_permission = section("private fun SitePermissionSheet(", "@Composable\nprivate fun CloseTabSheet(")
if "MilaIconOrb(" not in settings_categories or "MilaIconOrb(" not in clear_options:
    raise SystemExit("Settings category and clear-data content icons must use the shared refraction well.")
if "MilaIconOrb(" not in home_profile or "MilaIconOrb(" not in tab_action:
    raise SystemExit("Home profile and tab-card content icons must use the shared refraction well.")
if (
    "horizontalArrangement = Arrangement.Center" not in compact_navigation
    or "verticalAlignment = Alignment.CenterVertically" not in compact_navigation
    or "heightIn(min = MilaTokens.Space.dp42)" not in compact_navigation
    or "MilaPillAction(" not in context_actions
    or "height = MilaTokens.Control.compactActionHeight" not in context_actions
    or "horizontalArrangement = Arrangement.Center" not in component_engine
    or "verticalAlignment = Alignment.CenterVertically" not in component_engine
):
    raise SystemExit("Navigation actions and compact context-menu actions must use centered icon/label groups and the shared compact hit-area control.")
if "MilaIconOrb(" not in site_info or "MilaIconOrb(" not in site_permission:
    raise SystemExit("Site information and permission content must use the shared refraction well.")
profile_manager_action = section(
    "private fun ProfileManagerActionButton(",
    "@Composable\nprivate fun TabSelectionOrb("
)
tool_action = section(
    "private fun ToolIconAction(",
    "@Composable\nprivate fun ProfileManagerActionButton("
)
add_tab_card = section(
    "private fun AddTabCard(",
    "@Composable\nprivate fun ProfileEditorSheet("
)
if (
    "Row(" not in profile_manager_action
    or "horizontalArrangement = Arrangement.Center" not in profile_manager_action
    or "verticalAlignment = Alignment.CenterVertically" not in profile_manager_action
    or "MilaTokens.Control.compactActionHeight" not in profile_manager_action
    or "MilaTokens.Control.actionHeight" not in profile_manager_action
):
    raise SystemExit("Profile Edit/Add/Delete/New tab and editor actions must keep a compact centered icon/label row.")
if (
    "Row(" not in tool_action
    or "horizontalArrangement = Arrangement.Center" not in tool_action
    or "heightIn(min = MilaTokens.Space.dp48)" not in tool_action
    or "TextAlign.Center" not in tool_action
    or "Alignment.CenterEnd" not in tool_action
    or 'contentDescription = "$label guide"' not in tool_action
    or "Icons.AutoMirrored.Filled.ArrowForward" in tool_action
):
    raise SystemExit("More tools items must keep compact centered icon/label rows and a separate guide control without a trailing arrow.")
if (
    add_tab_card.count("horizontalAlignment = Alignment.CenterHorizontally") != 2
    or add_tab_card.count("TextAlign.Center") != 4
):
    raise SystemExit("The compact and spacious New tab cards must center their icon and both labels.")
tab_preview_actions = section("private fun TabPreviewActionButton(", "@Composable\nprivate fun AddTabCard(")
new_tab_cards = section("private fun AddTabCard(", "@Composable\nprivate fun ProfileEditorSheet(")
context_sheet = section("private fun PageContextMenuSheet(", "@Composable\nprivate fun FindSheet(")
empty_state = source[source.index("private fun EmptyState("):]
if "MilaIconOrb(" not in new_tab_cards:
    raise SystemExit("New Tab cards must use the shared refraction icon.")
if "MilaIconOrb(" not in tab_preview_actions or "MilaIconOrb(" not in empty_state:
    raise SystemExit("Tab preview actions and empty states must use the shared refraction icon.")
if "MilaIconOrb(" not in context_sheet:
    raise SystemExit("Context menu category and action icons must use the shared refraction icon.")
profile_editor = source[source.index("private fun ProfileEditorSheet("):source.index("private fun SettingsCategoryAccordion(")]
if profile_editor.count("ProfileEditorPickerPill(") != 4 or 'expandedProfilePicker == "pill-gradient"' not in profile_editor:
    raise SystemExit("Profile editor must expose four compact, expandable pills including Pill gradient.")
if "expandedProfilePicker == \"icons\"" not in profile_editor or "expandedProfilePicker == \"colors\"" not in profile_editor or "expandedProfilePicker == \"group-icons\"" not in profile_editor:
    raise SystemExit("Profile icon, profile color and group icon must remain independently expandable.")
if "profileDraftOmniboxLoadingStyle" not in profile_editor or "pageLoadingStyleOptions" not in profile_editor:
    raise SystemExit("Omnibox loading fill choices must live inside the profile-owned Pill gradient panel.")
loading_fill_panel = profile_editor.split('AnimatedVisibility(visible = expandedProfilePicker == "pill-gradient")', 1)[1].split('AnimatedVisibility(visible = expandedProfilePicker == "colors")', 1)[0]
if (
    "Arrangement.spacedBy(MilaTokens.Space.dp8)" not in loading_fill_panel
    or "Arrangement.spacedBy(MilaTokens.Space.dp8, Alignment.CenterHorizontally)" not in loading_fill_panel
    or "pageLoadingStyleOptions.forEach { style ->" not in loading_fill_panel
):
    raise SystemExit("Pill gradient, Mila accent and Minimal controls must have clear horizontal and vertical spacing.")
if "profileDraftGroupIconKey" not in profile_editor or "Choose group icon" not in profile_editor:
    raise SystemExit("Profile editor must expose an icon-only group icon picker.")
if "MilaProfileOrbPreference(" not in profile_editor or "profileDraftIconOrbEnabled" not in profile_editor:
    raise SystemExit("Profile editing must retain its per-profile ORB/HALO preference.")
if "MilaProfileChip(" not in profiles_sheet or "orbEnabled = profile.iconOrbEnabled" not in profiles_sheet:
    raise SystemExit("The profile selector must be a reusable chip and honor each profile's saved orb appearance.")
if "orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true" not in source:
    raise SystemExit("Active profile group and tab icons must honor the active profile's saved orb appearance.")
if "TabGroupSwitcher(" not in source or "controller.switchToTabGroup(name)" not in source:
    raise SystemExit("The browser must expose a working quick switcher for the current profile's groups.")
appearance = section("private fun AppearanceSettingsContent(", "private fun ScriptsScreen(")
if "pageLoadingStyleOptions" in appearance or "controller.updatePageLoadingStyle(it)" in appearance:
    raise SystemExit("Omnibox loading style must be profile-owned, not an Appearance-wide setting.")
if '"Dynamic palette"' not in appearance or "controller::updateDynamicPalette" not in appearance:
    raise SystemExit("Appearance must retain the separate app-wide Dynamic palette control.")
if "profileDraftOmniboxLoadingStyle" not in profile_editor or "pageLoadingStyleOptions" not in profile_editor:
    raise SystemExit("Profile creation/editing must persist the selected omnibox loading fill.")
if "controller.showTabGroupInOmnibox" not in appearance or "controller::updateShowTabGroupInOmnibox" not in appearance:
    raise SystemExit("Appearance must provide a working toggle for the omnibox group icon.")
new_tab = section("private fun NewTabPage(", "private fun AddressToolbar(")
if "TabGroupSwitcher(" in new_tab:
    raise SystemExit("The group icon must not appear on Home or New Tab.")
if (
    "SearchField(" not in new_tab
    or "ProfileSwitcherButton(controller)" not in new_tab
    or "TabsCounterButton(" not in new_tab
    or "NewTabPageEntryRow" in source
    or "Recently visited" in new_tab
    or 'label = "History"' in new_tab
    or 'label = "Tabs"' in new_tab
    or 'label = "Downloads"' in new_tab
):
    raise SystemExit("Home must remain a clean profile/tabs header and centered search surface without shortcuts or visited-page content.")
if (
    "inPreferredConfig = android.graphics.Bitmap.Config.RGB_565" not in source
    or "delay(750)" in source
    or "captureRecentlyClosedWebViewStateAsync(tabId, closingWebView!!)" not in controller
    or "Parcel serialization and disk writes are kept off the UI thread." not in controller
):
    raise SystemExit("Tab previews, tab-close state persistence and Downloads updates must avoid repeat UI-thread work.")
if (
    "profiles.forEach { profileDownloadEngine(it.id) }" in controller
    or "loadDownloads()" in controller
    or "fun refreshDownloadsForProfile(profileId: String)" not in controller
):
    raise SystemExit("Profile Fetch engines must initialize on demand, not block browser startup.")
if (
    "private fun persistHistory(synchronous: Boolean = false)" not in controller
    or "historyPersistenceJob = ioScope.launch" not in controller
    or "currentCoroutineContext().ensureActive()" not in controller
    or "persistHistory(synchronous = true)" not in controller
):
    raise SystemExit("Browsing history must be serialized off the UI thread, coalesce superseded writes, and flush on shutdown.")

if (
    "pendingWebViewMaterializations" not in controller
    or "host.postOnAnimation" not in controller
    or "scheduleWebViewDestroy(tabId, closingWebView)" not in controller
    or "pendingRecentlyClosedRestoreTabIds" not in controller
):
    raise SystemExit("Tab selection must defer first-time WebView construction, tab closure must defer renderer teardown, and rapid recently-closed restores must retain session state.")
if (
    "shouldDetachInactiveWebViewFromHost(tabId, resolvedSelectedId)" not in controller
    or "shouldDetachInactiveWebViewFromHost(" not in models
    or "inactiveRetainedWebViewsDetachWithoutDestroyingTheirDocuments" not in materialization_tests
):
    raise SystemExit("Inactive tabs/profiles must detach their Views from the active host while retaining the same WebView document and renderer instance.")
address_toolbar = section("private fun AddressToolbar(", "private fun TabsCounterButton(")
if "AddressToolbarLoadingFill(" not in address_toolbar or "controller.activeOmniboxLoadingStyle" not in address_toolbar:
    raise SystemExit("Page loading progress must render inside the configured omnibox.")
refresh_layout = (ROOT / "app/src/main/java/com/milagro/browser/MilaPullRefreshLayout.kt").read_text(encoding="utf-8")
refresh_tests = (ROOT / "app/src/test/java/com/milagro/browser/MilaPullRefreshDragStateTest.kt").read_text(encoding="utf-8")
morph_indicator = (ROOT / "app/src/main/java/com/milagro/browser/MilaPullRefreshIndicator.kt").read_text(encoding="utf-8")
app_gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
if (
    "MilaPullRefreshLayout(" not in source
    or "milaPullRefreshIndicatorSyncFraction(isRefreshing: Boolean, pullIndicatorOwned: Boolean)" not in refresh_layout
    or "pullIndicatorOwned = pullRefreshActive && showWebPage" not in source
    or "MilaPullRefreshMorphIndicator(" not in source
    or "onPullProgress = pullIndicatorState::updateDistanceFraction" not in source
    or "class MilaPullRefreshIndicatorState" not in morph_indicator
    or "ContainedLoadingIndicator(" not in morph_indicator
    or "ExperimentalMaterial3ExpressiveApi" not in morph_indicator
    or "progress = { state.distanceFraction }" not in morph_indicator
    or "milaPullRefreshIndicatorOffsetDp(progress)" not in morph_indicator
    or ".graphicsLayer {" not in morph_indicator
    or "MILA_PULL_REFRESH_THRESHOLD_DP = 80f" not in refresh_layout
    or "controller.isPullRefreshActive" not in source
    or "controller.pullToRefresh()" not in source
    or "refreshing = controller.pageRefreshActive" not in source
    or "private val onRefresh: () -> Boolean" not in refresh_layout
    or "if (!refreshAccepted)" not in refresh_layout
    or "fun pullToRefresh(): Boolean" not in controller
    or "FrameLayout(context)" not in refresh_layout
    or "MilaMorphIndicatorView(context)" in refresh_layout
    or "onPullProgress(gesture.displayFraction)" not in refresh_layout
    or "MotionEvent.ACTION_MOVE" not in refresh_layout
    or "gesture.shouldIntercept(" not in refresh_layout
    or "contentHost.translationY" in refresh_layout
    or "contentHost.layout(" in refresh_layout
    or "requestDisallowInterceptTouchEvent(" not in refresh_layout
    or "MILA_PULL_REFRESH_VERTICAL_DOMINANCE = 1.73f" not in refresh_layout
    or "shouldIgnoreMilaPullRefreshDisallowIntercept(" not in refresh_layout
    or "WebViewDisallowInterceptCannotBlockTheAsynchronousPageBoundaryProbe" not in refresh_tests
    or "refreshRequiresClearVerticalDominanceNotADiagonalSwipe" not in refresh_tests
    or "SwipeRefreshLayout" in refresh_layout
    or "androidx.swiperefreshlayout" in app_gradle
    or "expressiveIndicatorStateTracksPullOvershootAndReturnsToIdle" not in refresh_tests
):
    raise SystemExit("Pull-to-refresh must use Material 3 Expressive's contained morph, track native WebView drag progress, arbitrate top-edge gestures, and keep the WebView viewport stationary.")
pull_probe_start = controller.index("private const val MILA_PULL_REFRESH_PROBE_SCRIPT")
pull_probe_end = controller.index('""".trimIndent()', pull_probe_start)
pull_probe = controller[pull_probe_start:pull_probe_end]
indicator_semantics = morph_indicator[
    morph_indicator.index(".semantics(mergeDescendants = true)"):
    morph_indicator.index("val indicatorModifier")
]
if (
    "if (contentConsumedThisGesture) return;" not in pull_probe
    or "if (!contentConsumedThisGesture &&" not in pull_probe
):
    raise SystemExit("Pull-refresh probe must skip per-touchmove ancestor/computed-style checks after page content consumed the gesture.")
if "state.distanceFraction" in indicator_semantics:
    raise SystemExit("Pull-refresh drag progress must not invalidate accessibility semantics on every MotionEvent.")
if "AnimatedContent(" in section("private fun ProfilesSheet(", "@Composable\nprivate fun SharedSheetContent("):
    raise SystemExit("The pull-refresh morph must remain on the browser surface, not the tabs toolbar.")
refresh_test = smoke_test.split("# A single valid upward swipe", 1)[1].split("# Verify the complete in-memory identity", 1)[0]
if (
    "refresh_token_before_upward" not in refresh_test
    or "input swipe" not in refresh_test
    or "refresh_token_after_upward" not in refresh_test
    or "tab-live-refresh-upward-negative.png" not in refresh_test
    or "input motionevent" in smoke_test
    or "refresh_reverse_token" in smoke_test
):
    raise SystemExit("The emulator test must verify that a real upward swipe does not trigger pull-to-refresh and must not synthesize split touch events.")
if (
    "input swipe" not in smoke_test
    or "refresh_token_after" not in smoke_test
    or "Pull-to-refresh committed" not in smoke_test
):
    raise SystemExit("The emulator test must retain a positive downward pull-to-refresh document reload check.")
if (
    "refresh_token_before_upward" not in feature_smoke_test
    or "refresh_token_after_upward" not in feature_smoke_test
    or "tab-live-refresh-upward-negative.png" not in feature_smoke_test
    or "tab-live-refresh-morph-midpoint.png" not in feature_smoke_test
    or "Pull-to-refresh committed:" not in feature_smoke_test
    or 'state["page_loads"] == 2' not in feature_smoke_test
):
    raise SystemExit("The feature emulator test must prove upward swipes do not refresh and a downward top-edge pull displays the morph and commits exactly one reload.")
if (
    'tap_node "$OUT/tabs-group-delete-menu.xml" text "Delete group"' not in smoke_test
    or "group_member_tabs" not in smoke_test
    or "tabs-group-deleted.png" not in smoke_test
    or 'content-desc="Keep"' in smoke_test
    or "tabs-keep-confirmation" in smoke_test
):
    raise SystemExit("The emulator test must verify group deletion preserves its tabs and must not require the removed Keep action.")
if "shouldDismissAddressEditorOnGesture(" not in source or "shouldDismissAddressEditorOnGesture(maximumMovePx" not in models:
    raise SystemExit("Omnibox editing must remain stable during a drag/swipe gesture.")
if "cachedLongPressEditable" not in controller or "isEditableTarget = cachedLongPressEditable" not in controller:
    raise SystemExit("Custom page long-press must reject editable DOM targets.")
if "shouldUseCustomWebContextMenuForTarget(" not in controller:
    raise SystemExit("Custom page long-press must use positive link/image/video target detection.")
if "TabGroupBadge(" not in source or "TabGroupSectionHeader(" in source or '"Ungrouped"' in source:
    raise SystemExit("Grouped tabs must keep their icon badges without duplicate count/line headers or an ungrouped heading.")
if "groupIconFor(controller.activeProfileId" not in source:
    raise SystemExit("Group cards, filters and the omnibox must use each group's saved icon.")
if "ProfileIconMark(" not in profile_editor:
    raise SystemExit("Profile icon picker must render with the shared Mila profile orb.")
if "ProfileIconMark(" not in source[source.index("private fun DownloadsScreen("):source.index("private fun formatDownloadEta(")]:
    raise SystemExit("Downloads profile chips must use the shared Mila profile orb.")
history = section("private fun HistoryVisitRow(", "private fun ReadingListScreen(")
if "Remove from history" not in history or "History actions for $title" not in history:
    raise SystemExit("History row actions must be available through the item menu.")
screen_header = section("private fun ScreenHeader(", "private fun settingIconFor(")
action_button = section("private fun MilaIconActionButton(", "@Composable\nprivate fun MilaAnimatedVisibility(")
if (
    "MilaIconActionButton(" not in screen_header
    or "Icons.AutoMirrored.Filled.ArrowBack" not in screen_header
    or "MilaIconOrb(" not in action_button
):
    raise SystemExit("Library screen headers must delegate to the shared accessible neutral Mila action button.")
scripts = section("private fun ScriptsScreen(", "@Composable\nprivate fun BookmarksScreen(")
bookmarks = section("private fun BookmarksScreen(", "@Composable\nprivate fun HistoryVisitRow(")
reading = section("private fun ReadingListScreen(", "@Composable\nprivate fun ReaderModeScreen(")
downloads_toolbar = section("private fun DownloadsScreen(", "private fun formatDownloadEta(")
if "MilaIconOrb(" not in scripts or "MilaIconOrb(" not in bookmarks or "MilaIconOrb(" not in reading:
    raise SystemExit("Legacy Scripts, Bookmarks and Reading List actions must use the shared Mila orb style.")
if "MilaIconOrb(" not in downloads_toolbar or "bytesSummary" not in downloads_toolbar:
    raise SystemExit("Downloads toolbar and manager rows must use the current Mila action and telemetry treatment.")
if 'contentDescription = "Remove $title"' in history:
    raise SystemExit("History must not show the old dedicated trash button.")
if "historySectionTitle" not in history or "groupedHistory" not in history:
    raise SystemExit("History must render the visit list in date groups.")
if (
    "Brush.linearGradient(" not in history
    or "profileAccent.copy(alpha = if (isSelected) 0.40f else 0.16f)" not in history
    or "selectionMode" not in history
    or "selectedHistoryIds" not in history
    or "controller.removeHistoryEntries(selectedHistoryIds.toList())" not in history
    or "if (selectionMode) onToggleSelection() else onOpen()" not in history
    or ".combinedClickable(" not in history
    or "onLongClick = { if (selectionMode) onToggleSelection() else onStartSelection() }" not in history
):
    raise SystemExit("History must use compact profile-accent rows, tap-only navigation, multi-selection and undoable bulk deletion.")
downloads = section("private fun DownloadsScreen(", "private fun formatDownloadEta(")
if "Brush.linearGradient(" not in downloads or "downloadProfileAccent.copy(alpha = 0.24f)" not in downloads:
    raise SystemExit("Downloads entries must use the current profile-accent gradient card treatment.")
if "downloadDisplayName(item.title)" not in downloads or "fileExtension" not in downloads:
    raise SystemExit("Downloads must display the file title and its real extension in separate compact labels.")
if "Uri.parse(item.url).host" in downloads or "transferDetails" in downloads or "item.status.uppercase(Locale.ROOT)" in downloads:
    raise SystemExit("Downloads rows must not show URL hosts, transfer-detail paragraphs, or a text status badge.")
if "bytesSummary" not in downloads or "speedSummary" not in downloads or "etaSummary" not in downloads:
    raise SystemExit("Downloads must keep byte totals, transfer speed and ETA when available.")
if "formatDownloadBytes(item.downloadedBytes)" not in downloads or "formatDownloadBytes(item.totalBytes)" not in downloads:
    raise SystemExit("Downloads must show transferred and total byte amounts.")
if "formatDownloadEta(it)" not in downloads:
    raise SystemExit("Downloads must show ETA when the transfer manager supplies it.")
tabs_manager = section("private fun ProfilesSheet(", "@Composable\nprivate fun SharedSheetContent(")
if '"Select tabs"' not in tabs_manager or '"Select all"' not in tabs_manager:
    raise SystemExit("Profile Manager Select must open a working selection panel.")
if '"Recently closed"' not in tabs_manager or "available to restore" not in tabs_manager:
    raise SystemExit("Profile Manager Recently Closed must have its own restore content.")
search_start = tabs_manager.index("AnimatedVisibility(visible = tabSearchExpanded)")
search_end = tabs_manager.index("if (!showRecentlyClosed && groupNames.isNotEmpty())", search_start)
search_panel = tabs_manager[search_start:search_end]
selection_start = tabs_manager.index("if (selectionMode && !showRecentlyClosed)")
selection_end = tabs_manager.index("if (visibleTabs.isEmpty())", selection_start)
selection_panel = tabs_manager[selection_start:selection_end]
recent_label = tabs_manager.index('"Recently closed"')
recent_start = tabs_manager.rfind("if (showRecentlyClosed) {", 0, recent_label)
recent_panel = tabs_manager[recent_start:selection_start]
tab_grid = tabs_manager[selection_end:]
selection_actions = section("private fun TabSelectionAction(", "private fun TabsManagerScreen(")
if (
    "modifier: Modifier = Modifier" not in selection_actions
    or "height(MilaTokens.Space.dp48)" not in selection_actions
    or "MilaCenteredIconLabelContent(" not in selection_actions
    or "Modifier.weight(1f)" not in selection_panel
):
    raise SystemExit("Selected-tab actions must be equal-width controls with centered icons and labels that fit their hit areas.")
if (
    "Icons.Default.Search" not in search_panel
    or "tint = profileAccent" not in search_panel
    or "cursorBrush = SolidColor(profileAccent)" not in search_panel
    or "value = tabSearchQuery" not in search_panel
    or "onValueChange = { tabSearchQuery = it }" not in search_panel
):
    raise SystemExit("Profile Manager Search must keep its profile-colored search field and live filtering input.")
if (
    not re.search(r"\bIcon\s*\(\s*Icons\.Default\.Check", selection_panel)
    or re.search(r"MilaIconOrb\s*\(\s*Icons\.Default\.Check", selection_panel)
    or '"Select tabs"' not in selection_panel
    or '"Select all"' not in selection_panel
):
    raise SystemExit("Profile Manager's summary check must be a plain glyph while its selection controls remain functional.")
tab_selection_orb = section("private fun TabSelectionOrb(", "private fun TabSelectionAction(")
if "MilaIconOrb(" not in tab_selection_orb:
    raise SystemExit("Individual selected tab checkmarks must remain inside Mila orbs.")
if "MilaCenteredIconLabelContent(" not in selection_actions or "TabSelectionAction(" not in selection_panel:
    raise SystemExit("Select action tiles must keep the shared profile-colored centered icon/label treatment.")
if "enabled = bookmarkableSelectedTabCount > 0" not in profiles_sheet or "enabled = shareableSelectedTabCount > 0" not in profiles_sheet:
    raise SystemExit("Selected-tab Save and Share must be disabled when none of the selected tabs can be acted on.")
group_dialog_start = profiles_sheet.index("if (groupDialogVisible)")
group_dialog_end = profiles_sheet.index("deleteConfirmation?.let", group_dialog_start)
group_dialog = profiles_sheet[group_dialog_start:group_dialog_end]
group_dialog_contracts = (
    (r'Text\s*\(\s*"Group selected tabs"', "Group selected tabs heading"),
    (r'"Use an existing group"', "existing-group selector"),
    (r'enabled\s*=\s*groupNameDraft\.isNotBlank\(\)', "disabled empty-name validation"),
    (r'Text\s*\(\s*"Ungroup"', "Ungroup action"),
)
for pattern, label in group_dialog_contracts:
    if not re.search(pattern, group_dialog):
        raise SystemExit("Selected-tab Group dialog is missing " + label + ".")
dialog_component = section("private fun MilaCompactDialog(", "\nprivate fun profileGlyph(")
if (
    "shape: androidx.compose.ui.graphics.Shape = milaCorner(MilaTokens.Layout.Dialog.cornerRadius)" not in dialog_component
    or "val cornerRadius = MilaTokens.Space.dp24" not in design_system
    or "val verticalPadding = MilaTokens.Space.dp10" not in design_system
    or "val contentGap = MilaTokens.Space.dp8" not in design_system
    or "HorizontalDivider(" not in dialog_component
    or 'contentDescription = "Done"' in dialog_component
    or "dismissButton?.invoke()" not in dialog_component
    or "confirmButton()" not in dialog_component
    or "Icons.Default.Close" in dialog_component
    or "MilaThemeFactory.profileOverlay(" not in dialog_component
):
    raise SystemExit("Compact dialogs must preserve explicit footer confirmation/cancellation and must not silently dismiss from a header checkmark.")
if 'if (!controller.privateMode)' not in selection_panel:
    raise SystemExit("Private Mode must not offer profile-persistent Group, Save or Keep actions.")
if "MilaIconOrb(" not in recent_panel or '"RESTORE"' not in recent_panel or "available to restore" not in recent_panel or "Restore most recently closed tab" not in recent_panel or "milaButtonAction(" not in recent_panel:
    raise SystemExit("Recently Closed must expose a working restore action, not a decorative label.")
if "isRecentlyClosed = recentlyClosedItem" not in tab_grid or "controller.reopenRecentlyClosedTab(tab.id)" not in tab_grid:
    raise SystemExit("Recently Closed cards must keep their explicit restore behavior.")
if "title," not in history or "host.ifBlank { item.url }" not in history:
    raise SystemExit("History rows must show both the page title and its host.")
if "tint = profileAccent" not in source:
    raise SystemExit("Profile editor lost its accent-colored profile glyphs.")
if "tint = Color(profile.accent)" not in source:
    raise SystemExit("Downloads lost its per-profile icon tint.")
if "tint = accent," not in source:
    raise SystemExit("Profiles list lost its per-profile icon tint.")
home_profile_switcher = source[source.index("private fun ProfileSwitcherButton("):source.index("private fun NewTabPage(")]
if (
    "if (privateMode)" not in home_profile_switcher
    or "ProfileIconMark(" not in home_profile_switcher
    or "tint = accent," not in home_profile_switcher
    or "tint = MaterialTheme.colorScheme.primary" not in home_profile_switcher
):
    raise SystemExit("Home profile switcher must tint its saved profile glyph with the profile accent and retain the Private-mode app accent.")
palette_getter = controller_section("val activePaletteIndex: Int", "val activeToolbarDensity:")
palette_setter = controller_section("fun setPalette(value: Int)", "fun updateSearchEngine(value: String)")
if "paletteIndex.coerceIn(0, milaPalettes.lastIndex)" not in palette_getter or "activeProfile" in palette_getter:
    raise SystemExit("Settings palette selection must remain app-wide and independent of the selected profile.")
if "updateProfile(" in palette_setter:
    raise SystemExit("Changing general Mila colors must not overwrite the active profile's saved accent.")
if "val baseAccent = Color(globalPaletteAccent)" not in source:
    raise SystemExit("App surfaces are not using the general Mila palette.")
if "screenScheme = if (controller.screen == MilaScreen.SETTINGS) scheme else profileScheme" not in source:
    raise SystemExit("Profile-owned screens must use their profile accent while Settings retains general Mila colors.")
if "MilaThemeFactory.withAccent(scheme, profileAccent)" not in source or "MilaThemeFactory.withAccent(" not in source[source.index("private fun DownloadsScreen("):]:
    raise SystemExit("Scoped profile accent themes must use the same shared Material 3 accent-role helper.")
if "matchingSettingsCategories(filter, searchableSettingsGroups)" not in source:
    raise SystemExit("Settings search must use exact multi-word setting matches to prefer the true owning category.")
if "expandedCategory = matchingCategories.singleOrNull()" not in source:
    raise SystemExit("Settings search must clear stale expanded categories for multi-match and no-match queries.")
if "exactPhraseMatches.ifEmpty" not in models or "matchingSettingsCategories(" not in models:
    raise SystemExit("The Settings search resolver is missing exact setting-name prioritization.")
settings_root = section("private fun SettingsScreen(", "private fun AppearanceSettingsContent(")
expected_order = ['title = "Appearance"', 'title = "Search & home"', 'title = "Browsing & websites"', 'title = "Privacy & security"', 'title = "Performance"', 'title = "About"']
positions = [settings_root.find(label) for label in expected_order]
if any(position < 0 for position in positions) or positions != sorted(positions):
    raise SystemExit("Settings categories must be ordered Appearance, Search, Browsing, Privacy, Performance, About.")
search_index = settings_root[settings_root.index("val searchableSettingsGroups = remember {"):settings_root.index("val matchingCategories")]
required_search_labels = ("website icon", "downloaded files", "offline reading list", "reader theme light dark")
if any(label not in search_index.lower() for label in required_search_labels):
    raise SystemExit("Settings search index is missing one or more visible control labels.")
appearance_search_index = section('"Appearance" to listOf(', '"Search & home" to listOf(')
search_home_index = section('"Search & home" to listOf(', '"Browsing & websites" to listOf(')
removed_home_search_labels = ("quick links", "saved pages", "recently visited", "new tab density")
if any(label in search_home_index.lower() for label in removed_home_search_labels):
    raise SystemExit("Search & home must not index removed Home shortcuts or saved/recent-page sections.")
if any(label in appearance_search_index.lower() for label in removed_home_search_labels):
    raise SystemExit("Appearance search index still owns removed Home content controls.")
if "initialMilaThemeMode(" not in models or "prefs.contains(\"darkMode\")" not in controller:
    raise SystemExit("Fresh installs must use System while legacy dark-mode preferences remain compatible.")
restore = controller_section("fun restoreToolbarDefaults()", "/** Toolbar/New Tab overflow")
restore_defaults = (
    'updateThemeMode("System")',
    "updateDynamicPalette(false)",
    "paletteIndex = 0",
    'updateAccentStrength("Strong")',
    "setPreviews(true)",
    "updateHomeQuickLinks(true)",
    "updateHomeSavedPages(true)",
    "updateHomeRecentPages(true)",
    'updateNewTabDensity("Compact")',
    'updateInterfaceDensity("Compact")',
    'updateActionLabelMode(DEFAULT_ACTION_LABEL_MODE)',
    'updateIconSizeMode("Small")',
    'updateCornerStyle("Rounded")',
    "updateReducedMotion(true)",
    "updateReduceBlur(false)",
    'updateTabPreviewSize("Compact")',
    'updateToolbarDensity("Compact")',
    'updateToolbarPosition("Top")',
    'updateAddressDisplayMode("Page title")',
    "setToolbarGradient(0)",
    "updateToolbarShowBack(false)",
    "updateToolbarShowPageIcon(false)",
    "updateToolbarShowReload(false)",
    "updateToolbarShowHome(true)",
    "updateToolbarShowTabs(true)",
    "updatePageCacheEnabled(true)",
    "updateSwipeToRefreshEnabled(true)"
)
if any(value not in restore for value in restore_defaults):
    raise SystemExit("Restore appearance defaults is missing one or more app, New Tab, toolbar, motion or browser-layout defaults.")
if "setPalette(" in restore or "updateProfile(" in restore:
    raise SystemExit("Restoring global appearance must not overwrite any profile accent.")
if 'persistSetting("toolbarShowBack", toolbarShowBack)' not in restore or 'persistSetting("toolbarShowHome", toolbarShowHome)' not in restore:
    raise SystemExit("Toolbar reset must persist matching global fallbacks for older profiles.")
if "SettingCheckOption(" not in source or 'SettingCheckOption("History"' not in source:
    raise SystemExit("Clear browsing data must use the Mila-styled checkable option rows.")
if "searchFocusRequester.requestFocus()" not in source or "searchKeyboardController?.show()" not in source:
    raise SystemExit("Settings search must focus its field and open the keyboard when activated.")
if ".toggleable(" not in source or "Checkbox(checked = checked, onCheckedChange = null)" not in source:
    raise SystemExit("Clear-data option rows must expose one accessible toggle control each.")
setting_switch = section("private fun SettingSwitch(", "@Composable\nprivate fun SettingChoice(")
if ".toggleable(" not in setting_switch or "MilaSwitchControl(checked = checked, onCheckedChange = null, enabled = enabled)" not in setting_switch:
    raise SystemExit("Settings switches must expose one accessible full-row toggle through the shared switch engine, not duplicate nested switch controls.")
if "SettingHelpIcon(title, helpText, size = MilaTokens.Layout.Settings.helpActionSize)" not in setting_switch or "val helpActionSize = MilaTokens.Space.dp34" not in design_system:
    raise SystemExit("Settings switches must retain compact question-mark guides when help text is supplied.")
if (
    "MilaSwitchControl(" not in source
    or re.search(r"(?<!Mila)\bSwitch\s*\(", source)
    or "SwitchDefaults.colors(" not in component_engine
):
    raise SystemExit("Every switch control must use the single themed Mila switch engine.")
if (
    "MilaDialogSurface(" not in source
    or "MilaInputSurface(" not in source
    or "MilaTokens.Layout.Profile." not in source
    or "MilaTokens.Layout.Settings." not in source
):
    raise SystemExit("Profile, Settings, dialog and omnibox layouts must use named layout presets over shared component engines.")
if (
    "if (checked)" not in setting_switch
    or "surfaceVariant.copy(alpha = 0.30f)" not in setting_switch
    or "surfaceVariant.copy(alpha = 0.20f)" not in setting_switch
    or "accent.copy(alpha = 0.18f)" not in setting_switch
):
    raise SystemExit("Settings switches must accent enabled values while preserving neutral grey for disabled values.")
if ".clickable(enabled = enabled, role = Role.Switch)" in setting_switch:
    raise SystemExit("Settings switches still expose duplicate nested click semantics.")
tab_card = section("private fun TabPreviewCard(", "@Composable\nprivate fun TabPreviewActionButton(")
tab_selection_orb = section("private fun TabSelectionOrb(", "@Composable\nprivate fun TabSelectionAction(")
if "TabSelectionOrb(" not in tab_card or "Checkbox(" in tab_card:
    raise SystemExit("Both tab preview layouts must use the orb-backed selection control.")
if "MilaIconOrb(" not in tab_selection_orb or "Icons.Default.Check" not in tab_selection_orb:
    raise SystemExit("Selected tab checkmarks must render inside the shared Mila icon orb.")
controller_web_profiles = controller_section("private fun loadProfiles()", "private fun loadTabs()")
if "normalizeProfileWebStoreNames(restored)" not in controller_web_profiles or 'iconOrbEnabled = o.optBoolean("iconOrb", true)' not in controller_web_profiles:
    raise SystemExit("Restored profiles must repair blank/duplicate WebView stores and restore the icon-orb preference.")
controller_tabs = controller_section("private fun loadTabs()", "private fun loadCollections()")
if 'BrowserTab(o.getString("id"), profile, webNameFor(profile)' not in controller_tabs:
    raise SystemExit("Restored tabs must use their owning profile's WebView store, not a stale tab-level name.")
if (
    "ProfileStore.getInstance().getOrCreateProfile(owningStoreName)" not in controller
    or "WebViewCompat.setProfile(view, namedProfile.name)" not in controller
    or "WebViewCompat.getProfile(view).name" not in controller
    or "webProfileAssignmentMatches(owningStoreName, assignedStoreName)" not in controller
):
    raise SystemExit("WebViews must attach to the verified owning profile store and confirm the assigned WebView profile before navigation.")
if (
    "setRendererPriorityPolicy(" in controller
    or "override fun onRenderProcessGone(" not in controller
    or "private fun pauseWebViewRenderer(" not in controller
    or "private fun resumeWebViewRenderer(" not in controller
    or ".pauseTimers(" in controller
    or ".resumeTimers(" in controller
):
    raise SystemExit(
        "Retained WebViews must use Android's default IMPORTANT renderer priority, "
        "recover renderer loss, and pause/resume only the selected WebView instance "
        "without process-global timers."
    )
if 'contentDescription = if (isSelected) "Deselect tab" else "Select tab"' not in tab_selection_orb:
    raise SystemExit("The tab selection orb must expose the correct selected/unselected accessibility action.")
if ".toggleable(" not in tab_selection_orb or "role = Role.Checkbox" not in tab_selection_orb:
    raise SystemExit("The tab selection orb must retain accessible checkbox interaction semantics.")
selection_header_control = profiles_sheet.split('Icons.Default.Check', 1)[0].rsplit('MilaOrbActionButton(', 1)[-1] + 'Icons.Default.Check'
orb_action = design_system[design_system.index("internal fun MilaOrbActionButton("):]
if "Icons.Default.Check" not in selection_header_control or "MilaIconOrb(" not in orb_action or ".clip(CircleShape)" not in orb_action or ".milaButtonAction(" not in orb_action:
    raise SystemExit("The Profiles selection-mode toolbar check must remain an accessible bordered Mila orb action.")
if "val pageTitle = tab.title.trim().takeIf" not in tab_card or "val previewTitle = pageTitle ?: domain" not in tab_card:
    raise SystemExit("Tab previews must resolve the real page title independently from the website domain.")
if "Preview of $previewTitle ($domain)" not in tab_card or "fontSize = MilaTokens.Type.tiny" not in tab_card:
    raise SystemExit("Tab previews must expose the real title in semantics and visible card content.")
if "pageTitle?.let" not in tab_card:
    raise SystemExit("Tab previews must display the page title alongside the domain.")
if (
    "val tabActionTint = MaterialTheme.colorScheme.primary" not in tab_card
    or tab_card.count("tint = tabActionTint") != 6
    or tab_card.count("TabSelectionOrb(") != 2
    or tab_card.count("TabPreviewActionButton(") != 4
):
    raise SystemExit("Both tab-card layouts must tint their selection orb, bookmark and close/restore actions with the active profile color.")
toast_host = section(
    "@Composable\nprivate fun MilaFeedbackHosts(",
    "@Composable\nprivate fun MilaFloatingFeedback("
)
feedback = section("private fun MilaFloatingFeedback(", "@Composable\nprivate fun OmniboxLoadingIndicator(")
if (
    "contentAlignment = Alignment.BottomCenter" not in toast_host
    or "padding(bottom = MilaTokens.Space.dp104)" not in toast_host
    or "navigationBarsPadding()" not in toast_host
    or "controller.activeProfile?.accent?.let(::Color) ?: accent" not in source
    or source.count("MilaFloatingFeedback(") != 2
    or toast_host.count("profileAccent = profileAccent") != 1
    or "feedbackHostState.showSnackbar(" not in source
    or "shouldShowMilaFeedback(message" not in source
    or "actionLabel = controller.toastActionLabel.takeIf" not in source
    or "controller.performToastAction()" not in source
    or "compactToastMessage(message)" not in source
    or "compactToastMessage(data.visuals.message)" not in toast_host
    or "contentAlignment = Alignment.Center" not in toast_host
    or "shape = milaCorner(MilaTokens.Space.dp18)" not in feedback
    or "color = MaterialTheme.colorScheme.surface" not in feedback
    or "outlineVariant.copy(alpha = 0.72f)" not in feedback
    or "color = profileAccent" not in feedback
    or "widthIn(max = MilaTokens.Space.dp356)" not in feedback
    or "color = scheme.inverseSurface" in feedback
    or "zIndex(50f)" not in source
):
    raise SystemExit("Mila feedback must be centered, profile-colored, important-only and retain real optional actions.")
if "MilaThemeFactory.profileOverlay(" not in toast_host or 'else "Done"' not in toast_host:
    raise SystemExit("Floating feedback must use the active profile overlay palette and a Done action.")
if source.count("MilaDropdownMenu(") < 8 or "private fun MilaDropdownMenu(" not in source:
    raise SystemExit("Every app dropdown popup must use the shared active-profile themed menu wrapper.")
if "fastSpatialSpec()" not in source or "slowEffectsSpec()" not in source or "activeMotionScheme = if (controller.reducedMotionEnabled)" not in source:
    raise SystemExit("Modal, menu and dialog transitions must use the shared responsive Material motion scheme.")
appearance = section("private fun AppearanceSettingsContent(", "private fun ScriptsScreen(controller: BrowserController) {")
if "SettingsCategoryAccordion(" in appearance or "ScreenHeader(" in appearance:
    raise SystemExit("Appearance must expose its controls directly without a second nested Settings screen.")
if '"Theme mode"' not in appearance or "milaThemeModeOptions" not in appearance:
    raise SystemExit("Appearance is missing the direct System/Light/Dark/AMOLED theme selector.")
if '"Mila palette & accent"' not in appearance:
    raise SystemExit("Mila palette and accent controls must be inside the flat Appearance section.")
if 'val amoledTheme = controller.themeMode == "AMOLED"' not in source or "val amoledBackground = Color.Black" not in design_system:
    raise SystemExit("AMOLED app surfaces must use the centralized true-black palette token while dynamic palette remains independently available.")
if "LaunchedEffect(controller.darkMode, controller.themeMode, screenScheme.background)" not in source or "resolveMilaSurfaceColor(" not in source or "dynamicPalette = controller.dynamicPalette" not in source:
    raise SystemExit("AMOLED and dynamic palette changes must update WebView surfaces from the shared theme factory.")
browsing = section('title = "Browsing & websites"', 'title = "Performance"')
performance = section('title = "Performance"', 'title = "About"')
if '"Tab card size"' not in browsing or '"Reader theme"' not in browsing or '"Swipe to refresh"' not in browsing:
    raise SystemExit("Browsing & websites must own tabs, refresh and Reader controls.")
if any(label in performance for label in ('"Tab card size"', '"Reader theme"', '"App animations"')) or '"JavaScript", null' in performance:
    raise SystemExit("Performance contains controls belonging to another settings area.")
if not all(label in performance for label in ('"Data Saver"', '"Page cache"', '"Ad blocker"')):
    raise SystemExit("Performance is missing its data/cache/ad-blocking controls.")
if '"Block known trackers"' in source:
    raise SystemExit("The old limited tracker-only setting label must be replaced by the shared Ad blocker label.")
if (
    '"Open links in apps"' not in browsing
    or '"Default browser"' not in browsing
    or "controller.requestDefaultBrowser()" not in browsing
    or "externalAppLinkModeOptions" not in browsing
    or not any(callback in browsing for callback in (
        "controller::updateExternalAppLinkMode",
        "controller.updateExternalAppLinkMode(it)"
    ))
):
    raise SystemExit("Browsing & websites must expose the persisted app-link opening policy.")
protection = section("private fun ProfileMoreToolsContent(", "private fun ProfileToolActionRow(")
if (
    '"Protection"' not in protection
    or '"Do Not Track"' not in protection
    or 'controller.doNotTrackEnabled' not in protection
    or 'controller::updateDoNotTrack' not in protection
    or '"Ad blocker"' not in protection
    or "controller.contentBlockerEnabled" not in protection
    or "controller::updateContentBlocker" not in protection
    or "controller.adBlockFilterCount" not in protection
    or "controller.refreshAdBlockLists()" not in protection
    or '"Open links in apps"' not in protection
    or not any(callback in protection for callback in (
        "controller::updateExternalAppLinkMode",
        "controller.updateExternalAppLinkMode(it)"
    ))
):
    raise SystemExit("Profiles > More tools > Protection must expose the shared Ad blocker switch, filter status/update and app-link policy.")
if (
    "https://easylist.to/easylist/easylist.txt" not in adblocker
    or "https://easylist.to/easylist/easyprivacy.txt" not in adblocker
    or "REFRESH_INTERVAL_MS = 4L * 24L * 60L * 60L * 1000L" not in adblocker
    or "fun fromFilterLists(filterLists: List<String>)" not in adblocker
    or "internal fun fromFilterListFiles(filterListFiles: List<File>)" not in adblocker
    or "return AdBlockRuleSet.fromFilterListFiles(files)" not in adblocker
    or "AdBlockRuleSet.fromFilterListFiles(listOf(easyListDownload, easyPrivacyDownload))" not in adblocker
    or "adBlockRuleSet.shouldBlock" not in controller
    or "cosmeticCssForPage" not in adblocker
    or "applyAdBlockCosmetics(view, current)" not in controller
):
    raise SystemExit("Ad blocker must use cached EasyList and EasyPrivacy subscriptions and enforce their compiled network rules.")
if (
    'DO_NOT_TRACK_DOCUMENT_START_SCRIPT' not in controller
    or 'WebViewFeature.DOCUMENT_START_SCRIPT' not in controller
    or 'doNotTrackRequestHeaders(doNotTrackEnabled, url)' not in controller
    or 'val navigationUrl = uri.toString()' not in controller
    or 'rawUrl = navigationUrl' not in controller
    or 'isGoogleOAuthUrl(rawUrl)' not in models
    or 'host === "accounts.google.com"' not in models
    or 'prefs.edit().putBoolean("doNotTrackEnabled", value).apply()' not in controller
):
    raise SystemExit("Do Not Track must persist and use document-start/request signals, while leaving Google account authentication untouched.")
if (
    "routeGoogleOAuthToExternalBrowser" in controller
    or "returnToSafePageAfterGoogleOAuth" in controller
    or "openGoogleSignInExternally" in controller
    or "openGoogleSignInExternally" in models
    or "Use external browser for Google sign-in" in profile_editor
    or "WebViewCompat.setProfile(view, namedProfile.name)" not in controller
    or "WebViewCompat.getProfile(view).getCookieManager()" not in controller
    or "profileCookieManager.setAcceptThirdPartyCookies(view, thirdPartyCookiesEnabled)" not in controller
    or "profileId = opener.profileId" not in controller
    or "webNameFor(opener.profileId)" not in controller
):
    raise SystemExit("Google navigation must remain in the selected Mila tab and use the owning WebView profile for cookies and popup windows.")
if (
    "RoleManager.ROLE_BROWSER" not in controller
    or "createRequestRoleIntent" not in controller
    or "Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS" not in controller
):
    raise SystemExit("Default browser must use Android's browser role request and a legacy default-app settings fallback.")
if (
    "shouldAskBeforeOpeningExternalApp(externalAppLinkMode)" not in controller
    or "shouldBlockExternalAppLinks(externalAppLinkMode)" not in controller
    or "Intent.CATEGORY_BROWSABLE" not in controller
    or "pendingExternalAppLink" not in source
    or "Open app" not in source
    or "Stay in Mila" not in source
):
    raise SystemExit("External app links must obey allow/ask/block settings and show an explicit in-browser confirmation when required.")

# Bottom-sheet routes must animate as one coordinated surface. Keep the modal's
# enter/exit motion and every in-sheet destination transition under one scheme.
sheet_content = section(
    "@Composable\nprivate fun SharedSheetContent(",
    "@Composable\nprivate fun PageContextMenuSheet("
)
if (
    source.count("ModalBottomSheet(") != 1
    or "AnimatedContent(" not in sheet_content
    or "slideInVertically(" not in sheet_content
    or "slideOutVertically(" not in sheet_content
    or "targetState = controller.sheet" not in sheet_content
    or "MilaSheet.PROFILES" not in sheet_content
    or "MilaSheet.PROFILE_EDITOR" not in sheet_content
    or "MilaSheet.PAGE_CONTEXT_MENU" not in sheet_content
    or "BrowserMenuSheet(controller, sheet, onNavigateToScreen)" not in sheet_content
    or "sizeTransform = null" not in sheet_content
):
    raise SystemExit("Every shared bottom-sheet route must animate in/out without reading the wrong live sheet state.")
if (
    "private val MilaFastSheetMotionScheme" not in source
    or "spring(dampingRatio = 0.92f, stiffness = MilaTokens.Motion.springStiffness)" not in source
    or "tween(durationMillis = MilaTokens.Motion.transition" not in source
    or "val transition = 320" not in design_system
    or "val springStiffness = 280f" not in design_system
    or "activeMotionScheme = if (controller.reducedMotionEnabled)" not in source
):
    raise SystemExit("Modal-sheet spatial and effect transitions must use Mila's single shared motion tokens and respect Reduced Motion.")

# Expensive main-thread renderer fan-outs are bounded and coalesced; WebView
# methods remain on main but are no longer run over every inactive tab at once.
webview_batcher = controller_section(
    "private fun scheduleWebViewUpdates(",
    "private fun webNameFor("
)
setting_updates = controller_section(
    "fun updateWebsiteJavaScriptEnabled(",
    "private fun isBlockedTrackerHost("
)
if (
    "webViewUpdateHandler.postDelayed(runnable, 16L)" not in webview_batcher
    or "(nextIndex + 3)" not in webview_batcher
    or "sortedBy { it.first != activeTabId }" not in webview_batcher
    or setting_updates.count("scheduleWebViewUpdates(") < 6
    or "scheduleWebViewUpdates(\"surface-color\")" not in controller
    or "scheduleWebViewUpdates(\"do-not-track\")" not in controller
):
    raise SystemExit("Retained WebView settings must be applied in active-tab-first frame batches, with stale queued updates replaced.")

collection_persistence = controller_section(
    "private fun <T> persistJsonCollection(",
    "private fun persistProfiles("
)
dispose = controller_section("fun dispose()", "\n}")
if (
    "collectionPersistenceRevisions" not in controller
    or "ioScope.launch" not in collection_persistence
    or "private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)" not in controller
    or "synchronous: Boolean = false" not in collection_persistence
    or "persistRecentlyClosedTabs(synchronous = true)" not in dispose
    or "persistBookmarks(synchronous = true)" not in dispose
    or "persistScripts(synchronous = true)" not in dispose
    or "persistOfflinePages(synchronous = true)" not in dispose
    or "persistSitePermissions(synchronous = true)" not in dispose
):
    raise SystemExit("Collection persistence must be revision-gated on I/O and flushed before the controller is disposed.")

recent_restore = controller_section(
    "fun reopenRecentlyClosedTab(",
    "fun clearRecentlyClosedForCurrentProfile("
)
private_exit = controller_section(
    "fun exitPrivateMode()",
    "private fun beginPrivateProviderCleanup("
)
if (
    "ioScope.launch" not in recent_restore
    or "loadRecentlyClosedWebViewState(statePath)" not in recent_restore
    or "clearNextWebViewBatch()" not in private_exit
    or "postDelayed({ clearNextWebViewBatch() }, 16L)" not in private_exit
    or "CoroutineScope(SupervisorJob() + Dispatchers.IO).launch" not in private_exit
    or "finishPrivateExitIfReady()" not in private_exit
):
    raise SystemExit("Recently-closed restore and Private Mode exit cleanup must not block the UI or bypass the cleanup completion gate.")

profile_delete = controller_section(
    "fun deleteProfile(",
    "fun handleExternalAppLink("
)
cache_clear = controller_section(
    "fun clearWebViewResourceCache()",
    "fun clearCurrentProfileBrowsingData("
)
if (
    "ioScope.launch" not in profile_delete
    or "scheduleWebViewDestroy(" not in profile_delete
    or "Handler(Looper.getMainLooper()).post {" not in cache_clear
    or "view.clearCache(true)" not in cache_clear
    or "webViewCacheClearInProgress = false" not in cache_clear
):
    raise SystemExit("Profile deletion and shared WebView cache clearing must be scheduled outside the tap handler and clear the shared cache only once.")

if (
    "ioScope.launch" not in controller_section("fun openReaderMode()", "fun openSiteInformation()")
    or "org.json.JSONTokener(encoded ?: \"null\")" not in controller_section("fun openReaderMode()", "fun openSiteInformation()")
    or "Handler(Looper.getMainLooper()).postDelayed" not in controller_section("fun removeSitePermission(", "fun openSitePermissions()")
    or "setStoredLocationPermission(item, allowed = false)" not in controller_section("fun removeSitePermission(", "fun openSitePermissions()")
    or "postDelayed" not in controller_section("fun clearCurrentProfileBrowsingData(", "fun clearCurrentSiteData()")
    or "postDelayed" not in controller_section("fun clearCurrentSiteData()", "fun findOnPage(")
    or "Handler(Looper.getMainLooper()).post { closeProfileDownloadEngine(id) }" not in profile_delete
    or "refreshDefaultBrowserStatus()" in controller_section("fun requestDefaultBrowser()", "fun updateContentBlocker(")
):
    raise SystemExit("Reader parsing, permission-store work, site-data clearing and profile download cleanup must not execute synchronously in tap handlers.")
if (
    "file.contentPath" in controller_section("fun removeOfflinePage(", "private fun persistOfflinePages(")
    or "File(page.contentPath).isFile" in controller_section("fun removeOfflinePage(", "private fun persistOfflinePages(")
):
    raise SystemExit("Offline-page removal must not perform a synchronous filesystem stat while undoing a tap.")

if (
    "webViewUpdateHandler.post(runnable)" not in webview_batcher
    or "runnable.run()" in webview_batcher
    or "Handler(Looper.getMainLooper()).post { closeProfileDownloadEngine(id) }" not in profile_delete
    or "webViewUpdateHandler.postDelayed({ disposeNextWebViewBatch() }, 16L)" not in dispose
    or "thumbnailPath = null" in controller_section("override fun onPageStarted(", "override fun doUpdateVisitedHistory(")
):
    raise SystemExit("Tap-critical work and Activity teardown must yield; old preview files must be removed on I/O.")

modal_sheet_lifecycle = section(
    "val sheetState = rememberModalBottomSheetState(",
    "BackHandler(enabled = controller.shouldInterceptSystemBack)"
)
if (
    "modalSheetRequested" not in modal_sheet_lifecycle
    or "sheetState.hide()" not in modal_sheet_lifecycle
    or "keepModalSheetMounted = false" not in modal_sheet_lifecycle
    or "if (keepModalSheetMounted)" not in source
    or "MilaSheet.PAGE_CONTEXT_MENU -> Unit" not in sheet_content
):
    raise SystemExit("Programmatic bottom-sheet dismissals must finish the hide motion before unmounting; page context menus must not render twice.")

file_picker = controller_section(
    "private fun showAndroidFilePicker(",
    "private fun cancelPendingCallbacksForTab("
)
file_picker_result = controller_section(
    "fun onFilePickerResult(",
    "private fun cancelPendingCallbacksForTab("
)
if (
    "ioScope.launch" not in file_picker
    or "FileProvider.getUriForFile(activity, authority, captureFile)" not in file_picker
    or "withContext(NonCancellable + Dispatchers.Main)" not in file_picker
    or "private fun deleteTemporaryFileOffMain(" not in file_picker
    or "cameraFile.isFile && cameraFile.length() > 0L" not in file_picker_result
    or "ioScope.launch" not in file_picker_result
    or "cameraFile?.let(::deleteTemporaryFileOffMain)" not in file_picker_result
):
    raise SystemExit("Web upload camera preparation, file checks and temporary cleanup must stay off the tap/UI thread.")

download_manager_actions = controller_section(
    "private fun withProfileDownloadEngine(",
    "/** Detach UI listeners"
)
download_action_handlers = controller_section(
    "fun updateDownloadPriority(",
    "fun openDownload("
)
download_remove_handler = controller_section(
    "fun removeDownload(",
    "private fun recordHistory("
)
downloads_refresh = controller_section(
    "fun refreshDownloadsForProfile(",
    "fun refreshDownloadProgress("
)
if (
    "profileDownloadEngineCreationJobs" not in controller
    or "pendingProfileDownloadEngineActions" not in controller
    or "ioScope.launch" not in download_manager_actions
    or "NonCancellable + Dispatchers.Main" not in download_manager_actions
    or "withProfileDownloadEngine(" not in downloads_refresh
    or download_action_handlers.count("withProfileDownloadEngine(") < 5
    or "withProfileDownloadEngine(" not in download_remove_handler
    or "profileDownloadEngine(" in download_action_handlers
    or "profileDownloadEngine(" in download_remove_handler
):
    raise SystemExit("Fetch manager startup must be coalesced on I/O; Pause/Resume/Retry/Cancel/Remove/Priority must not initialize it synchronously.")

regular_download_start = controller_section(
    "private fun startDownload(",
    "private fun privateDownloadDirectory()"
)
regular_download_prepare = controller_section(
    "private fun enqueueProfileDownload(",
    "private fun privateDownloadDirectory()"
)
if (
    "cookieManager?.getCookie(url)" not in regular_download_start
    or "ioScope.launch" not in regular_download_start
    or "ioScope.launch" not in regular_download_prepare
    or "activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)" not in regular_download_prepare
    or "profileDownloadEngines[profileId] ?: resolvedEngine" not in regular_download_prepare
    or "NonCancellable + Dispatchers.Main" not in regular_download_prepare
):
    raise SystemExit("Regular download cookie lookup, storage setup and first Fetch-manager creation must happen off the click path.")

if (
    "internal fun MilaProfileChip(" not in component_engine
    or "MilaPillAction(" not in section("private fun ContextMenuActionRow(", "private fun SiteInfoSheet(")
    or "MilaPillAction(" in section("private fun ProfileEditorPickerPill(", "private fun TabGroupBadge(")
    or "MilaPillAction(" in section("private fun ProfileToolActionRow(", "private fun CompactNavigationAction(")
    or "MilaPillAction(" in section("private fun ToolIconAction(", "private fun ProfileManagerActionButton(")
    or "MilaPillAction(" in section("private fun ProfileManagerActionButton(", "private fun TabSelectionOrb(")
    or 'milaButtonAction("Switch profile:' not in section("private fun ProfileSwitcherButton(", "private fun NewTabPage(")
    or "MilaSettingAction(" in section("private fun SettingAction(", "private fun SettingActionHelpRow(")
    or "MilaCheckboxControl(" in section("private fun SettingCheckOption(", "private fun SettingsScreen(")
    or "LocalMilaUiDensity provides controller.interfaceDensity" not in source
    or "LocalMilaAnimationsEnabled" not in design_system
):
    raise SystemExit("Profile selectors, editor controls, profile tools and settings must retain dedicated screen layouts.")

profile_quick_actions = section("private fun ProfileMoreToolsContent(", "private fun MilaCenteredIconLabelContent(")
if (
    'Triple("History", Icons.Default.History)' not in profile_quick_actions
    or 'Triple("Downloads", Icons.Default.Download)' not in profile_quick_actions
    or 'Triple("Stop loading", Icons.Default.Pause)' not in profile_quick_actions
    or 'label = "Clear Cache"' in profile_quick_actions
    or 'label = "Pause"' in profile_quick_actions
):
    raise SystemExit("Profile More tools must retain its original category layout and place Stop loading in Activity.")

open_profiles = controller_section("fun openProfiles()", "fun updateWebsiteJavaScriptEnabled(")
if (
    "sheet = MilaSheet.PROFILES" not in open_profiles
    or "refreshActiveTabPreview" in open_profiles
    or "shouldRefreshTabPreviewBeforeOpening" in controller
    or "TAB_PREVIEW_REFRESH_INTERVAL_MILLIS" in controller
    or "refreshActiveTabPreview" in controller
    or "capturePreview(view, latestTab)" not in controller
    or "scheduleTabPreviewCapture(activeTabId, activeView, delayMillis = 0L)" not in controller_section("fun setPreviews(", "fun updateHomeQuickLinks(")
    or "thumbnailPath = null" in controller_section("override fun onPageStarted(", "override fun doUpdateVisitedHistory(")
):
    raise SystemExit("Opening Profiles must be immediate; preview capture must be one-shot and preserve the last thumbnail.")

new_tab = section("private fun NewTabPage(", "private fun toolbarAddressDisplayText(")
if (
    "Box(" not in new_tab
    or "contentAlignment = Alignment.Center" not in new_tab
    or "SearchField(" not in new_tab
    or 'placeholder = "Search or enter address"' not in new_tab
    or "R.drawable.mila_logo" not in new_tab
    or "MilaTokens.Space.dp136" not in new_tab
    or "MilaTokens.Type.homeDisplay" not in new_tab
    or any(label in new_tab for label in (
        "Quick links", "Recently visited", "Bookmarks",
        "bookmarksForCurrentProfile", "historyForCurrentProfile",
        "controller.showHomeQuickLinks", "controller.showHomeRecentPages"
    ))
):
    raise SystemExit("Mila Home must keep the large centered logo, native address/search field and no bookmarks/history shortcut dashboard.")

context_menu = section("private fun PageContextMenuSheet(", "private data class ContextMenuAction(")
context_menu_actions = section("private fun ContextMenuActionRow(", "@Composable\nprivate fun SiteInfoSheet(")
context_menu_popup = section(
    "if (controller.sheet == MilaSheet.PAGE_CONTEXT_MENU && controller.pageContextMenu != null)",
    "if (keepModalSheetMounted)"
)
if (
    "object ContextMenu {" in design_system
    or "MilaTokens.Layout.ContextMenu" in context_menu_popup + context_menu + context_menu_actions
    or "MilaTokens.Space.dp220" not in context_menu_popup
    or "MilaTokens.Control.compactActionHeight" not in context_menu
    or "MilaTokens.Control.compactActionIconSize" not in context_menu
    or "MilaTokens.Control.compactActionHeight" not in context_menu_actions
    or "MilaTokens.Control.compactActionIconSize" not in context_menu_actions
    or "MilaTokens.Control.compactActionHorizontalPadding" not in context_menu + context_menu_actions
    or "MilaTokens.Control.compactActionIconGap" not in context_menu + context_menu_actions
    or 'if (showMoreActions) "Less" else "More"' not in context_menu
    or "actions.chunked(3)" not in context_menu_actions
    or "repeat(3 - rowActions.size)" not in context_menu_actions
    or "MilaTokens.Space.dp48" in context_menu_actions
    or 'contentDescription = "Mila compact page context menu"' not in context_menu_popup
    or "node_dimensions" not in feature_smoke_test
    or "POPUP_WIDTH_DP > 224 || POPUP_HEIGHT_DP > 136" not in feature_smoke_test
    or 'wait_for_text "More" page-context-menu-open 5' not in feature_smoke_test
    or 'tap_text "More" page-context-menu-show-more' not in feature_smoke_test
    or 'wait_for_text "Download" page-context-menu-expanded 5' not in feature_smoke_test
    or 'wait_for_text "Less" page-context-menu-expanded 5' not in feature_smoke_test
):
    raise SystemExit("The anchored page context menu must use shared compact control tokens, progressive action disclosure, and verified compact bounds.")

if (
    "cachedLongPressEditable) return@setOnLongClickListener false" not in controller
    or "shouldOpenMilaContextMenuAbove(" not in source
    or "shouldOpenMilaContextMenuAbove(" not in models
    or "onlyLinksImagesAndVideosOpenTheCustomContextMenu" not in page_context_tests
    or "ordinaryPageTextDoesNotOpenTheFloatingContextMenu" not in page_context_tests
    or "editableTargetsAlwaysKeepNativeTextAndFormSelection" not in page_context_tests
    or "floatingMenuPrefersTheSideWithMoreAvailableSpace" not in page_context_tests
    or "phoneEmailAndGeoTargetsKeepNativeWebViewActions" not in page_context_tests
):
    raise SystemExit("Long press must preserve native text/edit selection, intercept only web objects, and place its overlay on the roomier side.")
if (
    "normalizeInterfaceDensity(" not in controller
    or "normalizeInterfaceDensity(" not in models
    or "interfaceDensityIsNormalizedToOneOfThreeSharedModes" not in ui_policy_tests
    or "tabManagerRefreshesMissingOrStalePreviewsBeforeOpening" in ui_policy_tests
    or "shouldDetachInactiveWebViewFromHost(" not in controller
    or "inactiveRetainedWebViewsDetachWithoutDestroyingTheirDocuments" not in materialization_tests
):
    raise SystemExit("Three-level UI density, immediate Profiles opening and detached-but-retained WebViews must be covered by source and unit contracts.")
if source.count("OutlinedTextField(") != source.count("colors = milaSearchFieldColors()"):
    raise SystemExit("All outlined text inputs must use the same theme-aware Mila input color treatment.")
if (
    "GridCells.Adaptive(minSize = MilaTokens.Space.dp160)" not in tabs_manager
    or "GridCells.Adaptive(minSize = MilaTokens.Space.dp160)" not in general
    or "page-tools-updated.png" not in feature_smoke_test
    or "profile-tools-pills-updated.png" not in feature_smoke_test
    or "profile-tools-expanded-updated.png" not in feature_smoke_test
    or "profile-editor-icon-pill-updated.png" not in feature_smoke_test
    or "profiles-manager-updated.png" not in feature_smoke_test
    or "tabs-preview-grid-updated.png" not in feature_smoke_test
    or "webview-page-updated.png" not in feature_smoke_test
    or "settings-overview-updated.png" not in feature_smoke_test
    or "settings-appearance-updated.png" not in feature_smoke_test
    or "settings-density-options-updated.png" not in feature_smoke_test
    or "page-context-menu-compact.png" not in feature_smoke_test
):
    raise SystemExit("Tabs, Page tools and Settings must use responsive layouts and the build must produce fresh screenshots of the updated surfaces.")

indicator_source = (ROOT / "app/src/main/java/com/milagro/browser/MilaPullRefreshIndicator.kt").read_text(encoding="utf-8")
if (
    "MILA_PULL_REFRESH_INDICATOR_SIZE_DP = 40f" not in indicator_source
    or "MILA_PULL_REFRESH_OVERLAY_HEIGHT_DP = 50f" not in indicator_source
    or ".height(MilaTokens.Space.dp50)" not in indicator_source
    or ".size(MilaTokens.Space.dp40)" not in indicator_source
):
    raise SystemExit("Pull-to-refresh must use the requested 40 dp morph in a 50 dp overlay.")

print("Settings categories, New Tab ownership, ad filtering, shared Protection/Do Not Track controls, default browser role and external app-link policy passed source guards.")
