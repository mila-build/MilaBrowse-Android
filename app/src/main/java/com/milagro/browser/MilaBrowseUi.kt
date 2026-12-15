package com.milagro.browser

import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MilaBackground = Color(0xFFF8FAF8)
private val MilaSurface = Color(0xFFFFFFFF)
private val MilaText = Color(0xFF202124)
private val MilaMuted = Color(0xFF687078)
private val MilaStroke = Color(0xFFE4E9E7)

/**
 * A swatch exposes its label and accessibility click action on one semantics node.
 * Pointer handling remains a normal in-app tap; Android accessibility uses the same
 * onClick action without a second, unlabeled clickable semantics node.
 */
private fun Modifier.accessibleSwatch(label: String, onSelect: () -> Unit): Modifier =
    pointerInput(label) {
        detectTapGestures(onTap = { onSelect() })
    }.semantics {
        contentDescription = label
        role = Role.Button
        onClick(label = "Select $label") {
            onSelect()
            true
        }
    }

private fun softenAccent(color: Color, amount: Float): Color {
    val blend = amount.coerceIn(0f, 0.35f)
    return Color(
        red = color.red + (1f - color.red) * blend,
        green = color.green + (1f - color.green) * blend,
        blue = color.blue + (1f - color.blue) * blend,
        alpha = color.alpha
    )
}

private fun blendColor(base: Color, accent: Color, amount: Float): Color {
    val blend = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red * (1f - blend) + accent.red * blend,
        green = base.green * (1f - blend) + accent.green * blend,
        blue = base.blue * (1f - blend) + accent.blue * blend,
        alpha = base.alpha
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MilaBrowseApp(
    controller: BrowserController,
    activity: ComponentActivity,
    backCallback: androidx.activity.OnBackPressedCallback
) {
    val context = LocalContext.current
    // The WebView's BackForwardList is not a Compose snapshot. Keying this
    // derived value to navigationStateRevision makes restored history changes
    // observable even when the persisted BrowserTab fields are unchanged.
    val navigationStateRevision = controller.navigationStateRevision
    // Screen, sheet, script-editor and active-tab state are separate Compose
    // snapshots from WebView history. They must also invalidate this decision;
    // otherwise Back can remain disabled after opening Customizations/Settings.
    val shouldInterceptBack = remember(
        controller,
        navigationStateRevision,
        controller.screen,
        controller.sheet,
        controller.isScriptEditorOpen,
        controller.privateMode,
        controller.activeTabId
    ) {
        controller.shouldInterceptBack
    }
    SideEffect {
        // Keep the Activity dispatcher disabled at the browser root so Android
        // can provide predictive back-to-home; enable it only for app-owned routes.
        if (backCallback.isEnabled != shouldInterceptBack) {
            backCallback.isEnabled = shouldInterceptBack
            if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                android.util.Log.d(
                    "MilaBrowseNavigation",
                    "BROWSER_BACK_DISPATCHER enabled=$shouldInterceptBack"
                )
            }
        }
    }
    val globalPaletteAccent = milaPalettes[controller.paletteIndex.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
    val baseAccent = Color(
        if (controller.privateMode) globalPaletteAccent
        else milaPalettes[controller.activePaletteIndex.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
    )
    val accentSoftening = when (controller.accentStrength) {
        "Soft" -> 0.22f
        "Medium" -> 0.10f
        else -> 0f
    }
    val accent = softenAccent(baseAccent, accentSoftening)
    val dynamicLightBackground = if (controller.dynamicPalette) blendColor(MilaBackground, accent, 0.065f) else MilaBackground
    val dynamicLightSurface = if (controller.dynamicPalette) blendColor(MilaSurface, accent, 0.045f) else MilaSurface
    val dynamicDarkBackground = if (controller.dynamicPalette) blendColor(Color(0xFF111512), accent, 0.10f) else Color(0xFF111512)
    val dynamicDarkSurface = if (controller.dynamicPalette) blendColor(Color(0xFF1B211E), accent, 0.12f) else Color(0xFF1B211E)
    val lightVariant = if (controller.dynamicPalette) blendColor(Color(0xFFF1F4F2), accent, 0.18f) else Color(0xFFF1F4F2)
    val darkVariant = if (controller.dynamicPalette) blendColor(Color(0xFF252D29), accent, 0.22f) else Color(0xFF252D29)
    val scheme = if (controller.darkMode) {
        darkColorScheme(
            primary = accent,
            secondary = accent,
            background = dynamicDarkBackground,
            surface = dynamicDarkSurface,
            surfaceVariant = darkVariant,
            onPrimary = Color.White,
            onSurface = Color(0xFFEAF0EC),
            onBackground = Color(0xFFEAF0EC)
        )
    } else {
        lightColorScheme(
            primary = accent,
            secondary = accent,
            background = dynamicLightBackground,
            surface = dynamicLightSurface,
            surfaceVariant = lightVariant,
            onPrimary = Color.White,
            onSurface = MilaText,
            onBackground = MilaText
        )
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var previousSheet by remember { mutableStateOf(controller.sheet) }
    LaunchedEffect(controller.sheet) {
        val wasToolsSheet = previousSheet == MilaSheet.PROFILE_TOOLS ||
            previousSheet == MilaSheet.BROWSER_MENU
        previousSheet = controller.sheet
        // ModalBottomSheet keeps its state object after a swipe hides it. When
        // the shared Tools surface returns to Profiles, explicitly show that
        // same sheet again; otherwise the overlay stays invisibly dismissed.
        if (wasToolsSheet && controller.sheet == MilaSheet.PROFILES && !sheetState.isVisible) {
            sheetState.show()
        }
    }
    LaunchedEffect(controller.toastText) {
        val message = controller.toastText
        if (message.isNotBlank()) {
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
            controller.consumeToast()
        }
    }

    LaunchedEffect(controller.darkMode) {
        // Keep transparent edge-to-edge system bars readable when the user
        // toggles appearance without recreating BrowserActivity.
        WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !controller.darkMode
            isAppearanceLightNavigationBars = !controller.darkMode
        }
        controller.setWebSurfaceColor(
            if (controller.darkMode) android.graphics.Color.rgb(17, 21, 18)
            else android.graphics.Color.rgb(248, 250, 248)
        )
    }

    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background
        ) {
            // Android owns the keyboard and delivers the IME inset. Apply that
            // platform inset once at the browser root so edge-to-edge WebView content
            // follows the resized viewport; no app-owned keyboard control is used.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
            ) {
                BrowserScreen(controller)
                if (controller.screen != MilaScreen.BROWSER) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = scheme.background
                    ) {
                        when (controller.screen) {
                            MilaScreen.BROWSER -> Unit
                            MilaScreen.SETTINGS, MilaScreen.CUSTOMIZATIONS -> SettingsScreen(controller)
                            MilaScreen.SCRIPTS -> ScriptsScreen(controller)
                            MilaScreen.BOOKMARKS -> BookmarksScreen(controller)
                            MilaScreen.HISTORY -> HistoryScreen(controller)
                            MilaScreen.DOWNLOADS -> DownloadsScreen(controller)
                        }
                    }
                }
            }
        }

        if (controller.sheet != MilaSheet.NONE) {
            ModalBottomSheet(
                onDismissRequest = {
                    when (controller.sheet) {
                        MilaSheet.SITE_PERMISSION -> controller.denySitePermission()
                        MilaSheet.CLOSE_TAB -> controller.cancelCloseTab()
                        MilaSheet.PROFILE_EDITOR -> controller.cancelProfileEditor()
                        MilaSheet.SETTING_CHOICE -> controller.dismissSettingChoice()
                        // Dismissing the Tools grid backs out to Profiles, matching
                        // handleBack(); dismissing Profiles itself closes the sheet.
                        MilaSheet.PROFILE_TOOLS, MilaSheet.BROWSER_MENU -> controller.sheet = MilaSheet.PROFILES
                        else -> controller.sheet = MilaSheet.NONE
                    }
                },
                sheetState = sheetState,
                containerColor = scheme.surface,
                contentColor = scheme.onSurface,
                dragHandle = {
                    Box(
                        Modifier
                            .padding(top = 10.dp, bottom = 8.dp)
                            .size(width = 38.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(scheme.onSurface.copy(alpha = 0.22f))
                    )
                }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 720.dp)
                ) {
                    SharedSheetContent(controller)
                }
            }
        }

    }
}

