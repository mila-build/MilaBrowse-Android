package com.milagro.browser

import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.text.Editable
import android.text.TextWatcher
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MilaBackground = Color(0xFFF8FAF8)
private val MilaSurface = Color(0xFFFFFFFF)
private val MilaText = Color(0xFF202124)
private val MilaMuted = Color(0xFF687078)
private val MilaStroke = Color(0xFFE4E9E7)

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
    BackHandler(enabled = true) {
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
            // Android owns IME resizing. The app only pads for system bars and cutouts.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            ) {
                BrowserScreen(controller)
                if (controller.screen != MilaScreen.BROWSER) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize(),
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
    val isSheetOpen = controller.sheet != MilaSheet.NONE
    val openTabs = controller.tabs.toList()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!isNewTab) {
            key(tab?.id ?: "no-active-tab") {
                AddressToolbar(controller)
            }
            if (tab?.loading == true) {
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
                    // Only the foreground browser page is VISIBLE. Android clears
                    // focus and its InputConnection automatically when this native view
                    // becomes INVISIBLE; all WebViews stay attached and retain page state.
                    host.visibility = if (!isNewTab && isBrowserScreen && !isSheetOpen) {
                        android.view.View.VISIBLE
                    } else {
                        android.view.View.INVISIBLE
                    }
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
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileSwitcherButton(controller)
            Spacer(Modifier.weight(1f))
        }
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
            editorVisible = controller.sheet == MilaSheet.NONE,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!controller.privateMode) {
                QuickAction(Icons.Default.BookmarkBorder, "Bookmarks") {
                    controller.navigateToScreen(MilaScreen.BOOKMARKS)
                }
            }
            if (controller.privateMode) {
                QuickAction(Icons.Default.VisibilityOff, "Close private") {
                    controller.exitPrivateMode()
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun NativeTextEditor(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String = "",
    inputType: Int = InputType.TYPE_CLASS_TEXT,
    imeAction: Int = EditorInfo.IME_ACTION_DONE,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    textSizeSp: Float = 16f,
    monospace: Boolean = false,
    visible: Boolean = true,
    contentDescription: String? = null,
    transparentBackground: Boolean = false,
    onClick: (() -> Unit)? = null,
    selectAllOnValueChange: Boolean = false,
    onSubmit: (() -> Unit)? = null
) {
    val latestValue by rememberUpdatedState(value)
    val latestChange by rememberUpdatedState(onValueChange)
    val latestSubmit by rememberUpdatedState(onSubmit)
    val latestClick by rememberUpdatedState(onClick)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            EditText(context).apply {
                this.hint = hint
                this.contentDescription = contentDescription
                this.inputType = inputType
                imeOptions = imeAction
                setSingleLine(singleLine)
                setMinLines(minLines)
                setMaxLines(maxLines)
                textSize = textSizeSp
                if (monospace) typeface = android.graphics.Typeface.MONOSPACE
                if (transparentBackground) setBackgroundColor(android.graphics.Color.TRANSPARENT)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(editable: Editable?) {
                        val updated = editable?.toString().orEmpty()
                        if (updated != latestValue) latestChange(updated)
                    }
                })
                setOnClickListener {
                    // EditText handles touch focus and opening the platform IME.
                    // This callback changes only the value shown in the address field.
                    latestClick?.invoke()
                }
                setOnEditorActionListener { _, actionId, event ->
                    // Modern IMEs send the configured action ID. Older Android
                    // IMEs may report IME_NULL with a physical Enter key event.
                    // Accept either normal submission signal without commanding
                    // the keyboard or focus state.
                    val enterKeyDown = event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                        event.action == android.view.KeyEvent.ACTION_DOWN
                    val submitAction = actionId == imeAction ||
                        actionId == EditorInfo.IME_NULL ||
                        enterKeyDown
                    if (submitAction && latestSubmit != null) {
                        latestSubmit?.invoke()
                        true
                    } else {
                        false
                    }
                }
            }
        },
        update = { editor ->
            editor.hint = hint
            editor.contentDescription = contentDescription
            // Android drops focus and the InputConnection when an underlying editor
            // becomes INVISIBLE beneath a sheet. No app-directed focus/IME command.
            editor.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
            if (editor.text.toString() != value) {
                val start = editor.selectionStart.coerceAtLeast(0).coerceAtMost(value.length)
                val end = editor.selectionEnd.coerceAtLeast(0).coerceAtMost(value.length)
                editor.setText(value)
                if (selectAllOnValueChange && editor.hasFocus()) {
                    editor.selectAll()
                } else {
                    editor.setSelection(minOf(start, end), maxOf(start, end))
                }
            }
        }
    )
}

