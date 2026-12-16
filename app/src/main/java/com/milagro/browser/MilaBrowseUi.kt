package com.milagro.browser

import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
fun MilaBrowseApp(controller: BrowserController, activity: ComponentActivity) {
    val context = LocalContext.current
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
    BackHandler(enabled = controller.shouldInterceptSystemBack) {
        if (!controller.handleBack()) activity.finish()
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
            // Android owns the keyboard and delivers the IME inset. Apply that
            // platform inset once at the browser root so edge-to-edge WebView content
            // follows the resized viewport; no app-owned keyboard control is used.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .windowInsetsPadding(WindowInsets.ime)
            ) {
                BrowserScreen(controller)
                if (controller.screen != MilaScreen.BROWSER) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = scheme.background
                    ) {
                        when (controller.screen) {
                            MilaScreen.BROWSER -> Unit
                            MilaScreen.SETTINGS -> SettingsScreen(controller)
                            MilaScreen.CUSTOMIZATIONS -> CustomizationsScreen(controller)
                            MilaScreen.SCRIPTS -> ScriptsScreen(controller)
                            MilaScreen.BOOKMARKS -> BookmarksScreen(controller)
                            MilaScreen.HISTORY -> HistoryScreen(controller)
                            MilaScreen.DOWNLOADS -> DownloadsScreen(controller)
                            MilaScreen.SITE_PERMISSIONS -> SitePermissionsScreen(controller)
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
        if (isBrowserScreen) {
            key(tab?.id ?: "no-active-tab") {
                AddressToolbar(controller)
            }
            if (!isNewTab && tab?.loading == true) {
                LinearProgressIndicator(
                    progress = { (tab.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent
                )
            } else {
                Spacer(Modifier.height(2.dp))
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // This AndroidView is deliberately stable: it is never keyed to a tab.
            // Each open WebView remains attached to this one host while selection
            // changes only which existing view is brought to the front.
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
                    // Keep every child attached, but let Compose overlays/new-tab
                    // content draw above the WebView surface when the browser is not
                    // the active full-screen destination.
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

@Composable
private fun AddressToolbar(controller: BrowserController) {
    val tab = controller.activeTab ?: return
    var editingAddress by rememberSaveable(tab.id) { mutableStateOf(false) }
    var addressFocusStartedAtMs by remember(tab.id) { mutableStateOf(0L) }
    val focusManager = LocalFocusManager.current
    val addressDisplayText = if (tab.url == "about:blank") {
        ""
    } else {
        tab.title.takeIf { it.isNotBlank() && it != tab.url }
            ?: Uri.parse(tab.url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
            ?: "Search or type URL"
    }
    // Keep the same text-input node attached for the entire lifetime of this tab.
    // The tap handler can focus it in the original input event instead of waiting
    // for a conditional Compose insertion and a later LaunchedEffect frame.
    val queryState = rememberTextFieldState(initialText = addressDisplayText)
    val addressFocusRequester = remember { FocusRequester() }
    ImeLatencyProbe(
        "ADDRESS_EDITOR",
        editingAddress,
        addressFocusStartedAtMs,
        onKeyboardDismissed = {
            editingAddress = false
            focusManager.clearFocus()
        }
    )
    val submitAddress = {
        val input = queryState.text.toString()
        if (input.isNotBlank()) controller.navigate(input)
        editingAddress = false
        focusManager.clearFocus()
    }
    BackHandler(enabled = editingAddress) {
        editingAddress = false
        focusManager.clearFocus()
    }
    LaunchedEffect(tab.id, editingAddress, tab.url, tab.title) {
        if (!editingAddress) {
            queryState.setTextAndPlaceCursorAtEnd(addressDisplayText)
        }
    }

    val toolbarHeightDp = controller.activeToolbarHeightDp
    val addressPillHeightDp = controller.activeAddressPillHeightDp
    val gradient = milaGradients[controller.activeToolbarGradientIndex]
    val gradientBrush = Brush.horizontalGradient(
        listOf(Color(gradient.startColor.toInt()), Color(gradient.endColor.toInt()))
    )

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MilaStroke)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .height(toolbarHeightDp.dp)
                    .padding(start = 7.dp, end = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                IconButton(onClick = controller::goHome, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Home, "Home", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                }

                Surface(
                    modifier = Modifier.weight(1f).height(addressPillHeightDp.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(enabled = !editingAddress) {
                            addressFocusStartedAtMs = android.os.SystemClock.elapsedRealtime()
                            queryState.setTextAndPlaceCursorAtEnd(tab.url.takeUnless { it == "about:blank" }.orEmpty())
                            editingAddress = true
                            // The field is already composed, so focus is requested synchronously
                            // in the tap callback rather than in a post-composition effect.
                            addressFocusRequester.requestFocus()
                        }
                        .semantics { contentDescription = "Address bar" },
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 10.dp, end = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (tab.url == "about:blank") {
                        SearchEngineMark(controller.searchEngine)
                    } else if (controller.activeToolbarShowPageIcon) {
                        Icon(
                            if (tab.url.startsWith("https://")) Icons.Default.Lock else Icons.Default.Web,
                            contentDescription = "Page identity",
                            tint = Color(gradient.startColor.toInt()),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    BasicTextField(
                        state = queryState,
                        modifier = Modifier.weight(1f)
                            .focusRequester(addressFocusRequester)
                            .padding(horizontal = 8.dp)
                            .heightIn(min = 32.dp)
                            .onFocusChanged { focus ->
                                // Also support direct taps on the already-mounted
                                // text field if its pointer handler wins over the
                                // surrounding address-bar surface click.
                                if (focus.isFocused && !editingAddress) {
                                    addressFocusStartedAtMs = android.os.SystemClock.elapsedRealtime()
                                    queryState.setTextAndPlaceCursorAtEnd(
                                        tab.url.takeUnless { it == "about:blank" }.orEmpty()
                                    )
                                    editingAddress = true
                                }
                            },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        keyboardOptions = KeyboardOptions(
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        onKeyboardAction = { submitAddress() },
                        decorator = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (queryState.text.isEmpty()) {
                                    Text("Search or type URL", color = MilaMuted, fontSize = 13.sp)
                                }
                                innerTextField()
                            }
                        }
                    )
                    if (editingAddress) {
                        IconButton(onClick = submitAddress, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, "Go", modifier = Modifier.size(17.dp))
                        }
                    } else {
                        Icon(
                            Icons.Default.ExpandMore,
                            contentDescription = "Address options",
                            tint = MilaMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    }
                }

                if (controller.activeToolbarShowReload && !editingAddress && tab.url != "about:blank") {
                    IconButton(onClick = controller::reload, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Refresh, "Reload", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }

                Surface(
                    modifier = Modifier.width(42.dp).height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { controller.openProfiles() }
                        .semantics { contentDescription = "Tabs" },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.3.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            controller.tabsForCurrentProfile().size.toString(),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                IconButton(onClick = controller::openBrowserMenu, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.MoreVert, "More tools", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(21.dp))
                }
            }
            Box(
                Modifier.fillMaxWidth().height(2.dp).background(gradientBrush)
            )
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
private fun ImeLatencyProbe(
    label: String,
    focused: Boolean,
    focusStartedAtMs: Long,
    onKeyboardDismissed: () -> Unit = {}
) {
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    LaunchedEffect(label, focused, focusStartedAtMs) {
        if (!focused) return@LaunchedEffect
        val startedAt = focusStartedAtMs.takeIf { it > 0L }
            ?: android.os.SystemClock.elapsedRealtime()
        val visibleInset = withTimeoutOrNull(8_000L) {
            snapshotFlow { imeInsets.getBottom(density) }.first { it > 0 }
        }
        if (visibleInset == null) {
            android.util.Log.w("MilaBrowseKeyboard", "${label}_IME_VISIBLE_TIMEOUT")
            return@LaunchedEffect
        }
        val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
        android.util.Log.d(
            "MilaBrowseKeyboard",
            "${label}_IME_VISIBLE_MS=$elapsed imeBottomPx=$visibleInset"
        )
        // Return the address bar to its non-editing appearance once the native IME
        // closes. This also allows an immediate, measurable keyboard re-open.
        snapshotFlow { imeInsets.getBottom(density) }.first { it == 0 }
        onKeyboardDismissed()
    }
}

@Composable
private fun SearchField(
    resetKey: String,
    onSubmit: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val textState = rememberTextFieldState()
    var searchFocused by remember(resetKey) { mutableStateOf(false) }
    var focusStartedAtMs by remember(resetKey) { mutableStateOf(0L) }
    ImeLatencyProbe("NEW_TAB_SEARCH", searchFocused, focusStartedAtMs)
    val submitSearch = {
        val query = textState.text.toString()
        if (query.isNotBlank()) onSubmit(query)
    }
    LaunchedEffect(resetKey) { textState.clearText() }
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
            BasicTextField(
                state = textState,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp).onFocusChanged { focus ->
                    if (focus.isFocused && !searchFocused) {
                        focusStartedAtMs = android.os.SystemClock.elapsedRealtime()
                    }
                    searchFocused = focus.isFocused
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                // This field is the browser omnibox: keep URL-like input literal.
                // URI input prevents the system IME from autocorrecting host/path text
                // (for example, splitting "privatestorage" into separate words).
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search
                ),
                onKeyboardAction = { submitSearch() },
                decorator = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (textState.text.isEmpty()) Text(placeholder, color = MilaMuted, fontSize = 14.sp)
                        innerTextField()
                    }
                }
            )
            IconButton(
                onClick = { submitSearch() }
            ) {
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
    cardHeightDp: Int,
    previewImageHeightDp: Int,
    onClick: () -> Unit,
    onClose: () -> Unit
) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, tab.thumbnailPath, showPreview) {
        value = if (showPreview && !tab.thumbnailPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try { BitmapFactory.decodeFile(tab.thumbnailPath)?.asImageBitmap() } catch (_: Throwable) { null }
            }
        } else null
    }
    val normalizedCardHeightDp = normalizeTabCardHeightDp(cardHeightDp)
    val cardHeight = normalizedCardHeightDp.dp
    val imageHeight = normalizeTabPreviewImageHeightDp(previewImageHeightDp, normalizedCardHeightDp).dp
    val contentPadding = if (previewSize == "Compact") 9.dp else 13.dp
    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth().height(cardHeight),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Box {
            Column {
                Box(Modifier.fillMaxWidth().height(imageHeight)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)) {
                    if (bitmap != null) {
                        Image(bitmap!!, contentDescription = "Preview of ${tab.title}", modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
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
                                modifier = Modifier.size(if (previewSize == "Compact") 30.dp else 40.dp)
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Mila Browse",
                                fontSize = if (previewSize == "Compact") 9.sp else 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(5.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(0.82f).height(if (previewSize == "Compact") 17.dp else 20.dp),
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
                                        fontSize = if (previewSize == "Compact") 7.sp else 8.sp,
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
                            Surface(Modifier.size(if (previewSize == "Compact") 42.dp else 54.dp), shape = CircleShape,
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
                Column(Modifier.padding(start = contentPadding, end = contentPadding, top = 8.dp, bottom = 6.dp)) {
                    Text(tab.title.ifBlank { "New tab" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold, fontSize = if (previewSize == "Compact") 12.sp else 13.sp)
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                Box(Modifier.size(30.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Close, "Close tab", modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun AddTabCard(cardHeightDp: Int, onClick: () -> Unit) {
    val cardHeight = normalizeTabCardHeightDp(cardHeightDp).dp
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(cardHeight),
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
private fun SettingsCategoryRow(
    title: String,
    summary: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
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
                Text(summary, fontSize = 12.sp, color = MilaMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MilaMuted, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun SettingsScreen(controller: BrowserController) {
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    fun returnFromCategory() {
        category = if (category == "Site permissions") "Privacy & security" else null
    }
    BackHandler(enabled = category != null && controller.sheet == MilaSheet.NONE) { returnFromCategory() }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(category ?: "Settings", if (category == null) "Application-wide browser settings" else "Settings") {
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
                    if ("About".contains(filter, ignoreCase = true) ||
                        "Version Mila Browse".contains(filter, ignoreCase = true)) {
                        SettingsCategoryRow(
                            "About",
                            "Mila Browse version and application information",
                            Icons.Default.Info
                        ) { category = "About" }
                    }
                }
                "Search & home" -> {
                    SectionTitle("Search")
                    SettingChoice("Search engine",
                        controller.searchEngine,
                        listOf("Google", "Bing", "DuckDuckGo", "Brave")
                    ) { controller.updateSearchEngine(it) }
                }
                "Privacy & security" -> {
                    SectionTitle("Privacy and security")
                    SettingSwitch("Safe Browsing", null, controller.safeBrowsingEnabled, onChange = controller::updateSafeBrowsingEnabled)
                    SettingSwitch("Third-party cookies", null, controller.thirdPartyCookiesEnabled, onChange = controller::updateThirdPartyCookiesEnabled)
                    SettingAction(
                        "Site permissions",
                        "Camera, microphone and location remembered for this profile",
                        Icons.Default.Security
                    ) { category = "Site permissions" }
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
                    SettingSwitch("JavaScript", null, controller.websiteJavaScriptEnabled, onChange = controller::updateWebsiteJavaScriptEnabled)
                    SettingSwitch("Pop-up windows", null, controller.popupsEnabled, onChange = controller::updatePopupsEnabled)
                    SettingSwitch("Load images", null, controller.imagesEnabled, onChange = controller::updateImagesEnabled)
                    SettingChoice("Page text size",
                        "${controller.pageTextSize}%",
                        listOf("80%", "90%", "100%", "110%", "125%", "150%")
                    ) { value ->
                        controller.updatePageTextSize(value.removeSuffix("%").toIntOrNull() ?: 100)
                    }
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
}

@Composable
private fun CustomizationsScreen(controller: BrowserController) {
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = category != null && controller.sheet == MilaSheet.NONE) { category = null }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(category ?: "Customizations", if (category == null) "Browser appearance and layout" else "Customizations") {
            if (category == null) controller.navigateToScreen(MilaScreen.BROWSER) else category = null
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            when (category) {
                null -> {
                    SettingsCategoryRow(
                        "Appearance",
                        "${if (controller.darkMode) "Dark" else "Light"} theme · ${if (controller.dynamicPalette) "Dynamic color on" else "Dynamic color off"}",
                        Icons.Default.Tune
                    ) { category = "Appearance" }
                    SettingsCategoryRow(
                        "Mila palette & accent",
                        "${milaPalettes[controller.activePaletteIndex].name} · ${controller.accentStrength} accent",
                        Icons.Default.Check
                    ) { category = "Mila palette & accent" }
                    SettingsCategoryRow(
                        "Toolbar",
                        "${controller.activeToolbarDensity} size · ${milaGradients[controller.activeToolbarGradientIndex].name} gradient",
                        Icons.Default.Home
                    ) { category = "Toolbar" }
                    SettingsCategoryRow(
                        "Tabs & layout",
                        "${if (controller.showTabPreviews) "Previews on" else "Previews off"} · tab-close confirmation",
                        Icons.Default.Tab
                    ) { category = "Tabs & layout" }
                    SettingsCategoryRow(
                        "Profile appearance",
                        "Current profile tab size: ${controller.activeTabPreviewSize}",
                        Icons.Default.Person
                    ) { category = "Profile appearance" }
                }
                "Appearance" -> {
                    SectionTitle("Appearance")
                    SettingSwitch("Dark appearance", null, controller.darkMode, onChange = controller::updateDarkMode)
                    SettingSwitch("Dynamic palette", null, controller.dynamicPalette, onChange = controller::updateDynamicPalette)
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
                        listOf("Soft", "Medium", "Strong")
                    ) { controller.updateAccentStrength(it) }
                }
                "Toolbar" -> {
                    SectionTitle("Toolbar")
                    SettingChoice("Toolbar size",
                        controller.activeToolbarDensity,
                        listOf("Compact", "Comfortable")
                    ) { controller.updateToolbarDensity(it) }
                    SettingSlider(
                        "Toolbar height",
                        controller.activeToolbarHeightDp,
                        48..80,
                        controller::updateToolbarHeightDp
                    )
                    SettingSlider(
                        "Address field height",
                        controller.activeAddressPillHeightDp,
                        36..56,
                        controller::updateAddressPillHeightDp
                    )
                    SettingSwitch("Back button in tools", null, controller.activeToolbarShowBack, onChange = controller::updateToolbarShowBack)
                    SettingSwitch("Page identity icon", null, controller.activeToolbarShowPageIcon, onChange = controller::updateToolbarShowPageIcon)
                    SettingSwitch("Refresh button", null, controller.activeToolbarShowReload, onChange = controller::updateToolbarShowReload)
                    SettingAction("Restore toolbar defaults", null, Icons.Default.Refresh, onClick = controller::restoreToolbarDefaults)

                    SectionTitle("Toolbar gradient")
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
                }
                "Tabs & layout" -> {
                    SectionTitle("Browser layout")
                    SettingSwitch("Tab previews", null, controller.showTabPreviews, onChange = controller::setPreviews)
                    SettingSwitch("Confirm closing tabs", null, controller.confirmCloseTabs, onChange = controller::setConfirmClose)
                    SettingSlider(
                        "Tab card height",
                        controller.activeTabCardHeightDp,
                        140..260,
                        controller::updateTabCardHeightDp
                    )
                    SettingSlider(
                        "Tab image height",
                        controller.activeTabPreviewImageHeightDp,
                        72..(controller.activeTabCardHeightDp - 48).coerceAtLeast(72),
                        controller::updateTabPreviewImageHeightDp
                    )
                    SettingAction(
                        "Restore tab preview defaults",
                        null,
                        Icons.Default.Refresh,
                        onClick = controller::restoreTabPreviewDefaults
                    )
                }
                "Profile appearance" -> {
                    SectionTitle("Current profile")
                    SettingChoice("Tab preview size", controller.activeTabPreviewSize,
                        listOf("Compact", "Comfortable", "Spacious")
                    ) { controller.updateTabPreviewSize(it) }
                }
            }
        }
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
    val downloads = controller.downloadsForCurrentProfile()
    val scopeLabel = if (controller.privateMode) "Private session only"
        else "This profile: ${controller.activeProfile?.name ?: "Personal"}"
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
private fun BrowserMenuSheet(controller: BrowserController) {
    val canBack = controller.activeTab?.canGoBack == true
    val canForward = controller.activeTab?.canGoForward == true
    Column(
        Modifier.fillMaxWidth().heightIn(max = 520.dp)
            .padding(horizontal = 14.dp).padding(bottom = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { controller.sheet = MilaSheet.PROFILES }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to profiles")
            }
            Text("More tools", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 6.dp)
        ) {
            item(key = "tools-navigation-heading", span = { GridItemSpan(maxLineSpan) }) {
                SectionTitle("Navigation")
            }
            if (controller.activeToolbarShowBack) {
                item(key = "tool-back") {
                    ToolIconAction("Back", Icons.AutoMirrored.Filled.ArrowBack) {
                        controller.sheet = MilaSheet.NONE
                        if (canBack) controller.goBack()
                    }
                }
            }
            item(key = "tool-forward") {
                ToolIconAction("Forward", Icons.AutoMirrored.Filled.ArrowForward) {
                    controller.sheet = MilaSheet.NONE
                    if (canForward) controller.goForward()
                }
            }
            item(key = "tool-home") {
                ToolIconAction("Home", Icons.Default.Home) {
                    controller.sheet = MilaSheet.NONE
                    controller.goHome()
                }
            }

            item(key = "tools-profile-heading", span = { GridItemSpan(maxLineSpan) }) {
                SectionTitle(if (controller.privateMode) "Private session" else "This profile")
            }
            item(key = "tool-new-tab") {
                ToolIconAction("New tab", Icons.Default.Add) {
                    controller.sheet = MilaSheet.NONE
                    controller.createTab()
                }
            }
            item(key = "tool-tabs-profiles") {
                ToolIconAction("Tabs and profiles", Icons.Default.Tab) {
                    controller.openProfiles()
                }
            }
            if (!controller.privateMode) {
                item(key = "tool-site-permissions") {
                    ToolIconAction("Site permissions", Icons.Default.Security) {
                        controller.sheet = MilaSheet.NONE
                        controller.openSitePermissions()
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
                item(key = "tool-scripts") {
                    ToolIconAction("User scripts", Icons.Default.Code) {
                        controller.sheet = MilaSheet.NONE
                        controller.navigateToScreen(MilaScreen.SCRIPTS)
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
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.DOWNLOADS)
                }
            }
            item(key = "tool-customizations") {
                ToolIconAction("Customizations", Icons.Default.Tune) {
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.CUSTOMIZATIONS)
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
                TabPreviewCard(
                    tab = tab,
                    showPreview = controller.showTabPreviews,
                    previewSize = controller.activeTabPreviewSize,
                    cardHeightDp = controller.activeTabCardHeightDp,
                    previewImageHeightDp = controller.activeTabPreviewImageHeightDp,
                    onClick = { controller.selectTab(tab.id) },
                    onClose = { controller.requestCloseTab(tab.id) }
                )
            }
            item(key = "new-tab") {
                AddTabCard(cardHeightDp = controller.activeTabCardHeightDp, onClick = {
                    controller.sheet = MilaSheet.NONE
                    controller.createTab(profileId = controller.activeProfileId)
                })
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
        MilaSheet.NONE -> Unit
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
private fun SettingSlider(
    title: String,
    current: Int,
    range: IntRange,
    onCommit: (Int) -> Unit
) {
    var pendingValue by remember(title, current, range.first, range.last) { mutableStateOf(current.toFloat()) }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text("$current dp", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
        }
        Slider(
            value = pendingValue,
            onValueChange = { pendingValue = it },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
            onValueChangeFinished = {
                val selected = pendingValue.toInt().coerceIn(range.first, range.last)
                if (selected != current) onCommit(selected)
            },
            modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "$title slider" }
        )
    }
}

@Composable
private fun SettingChoice(
    title: String,
    current: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable { expanded = true }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(current, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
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
