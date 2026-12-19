package com.milagro.browser

import android.graphics.BitmapFactory
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import android.net.Uri
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.key
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.PictureAsPdf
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.awaitEachGesture
import androidx.compose.ui.input.pointer.awaitFirstDown
import androidx.compose.ui.input.pointer.waitForUpOrCancellation
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val MilaBackground = Color(0xFFF8FAF8)
private val MilaSurface = Color(0xFFFFFFFF)
private val MilaText = Color(0xFF202124)
private val MilaMuted = Color(0xFF687078)
private val MilaStroke = Color(0xFFE4E9E7)

private val profileIconKeys = listOf("person", "folder", "bookmark", "code", "home", "tabs", "secure", "web")

private fun profileGlyph(key: String): ImageVector = when (key) {
    "folder" -> Icons.Default.Folder
    "bookmark" -> Icons.Default.BookmarkBorder
    "code" -> Icons.Default.Code
    "home" -> Icons.Default.Home
    "tabs" -> Icons.Default.Tab
    "secure" -> Icons.Default.Security
    "web" -> Icons.Default.Web
    else -> Icons.Default.Person
}

private fun Modifier.longPressReorderTarget(
    itemId: String,
    bounds: MutableMap<String, Rect>,
    onMove: (String, String) -> Unit
): Modifier = this
    .onGloballyPositioned { bounds[itemId] = it.boundsInRoot() }
    .pointerInput(itemId) {
        var pointerInRoot = Offset.Zero
        var lastTarget = itemId
        detectDragGesturesAfterLongPress(
            onDragStart = { start ->
                pointerInRoot = (bounds[itemId]?.topLeft ?: Offset.Zero) + start
                lastTarget = itemId
            },
            onDrag = { change, dragAmount ->
                change.consume()
                pointerInRoot += dragAmount
                val targetId = bounds.entries.firstOrNull { it.value.contains(pointerInRoot) }?.key
                if (targetId != null && targetId != lastTarget) {
                    onMove(itemId, targetId)
                    lastTarget = targetId
                }
            }
        )
    }

/**
 * Expose each gradient/palette swatch as one standard Compose button.
 * Pointer and accessibility activation invoke the same callback.
 */