@Composable
private fun AddressToolbar(controller: BrowserController) {
    val tab = controller.activeTab ?: return
    var editingAddress by remember(tab.id) { mutableStateOf(false) }
    BackHandler(enabled = editingAddress) {
        // Removing the native editor lets Android handle the normal focus/IME lifecycle.
        editingAddress = false
    }
    var addressText by remember(tab.id) { mutableStateOf(tab.url) }
    val submitAddress = {
        val target = addressText
        editingAddress = false
        controller.navigate(target)
    }
    val compactToolbar = controller.toolbarDensity == "Compact"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compactToolbar) 48.dp else 56.dp)
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (controller.toolbarShowBack) {
            IconButton(onClick = { controller.goBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
            }
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(if (compactToolbar) 40.dp else 48.dp)
                .semantics { contentDescription = "Address bar container" },
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(22.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (controller.toolbarShowPageIcon) {
                    Icon(
                        if (tab.url.startsWith("https://")) Icons.Default.Lock else Icons.Default.Web,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                val title = tab.title.takeIf { it.isNotBlank() && it != tab.url }
                    ?: Uri.parse(tab.url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
                    ?: "New tab"
                NativeTextEditor(
                    value = if (editingAddress) addressText else title,
                    onValueChange = {
                        addressText = it
                        editingAddress = true
                    },
                    modifier = Modifier.weight(1f)
                        .padding(horizontal = 8.dp)
                        .heightIn(min = if (compactToolbar) 32.dp else 40.dp)
                        .semantics { contentDescription = "Address bar" },
                    hint = "Search or enter address",
                    contentDescription = "Address bar",
                    inputType = InputType.TYPE_CLASS_TEXT or
                        InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                    imeAction = EditorInfo.IME_ACTION_GO,
                    onClick = {
                        if (!editingAddress) {
                            addressText = tab.url
                            editingAddress = true
                        }
                    },
                    selectAllOnValueChange = true,
                    onSubmit = { submitAddress() },
                    visible = controller.sheet == MilaSheet.NONE,
                    textSizeSp = 14f,
                    transparentBackground = true
                )
                if (editingAddress) {
                    IconButton(
                        modifier = Modifier.size(34.dp),
                        onClick = { submitAddress() }
                    ) {
                        Icon(Icons.Default.Search, "Go", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (controller.toolbarShowReload) {
            IconButton(onClick = { controller.reload() }) {
                Icon(Icons.Default.Refresh, "Refresh")
            }
        }
        ProfileSwitcherButton(controller)
        if (controller.privateMode) {
            IconButton(onClick = { controller.exitPrivateMode() }) {
                Icon(Icons.Default.VisibilityOff, "Close private mode")
            }
        }
    }
}

@Composable
private fun ProfileSwitcherButton(controller: BrowserController) {
    val accent = controller.activeProfile?.accent?.let { Color(it) }
        ?: MaterialTheme.colorScheme.primary
    IconButton(
        onClick = controller::openProfiles,
        modifier = Modifier.size(40.dp)
    ) {
        Icon(
            if (controller.privateMode) Icons.Default.VisibilityOff else Icons.Default.Person,
            contentDescription = "Profiles",
            tint = if (controller.privateMode) MaterialTheme.colorScheme.primary else accent
        )
    }
}

@Composable
private fun SearchField(
    resetKey: String,
    onSubmit: (String) -> Unit,
    placeholder: String,
    editorVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    var query by remember(resetKey) { mutableStateOf("") }
    val submitSearch = {
        val target = query.trim()
        if (target.isNotBlank()) onSubmit(target)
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
            NativeTextEditor(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                hint = placeholder,
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                imeAction = EditorInfo.IME_ACTION_GO,
                onSubmit = { submitSearch() },
                textSizeSp = 16f,
                visible = editorVisible,
                transparentBackground = true
            )
            IconButton(onClick = { submitSearch() }) {
                Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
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

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Box {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (bitmap != null) {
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
                                        if (tab.url == "about:blank") Icons.Default.Add else Icons.Default.Web,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            if (tab.url != "about:blank") {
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
                        tab.title.ifBlank { "New tab" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(32.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f), CircleShape)
            ) {
                Icon(Icons.Default.Close, "Close tab", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AddTabCard(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().aspectRatio(0.92f),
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
        NativeTextEditor(
            value = controller.profileDraftName,
            onValueChange = { controller.profileDraftName = it },
            hint = "Name",
            modifier = Modifier.fillMaxWidth(),
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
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
                            .padding(4.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(palette.color.toInt()))
                            .then(
                                if (controller.profileDraftAccent == index) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else Modifier
                            )
                            .clickable { controller.profileDraftAccent = index }
                            .semantics { contentDescription = "Profile color ${palette.name}" },
                        contentAlignment = Alignment.Center
                    ) {
                        if (controller.profileDraftAccent == index) {
                            Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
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
        Button(
            onClick = {
                controller.saveProfileDraft()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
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
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Settings", "") { controller.navigateToScreen(MilaScreen.BROWSER) }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            SectionTitle("Search")
            SettingChoice(
                controller,
                "Search engine",
                controller.searchEngine,
                listOf("Google", "Bing", "DuckDuckGo", "Brave")
            ) { controller.updateSearchEngine(it) }

            SectionTitle("Privacy and security")
            SettingSwitch("Safe Browsing", null, controller.safeBrowsingEnabled, onChange = controller::updateSafeBrowsingEnabled)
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

            SectionTitle("About")
            SettingAction("Mila Browse", "Version 0.47.0", Icons.Default.Info) {
                controller.notifyToast("Mila Browse 0.47.0")
            }
        }
    }
}

@Composable
private fun CustomizationsScreen(controller: BrowserController) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Customizations", "") { controller.navigateToScreen(MilaScreen.BROWSER) }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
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
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(palette.color.toInt()))
                            .then(
                                if (controller.activePaletteIndex == index) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else Modifier
                            )
                            .clickable { controller.setPalette(index) }
                            .semantics { contentDescription = "Palette ${palette.name}" },
                        contentAlignment = Alignment.Center
                    ) {
                        if (controller.activePaletteIndex == index) {
                            Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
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
            SettingSwitch("Back button", null, controller.toolbarShowBack, onChange = controller::updateToolbarShowBack)
            SettingSwitch("Page identity icon", null, controller.toolbarShowPageIcon, onChange = controller::updateToolbarShowPageIcon)
            SettingSwitch("Refresh button", null, controller.toolbarShowReload, onChange = controller::updateToolbarShowReload)
            SettingAction("Restore toolbar defaults", null, Icons.Default.Refresh, onClick = controller::restoreToolbarDefaults)

            SectionTitle("Browser layout")
            SettingSwitch("Tab previews", null, controller.showTabPreviews, onChange = controller::setPreviews)
            SettingSwitch("Confirm closing tabs", null, controller.confirmCloseTabs, onChange = controller::setConfirmClose)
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
            } else {
                controller.navigateToScreen(MilaScreen.BROWSER)
            }
        }
        if (controller.isScriptEditorOpen) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NativeTextEditor(
                    value = controller.scriptDraftName,
                    onValueChange = { controller.scriptDraftName = it },
                    hint = "Script name",
                    modifier = Modifier.fillMaxWidth(),
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                )
                NativeTextEditor(
                    value = controller.scriptDraftMatch,
                    onValueChange = {
                        controller.scriptDraftMatch = it
                        if (!isValidUserScriptMatchPattern(it)) controller.scriptDraftEnabled = false
                    },
                    hint = "Match pattern · https://example.com/*",
                    modifier = Modifier.fillMaxWidth(),
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                )
                NativeTextEditor(
                    value = controller.scriptDraftCode,
                    onValueChange = { controller.scriptDraftCode = it },
                    hint = "JavaScript",
                    modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp),
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                    singleLine = false,
                    minLines = 14,
                    maxLines = 30,
                    textSizeSp = 13f,
                    monospace = true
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
                Button(
                    onClick = {
                                controller.saveScriptDraft()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                    OutlinedButton(
                        onClick = {
                                        picker.launch(arrayOf("text/javascript", "application/javascript", "text/plain", "application/x-javascript"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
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
            item(key = "tool-new-tab") {
                ToolIconAction("New tab", Icons.Default.Add) {
                    controller.sheet = MilaSheet.NONE
                    controller.createTab()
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
            item(key = "tool-downloads") {
                ToolIconAction("Downloads", Icons.Default.Download) {
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.DOWNLOADS)
                }
            }
            item(key = "tool-scripts") {
                ToolIconAction("User scripts", Icons.Default.Code) {
                    controller.sheet = MilaSheet.NONE
                    controller.navigateToScreen(MilaScreen.SCRIPTS)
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
                    onClick = { controller.selectTab(tab.id) },
                    onClose = { controller.requestCloseTab(tab.id) }
                )
            }
            item(key = "new-tab") {
                AddTabCard(onClick = {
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
        NativeTextEditor(
            value = query,
            onValueChange = {
                query = it
                if (it.isBlank()) controller.clearFind() else controller.findOnPage(it)
            },
            modifier = Modifier.fillMaxWidth(),
            hint = "Text to find",
            imeAction = EditorInfo.IME_ACTION_SEARCH,
            inputType = InputType.TYPE_CLASS_TEXT
        )
        Button(
            onClick = {
                controller.findOnPage(query)
                controller.sheet = MilaSheet.NONE
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Find") }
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