@Composable
private fun BrowserScreen(controller: BrowserController) {
    val tab = controller.activeTab
    val isNewTab = tab == null || (tab.url == "about:blank" && !tab.isPopup)
    val isBrowserScreen = controller.screen == MilaScreen.BROWSER
    val openTabs = controller.tabs.toList()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (tab != null) {
            key(tab.id) { AddressToolbar(controller) }
            if (tab.loading && !isNewTab) {
                LinearProgressIndicator(
                    progress = { (tab.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                // WebView M139+ consumes the native IME inset and resizes only
                // the page's visual viewport. Do not also resize its Android View.
                // Older providers lack that behavior, so apply the IME inset once
                // to this container as the compatible legacy viewport strategy.
                .then(
                    if (controller.webViewImeInsetsMode == WebViewImeInsetsMode.LEGACY_LAYOUT_RESIZE) {
                        Modifier.windowInsetsPadding(WindowInsets.ime)
                    } else {
                        Modifier
                    }
                )
                .background(MaterialTheme.colorScheme.background)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    android.widget.FrameLayout(context).apply {
                        clipChildren = true
                        clipToPadding = true
                        setBackgroundColor(
                            if (controller.darkMode) android.graphics.Color.rgb(17, 21, 18)
                            else android.graphics.Color.rgb(248, 250, 248)
                        )
                    }
                },
                update = { host ->
                    host.alpha = if (!isNewTab && isBrowserScreen) 1f else 0f
                    controller.bindWebViewHost(host, tab?.id.orEmpty(), openTabs)
                }
            )

            if (isNewTab) {
                NewTabPage(controller, Modifier.fillMaxSize())
            } else {
                val visibleError = tab?.errorMessage
                if (!visibleError.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary)
                            Text(visibleError, Modifier.weight(1f), fontSize = 13.sp)
                            TextButton(onClick = { controller.reload() }) { Text("Reload") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewTabPage(controller: BrowserController, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.mila_logo),
            contentDescription = "Mila Browse",
            modifier = Modifier.size(132.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Mila Browse",
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun AddressToolbar(controller: BrowserController) {
    val tab = controller.activeTab ?: return
    var editingAddress by rememberSaveable(tab.id) { mutableStateOf(false) }
    val queryState = rememberTextFieldState(initialText = tab.url.takeUnless { it == "about:blank" }.orEmpty())
    val addressFocusRequester = remember { FocusRequester() }
    val toolbarShape = RoundedCornerShape(controller.toolbarCornerRadiusDp.dp)
    val selectedGradient = milaGradients.getOrNull(controller.toolbarGradientIndex)
    val toolbarBrush = selectedGradient?.let {
        Brush.horizontalGradient(listOf(Color(it.startColor.toInt()), Color(it.endColor.toInt())))
    }
    val submitAddress = {
        val value = queryState.text.toString()
        if (value.isNotBlank()) controller.navigate(value)
        editingAddress = false
    }

    BackHandler(enabled = editingAddress) {
        editingAddress = false
    }
    LaunchedEffect(tab.id, editingAddress) {
        if (editingAddress) addressFocusRequester.requestFocus()
    }

    val toolbarHeight = controller.toolbarHeightDp.dp
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .height(toolbarHeight),
        color = MaterialTheme.colorScheme.surface,
        shape = toolbarShape,
        shadowElevation = 4.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MilaStroke)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(if (toolbarBrush != null) Modifier.background(toolbarBrush, toolbarShape) else Modifier)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (controller.showToolbarHomeButton) {
                IconButton(
                    onClick = { editingAddress = false; controller.goHome() },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Outlined.Home, contentDescription = "Home", modifier = Modifier.size(23.dp))
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(enabled = !editingAddress) {
                        queryState.setTextAndPlaceCursorAtEnd(
                            tab.url.takeUnless { it == "about:blank" }.orEmpty()
                        )
                        editingAddress = true
                    }
                    .semantics { contentDescription = "Address bar" }
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (controller.showToolbarSearchEngineControl) {
                Canvas(Modifier.size(21.dp)) {
                    val strokeWidth = size.minDimension * 0.22f
                    val inset = strokeWidth / 2f
                    val arcSize = androidx.compose.ui.geometry.Size(
                        size.width - strokeWidth,
                        size.height - strokeWidth
                    )
                    val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                    val ring = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeWidth,
                        cap = androidx.compose.ui.graphics.StrokeCap.Butt
                    )
                    drawArc(Color(0xFFEA4335), 220f, 90f, false, topLeft, arcSize, style = ring)
                    drawArc(Color(0xFFFBBC05), 130f, 90f, false, topLeft, arcSize, style = ring)
                    drawArc(Color(0xFF34A853), 40f, 90f, false, topLeft, arcSize, style = ring)
                    drawArc(Color(0xFF4285F4), -50f, 90f, false, topLeft, arcSize, style = ring)
                    drawLine(
                        Color(0xFF4285F4),
                        start = androidx.compose.ui.geometry.Offset(size.width * 0.50f, size.height * 0.50f),
                        end = androidx.compose.ui.geometry.Offset(size.width - inset * 0.15f, size.height * 0.50f),
                        strokeWidth = strokeWidth,
                        cap = androidx.compose.ui.graphics.StrokeCap.Butt
                    )
                }
                }
                if (editingAddress) {
                    BasicTextField(
                        state = queryState,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(addressFocusRequester)
                            .heightIn(min = 38.dp),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        ),
                        keyboardOptions = KeyboardOptions(
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        onKeyboardAction = { submitAddress() },
                        decorator = { innerTextField ->
                            Box(contentAlignment = Alignment.Center) {
                                if (queryState.text.isEmpty()) {
                                    Text(
                                        "Search or type URL",
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MilaMuted,
                                        fontSize = 16.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )
                    IconButton(onClick = { submitAddress() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, "Go", modifier = Modifier.size(19.dp))
                    }
                } else {
                    val display = if (tab.url == "about:blank") "Search or type URL" else tabDisplayTitle(tab)
                    Text(
                        text = display,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        color = if (tab.url == "about:blank") MilaMuted else MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (controller.showToolbarSearchEngineControl) {
                    IconButton(
                        onClick = {
                            controller.openSettingChoice(
                                "Search engine",
                                controller.searchEngine,
                                listOf("Google", "Bing", "DuckDuckGo", "Brave", "Yahoo"),
                                controller::updateSearchEngine
                            )
                        },
                        modifier = Modifier.size(28.dp)
                            .semantics { contentDescription = "Choose search engine" }
                    ) {
                        Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (controller.showToolbarTabCounter) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clickable { controller.openProfiles() }
                    .semantics { contentDescription = "Profiles" },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .border(
                            1.5.dp,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            RoundedCornerShape(7.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        controller.tabsForCurrentProfile().size.toString(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            }
            if (controller.showToolbarMoreTools) {
                IconButton(
                    onClick = controller::openBrowserMenu,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More tools", modifier = Modifier.size(21.dp))
                }
            }
        }
    }
}

@Composable
private fun TabPreviewCard(
    tab: BrowserTab,
    showPreview: Boolean,
    previewHeightDp: Int,
    onClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    val useStoredThumbnail = shouldUseStoredTabThumbnail(tab.url, showPreview)
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        null,
        tab.thumbnailPath,
        tab.url,
        showPreview
    ) {
        value = if (useStoredThumbnail && !tab.thumbnailPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try { BitmapFactory.decodeFile(tab.thumbnailPath)?.asImageBitmap() } catch (_: Throwable) { null }
            }
        } else null
    }

    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Box {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(previewHeightDp.dp)
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (tab.url == "about:blank") {
                        // Ignore any stale thumbnail path restored from older versions.
                        // A blank tab is the native Mila Browse start page, not a WebView.
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.mila_logo),
                                contentDescription = "Mila Browse preview",
                                modifier = Modifier.size(46.dp)
                            )
                            Spacer(Modifier.height(7.dp))
                            Text(
                                "Mila Browse",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    } else if (useStoredThumbnail && bitmap != null) {
                        Image(
                            bitmap!!,
                            contentDescription = "Preview of ${tab.title}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(54.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Web,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                Uri.parse(tab.url).host.orEmpty(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (tab.loading) {
                        LinearProgressIndicator(
                            progress = { tab.progress / 100f },
                            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp)
                        )
                    }
                }
                Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 13.dp)) {
                    Text(
                        tabDisplayTitle(tab),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
            ) {
                Box(
                    Modifier.size(32.dp).background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        CircleShape
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, "Close tab", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AddTabCard(onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    Card(
        onClick = onClick,
        modifier = modifier.aspectRatio(0.92f),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Add, "New tab", modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun ProfileEditorSheet(controller: BrowserController) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (controller.profileEditorId == null) "Create profile" else "Edit profile",
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold
        )
        OutlinedTextField(
            value = controller.profileDraftName,
            onValueChange = { controller.profileDraftName = it },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Color", fontWeight = FontWeight.Medium, fontSize = 13.sp)
        milaPalettes.chunked(5).forEachIndexed { rowIndex, rowPalettes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowPalettes.forEachIndexed { indexInRow, palette ->
                    val index = rowIndex * 5 + indexInRow
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .accessibleSwatch("Profile color ${palette.name}") {
                                controller.profileDraftAccent = index
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(palette.color.toInt()))
                                .then(
                                    if (controller.profileDraftAccent == index) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (controller.profileDraftAccent == index) {
                                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
        }
        Text(
            milaPalettes[controller.profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].name,
            color = MilaMuted,
            fontSize = 12.sp
        )
        Button(onClick = { controller.saveProfileDraft() }, modifier = Modifier.fillMaxWidth()) {
            Text("Save")
        }
        TextButton(
            onClick = {
                controller.cancelProfileEditor()
            },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Cancel")
        }
    }
}

@Composable
private fun SettingsScreen(controller: BrowserController) {
    val showCustomizations = controller.screen == MilaScreen.CUSTOMIZATIONS
    val generalScrollState = rememberScrollState()
    val customizationsScrollState = rememberScrollState()
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Settings", "") {
            if (showCustomizations) controller.returnFromCustomizations()
            else controller.navigateToScreen(MilaScreen.BROWSER)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsSectionTab(
                label = "General",
                selected = !showCustomizations,
                modifier = Modifier.weight(1f)
            ) { controller.screen = MilaScreen.SETTINGS }
            SettingsSectionTab(
                label = "Customizations",
                selected = showCustomizations,
                modifier = Modifier.weight(1f)
            ) {
                if (!showCustomizations) controller.navigateToScreen(MilaScreen.CUSTOMIZATIONS)
            }
        }
        if (showCustomizations) CustomizationsContent(controller, customizationsScrollState)
        else SettingsGeneralContent(controller, generalScrollState)
    }
}

@Composable
private fun SettingsSectionTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp)
    ) {
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun SettingsGeneralContent(
    controller: BrowserController,
    scrollState: androidx.compose.foundation.ScrollState
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(scrollState).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        SectionTitle("This profile · browsing")
        SectionTitle("Search")
        SettingChoice(
            controller,
            "Search engine",
            controller.searchEngine,
            listOf("Google", "Bing", "DuckDuckGo", "Brave")
        ) { controller.updateSearchEngine(it) }

        SectionTitle("Application-wide protection")
        SettingSwitch("Safe Browsing", null, controller.safeBrowsingEnabled, onChange = controller::updateSafeBrowsingEnabled)

        SectionTitle("This profile · website data")
        SettingSwitch("Third-party cookies", null, controller.thirdPartyCookiesEnabled, onChange = controller::updateThirdPartyCookiesEnabled)

        SectionTitle("Website content")
        SettingSwitch("JavaScript", null, controller.websiteJavaScriptEnabled, onChange = controller::updateWebsiteJavaScriptEnabled)
        SettingSwitch("Pop-up windows", null, controller.popupsEnabled, onChange = controller::updatePopupsEnabled)
        SettingSwitch("Load images", null, controller.imagesEnabled, onChange = controller::updateImagesEnabled)
        SettingChoice(
            controller,
            "Page text size",
            "${controller.pageTextSize}%",
            listOf("80%", "90%", "100%", "110%", "125%", "150%")
        ) { value ->
            controller.updatePageTextSize(value.removeSuffix("%").toIntOrNull() ?: 100)
        }

        SectionTitle("Personalization")
        Text(
            "Toolbar, tabs, palettes and browser appearance are organized in the Customizations tab above.",
            color = MilaMuted,
            fontSize = 13.sp
        )

        SectionTitle("About")
        SettingAction("Mila Browse", "Version ${BuildConfig.VERSION_NAME}", Icons.Default.Info) {
            controller.notifyToast("Mila Browse ${BuildConfig.VERSION_NAME}")
        }
    }
}

@Composable
private fun CustomizationsContent(
    controller: BrowserController,
    scrollState: androidx.compose.foundation.ScrollState
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(scrollState).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
            SectionTitle("Appearance")
            SettingSwitch("Dark appearance", null, controller.darkMode, onChange = controller::updateDarkMode)
            SettingSwitch("Dynamic palette", null, controller.dynamicPalette, onChange = controller::updateDynamicPalette)

            SectionTitle("Mila palette")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                milaPalettes.forEachIndexed { index, palette ->
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .accessibleSwatch("Palette ${palette.name}") {
                                controller.setPalette(index)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(palette.color.toInt()))
                                .then(
                                    if (controller.activePaletteIndex == index) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (controller.activePaletteIndex == index) {
                                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
            Text(
                milaPalettes[controller.activePaletteIndex.coerceIn(0, milaPalettes.lastIndex)].name,
                fontSize = 12.sp,
                color = MilaMuted
            )
            SettingChoice(
                controller,
                "Accent strength",
                controller.accentStrength,
                listOf("Soft", "Medium", "Strong")
            ) { controller.updateAccentStrength(it) }

            SectionTitle("Toolbar")
            SettingChoice(
                controller,
                "Toolbar size",
                controller.toolbarDensity,
                listOf("Compact", "Comfortable")
            ) { controller.updateToolbarDensity(it) }
            Text(
                "Toolbar height · ${controller.toolbarHeightDp} dp",
                fontSize = 12.sp,
                color = MilaMuted
            )
            androidx.compose.material3.Slider(
                value = controller.toolbarHeightDp.toFloat(),
                onValueChange = { controller.updateToolbarHeightDp(it.toInt()) },
                valueRange = 56f..84f,
                modifier = Modifier.semantics { contentDescription = "Toolbar height" }
            )
            Text(
                "Toolbar corner radius · ${controller.toolbarCornerRadiusDp} dp",
                fontSize = 12.sp,
                color = MilaMuted
            )
            androidx.compose.material3.Slider(
                value = controller.toolbarCornerRadiusDp.toFloat(),
                onValueChange = { controller.updateToolbarCornerRadiusDp(it.toInt()) },
                valueRange = 20f..48f,
                modifier = Modifier.semantics { contentDescription = "Toolbar corner radius" }
            )
            Text("Toolbar gradient", fontSize = 12.sp, color = MilaMuted)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(
                            if (controller.toolbarGradientIndex == -1) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier
                        )
                        .accessibleSwatch("Default toolbar") { controller.updateToolbarGradient(-1) }
                )
                milaGradients.forEachIndexed { index, gradient ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(gradient.startColor.toInt()), Color(gradient.endColor.toInt()))
                                )
                            )
                            .then(
                                if (controller.toolbarGradientIndex == index) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .accessibleSwatch("Toolbar gradient ${gradient.name}") {
                                controller.updateToolbarGradient(index)
                            }
                    )
                }
            }
            SettingAction("Restore toolbar defaults", null, Icons.Default.Refresh, onClick = controller::restoreToolbarDefaults)

            SectionTitle("Toolbar items")
            SettingSwitch("Home button", null, controller.showToolbarHomeButton, onChange = controller::updateToolbarHomeButtonVisible)
            SettingSwitch("Search engine control", null, controller.showToolbarSearchEngineControl, onChange = controller::updateToolbarSearchEngineControlVisible)
            SettingSwitch(
                "Tab counter",
                "Keep More tools visible if you hide the tab counter.",
                controller.showToolbarTabCounter,
                onChange = controller::updateToolbarTabCounterVisible
            )
            SettingSwitch(
                "More tools",
                "Keep the tab counter visible if you hide the More tools button.",
                controller.showToolbarMoreTools,
                onChange = controller::updateToolbarMoreToolsVisible
            )

            SectionTitle("Profile tab layout")
            Text(
                "Tab preview height · ${controller.tabPreviewHeightDp} dp",
                fontSize = 12.sp,
                color = MilaMuted
            )
            androidx.compose.material3.Slider(
                value = controller.tabPreviewHeightDp.toFloat(),
                onValueChange = { controller.updateTabPreviewHeightDp(it.toInt()) },
                valueRange = 96f..208f,
                modifier = Modifier.semantics {
                    contentDescription = "Tab preview height"
                }
            )
            Text(
                "Tab preview width · ${controller.tabPreviewWidthDp} dp",
                fontSize = 12.sp,
                color = MilaMuted
            )
            androidx.compose.material3.Slider(
                value = controller.tabPreviewWidthDp.toFloat(),
                onValueChange = { controller.updateTabPreviewWidthDp(it.toInt()) },
                valueRange = 112f..240f,
                modifier = Modifier.semantics {
                    contentDescription = "Tab preview width"
                }
            )

            SectionTitle("Browser layout")
            SettingSwitch("Tab previews", null, controller.showTabPreviews, onChange = controller::setPreviews)
            SettingSwitch("Confirm closing tabs", null, controller.confirmCloseTabs, onChange = controller::setConfirmClose)
        }
}
@Composable
private fun ScriptsScreen(controller: BrowserController) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("The selected file could not be opened")
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var tooLarge = false
                input.use { stream ->
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        if (output.size() + read > 512_000) {
                            tooLarge = true
                            break
                        }
                        output.write(buffer, 0, read)
                    }
                }
                if (tooLarge) {
                    controller.notifyToast("JavaScript files must be 512 KB or smaller")
                } else {
                    var displayName = "Imported script.js"
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                    }
                    controller.importScript(output.toString(Charsets.UTF_8.name()), displayName)
                }
            } catch (_: Throwable) {
                controller.notifyToast("Could not read JavaScript file")
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(if (controller.isScriptEditorOpen) "User script" else "User scripts", "JavaScript runs in matching pages with the permissions of the page") {
            if (controller.isScriptEditorOpen) {
                controller.isScriptEditorOpen = false
                controller.scriptEditorId = null
            } else controller.navigateToScreen(MilaScreen.BROWSER)
        }
        if (controller.isScriptEditorOpen) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = controller.scriptDraftName,
                    onValueChange = { controller.scriptDraftName = it },
                    label = { Text("Script name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = controller.scriptDraftMatch,
                    onValueChange = {
                        controller.scriptDraftMatch = it
                        if (!isValidUserScriptMatchPattern(it)) controller.scriptDraftEnabled = false
                    },
                    label = { Text("Match pattern") },
                    supportingText = {
                        Text("Required. Use https://example.com/* or *://*.example.com/*. The all-sites pattern must be chosen explicitly.")
                    },
                    isError = controller.scriptDraftMatch.isNotBlank() &&
                        !isValidUserScriptMatchPattern(controller.scriptDraftMatch),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = controller.scriptDraftCode,
                    onValueChange = { controller.scriptDraftCode = it },
                    label = { Text("JavaScript") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp),
                    minLines = 14,
                    maxLines = 30,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                )
                val scriptPatternValid = isValidUserScriptMatchPattern(controller.scriptDraftMatch)
                SettingSwitch(
                    "Enabled",
                    if (scriptPatternValid) null else "Choose a valid site match pattern first",
                    controller.scriptDraftEnabled,
                    enabled = scriptPatternValid,
                    onChange = { controller.scriptDraftEnabled = it }
                )
                SettingSwitch(
                    "Allow in Private Mode",
                    null,
                    controller.scriptDraftAllowPrivate,
                    onChange = { controller.scriptDraftAllowPrivate = it }
                )
                Surface(color = Color(0xFFFFF2DA), shape = RoundedCornerShape(12.dp)) {
                    Text(
                        "New and imported scripts start disabled. Choose the exact sites where each script may run. Scripts can read and change matching pages; *://*/* runs on every HTTP(S) site. Google sign-in pages are excluded.",
                        modifier = Modifier.padding(12.dp),
                        color = Color(0xFF704D17),
                        fontSize = 12.sp
                    )
                }
                Button(onClick = { controller.saveScriptDraft() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save script")
                }
            }
        } else {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { controller.openScriptEditor(null) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(5.dp))
                        Text("Write")
                    }
                    OutlinedButton(onClick = { picker.launch(arrayOf("text/javascript", "application/javascript", "text/plain", "application/x-javascript")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Folder, null)
                        Spacer(Modifier.width(5.dp))
                        Text("Import .js")
                    }
                }
                Spacer(Modifier.height(14.dp))
                val scopedScripts = scriptsForProfile(controller.scripts, controller.activeProfileId)
                if (scopedScripts.isEmpty()) {
                    EmptyState("No user scripts", "Write JavaScript or import a .js file", Icons.Default.Code) { controller.openScriptEditor(null) }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                        items(scopedScripts, key = { it.id }) { script ->
                            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(13.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(script.name, fontWeight = FontWeight.SemiBold)
                                            val scopeValid = isValidUserScriptMatchPattern(script.matchPattern)
                                            Text(
                                                if (scopeValid) script.matchPattern else "No site scope — edit before enabling",
                                                fontSize = 11.sp,
                                                color = MilaMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val scopeValid = isValidUserScriptMatchPattern(script.matchPattern)
                                        Switch(
                                            checked = script.enabled && scopeValid,
                                            enabled = scopeValid,
                                            onCheckedChange = { controller.updateUserScript(script.copy(enabled = it)) }
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                        TextButton(onClick = { controller.openScriptEditor(script) }) { Icon(Icons.Default.Edit, null); Text("Edit") }
                                        TextButton(onClick = { controller.deleteUserScript(script.id) }) { Icon(Icons.Default.Delete, null); Text("Delete") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksScreen(controller: BrowserController) {
    val bookmarks = controller.bookmarksForCurrentProfile()
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Bookmarks", "Saved pages for this profile") { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (bookmarks.isEmpty()) {
            EmptyState("No bookmarks", "Saved pages will appear here", Icons.Default.BookmarkBorder) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(bookmarks, key = { it.id }) { item ->
                    PageListRow(item.title, item.url, Icons.Default.Bookmark, onClick = { controller.openBookmark(item) }, onDelete = { controller.removeBookmark(item.id) })
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(controller: BrowserController) {
    val history = controller.historyForCurrentProfile()
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("History", "Recent pages from this profile") { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (history.isEmpty()) {
            EmptyState("No history", "Pages you visit will appear here", Icons.Default.History) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(history, key = { it.id }) { item ->
                    PageListRow(item.title, item.url, Icons.Default.History, onClick = {
                        controller.openHistory(item)
                    }, onDelete = null)
                }
            }
        }
    }
}

@Composable
private fun DownloadsScreen(controller: BrowserController) {
    val downloads = controller.downloadsForApp()
    val scopeLabel = if (controller.privateMode) "Private session only" else "Shared across all profiles"
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Downloads", scopeLabel) { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (downloads.isEmpty()) {
            EmptyState("No downloads", "Downloads will appear here", Icons.Default.Download) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(downloads, key = { it.id }) { item ->
                    PageListRow(
                        item.title,
                        item.status + " · " + Uri.parse(item.url).host.orEmpty(),
                        Icons.Default.Download,
                        onClick = { controller.openDownload(item) },
                        onDelete = { controller.removeDownload(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserMenuSheet(controller: BrowserController) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 330.dp)
            .padding(horizontal = 14.dp)
            .padding(bottom = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { controller.sheet = MilaSheet.PROFILES }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to profiles")
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().heightIn(max = 270.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 6.dp)
        ) {
            item(key = "section-current-tab", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "This tab",
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            item(key = "tool-home") {
                ToolIconAction("Home", Icons.Default.Home) {
                    controller.sheet = MilaSheet.NONE
                    controller.goHome()
                }
            }
            if (controller.currentWebView?.canGoBack() == true) {
                item(key = "tool-back") {
                    ToolIconAction("Back", Icons.AutoMirrored.Filled.ArrowBack) {
                        controller.sheet = MilaSheet.NONE
                        controller.goBack()
                    }
                }
            }
            if (controller.currentWebView?.canGoForward() == true) {
                item(key = "tool-forward") {
                    ToolIconAction("Forward", Icons.AutoMirrored.Filled.ArrowForward) {
                        controller.sheet = MilaSheet.NONE
                        controller.goForward()
                    }
                }
            }
            if (controller.activeTab?.url != "about:blank") {
                item(key = "tool-reload") {
                    ToolIconAction("Reload", Icons.Default.Refresh) {
                        controller.sheet = MilaSheet.NONE
                        controller.reload()
                    }
                }
            }
            item(key = "tool-find") {
                ToolIconAction("Find in page", Icons.Default.FindInPage) {
                    controller.sheet = MilaSheet.FIND_IN_PAGE
                }
            }
            item(key = "tool-site-info") {
                ToolIconAction("Site information", Icons.Default.Security) {
                    controller.openSiteInformation()
                }
            }
            item(key = "section-profile", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "This profile",
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            item(key = "tool-new-tab") {
                ToolIconAction("New tab", Icons.Default.Add) {
                    controller.sheet = MilaSheet.NONE
                    controller.createTabFromUserAction()
                }
            }
            if (!controller.privateMode) {
                item(key = "tool-bookmark-page") {
                    ToolIconAction("Bookmark page", Icons.Default.Bookmark) {
                        controller.sheet = MilaSheet.NONE
                        controller.addBookmark()
                    }
                }
                item(key = "tool-bookmarks") {
                    ToolIconAction("Bookmarks", Icons.Default.Bookmark) {
                        controller.sheet = MilaSheet.NONE
                        controller.navigateToScreen(MilaScreen.BOOKMARKS)
                    }
                }
                item(key = "tool-history") {
                    ToolIconAction("History", Icons.Default.History) {
                        controller.sheet = MilaSheet.NONE
                        controller.navigateToScreen(MilaScreen.HISTORY)
                    }
                }
            }
            item(key = "tool-scripts") {
                ToolIconAction("User scripts", Icons.Default.Code) {
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.SCRIPTS)
                }
            }
            item(key = "tool-customizations") {
                ToolIconAction("Customizations", Icons.Default.Tune) {
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.CUSTOMIZATIONS)
                }
            }
            item(key = "section-application", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Application",
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            item(key = "tool-downloads") {
                ToolIconAction("Downloads", Icons.Default.Download) {
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.DOWNLOADS)
                }
            }
            if (controller.privateMode) {
                item(key = "tool-close-private") {
                    ToolIconAction("Close private mode", Icons.Default.VisibilityOff) {
                        controller.sheet = MilaSheet.NONE
                        controller.exitPrivateMode()
                    }
                }
            } else {
                item(key = "tool-private") {
                    ToolIconAction("Private browsing", Icons.Default.VisibilityOff) {
                        controller.sheet = MilaSheet.NONE
                        controller.openPrivateMode()
                    }
                }
            }
            item(key = "tool-settings") {
                ToolIconAction("Settings", Icons.Default.Settings) {
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.SETTINGS)
                }
            }
        }
    }
}

@Composable
private fun ToolIconAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(27.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ProfilesSheet(controller: BrowserController) {
    var deleteConfirmation by remember { mutableStateOf<BrowserProfile?>(null) }
    val activeProfile = controller.activeProfile
    val profileTabs = controller.tabsForCurrentProfile()

    Column(
        Modifier
            .fillMaxWidth()
            // Keep the profile manager a bottom popup, not a near-full-screen page.
            // The tab grid owns the remaining height and scrolls vertically as needed.
            .heightIn(max = 420.dp)
            .padding(horizontal = 14.dp)
            .padding(bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                if (controller.privateMode) "Private" else "Profiles ${controller.profiles.size}/${MAX_BROWSER_PROFILES}",
                modifier = Modifier.weight(1f),
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (!controller.privateMode) {
                IconButton(
                    enabled = activeProfile != null && controller.profileIsolationAvailable,
                    onClick = { activeProfile?.let(controller::openProfileEditor) }
                ) { Icon(Icons.Default.Edit, "Edit profile") }
                IconButton(
                    enabled = controller.profileIsolationAvailable && canCreateProfile(controller.profiles.size),
                    onClick = { controller.openProfileEditor() }
                ) {
                    Icon(
                        Icons.Default.Add,
                        if (canCreateProfile(controller.profiles.size)) {
                            "Add profile (${controller.profiles.size} of ${MAX_BROWSER_PROFILES})"
                        } else {
                            "Profile limit reached (${MAX_BROWSER_PROFILES} total)"
                        }
                    )
                }
                IconButton(
                    enabled = activeProfile != null && activeProfile.let {
                        canDeleteProfile(it, controller.profiles.size)
                    },
                    onClick = { deleteConfirmation = activeProfile }
                ) { Icon(Icons.Default.Delete, "Delete profile") }
            }
            IconButton(onClick = controller::openBrowserMenu) {
                Icon(Icons.Default.MoreVert, "More tools")
            }
        }

        if (!controller.privateMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 5.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                controller.profiles.forEach { profile ->
                val selected = profile.id == controller.activeProfileId
                Column(
                    modifier = Modifier
                        .width(82.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (selected) Color(profile.accent).copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable(enabled = canOpenIsolatedProfile(profile, controller.profileIsolationAvailable)) {
                            controller.switchProfile(profile.id)
                        }
                        .padding(horizontal = 7.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Color(profile.accent)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        profile.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (selected) {
                        Box(
                            Modifier.size(5.dp).clip(CircleShape)
                                .background(Color(profile.accent))
                        )
                    }
                    }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            gridItems(profileTabs, key = { it.id }) { tab ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    TabPreviewCard(
                        tab = tab,
                        showPreview = controller.showTabPreviews,
                        previewHeightDp = controller.tabPreviewHeightDp,
                        onClick = { controller.selectTab(tab.id) },
                        onClose = { controller.requestCloseTab(tab.id) },
                        modifier = Modifier.widthIn(max = controller.tabPreviewWidthDp.dp).fillMaxWidth()
                    )
                }
            }
            item(key = "new-tab") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    AddTabCard(
                        onClick = {
                            controller.sheet = MilaSheet.NONE
                            controller.createTabFromUserAction(profileId = controller.activeProfileId)
                        },
                        modifier = Modifier.widthIn(max = controller.tabPreviewWidthDp.dp).fillMaxWidth()
                    )
                }
            }
        }
    }

    deleteConfirmation?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleteConfirmation = null },
            title = { Text("Delete profile?") },
            text = { Text(profile.name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirmation = null
                        controller.deleteProfile(profile.id)
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmation = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SharedSheetContent(controller: BrowserController) {
    when (controller.sheet) {
        MilaSheet.PROFILES -> ProfilesSheet(controller)
        MilaSheet.PROFILE_TOOLS, MilaSheet.BROWSER_MENU -> BrowserMenuSheet(controller)
        MilaSheet.SITE_INFO -> SiteInfoSheet(controller)
        MilaSheet.SITE_PERMISSION -> SitePermissionSheet(controller)
        MilaSheet.CLOSE_TAB -> CloseTabSheet(controller)
        MilaSheet.FIND_IN_PAGE -> FindSheet(controller)
        MilaSheet.PROFILE_EDITOR -> ProfileEditorSheet(controller)
        MilaSheet.SETTING_CHOICE -> SettingChoiceSheet(controller)
        MilaSheet.NONE -> Unit
    }
}



@Composable
private fun SettingChoiceSheet(controller: BrowserController) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(controller.settingChoiceTitle, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        controller.settingChoiceOptions.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .clickable { controller.selectSettingChoice(option) }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(option, Modifier.weight(1f), fontSize = 14.sp)
                if (option == controller.settingChoiceCurrent) {
                    Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SiteInfoSheet(controller: BrowserController) {
    val url = controller.activeTab?.url.orEmpty()
    val secure = url.startsWith("https://")
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Site information", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (secure) Icons.Default.Lock else Icons.Default.Web, null, tint = if (secure) Color(0xFF18864B) else Color(0xFFB36B24), modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Uri.parse(url).host ?: "New tab", fontWeight = FontWeight.SemiBold)
                Text(if (secure) "Connection uses HTTPS" else "Connection isn't using HTTPS", fontSize = 12.sp, color = MilaMuted)
            }
        }
        HorizontalDivider(color = MilaStroke)
        Text("Address", fontSize = 12.sp, color = MilaMuted)
        Text(url, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        SettingAction("Clear this site's data", "Cookies and local storage for this origin", Icons.Default.Delete) { controller.clearCurrentSiteData() }
    }
}

@Composable
private fun SitePermissionSheet(controller: BrowserController) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Text("Site permission", fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
        }
        Text(
            controller.pendingPermissionOrigin,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "This site is requesting access to your " + controller.pendingPermissionDescription.lowercase() + ".",
            fontSize = 14.sp
        )
        Text(
            "Android will show its own permission request. Mila Browse only passes access to this requesting site after you approve it.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = { controller.approveSitePermission() }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Check, null)
            Spacer(Modifier.width(8.dp))
            Text("Allow")
        }
        TextButton(onClick = { controller.denySitePermission() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Deny")
        }
    }
}

@Composable
private fun CloseTabSheet(controller: BrowserController) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Close tab?", fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
        Text("This closes the selected tab.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { controller.confirmCloseTab() }, modifier = Modifier.fillMaxWidth()) { Text("Close tab") }
        TextButton(onClick = { controller.cancelCloseTab() }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel") }
    }
}

@Composable
private fun FindSheet(controller: BrowserController) {
    var query by rememberSaveable { mutableStateOf(controller.findText) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Find in page", fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                if (it.isBlank()) controller.clearFind() else controller.findOnPage(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Text to find") }
        )
        Button(onClick = { controller.findOnPage(query); controller.sheet = MilaSheet.NONE }, modifier = Modifier.fillMaxWidth()) { Text("Find") }
    }
}


@Composable
private fun ScreenHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = MilaMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 15.dp, bottom = 5.dp, start = 4.dp),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) Text(subtitle, color = MilaMuted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun SettingChoice(
    controller: BrowserController,
    title: String,
    current: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { controller.openSettingChoice(title, current, options, onSelect) }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        TextButton(onClick = { controller.openSettingChoice(title, current, options, onSelect) }) {
            Text(current)
            Icon(Icons.Default.ExpandMore, null)
        }
    }
}

@Composable
private fun SettingAction(title: String, subtitle: String?, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) Text(subtitle, color = MilaMuted, fontSize = 11.sp)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MilaMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PageListRow(
    title: String,
    url: String,
    icon: ImageVector,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(onClick = onClick, shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(url, fontSize = 11.sp, color = MilaMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Remove") }
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String, icon: ImageVector, action: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 42.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape, modifier = Modifier.size(70.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Spacer(Modifier.height(5.dp))
        Text(subtitle, color = MilaMuted, fontSize = 13.sp)
        if (action != null) {
            Spacer(Modifier.height(14.dp))
            Button(onClick = action) { Text("Continue") }
        }
    }
}