private fun Modifier.accessibleSwatch(label: String, onSelect: () -> Unit): Modifier =
    clickable(
        onClickLabel = "Select $label",
        role = Role.Button,
        onClick = onSelect
    ).semantics {
        contentDescription = label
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
fun MilaBrowseApp(controller: BrowserController, activity: ComponentActivity) {
    val context = LocalContext.current
    val globalPaletteAccent = milaPalettes[controller.paletteIndex.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
    val baseAccent = Color(
        if (controller.privateMode) globalPaletteAccent
        else milaPalettes[controller.activePaletteIndex.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
    )
    val accentSoftening = accentStrengthSoftening(controller.accentStrength)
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
    val sheetScope = rememberCoroutineScope()
    var suppressToolsSheetReturn by remember { mutableStateOf(false) }
    val navigateFromToolsSheet: (MilaScreen) -> Unit = { destination ->
        sheetScope.launch {
            suppressToolsSheetReturn = true
            try {
                if (sheetState.isVisible) sheetState.hide()
            } finally {
                controller.sheet = MilaSheet.NONE
                suppressToolsSheetReturn = false
            }
            controller.navigateToScreen(destination)
        }
    }
    var previousSheet by remember { mutableStateOf(controller.sheet) }
    LaunchedEffect(controller.sheet) {
        val wasToolsSheet = previousSheet == MilaSheet.PROFILE_TOOLS ||
            previousSheet == MilaSheet.BROWSER_MENU
        previousSheet = controller.sheet
        // ModalBottomSheet keeps its state object after a swipe hides it. When
        // the shared Tools surface returns to Profiles, explicitly show that
        // same sheet again; otherwise the overlay stays invisibly dismissed.
        if (wasToolsSheet && controller.sheet == MilaSheet.PROFILES &&
            !sheetState.isVisible && !suppressToolsSheetReturn
        ) {
            sheetState.show()
        }
    }
    BackHandler(enabled = controller.shouldInterceptSystemBack) {
        if (!controller.handleBack()) activity.finish()
    }

    LaunchedEffect(controller.sheet, controller.pageContextMenu) {
        if (controller.sheet == MilaSheet.PAGE_CONTEXT_MENU && controller.pageContextMenu == null) {
            controller.dismissPageContextMenu()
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
            val density = LocalDensity.current
            val statusBarInsetTop = WindowInsets.statusBars.getTop(density)
            // Some API 31 WebView/emulator configurations report a zero Compose
            // status-bar inset even while Android's status bar remains visible.
            // Only apply the Android resource fallback when Compose reports zero.
            val fallbackStatusBarPadding = if (statusBarInsetTop == 0) {
                val statusBarResource = context.resources.getIdentifier(
                    "status_bar_height", "dimen", "android"
                )
                if (statusBarResource != 0) {
                    with(density) {
                        context.resources.getDimensionPixelSize(statusBarResource).toDp()
                    }
                } else {
                    24.dp
                }
            } else {
                0.dp
            }
            val browserRootModifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = fallbackStatusBarPadding)
                .navigationBarsPadding()
            Box(modifier = browserRootModifier) {
                BrowserScreen(controller)
                AnimatedVisibility(
                    visible = controller.screen != MilaScreen.BROWSER,
                    modifier = Modifier.fillMaxSize(),
                    enter = if (controller.motionAnimationsEnabled) {
                        fadeIn(androidx.compose.animation.core.tween(170)) +
                            slideInVertically(androidx.compose.animation.core.tween(190)) { it / 28 }
                    } else androidx.compose.animation.EnterTransition.None,
                    exit = if (controller.motionAnimationsEnabled) {
                        fadeOut(androidx.compose.animation.core.tween(110)) +
                            slideOutVertically(androidx.compose.animation.core.tween(130)) { -it / 36 }
                    } else androidx.compose.animation.ExitTransition.None
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = scheme.background
                    ) {
                        when (controller.screen) {
                            MilaScreen.BROWSER -> Unit
                            MilaScreen.SETTINGS -> SettingsScreen(controller)
                            MilaScreen.SCRIPTS -> ScriptsScreen(controller)
                            MilaScreen.BOOKMARKS -> BookmarksScreen(controller)
                            MilaScreen.HISTORY -> HistoryScreen(controller)
                            MilaScreen.DOWNLOADS -> DownloadsScreen(controller)
                            MilaScreen.SITE_PERMISSIONS -> SitePermissionsScreen(controller)
                            MilaScreen.READER -> ReaderModeScreen(controller)
                            MilaScreen.READING_LIST -> ReadingListScreen(controller)
                        }
                    }
                }
            }
        }

        if (controller.sheet == MilaSheet.PAGE_CONTEXT_MENU && controller.pageContextMenu != null) {
            val contextTarget = controller.pageContextMenu!!
            val configuration = LocalConfiguration.current
            val density = LocalDensity.current
            val popupWidth = minOf(320.dp, (configuration.screenWidthDp - 16).coerceAtLeast(220).dp)
            val popupWidthPx = with(density) { popupWidth.roundToPx() }
            val popupHeightPx = with(density) { 340.dp.roundToPx() }
            val screenWidthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
            val screenHeightPx = with(density) { configuration.screenHeightDp.dp.roundToPx() }
            val popupX = (contextTarget.anchorX - popupWidthPx / 2)
                .coerceIn(8, (screenWidthPx - popupWidthPx - 8).coerceAtLeast(8))
            val popupY = if (contextTarget.anchorY + popupHeightPx > screenHeightPx - 8) {
                (contextTarget.anchorY - popupHeightPx).coerceAtLeast(8)
            } else {
                contextTarget.anchorY.coerceIn(8, (screenHeightPx - popupHeightPx - 8).coerceAtLeast(8))
            }
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(popupX, popupY),
                onDismissRequest = { controller.dismissPageContextMenu() },
                properties = PopupProperties(
                    focusable = true,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = true
                )
            ) {
                Surface(
                    modifier = Modifier.width(popupWidth).heightIn(max = 340.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 14.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MilaStroke)
                ) {
                    Box(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                        PageContextMenuSheet(controller)
                    }
                }
            }
        } else if (controller.sheet != MilaSheet.NONE && controller.sheet != MilaSheet.PAGE_CONTEXT_MENU) {
            ModalBottomSheet(
                onDismissRequest = {
                    if (suppressToolsSheetReturn) {
                        controller.sheet = MilaSheet.NONE
                    } else when (controller.sheet) {
                        MilaSheet.SITE_PERMISSION -> controller.denySitePermission()
                        MilaSheet.PAGE_CONTEXT_MENU -> controller.dismissPageContextMenu()
                        MilaSheet.CLOSE_TAB -> controller.cancelCloseTab()
                        MilaSheet.PROFILE_EDITOR -> controller.cancelProfileEditor()
                        // Only the Tools panel opened from Profiles returns there.
                        // The toolbar's independent three-dot menu closes to Browser.
                        MilaSheet.PROFILE_TOOLS, MilaSheet.BROWSER_MENU ->
                            controller.sheet = toolsExitDestination(controller.sheet)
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
                    SharedSheetContent(controller, navigateFromToolsSheet)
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
    val toolbarPosition = controller.toolbarPosition
    var addressEditing by rememberSaveable(tab?.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(controller.screen, tab?.id) {
        if (controller.screen == MilaScreen.BROWSER && !isNewTab) {
            controller.refreshActiveWebViewAfterOverlay()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (isBrowserScreen && toolbarPosition != "Bottom") {
            key(tab?.id ?: "no-active-tab") {
                AddressToolbar(
                    controller = controller,
                    editingAddress = addressEditing,
                    onEditingAddressChange = { addressEditing = it },
                    showNavigationActions = toolbarPosition == "Top"
                )
            }
        }
        if (isBrowserScreen && !isNewTab && tab?.loading == true) {
            LinearProgressIndicator(
                progress = { (tab.progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(addressEditing) {
                    if (addressEditing) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                            if (up != null) {
                                addressEditing = false
                                focusManager.clearFocus()
                            }
                        }
                    }
                }
        ) {
            // One stable AndroidView host keeps each existing WebView alive when
            // toolbar placement or the selected tab changes.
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
                    host.alpha = if (isNewTab) 0f else 1f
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

        if (isBrowserScreen && toolbarPosition == "Bottom") {
            key(tab?.id ?: "no-active-tab") {
                AddressToolbar(
                    controller = controller,
                    editingAddress = addressEditing,
                    onEditingAddressChange = { addressEditing = it },
                    showNavigationActions = true
                )
            }
        } else if (isBrowserScreen && toolbarPosition == "Split") {
            BrowserActionsPill(controller)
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
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(0.6f))
        Image(
            painter = painterResource(id = R.drawable.mila_logo),
            contentDescription = "Mila Browse",
            modifier = Modifier.size(136.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Mila Browse",
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(26.dp))
        SearchField(
            resetKey = controller.activeTabId,
            onSubmit = { controller.navigate(it) },
            placeholder = "Search or enter address",
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(20.dp))
        if (controller.privateMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickAction(Icons.Default.VisibilityOff, "Close private") {
                    controller.exitPrivateMode()
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

private fun floatingToolbarGradient(controller: BrowserController): Brush {
    val gradient = milaGradients[controller.activeToolbarGradientIndex]
    return Brush.linearGradient(
        listOf(
            Color(gradient.startColor.toInt()).copy(alpha = 0.13f),
            Color(gradient.endColor.toInt()).copy(alpha = 0.13f)
        )
    )
}

@Composable
private fun AddressToolbar(
    controller: BrowserController,
    editingAddress: Boolean,
    onEditingAddressChange: (Boolean) -> Unit,
    showNavigationActions: Boolean
) {
    val tab = controller.activeTab ?: return
    var addressQuery by rememberSaveable(tab.id) { mutableStateOf("") }
    var remoteSuggestions by remember(tab.id) { mutableStateOf(emptyList<String>()) }
    var engineMenuExpanded by rememberSaveable(tab.id) { mutableStateOf(false) }
    var addressSwipeStart by remember(tab.id) { mutableStateOf<Pair<Float, Float>?>(null) }
    val localSuggestions = if (editingAddress) controller.localOmniboxSuggestions(addressQuery) else emptyList()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val displayText = addressBarDisplayText(tab.url, tab.title, controller.addressLabelMode)
    val addressTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val addressHintColor = MilaMuted.toArgb()
    val addressInput = remember(tab.id) {
        EditText(context).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 0)
            background = null
            isFocusable = true
            isFocusableInTouchMode = true
            isCursorVisible = false
            isLongClickable = false
            setText(displayText)
        }
    }
    val favicon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, tab.faviconPath, tab.id) {
        value = if (!tab.faviconPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(tab.faviconPath)?.asImageBitmap() }.getOrNull()
            }
        } else null
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                addressInput.setText(spoken)
                addressInput.setSelection(addressInput.text.length)
                onEditingAddressChange(true)
            }
        }
    }
    DisposableEffect(addressInput) {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { addressQuery = s?.toString().orEmpty() }
        }
        addressInput.addTextChangedListener(watcher)
        onDispose { addressInput.removeTextChangedListener(watcher) }
    }

    LaunchedEffect(addressQuery, editingAddress, controller.searchEngine, controller.searchSuggestionsEnabled) {
        remoteSuggestions = emptyList()
        if (editingAddress && controller.searchSuggestionsEnabled && addressQuery.trim().length >= 2 &&
            !addressQuery.trim().contains("://")
        ) {
            delay(260)
            remoteSuggestions = controller.remoteSearchSuggestions(addressQuery)
        }
    }

    val finishAddressEditing = {
        onEditingAddressChange(false)
        addressQuery = ""
        remoteSuggestions = emptyList()
        engineMenuExpanded = false
        addressInput.clearFocus()
        focusManager.clearFocus()
    }
    val beginAddressEditing = {
        if (!editingAddress) {
            addressInput.setText(tab.url.takeUnless { it == "about:blank" }.orEmpty())
            addressInput.setSelection(addressInput.text.length)
            onEditingAddressChange(true)
            addressInput.requestFocus()
        }
    }
    val submitAddress = {
        val input = addressInput.text.toString()
        if (input.isNotBlank()) controller.navigate(input)
        finishAddressEditing()
    }
    BackHandler(enabled = editingAddress) { finishAddressEditing() }

    val compact = controller.activeToolbarDensity == "Compact"
    val motion = controller.motionAnimationsEnabled
    val rowHeight = if (compact) 50.dp else 56.dp
    val iconSize = if (compact) 38.dp else 42.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .animateContentSize(if (motion) androidx.compose.animation.core.tween(180) else androidx.compose.animation.core.snap())
            .semantics { contentDescription = "Floating browser address toolbar" },
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 4.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f))
    ) {
        Column(
            Modifier.fillMaxWidth().background(floatingToolbarGradient(controller))
        ) {
            Row(
                Modifier.fillMaxWidth().height(rowHeight).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (showNavigationActions) {
                    ToolbarSquareAction(Icons.Outlined.Home, "Home", iconSize, onClick = controller::goHome)
                    if (controller.activeToolbarShowBack) {
                        ToolbarSquareAction(
                            Icons.AutoMirrored.Filled.ArrowBack, "Back", iconSize,
                            enabled = tab.canGoBack, onClick = controller::goBack
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).height(42.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .clickable(enabled = !editingAddress) { beginAddressEditing() }
                        .semantics { contentDescription = "Address bar" },
                    color = if (editingAddress) MaterialTheme.colorScheme.surfaceContainerHighest
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 7.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box {
                            if (editingAddress) {
                                IconButton(onClick = { engineMenuExpanded = true }, modifier = Modifier.size(34.dp)) {
                                    SearchEngineMark(controller.searchEngine)
                                }
                                DropdownMenu(expanded = engineMenuExpanded, onDismissRequest = { engineMenuExpanded = false }) {
                                    listOf("Google", "Bing", "DuckDuckGo", "Brave").forEach { engine ->
                                        DropdownMenuItem(
                                            text = { Text(engine) },
                                            leadingIcon = { SearchEngineMark(engine) },
                                            onClick = {
                                                controller.updateSearchEngine(engine)
                                                engineMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            } else if (controller.activeToolbarShowPageIcon) {
                                if (favicon != null) {
                                    Image(
                                        favicon!!,
                                        contentDescription = "Website icon",
                                        modifier = Modifier.padding(start = 5.dp).size(21.dp)
                                    )
                                } else {
                                    Icon(
                                        if (tab.url.startsWith("https://")) Icons.Default.Lock else Icons.Default.Web,
                                        contentDescription = "Website icon",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 5.dp).size(20.dp)
                                    )
                                }
                            }
                        }
                        AndroidView(
                            factory = { addressInput },
                            modifier = Modifier.weight(1f).heightIn(min = 34.dp),
                            update = { view ->
                                view.setTextColor(addressTextColor)
                                view.setHintTextColor(addressHintColor)
                                view.hint = "Search or enter URL"
                                view.isCursorVisible = editingAddress
                                view.isLongClickable = editingAddress
                                view.setOnTouchListener { _, event ->
                                    when (event.actionMasked) {
                                        android.view.MotionEvent.ACTION_DOWN -> {
                                            addressSwipeStart = event.rawX to event.rawY
                                            if (!editingAddress) beginAddressEditing()
                                        }
                                        android.view.MotionEvent.ACTION_UP -> {
                                            val start = addressSwipeStart
                                            addressSwipeStart = null
                                            if (editingAddress && start != null) {
                                                val dx = kotlin.math.abs(event.rawX - start.first)
                                                val dy = event.rawY - start.second
                                                val threshold = 56f * context.resources.displayMetrics.density
                                                if (dy >= threshold && dx <= threshold * 0.75f) {
                                                    finishAddressEditing()
                                                }
                                            }
                                        }
                                        android.view.MotionEvent.ACTION_CANCEL -> addressSwipeStart = null
                                    }
                                    false
                                }
                                view.setOnFocusChangeListener { _, hasFocus ->
                                    // Losing EditText focus is not an exit signal: tapping a
                                    // search-engine menu or Android IME can move focus briefly.
                                    // Page taps and BackHandler explicitly leave address editing.
                                    if (hasFocus && !editingAddress) onEditingAddressChange(true)
                                }
                                view.setOnEditorActionListener { _, _, _ -> submitAddress(); true }
                                if (!editingAddress && !view.hasFocus() && view.text.toString() != displayText) {
                                    view.setText(displayText)
                                    view.setSelection(view.text.length)
                                }
                            }
                        )
                        if (editingAddress) {
                            IconButton(
                                onClick = {
                                    val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a search or web address")
                                    }
                                    runCatching { voiceLauncher.launch(speechIntent) }
                                        .onFailure {
                                            Toast.makeText(context, "Voice input isn't available on this device", Toast.LENGTH_SHORT).show()
                                        }
                                },
                                modifier = Modifier.size(32.dp)
                            ) { Icon(Icons.Default.Mic, contentDescription = "Voice input", modifier = Modifier.size(17.dp)) }
                            IconButton(onClick = submitAddress, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Go", modifier = Modifier.size(18.dp))
                            }
                        } else if (showNavigationActions && controller.activeToolbarShowReload && tab.url != "about:blank") {
                            ToolbarSquareAction(Icons.Default.Refresh, "Reload", 34.dp, onClick = controller::reload)
                        } else if (!editingAddress) {
                            Icon(Icons.Default.Search, null, tint = MilaMuted, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        }
                    }
                }

                if (showNavigationActions) {
                    Surface(
                        modifier = Modifier.size(width = 40.dp, height = 38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { controller.openProfiles() }
                            .semantics { contentDescription = "Tabs" },
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                controller.tabsForCurrentProfile().size.toString(),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    ToolbarSquareAction(Icons.Default.MoreVert, "More tools", iconSize, onClick = controller::openBrowserMenu)
                }
            }

            AnimatedVisibility(
                visible = editingAddress && (localSuggestions.isNotEmpty() || remoteSuggestions.isNotEmpty()),
                enter = if (motion) fadeIn(androidx.compose.animation.core.tween(140)) +
                    expandVertically(androidx.compose.animation.core.tween(160)) else androidx.compose.animation.EnterTransition.None,
                exit = if (motion) fadeOut(androidx.compose.animation.core.tween(100)) +
                    shrinkVertically(androidx.compose.animation.core.tween(140)) else androidx.compose.animation.ExitTransition.None
            ) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 216.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                ) {
                    localSuggestions.forEach { suggestion ->
                        AddressSuggestionRow(
                            suggestion.title,
                            suggestion.url,
                            suggestion.source,
                            onClick = {
                                val existing = controller.tabsForCurrentProfile().firstOrNull { it.url == suggestion.url }
                                if (existing != null) controller.selectTab(existing.id) else controller.navigate(suggestion.url)
                                finishAddressEditing()
                            }
                        )
                    }
                    remoteSuggestions.forEach { suggestion ->
                        AddressSuggestionRow(
                            suggestion,
                            "Search " + controller.searchEngine,
                            controller.searchEngine,
                            onClick = { controller.navigate(suggestion); finishAddressEditing() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddressSuggestionRow(title: String, detail: String, source: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(
            if (source == "Bookmark") Icons.Default.BookmarkBorder else Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, fontSize = 10.sp, color = MilaMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(source, fontSize = 9.sp, color = MilaMuted, maxLines = 1)
    }
}

@Composable
private fun ToolbarSquareAction(
    icon: ImageVector,
    label: String,
    size: Dp,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size).clip(RoundedCornerShape(13.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .semantics { contentDescription = label }
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun BrowserActionsPill(controller: BrowserController) {
    val tab = controller.activeTab
    val compact = controller.activeToolbarDensity == "Compact"
    val size = if (compact) 40.dp else 44.dp
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)
            .animateContentSize(if (controller.motionAnimationsEnabled) androidx.compose.animation.core.tween(180) else androidx.compose.animation.core.snap())
            .semantics { contentDescription = "Floating browser actions toolbar" },
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 4.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f))
    ) {
        Row(
            Modifier.fillMaxWidth()
                .height(if (compact) 50.dp else 56.dp)
                .background(floatingToolbarGradient(controller), RoundedCornerShape(22.dp))
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarSquareAction(Icons.Outlined.Home, "Home", size, onClick = controller::goHome)
            if (controller.activeToolbarShowBack) {
                ToolbarSquareAction(Icons.AutoMirrored.Filled.ArrowBack, "Back", size, enabled = tab?.canGoBack == true, onClick = controller::goBack)
            }
            if (controller.activeToolbarShowReload && tab?.url != "about:blank") {
                ToolbarSquareAction(Icons.Default.Refresh, "Reload", size, onClick = controller::reload)
            }
            Surface(
                modifier = Modifier.size(width = 42.dp, height = 38.dp).clip(RoundedCornerShape(12.dp))
                    .clickable { controller.openProfiles() }.semantics { contentDescription = "Tabs" },
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(controller.tabsForCurrentProfile().size.toString(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            ToolbarSquareAction(Icons.Default.MoreVert, "More tools", size, onClick = controller::openBrowserMenu)
        }
    }
}

@Composable
private fun SearchEngineMark(engine: String) {
    if (engine.equals("Google", ignoreCase = true)) {
        Canvas(Modifier.size(24.dp).semantics { contentDescription = "$engine search engine" }) {
            val strokeWidth = size.minDimension * 0.19f
            val inset = strokeWidth / 2f
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset(inset, inset)
            val arcSize = Size(diameter, diameter)
            val arcStroke = Stroke(width = strokeWidth)
            // A compact four-colour Google-style G mark sized for the toolbar.
            drawArc(Color(0xFFEA4335), 270f, 82f, false, topLeft, arcSize, style = arcStroke)
            drawArc(Color(0xFFFBBC05), 0f, 82f, false, topLeft, arcSize, style = arcStroke)
            drawArc(Color(0xFF34A853), 90f, 82f, false, topLeft, arcSize, style = arcStroke)
            drawArc(Color(0xFF4285F4), 180f, 82f, false, topLeft, arcSize, style = arcStroke)
            drawLine(
                color = Color(0xFF4285F4),
                start = Offset(size.width * 0.50f, size.height * 0.50f),
                end = Offset(size.width * 0.96f, size.height * 0.50f),
                strokeWidth = strokeWidth
            )
        }
    } else {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Text(
                engine.take(1).uppercase(),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SearchField(
    resetKey: String,
    onSubmit: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val searchTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val searchHintColor = MilaMuted.toArgb()
    val searchInput = remember {
        EditText(context).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 0)
            background = null
            isFocusable = true
            isFocusableInTouchMode = true
            hint = placeholder
        }
    }
    val submitSearch = {
        val query = searchInput.text.toString()
        if (query.isNotBlank()) onSubmit(query)
    }
    LaunchedEffect(resetKey) {
        searchInput.text.clear()
    }
    Surface(
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MilaStroke)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
            AndroidView(
                factory = { searchInput },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                update = { view ->
                    view.setTextColor(searchTextColor)
                    view.setHintTextColor(searchHintColor)
                    view.hint = placeholder
                    view.isCursorVisible = true
                    view.setOnEditorActionListener { _, _, _ ->
                        submitSearch()
                        true
                    }
                }
            )
            IconButton(onClick = { submitSearch() }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Go",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape, modifier = Modifier.size(46.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun TabPreviewCard(
    tab: BrowserTab,
    showPreview: Boolean,
    previewSize: String,
    onClick: () -> Unit,
    onClose: () -> Unit,
    isCurrent: Boolean = false,
    isPinned: Boolean = false,
    groupName: String? = null,
    selectionMode: Boolean = false,
    isRecentlyClosed: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onTogglePin: () -> Unit = {},
    dragModifier: Modifier = Modifier
) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, tab.thumbnailPath, showPreview) {
        value = if (showPreview && !tab.thumbnailPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try { BitmapFactory.decodeFile(tab.thumbnailPath)?.asImageBitmap() } catch (_: Throwable) { null }
            }
        } else null
    }
    val contentPadding = 9.dp
    val favicon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, tab.faviconPath, showPreview) {
        value = if (showPreview && !tab.faviconPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(tab.faviconPath)?.asImageBitmap() }.getOrNull()
            }
        } else null
    }
    // Every card uses one fixed dp footprint. Tall page screenshots are fitted
    // inside this small preview window so tab rows never jump between layouts.
    val previewContainerModifier = Modifier.fillMaxWidth()
        .height(tabPreviewImageHeightDp(previewSize).dp)
        .aspectRatio(TAB_PREVIEW_IMAGE_ASPECT_RATIO, matchHeightConstraintsFirst = false)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().then(dragModifier).then(
            if (isCurrent || isSelected) Modifier.border(
                2.dp,
                if (isSelected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                RoundedCornerShape(20.dp)
            ) else Modifier
        ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Box {
            Column {
                Box(previewContainerModifier
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)) {
                    if (bitmap != null) {
                        Image(
                            bitmap!!,
                            contentDescription = "Preview of ${tab.title}",
                            modifier = Modifier.fillMaxSize(),
                            // The image box matches the captured viewport ratio, so Fit
                            // displays every pixel without empty bands or cropped content.
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                            alignment = Alignment.Center
                        )
                    } else if (tab.url == "about:blank") {
                        // A newly opened tab gets a recognizable Mila start-page
                        // preview, not an empty rectangle or a generic plus icon.
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.mila_logo),
                                contentDescription = "Mila Browse start page preview",
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Mila Browse",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(5.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(0.82f).height(17.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(0.7.dp, MilaStroke)
                            ) {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Search, null, tint = MilaMuted, modifier = Modifier.size(10.dp))
                                    Text(
                                        "Search or type URL",
                                        color = MilaMuted,
                                        fontSize = 7.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            Modifier.fillMaxSize().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(Modifier.size(42.dp), shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Web, null,
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(Uri.parse(tab.url).host.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (tab.loading) LinearProgressIndicator(progress = { tab.progress / 100f },
                        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp))
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = contentPadding, end = contentPadding, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (favicon != null) {
                        Image(favicon!!, contentDescription = "Website icon", modifier = Modifier.size(17.dp))
                    } else {
                        Icon(Icons.Default.Web, contentDescription = null, tint = MilaMuted, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        tab.title.ifBlank { "New tab" },
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    if (selectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelection() },
                            modifier = Modifier.size(32.dp)
                        )
                    } else {
                        IconButton(onClick = onTogglePin, modifier = Modifier.size(26.dp)) {
                            Icon(
                                if (isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (isPinned) "Unpin tab" else "Pin tab",
                                tint = if (isPinned) MaterialTheme.colorScheme.primary else MilaMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    if (groupName != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(groupName, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), fontSize = 8.sp)
                        }
                    }
                    if (isCurrent) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text(
                                "Current",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            IconButton(onClick = if (selectionMode) onToggleSelection else onClose, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                Box(Modifier.size(30.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(
                        when {
                            selectionMode && isSelected -> Icons.Default.Check
                            isRecentlyClosed -> Icons.Default.History
                            else -> Icons.Default.Close
                        },
                        when {
                            selectionMode -> "Toggle selected tab"
                            isRecentlyClosed -> "Restore closed tab"
                            else -> "Close tab"
                        },
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddTabCard(previewSize: String, onClick: () -> Unit) {
    val imageHeight = tabPreviewImageHeightDp(previewSize)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height((imageHeight + 50).dp),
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
    var selectorExpanded by rememberSaveable(controller.profileEditorId) { mutableStateOf(false) }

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
        FilterChip(
            selected = selectorExpanded,
            onClick = { selectorExpanded = !selectorExpanded },
            label = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(profileGlyph(controller.profileDraftIconKey), null, modifier = Modifier.size(17.dp))
                    Text("Icon & color")
                }
            }
        )
        if (selectorExpanded) {
            Text("Icon", fontWeight = FontWeight.Medium, fontSize = 12.sp)
            profileIconKeys.chunked(4).forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowKeys.forEach { key ->
                        FilterChip(
                            selected = controller.profileDraftIconKey == key,
                            onClick = { controller.profileDraftIconKey = key },
                            label = { Text(key.replaceFirstChar { it.uppercase() }, fontSize = 10.sp) },
                            leadingIcon = { Icon(profileGlyph(key), null, modifier = Modifier.size(15.dp)) }
                        )
                    }
                }
            }
            Text("Color", fontWeight = FontWeight.Medium, fontSize = 12.sp)
        }
        if (selectorExpanded) milaPalettes.chunked(5).forEachIndexed { rowIndex, rowPalettes ->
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
        if (selectorExpanded) {
            Text(
                milaPalettes[controller.profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].name,
                color = MilaMuted,
                fontSize = 11.sp
            )
        }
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
private fun SettingsCategoryRow(
    title: String,
    summary: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    var showHelp by rememberSaveable(title) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(15.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = { showHelp = true }) {
                Icon(Icons.Default.HelpOutline, contentDescription = "$title help", modifier = Modifier.size(18.dp))
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MilaMuted, modifier = Modifier.size(17.dp))
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { Text(summary) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun SettingsScreen(controller: BrowserController) {
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    var showClearData by rememberSaveable { mutableStateOf(false) }
    var clearHistory by rememberSaveable { mutableStateOf(true) }
    var clearSiteData by rememberSaveable { mutableStateOf(true) }
    var clearDownloads by rememberSaveable { mutableStateOf(false) }
    var clearOfflinePages by rememberSaveable { mutableStateOf(false) }
    fun returnFromCategory() {
        category = if (category == "Site permissions") "Privacy & security" else null
    }
    BackHandler(enabled = category != null && controller.sheet == MilaSheet.NONE) { returnFromCategory() }
    if (category == "Appearance") {
        AppearanceSettingsContent(controller, onBack = { category = null })
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(category ?: "Settings", "") {
            if (category == null) controller.navigateToScreen(MilaScreen.BROWSER) else returnFromCategory()
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            when (category) {
                null -> {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Search settings") },
                        placeholder = { Text("Find a setting") }
                    )
                    if ("Appearance".contains(filter, ignoreCase = true) ||
                        "Theme palette toolbar tabs layout".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "Appearance",
                            "Theme, palette, toolbar and tab layout",
                            Icons.Default.Tune
                        ) { category = "Appearance" }
                    }
                    if ("Customizations".contains(filter, ignoreCase = true) ||
                        "Floating toolbar address label search suggestions cache swipe refresh motion".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "Customizations",
                            "Floating toolbar position, address display and browsing controls",
                            Icons.Default.Tune
                        ) { category = "Customizations" }
                    }
                    if ("Search & home".contains(filter, ignoreCase = true) ||
                        "Search engine".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "Search & home",
                            "Choose your preferred search provider and start page",
                            Icons.Default.Search
                        ) { category = "Search & home" }
                    }
                    if ("Privacy & security".contains(filter, ignoreCase = true) ||
                        "Safe Browsing third-party cookies".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "Privacy & security",
                            "Cookies, browser protection and profile site access",
                            Icons.Default.Security
                        ) { category = "Privacy & security" }
                    }
                    if ("Website behavior".contains(filter, ignoreCase = true) ||
                        "JavaScript popups images text size".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "Website behavior",
                            "Choose how websites display and behave",
                            Icons.Default.Web
                        ) { category = "Website behavior" }
                    }
                    if ("Performance".contains(filter, ignoreCase = true) ||
                        "Network savings tracker blocking animation blur".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "Performance",
                            "Network savings, tracker blocking and reduced effects",
                            Icons.Default.Tune
                        ) { category = "Performance" }
                    }
                    if ("About".contains(filter, ignoreCase = true) ||
                        "Version Mila Browse".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "About",
                            "Mila Browse version and application information",
                            Icons.Default.Info
                        ) { category = "About" }
                    }
                }
                "Customizations" -> {
                    SectionTitle("Floating toolbar")
                    SettingChoice(
                        "Toolbar position",
                        controller.toolbarPosition,
                        listOf("Top", "Bottom", "Split"),
                        helpText = "Top keeps the floating address and action pill above the page. Bottom places it below the page. Split keeps the address pill above and the compact actions pill below."
                    ) { controller.updateToolbarPosition(it) }
                    SettingChoice(
                        "Address label",
                        controller.addressLabelMode,
                        listOf("Title", "Domain", "Subdomain"),
                        helpText = "Choose what the collapsed address bar shows. Editing always reveals the full URL."
                    ) { controller.updateAddressLabelMode(it) }
                    SettingChoice(
                        "Toolbar size",
                        controller.activeToolbarDensity,
                        listOf("Compact", "Comfortable"),
                        helpText = "Adjust the floating pill height and button touch areas."
                    ) { controller.updateToolbarDensity(it) }
                    SettingChoice(
                        "Tab preview size",
                        controller.activeTabPreviewSize,
                        listOf("Compact", "Comfortable", "Spacious"),
                        helpText = "One shared dp size is used for every tab in every profile. Compact is the small default."
                    ) { controller.updateTabPreviewSize(it) }
                    SettingSwitch(
                        "Back button",
                        null,
                        controller.activeToolbarShowBack,
                        onChange = controller::updateToolbarShowBack,
                        helpText = "Show or hide the Back action in the floating toolbar."
                    )
                    SettingSwitch(
                        "Reload button",
                        null,
                        controller.activeToolbarShowReload,
                        onChange = controller::updateToolbarShowReload,
                        helpText = "Show or hide the Reload action in the floating toolbar."
                    )
                    SettingSwitch(
                        "Website icon",
                        null,
                        controller.activeToolbarShowPageIcon,
                        onChange = controller::updateToolbarShowPageIcon,
                        helpText = "Show the page's favicon in the normal address bar. The icon is captured by WebView when the site supplies one."
                    )
                    SettingSwitch(
                        "Toolbar gradient",
                        null,
                        controller.activeToolbarGradientIndex != 0,
                        onChange = { enabled -> if (!enabled) controller.setToolbarGradient(0) },
                        helpText = "Restore the neutral toolbar wash or choose a different gradient below."
                    )
                    SectionTitle("Toolbar color")
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        milaGradients.forEachIndexed { index, gradient ->
                            Box(
                                modifier = Modifier.size(48.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(gradient.startColor.toInt()), Color(gradient.endColor.toInt()))))
                                    .accessibleSwatch("Toolbar gradient ${gradient.name}") { controller.setToolbarGradient(index) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (controller.activeToolbarGradientIndex == index) {
                                    Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    Text(milaGradients[controller.activeToolbarGradientIndex].name, fontSize = 12.sp, color = MilaMuted)
                    SectionTitle("Search and page loading")
                    SettingSwitch(
                        "Search suggestions",
                        null,
                        controller.searchSuggestionsEnabled,
                        onChange = controller::updateSearchSuggestionsEnabled,
                        helpText = "Local tabs/bookmarks/history are always available. Google, Bing and DuckDuckGo can add remote suggestions. Brave stays local-only because its official autosuggest API requires a private API key. Remote queries are sent only while this is enabled; Private Mode stays local-only."
                    )
                    SettingSwitch(
                        "Website cache",
                        null,
                        controller.webCacheEnabled,
                        onChange = controller::updateWebCacheEnabled,
                        helpText = "Use Android System WebView's normal HTTP cache for faster repeat visits. This does not clear or share cookies between profiles. Clear browsing data removes site cache when the WebView provider supports it."
                    )
                    SettingSwitch(
                        "Swipe to refresh",
                        null,
                        controller.swipeToRefreshEnabled,
                        onChange = controller::updateSwipeToRefreshEnabled,
                        helpText = "Pull down from the top of a page to reload it. Normal scrolling remains unchanged unless the page is already at scroll position zero."
                    )
                    SectionTitle("Motion")
                    SettingSwitch(
                        "App transitions",
                        null,
                        controller.motionAnimationsEnabled,
                        onChange = controller::updateMotionAnimationsEnabled,
                        helpText = "Enable compact Material-style fades and short slides for app screens and toolbar suggestions. Disable this for immediate transitions."
                    )
                    SettingAction(
                        "Restore customization defaults",
                        null,
                        Icons.Default.Refresh,
                        onClick = controller::restoreToolbarDefaults
                    )
                }
                "Search & home" -> {
                    SectionTitle("Search")
                    SettingChoice("Search engine",
                        controller.searchEngine,
                        listOf("Google", "Bing", "DuckDuckGo", "Brave"),
                        helpText = "Choose which search provider receives searches entered without a web address."
                    ) { controller.updateSearchEngine(it) }
                }
                "Privacy & security" -> {
                    SectionTitle("Privacy and security")
                    SettingSwitch("Safe Browsing", null, controller.safeBrowsingEnabled, onChange = controller::updateSafeBrowsingEnabled, helpText = "Enable WebView Safe Browsing checks where supported by the installed provider.")
                    SettingSwitch("Third-party cookies", null, controller.thirdPartyCookiesEnabled, onChange = controller::updateThirdPartyCookiesEnabled, helpText = "Allow or block third-party cookies for this profile.")
                    SettingAction(
                        "Site permissions",
                        null,
                        Icons.Default.Security
                    ) { category = "Site permissions" }
                    if (!controller.privateMode) {
                        SettingActionHelpRow(
                            "Clear browsing data",
                            Icons.Default.Delete,
                            "Choose which data to remove from " + (controller.activeProfile?.name ?: "this profile") + ". Site data clearing includes cookies, cache and website storage. Download removal also deletes downloaded files."
                        ) { showClearData = true }
                    }
                    SettingHelpAction(
                        "Device autofill & passkeys",
                        Icons.Default.Security,
                        "Web forms can use the device's selected Android Autofill provider when the installed WebView and provider recognize the fields. Mila does not store passwords. Passkeys use the Android credential provider through WebView where supported. Each website must publish a Digital Asset Links association for Mila's package and signing certificate; otherwise the site must use its normal sign-in fallback."
                    )
                }
                "Site permissions" -> {
                    Text(
                        "Saved for ${controller.activeProfile?.name ?: "Personal"}",
                        fontSize = 12.sp,
                        color = MilaMuted
                    )
                    SitePermissionsContent(controller)
                }
                "Website behavior" -> {
                    SectionTitle("Website content")
                    SettingSwitch("JavaScript", null, controller.websiteJavaScriptEnabled, onChange = controller::updateWebsiteJavaScriptEnabled, helpText = "Allow websites to execute JavaScript. Some sites may not work when disabled.")
                    SettingSwitch("Pop-up windows", null, controller.popupsEnabled, onChange = controller::updatePopupsEnabled, helpText = "Allow websites to request opening additional windows and tabs.")
                    SettingSwitch("Load images", null, controller.imagesEnabled, onChange = controller::updateImagesEnabled, helpText = "Allow ordinary page images to load. Turning this off blocks all network images, so it is not used as a Data Saver mode.")
                    SettingChoice("Page text size",
                        "${controller.pageTextSize}%",
                        listOf("80%", "90%", "100%", "110%", "125%", "150%"),
                        helpText = "Changes the text scaling used by WebView pages without changing Android's system font size."
                    ) { value ->
                        controller.updatePageTextSize(value.removeSuffix("%").toIntOrNull() ?: 100)
                    }
                }
                "Performance" -> {
                    SectionTitle("Page performance")
                    SettingSwitch(
                        "Block known trackers",
                        null,
                        controller.contentBlockerEnabled,
                        onChange = controller::updateContentBlocker,
                        helpText = "Blocks a small built-in list of common analytics and advertising request hosts. Some sites may lose embedded analytics or ad-supported content."
                    )
                    SettingSwitch(
                        "Reduce animations",
                        null,
                        controller.reducedMotionEnabled,
                        onChange = controller::updateReducedMotion,
                        helpText = "Applies a local CSS rule to shorten CSS animation and transition durations. Script-driven animation may continue."
                    )
                    SettingSwitch(
                        "Reduce blur",
                        null,
                        controller.reduceBlurEnabled,
                        onChange = controller::updateReduceBlur,
                        helpText = "Removes CSS backdrop blur on pages to reduce some visual effects."
                    )
                    SettingHelpAction(
                        "Network savings",
                        Icons.Default.Info,
                        "Mila does not route pages through a compression proxy. Blocking known tracker hosts can reduce some third-party requests; ordinary images stay enabled."
                    )
                    SettingHelpAction(
                        "Rendering limits",
                        Icons.Default.Tune,
                        "Android WebView does not expose reliable public switches for WebGL, GIF-only blocking or an app-controlled compositor frame-rate cap. No false disable state is shown."
                    )
                }
                "About" -> {
                    SectionTitle("Application")
                    SettingAction("Mila Browse", "Version ${BuildConfig.VERSION_NAME}", Icons.Default.Info) {
                        controller.notifyToast("Mila Browse ${BuildConfig.VERSION_NAME}")
                    }
                }
            }
        }
    }
    if (showClearData) {
        AlertDialog(
            onDismissRequest = { showClearData = false },
            title = { Text("Clear browsing data") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(controller.activeProfile?.name ?: "This profile", color = MilaMuted, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth().clickable { clearHistory = !clearHistory }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(clearHistory, onCheckedChange = { clearHistory = it })
                        Text("History", fontSize = 13.sp)
                    }
                    Row(Modifier.fillMaxWidth().clickable { clearSiteData = !clearSiteData }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(clearSiteData, onCheckedChange = { clearSiteData = it })
                        Text("Cookies, cache & site data", fontSize = 13.sp)
                    }
                    Row(Modifier.fillMaxWidth().clickable { clearDownloads = !clearDownloads }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(clearDownloads, onCheckedChange = { clearDownloads = it })
                        Text("Downloaded files", fontSize = 13.sp)
                    }
                    Row(Modifier.fillMaxWidth().clickable { clearOfflinePages = !clearOfflinePages }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(clearOfflinePages, onCheckedChange = { clearOfflinePages = it })
                        Text("Offline reading list", fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = clearHistory || clearSiteData || clearDownloads || clearOfflinePages,
                    onClick = {
                        showClearData = false
                        controller.clearCurrentProfileBrowsingData(
                            clearHistory = clearHistory,
                            clearSiteData = clearSiteData,
                            clearDownloads = clearDownloads,
                            clearOfflinePages = clearOfflinePages
                        )
                    }
                ) { Text("Clear selected") }
            },
            dismissButton = { TextButton(onClick = { showClearData = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AppearanceSettingsContent(controller: BrowserController, onBack: () -> Unit) {
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = category != null && controller.sheet == MilaSheet.NONE) { category = null }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(category ?: "Appearance", "Settings · Appearance") {
            if (category == null) onBack() else category = null
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            when (category) {
                null -> {
                    SettingsCategoryRow(
                        "Mila palette & accent",
                        "${milaPalettes[controller.activePaletteIndex].name} · ${controller.accentStrength} accent",
                        Icons.Default.Check
                    ) { category = "Mila palette & accent" }
                    SettingsCategoryRow(
                        "Tabs & layout",
                        "${if (controller.showTabPreviews) "Previews on" else "Previews off"} · tab-close confirmation",
                        Icons.Default.Tab
                    ) { category = "Tabs & layout" }
                }
                "Appearance" -> {
                    SectionTitle("Appearance")
                    SettingSwitch("Dark appearance", null, controller.darkMode, onChange = controller::updateDarkMode, helpText = "Use the dark app theme for Mila Browse surfaces.")
                    SettingSwitch("Dynamic palette", null, controller.dynamicPalette, onChange = controller::updateDynamicPalette, helpText = "Let Android's dynamic colors influence the browser palette where supported.")
                }
                "Mila palette & accent" -> {
                    SectionTitle("Mila palette")
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        milaPalettes.forEachIndexed { index, palette ->
                            Box(
                                modifier = Modifier.size(48.dp).accessibleSwatch("Palette ${palette.name}") {
                                    controller.setPalette(index)
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier.size(24.dp).clip(CircleShape)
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
                    SettingChoice("Accent strength",
                        controller.accentStrength,
                        accentStrengthOptions,
                        helpText = "Adjust how strongly the selected profile accent appears across browser surfaces."
                    ) { controller.updateAccentStrength(it) }
                }
                "Tabs & layout" -> {
                    SectionTitle("Browser layout")
                    SettingSwitch("Tab previews", null, controller.showTabPreviews, onChange = controller::setPreviews, helpText = "Show visual previews for open tabs.")
                    SettingSwitch("Confirm closing tabs", null, controller.confirmCloseTabs, onChange = controller::setConfirmClose, helpText = "Ask before closing a tab so accidental closes can be cancelled.")
                }
            }
        }
    }
}

@Composable
private fun ScriptsScreen(controller: BrowserController) {
    val context = LocalContext.current
    var showScriptHelp by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                var displayName = "Imported script.txt"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                }
                val mimeType = context.contentResolver.getType(uri)
                if (!isSupportedUserScriptFileName(displayName) && !isTextMimeType(mimeType)) {
                    controller.notifyToast("Choose a text or JavaScript source file")
                } else {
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
                    val sourceBytes = output.toByteArray()
                    val looksBinary = sourceBytes.any { it == 0.toByte() }
                    if (tooLarge) {
                        controller.notifyToast("Script files must be 512 KB or smaller")
                    } else if (looksBinary) {
                        controller.notifyToast("The selected file is binary, not text source")
                    } else {
                        controller.importScript(output.toString(Charsets.UTF_8.name()), displayName, mimeType)
                    }
                }
            } catch (_: Throwable) {
                controller.notifyToast("Could not read script file")
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(if (controller.isScriptEditorOpen) "User script" else "User scripts", "") {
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
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = { showScriptHelp = !showScriptHelp }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Script editor help")
                    }
                }
                if (showScriptHelp) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "Use a site match such as https://example.com/* or *://*.example.com/*. Imported scripts keep their source and metadata and start disabled. Scripts can read and change matching pages.",
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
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
                    OutlinedButton(onClick = { picker.launch(arrayOf(
                            "text/*",
                            "application/javascript",
                            "application/x-javascript",
                            "application/json",
                            "application/xml",
                            "application/yaml",
                            "application/x-yaml",
                            "application/toml"
                        )) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Folder, null)
                        Spacer(Modifier.width(5.dp))
                        Text("Import")
                    }
                }
                Spacer(Modifier.height(14.dp))
                val scopedScripts = scriptsForProfile(controller.scripts, controller.activeProfileId)
                if (scopedScripts.isEmpty()) {
                    EmptyState("No user scripts", "Write or import a script", Icons.Default.Code) { controller.openScriptEditor(null) }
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
    val context = LocalContext.current
    val bookmarks = controller.bookmarksForCurrentProfile()
    val folders = controller.bookmarkFoldersForCurrentProfile
    var selectedFolder by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf("Recent") }
    var showNewFolder by rememberSaveable { mutableStateOf(false) }
    var newFolderName by rememberSaveable { mutableStateOf("") }
    var editingBookmark by remember { mutableStateOf<MilaBookmark?>(null) }
    var editTitle by rememberSaveable { mutableStateOf("") }
    var editUrl by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Couldn't open this bookmark file")
                val data = stream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > 2_000_000) {
                            throw IllegalArgumentException("Bookmark files must be 2 MB or smaller")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toString(Charsets.UTF_8.name())
                }
                controller.importBookmarkHtml(data)
            }.onFailure { controller.notifyToast(it.message ?: "Couldn't import bookmarks") }
        }
    }
    val visible = bookmarks.filter { bookmark ->
        (selectedFolder == "All" || bookmark.folder == selectedFolder) &&
            (query.isBlank() || bookmark.title.contains(query, true) || bookmark.url.contains(query, true))
    }
    val orderedVisible = if (sortMode == "A–Z") visible.sortedBy { it.title.lowercase() } else visible
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(
            "Bookmarks",
            "Saved pages for this profile",
            actionLabel = if (bookmarks.isNotEmpty()) "Export" else null,
            onAction = controller::shareBookmarkExport
        ) { controller.navigateToScreen(MilaScreen.BROWSER) }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { showNewFolder = true }) { Text("New folder", fontSize = 11.sp) }
            OutlinedButton(onClick = { picker.launch(arrayOf("text/html", "text/*", "application/x-netscape-bookmark")) }) {
                Text("Import", fontSize = 11.sp)
            }
        }
        if (bookmarks.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search bookmarks") },
                leadingIcon = { Icon(Icons.Default.Search, null) }
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (listOf("All") + folders).distinct().forEach { folder ->
                    FilterChip(
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder },
                        label = { Text(folder, fontSize = 11.sp) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = sortMode == "Recent",
                    onClick = { sortMode = "Recent" },
                    label = { Text("Recent", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = sortMode == "A–Z",
                    onClick = { sortMode = "A–Z" },
                    label = { Text("A–Z", fontSize = 11.sp) }
                )
            }
        }
        if (bookmarks.isEmpty()) {
            EmptyState("No bookmarks", "Saved pages will appear here", Icons.Default.BookmarkBorder)
        } else if (orderedVisible.isEmpty()) {
            EmptyState("No matching bookmarks", "Try another folder or search term", Icons.Default.Search)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(orderedVisible, key = { it.id }) { item ->
                    var menuExpanded by rememberSaveable(item.id) { mutableStateOf(false) }
                    PageListRow(
                        item.title,
                        item.url,
                        Icons.Default.Bookmark,
                        onClick = { controller.openBookmark(item) },
                        onDelete = { controller.removeBookmark(item.id) },
                        trailingContent = {
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Bookmark actions")
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Edit") },
                                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                                        onClick = {
                                            editTitle = item.title
                                            editUrl = item.url
                                            editingBookmark = item
                                            menuExpanded = false
                                        }
                                    )
                                    folders.forEach { folder ->
                                        DropdownMenuItem(
                                            text = { Text("Move to $folder") },
                                            leadingIcon = { Icon(Icons.Default.Folder, null) },
                                            onClick = {
                                                controller.moveBookmarkToFolder(item.id, folder)
                                                menuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
    if (showNewFolder) {
        AlertDialog(
            onDismissRequest = { showNewFolder = false },
            title = { Text("New bookmark folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it.take(40) },
                    singleLine = true,
                    label = { Text("Folder name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.createBookmarkFolder(newFolderName)
                    selectedFolder = newFolderName.trim().ifBlank { "All" }
                    showNewFolder = false
                    newFolderName = ""
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolder = false }) { Text("Cancel") } }
        )
    }
    val currentEditingBookmark = editingBookmark
    if (currentEditingBookmark != null) {
        AlertDialog(
            onDismissRequest = { editingBookmark = null },
            title = { Text("Edit bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it.take(120) },
                        singleLine = true,
                        label = { Text("Title") }
                    )
                    OutlinedTextField(
                        value = editUrl,
                        onValueChange = { editUrl = it.take(2048) },
                        singleLine = true,
                        label = { Text("Web address") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.updateBookmark(currentEditingBookmark.id, editTitle, editUrl)
                    editingBookmark = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingBookmark = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HistoryScreen(controller: BrowserController) {
    val history = controller.historyForCurrentProfile()
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val visibleHistory = filterHistoryItems(history, query)
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(
            "History",
            "Recent pages from this profile",
            onBack = { controller.navigateToScreen(MilaScreen.BROWSER) },
            actionLabel = if (history.isNotEmpty()) "Clear" else null,
            onAction = { confirmClear = true }
        )
        if (history.isEmpty()) {
            EmptyState("No history", "Pages you visit will appear here", Icons.Default.History) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                placeholder = { Text("Search title or address") }
            )
            Spacer(Modifier.height(10.dp))
            if (visibleHistory.isEmpty()) {
                EmptyState(
                    "No matching pages",
                    "Try another title or web address",
                    Icons.Default.Search
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleHistory, key = { it.id }) { item ->
                        PageListRow(
                            item.title,
                            item.url,
                            Icons.Default.History,
                            onClick = { controller.openHistory(item) },
                            onDelete = { controller.removeHistoryEntry(item.id) }
                        )
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this profile's history?") },
            text = {
                Text("This removes visited pages from ${controller.activeProfile?.name ?: "this profile"} only. Other profiles, bookmarks and downloads are unchanged.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    controller.clearCurrentProfileHistory()
                    query = ""
                }) { Text("Clear history") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ReadingListScreen(controller: BrowserController) {
    val pages = controller.offlinePagesForCurrentProfile()
    var renamePageId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameTitle by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(
            "Reading list",
            "Offline reading stores extracted article text only. Embedded images, video, scripts and interactive page features are not archived."
        ) { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (pages.isEmpty()) {
            EmptyState("No offline articles", "Use Save offline from the browser tools on a readable page", Icons.Default.Article)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pages, key = { it.id }) { page ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            PageListRow(
                                page.title,
                                "Offline text · ${Uri.parse(page.url).host.orEmpty()}",
                                Icons.Default.Article,
                                onClick = { controller.openOfflinePage(page.id) },
                                onDelete = { controller.removeOfflinePage(page.id) }
                            )
                        }
                        IconButton(onClick = { controller.shareOfflinePage(page.id) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share offline article")
                        }
                        IconButton(onClick = {
                            renamePageId = page.id
                            renameTitle = page.title
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename offline article")
                        }
                    }
                }
            }
        }
    }
    if (renamePageId != null) {
        AlertDialog(
            onDismissRequest = { renamePageId = null },
            title = { Text("Rename saved article") },
            text = {
                OutlinedTextField(
                    value = renameTitle,
                    onValueChange = { renameTitle = it.take(120) },
                    singleLine = true,
                    label = { Text("Title") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    renamePageId?.let { controller.renameOfflinePage(it, renameTitle) }
                    renamePageId = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renamePageId = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ReaderModeScreen(controller: BrowserController) {
    val article = controller.readerDocument
    var fontScale by rememberSaveable(article?.url) { mutableIntStateOf(100) }
    var lineSpacing by rememberSaveable(article?.url) { mutableIntStateOf(150) }
    var readerTheme by rememberSaveable(article?.url) { mutableStateOf("Light") }
    var showHelp by rememberSaveable(article?.url) { mutableStateOf(false) }
    val dark = readerTheme == "Dark"
    val pageBackground = if (dark) Color(0xFF151719) else Color(0xFFF8F6F0)
    val pageText = if (dark) Color(0xFFE8EAED) else Color(0xFF25282A)
    Column(Modifier.fillMaxSize().background(pageBackground).padding(horizontal = 20.dp)) {
        ScreenHeader("Reader mode", "") {
            controller.readerDocument = null
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        if (article == null) {
            EmptyState("No article", "This page has no readable content", Icons.Default.Article)
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { fontScale = (fontScale - 10).coerceAtLeast(80) }) { Text("A−", fontSize = 12.sp) }
                Text("$fontScale%", fontSize = 10.sp, color = pageText)
                TextButton(onClick = { fontScale = (fontScale + 10).coerceAtMost(180) }) { Text("A+", fontSize = 12.sp) }
                TextButton(onClick = {
                    lineSpacing = when (lineSpacing) {
                        130 -> 150
                        150 -> 175
                        175 -> 200
                        else -> 130
                    }
                }) { Text("Line $lineSpacing%", fontSize = 10.sp) }
                TextButton(onClick = { readerTheme = if (dark) "Light" else "Dark" }) { Text(readerTheme, fontSize = 10.sp) }
                IconButton(onClick = { showHelp = true }) {
                    Icon(Icons.Default.HelpOutline, contentDescription = "Reader controls help", modifier = Modifier.size(18.dp))
                }
            }
            Text(
                article.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = pageText,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            Text(
                article.text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 18.sp * (fontScale / 100f),
                    lineHeight = (18.sp * (fontScale / 100f)) * (lineSpacing / 100f)
                ),
                color = pageText,
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(bottom = 30.dp)
            )
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("Reader controls") },
            text = { Text("A− and A+ change text size. Line cycles line spacing. Light and Dark change the reading surface. These settings affect the reader view only.") },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun DownloadsScreen(controller: BrowserController) {
    val downloads = controller.downloadsForCurrentProfile()
    val scopeLabel = if (controller.privateMode) {
        "Private transfers use an isolated in-app queue with pause and resume."
    } else {
        "This profile: ${controller.activeProfile?.name ?: "Personal"}. Standard transfers use Android DownloadManager; manual in-app pause/resume is not exposed by that API."
    }
    LaunchedEffect(controller.screen) {
        while (controller.screen == MilaScreen.DOWNLOADS) {
            controller.refreshDownloadProgress()
            delay(900)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Downloads", scopeLabel) { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (downloads.isEmpty()) {
            EmptyState("No downloads", "Downloads will appear here", Icons.Default.Download) {
                controller.navigateToScreen(MilaScreen.BROWSER)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                items(downloads, key = { it.id }) { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PageListRow(
                            item.title,
                            item.status + " · " + Uri.parse(item.url).host.orEmpty(),
                            Icons.Default.Download,
                            onClick = { controller.openDownload(item) },
                            onDelete = { controller.removeDownload(item) }
                        )
                        item.progressPercent?.let { percent ->
                            LinearProgressIndicator(
                                progress = { percent / 100f },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                            )
                            Text(
                                "$percent% · ${formatDownloadBytes(item.downloadedBytes)} / ${formatDownloadBytes(item.totalBytes)}",
                                modifier = Modifier.padding(horizontal = 10.dp),
                                fontSize = 10.sp,
                                color = MilaMuted
                            )
                        } ?: if (item.status == "Downloading") {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                        } else Unit
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (controller.canPauseDownload(item)) {
                                TextButton(onClick = { controller.pauseDownload(item) }) { Text("Pause") }
                            }
                            if (controller.canResumeDownload(item)) {
                                TextButton(onClick = { controller.resumeDownload(item) }) { Text("Resume") }
                            }
                            if (item.status == "Failed" || item.status == "Cancelled") {
                                TextButton(onClick = { controller.retryDownload(item) }) { Text("Retry") }
                            }
                            if (!controller.privateMode && item.status == "Paused") {
                                Text("Android will resume this download automatically", fontSize = 10.sp, color = MilaMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDownloadBytes(bytes: Long): String {
    if (bytes < 0L) return "Unknown"
    if (bytes < 1024L) return "${bytes} B"
    val units = listOf("KB", "MB", "GB", "TB")
    var amount = bytes.toDouble()
    var unitIndex = -1
    do {
        amount /= 1024.0
        unitIndex++
    } while (amount >= 1024.0 && unitIndex < units.lastIndex)
    return String.format(java.util.Locale.ROOT, "%.1f %s", amount, units[unitIndex])
}

@Composable
private fun SitePermissionsContent(controller: BrowserController) {
    val permissions = controller.sitePermissionsForCurrentProfile()
    if (permissions.isEmpty()) {
        EmptyState(
            "No site permissions",
            "Camera, microphone and location choices for this profile will appear here.",
            Icons.Default.Security
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            permissions.forEach { item ->
                PageListRow(
                    item.origin,
                    "${item.permission} · ${if (item.allowed) "Allowed" else "Blocked"}",
                    Icons.Default.Security,
                    onClick = {},
                    onDelete = { controller.removeSitePermission(item.id) }
                )
            }
        }
    }
}

@Composable
private fun SitePermissionsScreen(controller: BrowserController) {
    val profileName = controller.activeProfile?.name ?: "Personal"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        ScreenHeader("Site permissions", "Saved for $profileName") {
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        SitePermissionsContent(controller)
    }
}

@Composable
private fun BrowserMenuSheet(
    controller: BrowserController,
    onNavigateToScreen: (MilaScreen) -> Unit
) {
    val canBack = controller.activeTab?.canGoBack == true
    val canForward = controller.activeTab?.canGoForward == true
    val openedFromProfiles = controller.sheet == MilaSheet.PROFILE_TOOLS
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showTranslationPicker by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 520.dp)
            .padding(horizontal = 14.dp).padding(bottom = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { controller.sheet = toolsExitDestination(controller.sheet) }) {
                Icon(
                    if (openedFromProfiles) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,
                    contentDescription = if (openedFromProfiles) "Back to profiles" else "Close more tools"
                )
            }
            Text("More tools", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            if (openedFromProfiles) {
                IconButton(onClick = { showHelp = true }) {
                    Icon(Icons.Default.HelpOutline, contentDescription = "More tools help")
                }
            }
        }
        if (!openedFromProfiles) {
            SectionTitle("Navigation")
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (controller.activeToolbarShowBack) {
                    CompactNavigationAction("Back", Icons.AutoMirrored.Filled.ArrowBack, Modifier.weight(1f)) {
                        controller.sheet = MilaSheet.NONE
                        if (canBack) controller.goBack()
                    }
                }
                CompactNavigationAction("Forward", Icons.AutoMirrored.Filled.ArrowForward, Modifier.weight(1f)) {
                    controller.sheet = MilaSheet.NONE
                    if (canForward) controller.goForward()
                }
                CompactNavigationAction("Home", Icons.Default.Home, Modifier.weight(1f)) {
                    controller.sheet = MilaSheet.NONE
                    controller.goHome()
                }
            }
        }
        if (openedFromProfiles) {
            ProfileMoreToolsContent(controller, onNavigateToScreen)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 6.dp)
            ) {
                item(key = "tools-profile-heading", span = { GridItemSpan(maxLineSpan) }) {
                    SectionTitle(if (controller.privateMode) "Private session" else "This profile")
                }
                item(key = "tool-new-tab") {
                    ToolIconAction("New tab", Icons.Default.Add) {
                        controller.sheet = MilaSheet.NONE
                        controller.createTab()
                    }
                }
                item(key = "tool-desktop-site") {
                    ToolIconAction(
                        if (controller.activeDesktopSite) "Mobile site" else "Desktop site",
                        Icons.Default.Web
                    ) {
                        controller.sheet = MilaSheet.NONE
                        controller.updateDesktopSite(!controller.activeDesktopSite)
                    }
                }
                item(key = "tool-tabs-profiles") {
                    ToolIconAction("Tabs and profiles", Icons.Default.Tab) { controller.openProfiles() }
                }
                if (!controller.privateMode) {
                    item(key = "tool-site-permissions") {
                        ToolIconAction("Site permissions", Icons.Default.Security) {
                            onNavigateToScreen(MilaScreen.SITE_PERMISSIONS)
                        }
                    }
                    item(key = "tool-bookmark-page") {
                        ToolIconAction("Bookmark page", Icons.Default.Bookmark) {
                            controller.sheet = MilaSheet.NONE
                            controller.addBookmark()
                        }
                    }
                    item(key = "tool-bookmarks") {
                        ToolIconAction("Bookmarks", Icons.Default.Bookmark) {
                            onNavigateToScreen(MilaScreen.BOOKMARKS)
                        }
                    }
                    item(key = "tool-history") {
                        ToolIconAction("History", Icons.Default.History) {
                            onNavigateToScreen(MilaScreen.HISTORY)
                        }
                    }
                    item(key = "tool-scripts") {
                        ToolIconAction("User scripts", Icons.Default.Code) {
                            onNavigateToScreen(MilaScreen.SCRIPTS)
                        }
                    }
                }
                item(key = "tool-translate") {
                    ToolIconAction("Translate", Icons.Default.Translate) { showTranslationPicker = true }
                }
                item(key = "tool-add-home") {
                    ToolIconAction("Add to Home", Icons.Default.AddToHomeScreen) {
                        controller.sheet = MilaSheet.NONE
                        controller.addCurrentPageToHomeScreen()
                    }
                }
                item(key = "tool-reader") {
                    ToolIconAction("Reader mode", Icons.Default.Article) {
                        controller.sheet = MilaSheet.NONE
                        controller.openReaderMode()
                    }
                }
                item(key = "tool-save-offline") {
                    ToolIconAction("Save offline", Icons.Default.Download) {
                        controller.sheet = MilaSheet.NONE
                        controller.saveCurrentPageOffline()
                    }
                }
                if (!controller.privateMode) {
                    item(key = "tool-reading-list") {
                        ToolIconAction("Reading list", Icons.Default.BookmarkBorder) {
                            onNavigateToScreen(MilaScreen.READING_LIST)
                        }
                    }
                }
                item(key = "tool-share") {
                    ToolIconAction("Share page", Icons.Default.Share) {
                        controller.sheet = MilaSheet.NONE
                        controller.shareCurrentPage()
                    }
                }
                item(key = "tool-save-pdf") {
                    ToolIconAction("Save as PDF", Icons.Default.PictureAsPdf) {
                        controller.sheet = MilaSheet.NONE
                        controller.saveCurrentPageAsPdf()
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
                item(key = "tools-app-heading", span = { GridItemSpan(maxLineSpan) }) {
                    SectionTitle("Application")
                }
                item(key = "tool-downloads") {
                    ToolIconAction("Downloads", Icons.Default.Download) {
                        onNavigateToScreen(MilaScreen.DOWNLOADS)
                    }
                }
                item(key = "tool-settings") {
                    ToolIconAction("Settings", Icons.Default.Settings) {
                        onNavigateToScreen(MilaScreen.SETTINGS)
                    }
                }
            }
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("Profile tools") },
            text = { Text("Open a pill to see tools for this profile. Browser-wide actions stay in the browser menu.") },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
    if (showTranslationPicker) {
        AlertDialog(
            onDismissRequest = { showTranslationPicker = false },
            title = { Text("Translate page") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Choose a language. Google Translate opens in a new tab and uses the network.", fontSize = 12.sp, color = MilaMuted)
                    listOf(
                        "English" to "en", "Spanish" to "es", "French" to "fr",
                        "German" to "de", "Portuguese" to "pt", "Hindi" to "hi",
                        "Japanese" to "ja", "Chinese" to "zh"
                    ).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (label, code) ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        showTranslationPicker = false
                                        controller.sheet = MilaSheet.NONE
                                        controller.openTranslation(code)
                                    },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTranslationPicker = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun ProfileMoreToolsContent(
    controller: BrowserController,
    onNavigateToScreen: (MilaScreen) -> Unit
) {
    val groups = listOf("Sites", "Scripts", "Privacy", "Saved", "Activity")
    var expandedGroup by rememberSaveable { mutableStateOf("Sites") }
    var categoryHelp by rememberSaveable { mutableStateOf<String?>(null) }
    val categoryHelpText = when (categoryHelp) {
        "Sites" -> "Open details for the current website, including its security and connection information."
        "Scripts" -> "Import, write, edit and control user scripts for this browser profile."
        "Privacy" -> "Review saved site permissions for this profile and remove individual grants."
        "Saved" -> "Open this profile's bookmarks and offline reading list, or save the current page."
        "Activity" -> "View this profile's browsing history and downloads."
        else -> ""
    }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        groups.chunked(2).forEach { rowGroups ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowGroups.forEach { group ->
                    val groupIcon = when (group) {
                        "Sites" -> Icons.Default.Web
                        "Scripts" -> Icons.Default.Code
                        "Privacy" -> Icons.Default.Security
                        "Saved" -> Icons.Default.BookmarkBorder
                        else -> Icons.Default.History
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = expandedGroup == group,
                            onClick = { expandedGroup = if (expandedGroup == group) "" else group },
                            leadingIcon = { Icon(groupIcon, null, modifier = Modifier.size(15.dp)) },
                            label = { Text(group, fontSize = 12.sp) }
                        )
                        IconButton(
                            onClick = { categoryHelp = group },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.HelpOutline,
                                contentDescription = "$group help",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        val actions = when (expandedGroup) {
            "Sites" -> listOf(Triple("Site info", Icons.Default.Info) { controller.openSiteInformation() })
            "Scripts" -> listOf(Triple("Scripts", Icons.Default.Code) { onNavigateToScreen(MilaScreen.SCRIPTS) })
            "Privacy" -> listOf(Triple("Permissions", Icons.Default.Security) { onNavigateToScreen(MilaScreen.SITE_PERMISSIONS) })
            "Saved" -> listOf(
                Triple("Bookmarks", Icons.Default.Bookmark) { onNavigateToScreen(MilaScreen.BOOKMARKS) },
                Triple("Reading list", Icons.Default.Article) { onNavigateToScreen(MilaScreen.READING_LIST) },
                Triple("Bookmark page", Icons.Default.BookmarkBorder) { controller.sheet = MilaSheet.NONE; controller.addBookmark() }
            )
            "Activity" -> listOf(
                Triple("History", Icons.Default.History) { onNavigateToScreen(MilaScreen.HISTORY) },
                Triple("Downloads", Icons.Default.Download) { onNavigateToScreen(MilaScreen.DOWNLOADS) }
            )
            else -> emptyList()
        }
        if (actions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                actions.forEach { action -> ProfileToolActionRow(action.first, action.second, action.third) }
            }
        }
    }
    if (categoryHelp != null) {
        AlertDialog(
            onDismissRequest = { categoryHelp = null },
            title = { Text(categoryHelp.orEmpty()) },
            text = { Text(categoryHelpText) },
            confirmButton = { TextButton(onClick = { categoryHelp = null }) { Text("OK") } }
        )
    }
}

@Composable
private fun ProfileToolActionRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            Text(label, fontWeight = FontWeight.Medium, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CompactNavigationAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier.heightIn(min = 58.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        Text(label, fontSize = 10.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            .heightIn(min = 78.dp)
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 7.dp, horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(25.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(5.dp))
            Text(
                label,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProfilesSheet(controller: BrowserController) {
    var deleteConfirmation by remember { mutableStateOf<BrowserProfile?>(null) }
    var groupDialogVisible by rememberSaveable { mutableStateOf(false) }
    var groupNameDraft by rememberSaveable { mutableStateOf("") }
    var tabSearchQuery by rememberSaveable { mutableStateOf("") }
    var selectedGroup by rememberSaveable { mutableStateOf("All") }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var showRecentlyClosed by rememberSaveable { mutableStateOf(false) }
    var bulkCloseAction by rememberSaveable { mutableStateOf("") }
    val selectedTabIds = remember { mutableStateListOf<String>() }
    val activeProfile = controller.activeProfile
    val profileTabs = controller.tabsForCurrentProfile()
    val recentlyClosed = controller.recentlyClosedForCurrentProfile()
    val groupNames = profileTabs.mapNotNull { it.groupName }.distinct().sorted()
    val orderedProfileTabs = orderPinnedTabsFirst(profileTabs, controller.activeProfileId)
    val visibleTabs = if (showRecentlyClosed) {
        recentlyClosed.filter { tab -> tabSearchQuery.isBlank() || tab.title.contains(tabSearchQuery, true) || tab.url.contains(tabSearchQuery, true) }
    } else {
        filterBrowserTabs(orderedProfileTabs, tabSearchQuery, selectedGroup.takeIf { it != "All" })
    }
    val profileBounds = remember { mutableMapOf<String, Rect>() }
    val tabBounds = remember { mutableMapOf<String, Rect>() }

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
                if (controller.privateMode) "Private" else "Profiles",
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
                    enabled = controller.profileIsolationAvailable,
                    onClick = { controller.openProfileEditor() }
                ) { Icon(Icons.Default.Add, "Add profile") }
                IconButton(
                    enabled = activeProfile != null && activeProfile.let {
                        canDeleteProfile(it, controller.profiles.size)
                    },
                    onClick = { deleteConfirmation = activeProfile }
                ) { Icon(Icons.Default.Delete, "Delete profile") }
            }
            IconButton(onClick = controller::openProfileTools) {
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
                        .padding(horizontal = 7.dp, vertical = 8.dp)
                        .longPressReorderTarget(profile.id, profileBounds, controller::moveProfile),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Color(profile.accent)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            profileGlyph(profile.iconKey),
                            contentDescription = profile.name + " profile",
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

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = tabSearchQuery,
                onValueChange = { tabSearchQuery = it },
                modifier = Modifier.weight(1f).height(48.dp),
                singleLine = true,
                placeholder = { Text(if (showRecentlyClosed) "Search closed tabs" else "Search tabs", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(17.dp)) },
                textStyle = MaterialTheme.typography.bodySmall,
            )
            IconButton(
                onClick = {
                    selectionMode = !selectionMode
                    selectedTabIds.clear()
                    showRecentlyClosed = false
                },
                enabled = !controller.privateMode && !showRecentlyClosed
            ) {
                Icon(Icons.Default.Check, contentDescription = "Select multiple tabs")
            }
            TextButton(
                onClick = {
                    showRecentlyClosed = !showRecentlyClosed
                    selectedTabIds.clear()
                    selectionMode = false
                    selectedGroup = "All"
                },
                enabled = !controller.privateMode
            ) {
                Text(if (showRecentlyClosed) "Open" else "Closed", fontSize = 10.sp)
            }
        }
        if (!showRecentlyClosed && groupNames.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                (listOf("All") + groupNames).forEach { group ->
                    FilterChip(
                        selected = selectedGroup == group,
                        onClick = { selectedGroup = group },
                        label = { Text(group, fontSize = 10.sp) }
                    )
                }
            }
        }
        if (selectionMode && selectedTabIds.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${selectedTabIds.size}", fontSize = 11.sp, color = MilaMuted)
                TextButton(onClick = { groupDialogVisible = true }) { Text("Group", fontSize = 10.sp) }
                TextButton(onClick = { controller.bookmarkTabs(selectedTabIds); selectedTabIds.clear() }, enabled = !controller.privateMode) { Text("Save", fontSize = 10.sp) }
                TextButton(onClick = { controller.shareTabs(selectedTabIds); selectedTabIds.clear() }) { Text("Share", fontSize = 10.sp) }
                TextButton(onClick = { controller.closeTabs(selectedTabIds); selectedTabIds.clear(); selectionMode = false }) { Text("Close", fontSize = 10.sp) }
                if (!controller.privateMode) {
                    TextButton(onClick = { bulkCloseAction = "others" }) { Text("Others", fontSize = 10.sp) }
                    TextButton(onClick = { bulkCloseAction = "all" }) { Text("All", fontSize = 10.sp) }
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
            gridItems(visibleTabs, key = { it.id }) { tab ->
                val recentlyClosedItem = showRecentlyClosed
                TabPreviewCard(
                    tab = tab,
                    showPreview = !recentlyClosedItem && controller.showTabPreviews,
                    previewSize = controller.activeTabPreviewSize,
                    onClick = {
                        if (recentlyClosedItem) {
                            controller.reopenRecentlyClosedTab(tab.id)
                            showRecentlyClosed = false
                        } else if (selectionMode) {
                            if (tab.id in selectedTabIds) selectedTabIds.remove(tab.id) else selectedTabIds.add(tab.id)
                        } else {
                            controller.selectTab(tab.id)
                        }
                    },
                    onClose = {
                        if (recentlyClosedItem) controller.reopenRecentlyClosedTab(tab.id)
                        else controller.requestCloseTab(tab.id)
                    },
                    isCurrent = !recentlyClosedItem && tab.id == controller.activeTabId,
                    isPinned = !recentlyClosedItem && tab.isPinned,
                    groupName = if (recentlyClosedItem) "Closed" else tab.groupName,
                    selectionMode = selectionMode,
                    isRecentlyClosed = recentlyClosedItem,
                    isSelected = tab.id in selectedTabIds,
                    onToggleSelection = {
                        if (tab.id in selectedTabIds) selectedTabIds.remove(tab.id) else selectedTabIds.add(tab.id)
                    },
                    onTogglePin = { if (!recentlyClosedItem) controller.togglePinTab(tab.id) },
                    dragModifier = if (recentlyClosedItem) Modifier else
                        Modifier.longPressReorderTarget(tab.id, tabBounds) { fromId, toId ->
                            controller.moveTabWithinProfile(controller.activeProfileId, fromId, toId)
                        }
                )
            }
            if (!showRecentlyClosed && tabSearchQuery.isBlank() && selectedGroup == "All") {
                item(key = "new-tab") {
                    AddTabCard(previewSize = controller.activeTabPreviewSize, onClick = {
                        controller.sheet = MilaSheet.NONE
                        controller.createTab(profileId = controller.activeProfileId)
                    })
                }
            }
        }
    }

    if (bulkCloseAction.isNotBlank()) {
        val closingOthers = bulkCloseAction == "others"
        AlertDialog(
            onDismissRequest = { bulkCloseAction = "" },
            title = { Text(if (closingOthers) "Close other tabs?" else "Close all tabs in this profile?") },
            text = {
                Text(
                    if (closingOthers) "Tabs selected above will stay open. All other tabs in this profile will close."
                    else "Every tab in this profile will close. A new blank tab will remain."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val keep = selectedTabIds.toList()
                    if (closingOthers) controller.closeOtherTabs(keep)
                    else controller.closeAllTabsInCurrentProfile()
                    selectedTabIds.clear()
                    selectionMode = false
                    bulkCloseAction = ""
                }) { Text("Close tabs") }
            },
            dismissButton = { TextButton(onClick = { bulkCloseAction = "" }) { Text("Cancel") } }
        )
    }
    if (groupDialogVisible) {
        AlertDialog(
            onDismissRequest = { groupDialogVisible = false },
            title = { Text("Create tab group") },
            text = {
                OutlinedTextField(
                    value = groupNameDraft,
                    onValueChange = { groupNameDraft = it.take(32) },
                    singleLine = true,
                    label = { Text("Group name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.setTabGroup(selectedTabIds, groupNameDraft)
                    groupDialogVisible = false
                    groupNameDraft = ""
                    selectedTabIds.clear()
                    selectionMode = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { groupDialogVisible = false }) { Text("Cancel") } }
        )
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
private fun SharedSheetContent(
    controller: BrowserController,
    onNavigateToScreen: (MilaScreen) -> Unit
) {
    when (controller.sheet) {
        MilaSheet.PROFILES -> ProfilesSheet(controller)
        MilaSheet.PROFILE_TOOLS, MilaSheet.BROWSER_MENU ->
            BrowserMenuSheet(controller, onNavigateToScreen)
        MilaSheet.SITE_INFO -> SiteInfoSheet(controller)
        MilaSheet.SITE_PERMISSION -> SitePermissionSheet(controller)
        MilaSheet.CLOSE_TAB -> CloseTabSheet(controller)
        MilaSheet.FIND_IN_PAGE -> FindSheet(controller)
        MilaSheet.PAGE_CONTEXT_MENU -> PageContextMenuSheet(controller)
        MilaSheet.PROFILE_EDITOR -> ProfileEditorSheet(controller)
        MilaSheet.NONE -> Unit
    }
}



@Composable
private fun PageContextMenuSheet(controller: BrowserController) {
    val context = controller.pageContextMenu
    var expandedGroup by rememberSaveable(context?.contextId) {
        mutableStateOf(
            when {
                context?.hasLink == true -> "Link"
                context?.hasVideo == true -> "Video"
                context?.hasImage == true -> "Image"
                else -> ""
            }
        )
    }
    if (context == null) {
        LaunchedEffect(Unit) { controller.dismissPageContextMenu() }
        return
    }
    val groups = buildList {
        if (context.hasLink) add("Link")
        if (context.hasVideo) add("Video")
        if (context.hasImage) add("Image")
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Open item", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            IconButton(onClick = controller::dismissPageContextMenu) {
                Icon(Icons.Default.Close, contentDescription = "Close context menu")
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            groups.forEach { group ->
                val icon = when (group) {
                    "Link" -> Icons.Default.Link
                    "Video" -> Icons.Default.PlayArrow
                    else -> Icons.Default.Image
                }
                FilterChip(
                    selected = expandedGroup == group,
                    onClick = { expandedGroup = if (expandedGroup == group) "" else group },
                    leadingIcon = { Icon(icon, null, modifier = Modifier.size(15.dp)) },
                    label = { Text(group, fontSize = 12.sp) }
                )
            }
        }
        val previewTarget = when (expandedGroup) {
            "Link" -> context.linkUrl ?: context.imageUrl
            "Video" -> context.videoUrl
            "Image" -> context.imageUrl
            else -> context.linkUrl ?: context.videoUrl ?: context.imageUrl
        }
        if (!previewTarget.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) {
                    Text(
                        context.linkLabel?.takeIf { it.isNotBlank() }
                            ?: Uri.parse(previewTarget).host.orEmpty().ifBlank { "Selected page item" },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        previewTarget,
                        fontSize = 10.sp,
                        color = MilaMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        val linkTarget = context.linkUrl ?: context.imageUrl ?: context.videoUrl
        when (expandedGroup) {
            "Link" -> {
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Open", Icons.Default.OpenInBrowser) { controller.openContextInCurrentTab() },
                        ContextMenuAction("New tab", Icons.Default.Tab) { controller.openContextInNewTab() },
                        ContextMenuAction("Background", Icons.Default.OpenInBrowser) { controller.openContextInNewTab(background = true) },
                        ContextMenuAction("Private", Icons.Default.VisibilityOff) { controller.openContextInPrivate() }
                    )
                )
                ContextMenuActionRow(
                    actions = listOfNotNull(
                        context.linkLabel?.takeIf { it.isNotBlank() }?.let {
                            ContextMenuAction("Copy text", Icons.Default.ContentCopy) {
                                controller.copyContextTextOrLink(copyText = true)
                            }
                        },
                        ContextMenuAction("Copy link", Icons.Default.ContentCopy) {
                            controller.copyContextTextOrLink()
                        },
                        ContextMenuAction("Share", Icons.Default.Share) { controller.shareContextLink() },
                        ContextMenuAction("Download", Icons.Default.Download) { controller.downloadContextResource("Link") }
                    )
                )
            }
            "Video" -> {
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Play", Icons.Default.PlayArrow) { controller.playContextVideo() },
                        ContextMenuAction("Open", Icons.Default.OpenInBrowser) { controller.openContextInCurrentTab("Video") },
                        ContextMenuAction("New tab", Icons.Default.Tab) { controller.openContextInNewTab(kind = "Video") },
                        ContextMenuAction("Background", Icons.Default.OpenInBrowser) { controller.openContextInNewTab(background = true, kind = "Video") },
                        ContextMenuAction("Private", Icons.Default.VisibilityOff) { controller.openContextInPrivate("Video") }
                    )
                )
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Copy link", Icons.Default.ContentCopy) { controller.copyContextTextOrLink(kind = "Video") },
                        ContextMenuAction("Share", Icons.Default.Share) { controller.shareContextLink("Video") },
                        ContextMenuAction("Download", Icons.Default.Download) { controller.downloadContextResource("Video") }
                    )
                )
            }
            "Image" -> {
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Open", Icons.Default.OpenInBrowser) { controller.openContextInCurrentTab("Image") },
                        ContextMenuAction("New tab", Icons.Default.Tab) { controller.openContextInNewTab(kind = "Image") },
                        ContextMenuAction("Background", Icons.Default.OpenInBrowser) { controller.openContextInNewTab(background = true, kind = "Image") },
                        ContextMenuAction("Private", Icons.Default.VisibilityOff) { controller.openContextInPrivate("Image") },
                        ContextMenuAction("Copy link", Icons.Default.ContentCopy) { controller.copyContextTextOrLink(kind = "Image") },
                        ContextMenuAction("Share", Icons.Default.Share) { controller.shareContextLink("Image") },
                        ContextMenuAction("Download", Icons.Default.Download) { controller.downloadContextResource("Image") }
                    )
                )
            }
            else -> Text("Choose Link, Video or Image", color = MilaMuted, fontSize = 12.sp)
        }
        if (linkTarget.isNullOrBlank()) {
            Text("This item is no longer available.", color = MilaMuted, fontSize = 11.sp)
        }
    }
}

private data class ContextMenuAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
private fun ContextMenuActionRow(actions: List<ContextMenuAction>) {
    actions.chunked(3).forEach { rowActions ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            rowActions.forEach { action ->
                Card(
                    onClick = action.onClick,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                        .semantics { contentDescription = action.label },
                    shape = RoundedCornerShape(13.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(action.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        Text(action.label, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            repeat(3 - rowActions.size) { Spacer(Modifier.weight(1f)) }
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
        if (secure) {
            val certificate = controller.activeTlsCertificate
            if (certificate != null) {
                HorizontalDivider(color = MilaStroke)
                Text("Certificate", fontSize = 12.sp, color = MilaMuted)
                Text("Issued to · ${certificate.issuedTo?.dName.orEmpty()}", fontSize = 12.sp)
                Text("Issued by · ${certificate.issuedBy?.dName.orEmpty()}", fontSize = 12.sp)
                certificate.validNotAfterDate?.let {
                    Text("Valid until · ${java.text.DateFormat.getDateInstance().format(it)}", fontSize = 12.sp)
                }
            } else {
                Text("TLS certificate details are unavailable from this WebView provider.", fontSize = 11.sp, color = MilaMuted)
            }
        }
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
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (controller.findMatchCount == 0) "0 matches"
                else "${controller.findActiveMatchIndex} of ${controller.findMatchCount}",
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                color = MilaMuted
            )
            IconButton(onClick = controller::findPrevious, enabled = controller.findMatchCount > 0) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous match")
            }
            IconButton(onClick = controller::findNext, enabled = controller.findMatchCount > 0) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next match")
            }
            TextButton(onClick = { controller.findOnPage(query); controller.sheet = MilaSheet.NONE }) {
                Text("Find")
            }
        }
    }
}


@Composable
private fun ScreenHeader(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onBack: () -> Unit
) {
    var showHelp by rememberSaveable(title) { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
        if (subtitle.isNotBlank()) {
            IconButton(onClick = { showHelp = true }) {
                Icon(Icons.Default.HelpOutline, contentDescription = "$title help", modifier = Modifier.size(18.dp))
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
    if (showHelp && subtitle.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { Text(subtitle) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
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
    onChange: (Boolean) -> Unit,
    helpText: String? = subtitle
) {
    var showHelp by rememberSaveable(title) { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        if (!helpText.isNullOrBlank()) {
            IconButton(onClick = { showHelp = true }) {
                Icon(Icons.Default.HelpOutline, contentDescription = "$title help", modifier = Modifier.size(18.dp))
            }
        }
    }
    if (showHelp && !helpText.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { Text(helpText) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun SettingChoice(
    title: String,
    current: String,
    options: List<String>,
    helpText: String? = null,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var showHelp by rememberSaveable(title) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, Modifier.weight(1f).clickable { expanded = true }, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(current, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Default.ExpandMore, contentDescription = "$title options", tint = MaterialTheme.colorScheme.primary)
            }
            if (!helpText.isNullOrBlank()) {
                IconButton(onClick = { showHelp = true }) {
                    Icon(Icons.Default.HelpOutline, contentDescription = "$title help", modifier = Modifier.size(18.dp))
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "$title option $option"
                    },
                    text = { Text(option) },
                    leadingIcon = if (option == current) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        expanded = false
                        if (option != current) onSelect(option)
                    }
                )
            }
        }
    }
    if (showHelp && !helpText.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { Text(helpText) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}
@Composable
private fun SettingAction(title: String, subtitle: String?, icon: ImageVector, onClick: () -> Unit) {
    var showHelp by rememberSaveable(title) { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        if (!subtitle.isNullOrBlank()) {
            IconButton(onClick = { showHelp = true }) {
                Icon(Icons.Default.HelpOutline, contentDescription = "$title help", modifier = Modifier.size(18.dp))
            }
        }
        IconButton(onClick = onClick) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = title, tint = MilaMuted, modifier = Modifier.size(18.dp))
        }
    }
    if (showHelp && !subtitle.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { Text(subtitle) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}
@Composable
private fun SettingActionHelpRow(
    title: String,
    icon: ImageVector,
    helpText: String,
    onClick: () -> Unit
) {
    var showHelp by rememberSaveable(title) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f).clickable(onClick = onClick), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        IconButton(onClick = onClick) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = title, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { showHelp = true }) {
            Icon(Icons.Default.HelpOutline, contentDescription = "$title help", modifier = Modifier.size(18.dp))
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { Text(helpText) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun SettingHelpAction(title: String, icon: ImageVector, helpText: String) {
    var showHelp by rememberSaveable(title) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        IconButton(onClick = { showHelp = true }) {
            Icon(Icons.Default.HelpOutline, contentDescription = "$title help", modifier = Modifier.size(18.dp))
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { Text(helpText) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun PageListRow(
    title: String,
    url: String,
    icon: ImageVector,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Card(onClick = onClick, shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(url, fontSize = 11.sp, color = MilaMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trailingContent?.invoke()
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
