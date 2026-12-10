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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(controller.screen) {
        if (controller.screen != MilaScreen.BROWSER) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    val baseAccent = Color(milaPalettes[controller.paletteIndex.coerceIn(0, milaPalettes.lastIndex)].color.toInt())
    val accentSoftening = when (controller.accentStrength) {
        "Soft" -> 0.22f
        "Medium" -> 0.10f
        else -> 0f
    }
    val accent = softenAccent(baseAccent, accentSoftening)
    val lightVariant = if (controller.dynamicPalette) blendColor(Color(0xFFF1F4F2), accent, 0.10f) else Color(0xFFF1F4F2)
    val darkVariant = if (controller.dynamicPalette) blendColor(Color(0xFF252D29), accent, 0.17f) else Color(0xFF252D29)
    val scheme = if (controller.darkMode) {
        darkColorScheme(
            primary = accent,
            secondary = accent,
            background = Color(0xFF111512),
            surface = Color(0xFF1B211E),
            surfaceVariant = darkVariant,
            onPrimary = Color.White,
            onSurface = Color(0xFFEAF0EC),
            onBackground = Color(0xFFEAF0EC)
        )
    } else {
        lightColorScheme(
            primary = accent,
            secondary = accent,
            background = MilaBackground,
            surface = MilaSurface,
            surfaceVariant = lightVariant,
            onPrimary = Color.White,
            onSurface = MilaText,
            onBackground = MilaText
        )
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Keep the browser surface mounted underneath every destination.
                    // This preserves WebView surfaces, page state and keyboard focus
                    // when users move between Browser, Tabs, Profiles and Settings.
                    BrowserScreen(controller)

                    if (controller.screen != MilaScreen.BROWSER) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = scheme.background
                        ) {
                            when (controller.screen) {
                                MilaScreen.BROWSER -> Unit
                                MilaScreen.TABS -> TabsScreen(
                                    controller = controller,
                                    onProfiles = { controller.navigateToScreen(MilaScreen.PROFILES) },
                                    onCreateProfile = { controller.openProfileEditor(null) },
                                    onEditProfile = { profile -> controller.openProfileEditor(profile) }
                                )
                                MilaScreen.PROFILES -> ProfilesScreen(
                                    controller = controller,
                                    onCreate = { controller.openProfileEditor(null) },
                                    onEdit = { profile -> controller.openProfileEditor(profile) }
                                )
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
        }

        if (controller.sheet != MilaSheet.NONE) {
            ModalBottomSheet(
                onDismissRequest = {
                    when (controller.sheet) {
                        MilaSheet.SITE_PERMISSION -> controller.denySitePermission()
                        MilaSheet.CLOSE_TAB -> controller.cancelCloseTab()
                        MilaSheet.PROFILE_EDITOR -> controller.cancelProfileEditor()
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
                        .heightIn(max = 640.dp)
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
    val isNewTab = tab == null || tab.url == "about:blank"

    LaunchedEffect(tab?.id, tab?.url) {
        if (tab != null && !isNewTab) controller.ensureWebView(tab.id)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!isNewTab) {
            AddressToolbar(controller)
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

        // Keep this Box and BrowserWebViewLayer at the same composition position
        // whether the selected tab is New Tab or a loaded page. Navigation therefore
        // never disposes/recreates the AndroidView host as the URL changes.
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (controller.darkMode) Color(0xFF111512) else MilaBackground)
        ) {
            BrowserWebViewLayer(controller, Modifier.fillMaxSize())

            if (isNewTab) {
                NewTabPage(controller)
            } else if (!tab?.errorMessage.isNullOrBlank()) {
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
                        Text(tab?.errorMessage ?: "", Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = { controller.reload() }) { Text("Reload") }
                    }
                }
            }
        }
    }
}

/**
 * WebViews are attached once and kept in this stable Compose layer. Only the active
 * page is visible; destination screens are composed above BrowserScreen rather than
 * removing the AndroidView and attempting to reattach a released View later.
 */
@Composable
private fun BrowserWebViewLayer(
    controller: BrowserController,
    modifier: Modifier = Modifier
) {
    val activeTab = controller.activeTab
    val visibleTabId = if (
        controller.screen == MilaScreen.BROWSER &&
        activeTab?.url != null &&
        activeTab.url != "about:blank"
    ) controller.activeTabId else ""

    Box(modifier) {
        controller.webViewTabIds.toList().forEach { tabId ->
            val tab = controller.tabs.firstOrNull { it.id == tabId } ?: return@forEach
            val visible = tabId == visibleTabId
            key(tabId, tab.rendererGeneration) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { _ ->
                        controller.obtainWebView(tabId).apply {
                            setBackgroundColor(controller.webSurfaceColor)
                            visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
                        }
                    },
                    update = { view ->
                        view.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
                    }
                )
            }
        }
    }
}

@Composable
private fun NewTabPage(controller: BrowserController) {
    var query by rememberSaveable(controller.activeTabId) { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(0.6f))
        Image(
            painter = painterResource(id = R.drawable.mila_logo),
            contentDescription = "Mila Browse",
            modifier = Modifier.size(104.dp)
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
            value = query,
            onValue = { query = it },
            onSubmit = {
                controller.navigate(query)
                keyboard?.hide()
            },
            placeholder = "Search or enter address",
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickAction(Icons.Default.BookmarkBorder, "Bookmarks") { controller.navigateToScreen(MilaScreen.BOOKMARKS) }
            QuickAction(Icons.Default.History, "History") { controller.navigateToScreen(MilaScreen.HISTORY) }
            QuickAction(Icons.Default.Tab, "Tabs") { controller.navigateToScreen(MilaScreen.TABS) }
            QuickAction(Icons.Default.Tune, "Customize") { controller.navigateToScreen(MilaScreen.CUSTOMIZATIONS) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { controller.sheet = MilaSheet.TOOLS }) {
                Icon(Icons.Default.MoreVert, null)
                Spacer(Modifier.width(6.dp))
                Text("Browser tools")
            }
            if (controller.privateMode) {
                TextButton(onClick = { controller.exitPrivateMode() }) {
                    Icon(Icons.Default.VisibilityOff, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Close private mode")
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun AddressToolbar(controller: BrowserController) {
    val tab = controller.activeTab ?: return
    var query by rememberSaveable(tab.id, tab.url) { mutableStateOf(tab.url) }
    val keyboard = LocalSoftwareKeyboardController.current
    val compactToolbar = controller.toolbarDensity == "Compact"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 10.dp, vertical = if (compactToolbar) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(onClick = { if (!controller.goBack()) controller.navigateToScreen(MilaScreen.TABS) }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
        }
        Surface(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(22.dp)
        ) {
            Row(
                Modifier.padding(start = 12.dp, end = 5.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (tab.url.startsWith("https://")) Icons.Default.Lock else Icons.Default.Web,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).heightIn(min = if (compactToolbar) 36.dp else 44.dp),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        controller.navigate(query)
                        keyboard?.hide()
                    }),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text("Search or enter address", color = MilaMuted, fontSize = 13.sp)
                            inner()
                        }
                    }
                )
                IconButton(
                    modifier = Modifier.size(36.dp),
                    onClick = {
                        controller.navigate(query)
                        keyboard?.hide()
                    }
                ) {
                    Icon(Icons.Default.Search, "Go", modifier = Modifier.size(18.dp))
                }
            }
        }
        IconButton(onClick = { controller.reload() }) {
            Icon(Icons.Default.Refresh, "Reload")
        }
        IconButton(onClick = { controller.navigateToScreen(MilaScreen.TABS) }) {
            Icon(Icons.Default.Tab, "Tabs")
        }
        IconButton(onClick = { controller.sheet = MilaSheet.TOOLS }) {
            Icon(Icons.Default.MoreVert, "Browser tools")
        }
        if (!controller.privateMode) {
            IconButton(onClick = { controller.navigateToScreen(MilaScreen.CUSTOMIZATIONS) }) {
                Icon(Icons.Default.Tune, "Customizations")
            }
        }
        if (controller.privateMode) {
            IconButton(onClick = { controller.exitPrivateMode() }) {
                Icon(Icons.Default.VisibilityOff, "Close private mode")
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValue: (String) -> Unit,
    onSubmit: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MilaStroke)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 7.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
            BasicTextField(
                value = value,
                onValueChange = onValue,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    onSubmit()
                    keyboard?.hide()
                }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(placeholder, color = MilaMuted, fontSize = 14.sp)
                        inner()
                    }
                }
            )
            IconButton(onClick = {
                onSubmit()
                keyboard?.hide()
            }) {
                Icon(Icons.Default.Search, "Search", tint = MaterialTheme.colorScheme.primary)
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
private fun TabsScreen(
    controller: BrowserController,
    onProfiles: () -> Unit,
    onCreateProfile: () -> Unit,
    onEditProfile: (BrowserProfile) -> Unit
) {
    val visibleTabs = controller.tabsForCurrentProfile()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Tabs", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Text(visibleTabs.size.toString() + " open", fontSize = 12.sp, color = MilaMuted)
            }
            IconButton(onClick = { controller.createTab() }) { Icon(Icons.Default.Add, "New tab") }
            IconButton(onClick = onProfiles) { Icon(Icons.Default.Person, "Profiles") }
            IconButton(onClick = { controller.navigateToScreen(MilaScreen.BROWSER) }) { Icon(Icons.Default.Close, "Done") }
        }
        if (!controller.privateMode) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                controller.profiles.forEach { profile ->
                    FilterChip(
                        selected = controller.activeProfileId == profile.id,
                        onClick = { controller.switchProfile(profile.id) },
                        label = { Text(profile.name, maxLines = 1) },
                        leadingIcon = {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(profile.accent)))
                        }
                    )
                }
                AssistChip(onClick = onCreateProfile, label = { Text("Add profile") }, leadingIcon = {
                    Icon(Icons.Default.PersonAdd, null, modifier = Modifier.size(16.dp))
                })
            }
            TextButton(onClick = onProfiles, modifier = Modifier.align(Alignment.End)) {
                Text("Manage profiles")
            }
        } else {
            Surface(color = Color(0xFFEDE7FA), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VisibilityOff, null, tint = Color(0xFF6552A2))
                    Spacer(Modifier.width(8.dp))
                    Text("Private tabs", color = Color(0xFF493B76), modifier = Modifier.weight(1f))
                    TextButton(onClick = { controller.exitPrivateMode() }) { Text("Close private mode") }
                }
            }
        }
        if (visibleTabs.isEmpty()) {
            EmptyState("No tabs", "Open a new tab to start browsing", Icons.Default.Tab) { controller.createTab() }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                gridItems(visibleTabs, key = { it.id }) { tab ->
                    TabPreviewCard(
                        tab = tab,
                        showPreview = controller.showTabPreviews,
                        selected = tab.id == controller.activeTabId,
                        profileAccent = controller.activeProfile?.accent ?: 0xFF4285F4.toInt(),
                        onClick = { controller.selectTab(tab.id) },
                        onClose = { controller.requestCloseTab(tab.id) }
                    )
                }
                item {
                    AddTabCard(onClick = { controller.createTab() })
                }
            }
        }
    }
}

@Composable
private fun TabPreviewCard(
    tab: BrowserTab,
    showPreview: Boolean,
    selected: Boolean,
    profileAccent: Int,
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
        border = if (selected) androidx.compose.foundation.BorderStroke(1.5.dp, Color(profileAccent)) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 2.dp else 1.dp)
    ) {
        Box {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (bitmap != null) {
                        Image(bitmap!!, null, Modifier.fillMaxSize())
                    } else {
                        Column(
                            Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.Web,
                                null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 12.dp)) {
                    Text(
                        tab.title.ifBlank { "New tab" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    Text(
                        tab.url.takeIf { it != "about:blank" }?.let { Uri.parse(it).host }.orEmpty().ifBlank { "New tab" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MilaMuted,
                        fontSize = 11.sp
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), CircleShape)
            ) {
                Icon(Icons.Default.Close, "Close tab", modifier = Modifier.size(16.dp))
            }
            if (tab.loading) {
                LinearProgressIndicator(
                    progress = { tab.progress / 100f },
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp)
                )
            }
        }
    }
}

@Composable
private fun AddTabCard(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().aspectRatio(0.82f),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text("New tab", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProfilesScreen(
    controller: BrowserController,
    onCreate: () -> Unit,
    onEdit: (BrowserProfile) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Profiles", "Same Mila Browse tools, with a separate profile store where supported") {
            controller.navigateToScreen(MilaScreen.TABS)
        }
        if (!controller.profileIsolationAvailable) {
            Surface(
                color = Color(0xFFFFF2DA),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Text(
                    "This installed Android System WebView does not report multi-profile storage support. Profiles may share cookies and site data on this device.",
                    modifier = Modifier.padding(12.dp),
                    color = Color(0xFF724D17),
                    fontSize = 12.sp
                )
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            items(controller.profiles, key = { it.id }) { profile ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(Color(profile.accent)), contentAlignment = Alignment.Center) {
                            Text(profile.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(profile.name, fontWeight = FontWeight.SemiBold)
                            Text(if (profile.isDefault) "Default profile" else "Profile", fontSize = 12.sp, color = MilaMuted)
                        }
                        IconButton(onClick = { controller.switchProfile(profile.id) }) { Icon(Icons.Default.OpenInBrowser, "Switch") }
                        IconButton(onClick = { onEdit(profile) }) { Icon(Icons.Default.Edit, "Edit") }
                        if (!profile.isDefault && controller.profiles.size > 1) {
                            IconButton(onClick = { controller.deleteProfile(profile.id) }) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    }
                }
            }
        }
        Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.PersonAdd, null)
            Spacer(Modifier.width(8.dp))
            Text("Create profile")
        }
    }
}

@Composable
private fun SettingsScreen(controller: BrowserController) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Settings", "") { controller.navigateToScreen(MilaScreen.BROWSER) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            SectionTitle("Privacy")
            SettingSwitch("Confirm closing tabs", null, controller.confirmCloseTabs, onChange = controller::setConfirmClose)
            SettingAction("Current site data", "", Icons.Default.Security) { controller.openSiteInformation() }
            SectionTitle("Downloads")
            SettingAction("Downloads", "", Icons.Default.Download) { controller.navigateToScreen(MilaScreen.DOWNLOADS) }
            SectionTitle("About")
            SettingAction("Mila Browse", "Version 0.43.0", Icons.Default.Info) { controller.notifyToast("Mila Browse") }
        }
    }
}

@Composable
private fun CustomizationsScreen(controller: BrowserController) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Customizations", "") { controller.navigateToScreen(MilaScreen.BROWSER) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            SectionTitle("Appearance")
            SettingSwitch("Dark appearance", null, controller.darkMode, onChange = controller::updateDarkMode)
            SettingSwitch("Dynamic palette", null, controller.dynamicPalette, onChange = controller::updateDynamicPalette)
            SectionTitle("Mila palette")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                milaPalettes.forEachIndexed { index, palette ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 5.dp)
                            .size(width = 36.dp, height = 42.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(palette.color.toInt()))
                            .clickable { controller.setPalette(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (controller.paletteIndex == index) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
            SettingChoice("Accent strength", controller.accentStrength, listOf("Soft", "Medium", "Strong")) { controller.updateAccentStrength(it) }
            SectionTitle("Search and input")
            SettingChoice("Search engine", controller.searchEngine, listOf("Google", "Bing", "DuckDuckGo", "Brave")) { controller.updateSearchEngine(it) }
            SectionTitle("Browser layout")
            SettingChoice("Toolbar size", controller.toolbarDensity, listOf("Compact", "Comfortable")) { controller.updateToolbarDensity(it) }
            SettingSwitch("Tab previews", null, controller.showTabPreviews, onChange = controller::setPreviews)
        }
    }
}

@Composable
private fun ScriptsScreen(controller: BrowserController) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                var displayName = "Imported script.js"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                }
                controller.importScript(text, displayName)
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
            } else controller.navigateToScreen(MilaScreen.CUSTOMIZATIONS)
        }
        if (controller.isScriptEditorOpen) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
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
                    onValueChange = { controller.scriptDraftMatch = it },
                    label = { Text("Match pattern") },
                    supportingText = { Text("Examples: *://example.com/* or *://*.example.com/*") },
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
                SettingSwitch("Enabled", null, controller.scriptDraftEnabled, onChange = { controller.scriptDraftEnabled = it })
                SettingSwitch(
                    "Allow in Private Mode",
                    "Scripts are off in private tabs unless explicitly enabled here",
                    controller.scriptDraftAllowPrivate,
                    onChange = { controller.scriptDraftAllowPrivate = it }
                )
                Surface(color = Color(0xFFFFF2DA), shape = RoundedCornerShape(12.dp)) {
                    Text(
                        "Only install scripts you trust. A userscript can read and change page content while it runs. Google sign-in pages are excluded.",
                        modifier = Modifier.padding(12.dp),
                        color = Color(0xFF704D17),
                        fontSize = 12.sp
                    )
                }
                }
                Button(
                    onClick = { controller.saveScriptDraft() },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp)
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
                    OutlinedButton(onClick = { picker.launch(arrayOf("text/javascript", "application/javascript", "text/plain", "application/x-javascript")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Folder, null)
                        Spacer(Modifier.width(5.dp))
                        Text("Import .js")
                    }
                }
                Spacer(Modifier.height(14.dp))
                val scopedScripts = controller.scripts
                    .filter { it.profileId == controller.scriptScopeProfileId || it.profileId == "global" }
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
                                            Text(script.matchPattern, fontSize = 11.sp, color = MilaMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Switch(checked = script.enabled, onCheckedChange = { controller.updateUserScript(script.copy(enabled = it)) })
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
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Bookmarks", "Saved pages for this browser") { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (controller.bookmarks.isEmpty()) {
            EmptyState("No bookmarks", "Saved pages will appear here", Icons.Default.BookmarkBorder) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(controller.bookmarks, key = { it.id }) { item ->
                    PageListRow(item.title, item.url, Icons.Default.Bookmark, onClick = { controller.openBookmark(item) }, onDelete = { controller.removeBookmark(item.id) })
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(controller: BrowserController) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("History", "Recent pages from this profile") { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (controller.history.isEmpty()) {
            EmptyState("No history", "Pages you visit will appear here", Icons.Default.History) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(controller.history, key = { it.id }) { item ->
                    PageListRow(item.title, item.url, Icons.Default.History, onClick = {
                        if (item.profileId != controller.activeProfileId) controller.switchProfile(item.profileId)
                        controller.createTab(item.url, item.profileId)
                    }, onDelete = null)
                }
            }
        }
    }
}

@Composable
private fun DownloadsScreen(controller: BrowserController) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Downloads", "Files saved by Mila Browse") { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (controller.downloads.isEmpty()) {
            EmptyState("No downloads", "Files you download will appear here", Icons.Default.Download) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(controller.downloads, key = { it.id }) { item ->
                    PageListRow(item.title, item.status + " · " + Uri.parse(item.url).host.orEmpty(), Icons.Default.Download, onClick = {
                        controller.notifyToast(item.status)
                    }, onDelete = null)
                }
            }
        }
    }
}

private data class BrowserToolAction(
    val label: String,
    val icon: ImageVector,
    val action: () -> Unit
)

private data class BrowserToolGroup(
    val title: String,
    val actions: List<BrowserToolAction>
)

@Composable
private fun BrowserToolsSheet(controller: BrowserController) {
    val dismiss = { controller.sheet = MilaSheet.NONE }
    val groups = buildList {
        add(
            BrowserToolGroup(
                "Tabs and navigation",
                listOf(
                    BrowserToolAction("New tab", Icons.Default.Add) { dismiss(); controller.createTab() },
                    BrowserToolAction("Tabs", Icons.Default.Tab) { dismiss(); controller.navigateToScreen(MilaScreen.TABS) },
                    BrowserToolAction("Find in page", Icons.Default.FindInPage) { controller.sheet = MilaSheet.FIND_IN_PAGE },
                    BrowserToolAction("Reload", Icons.Default.Refresh) { dismiss(); controller.reload() }
                )
            )
        )
        add(
            BrowserToolGroup(
                "Library",
                listOf(
                    BrowserToolAction("Bookmarks", Icons.Default.BookmarkBorder) { dismiss(); controller.navigateToScreen(MilaScreen.BOOKMARKS) },
                    BrowserToolAction("History", Icons.Default.History) { dismiss(); controller.navigateToScreen(MilaScreen.HISTORY) },
                    BrowserToolAction("Downloads", Icons.Default.Download) { dismiss(); controller.navigateToScreen(MilaScreen.DOWNLOADS) },
                    BrowserToolAction("User scripts", Icons.Default.Code) { dismiss(); controller.navigateToScreen(MilaScreen.SCRIPTS) }
                )
            )
        )
        add(
            BrowserToolGroup(
                "Privacy and sites",
                buildList {
                    add(BrowserToolAction("Site information", Icons.Default.Info) { controller.openSiteInformation() })
                    if (controller.privateMode) {
                        add(BrowserToolAction("Close private mode", Icons.Default.VisibilityOff) { controller.exitPrivateMode() })
                    } else {
                        add(BrowserToolAction("Private browsing", Icons.Default.VisibilityOff) { dismiss(); controller.openPrivateMode() })
                        add(BrowserToolAction("Profiles", Icons.Default.Person) { dismiss(); controller.navigateToScreen(MilaScreen.PROFILES) })
                    }
                }
            )
        )
        add(
            BrowserToolGroup(
                "App",
                listOf(
                    BrowserToolAction("Customizations", Icons.Default.Tune) { dismiss(); controller.navigateToScreen(MilaScreen.CUSTOMIZATIONS) },
                    BrowserToolAction("Settings", Icons.Default.Settings) { dismiss(); controller.navigateToScreen(MilaScreen.SETTINGS) }
                )
            )
        )
    }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 590.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Browser tools", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        groups.forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    group.title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                group.actions.chunked(3).forEach { rowActions ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowActions.forEach { tool ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 78.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(onClick = tool.action)
                                    .padding(horizontal = 5.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(tool.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    tool.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat(3 - rowActions.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedSheetContent(controller: BrowserController) {
    when (controller.sheet) {
        MilaSheet.TOOLS -> BrowserToolsSheet(controller)
        MilaSheet.PROFILE_EDITOR -> ProfileEditorSheet(controller)
        MilaSheet.SITE_INFO -> SiteInfoSheet(controller)
        MilaSheet.SITE_PERMISSION -> SitePermissionSheet(controller)
        MilaSheet.CLOSE_TAB -> CloseTabSheet(controller)
        MilaSheet.FIND_IN_PAGE -> FindSheet(controller)
        MilaSheet.NONE -> Unit
    }
}



@Composable
private fun ProfileEditorSheet(controller: BrowserController) {
    val editing = controller.profileEditorId != null
    val selectedIndex = controller.profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 590.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text(
            if (editing) "Edit profile" else "Create profile",
            fontSize = 21.sp,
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            milaPalettes.chunked(2).forEachIndexed { rowIndex, rowPalettes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowPalettes.forEachIndexed { indexInRow, palette ->
                        val index = rowIndex * 2 + indexInRow
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
.size(width = 112.dp, height = 40.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color(palette.color.toInt()))
                                .semantics {
                                    contentDescription = palette.name
                                    selected = selectedIndex == index
                                }
                                .then(
                                    if (selectedIndex == index) Modifier.border(
                                        3.dp,
                                        MaterialTheme.colorScheme.onSurface,
                                        RoundedCornerShape(22.dp)
                                    ) else Modifier
                                )
                                .clickable { controller.profileDraftAccent = index },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selectedIndex == index) {
                                Icon(Icons.Default.Check, palette.name, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        Text(
            milaPalettes[selectedIndex].name,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Button(
            onClick = { controller.saveProfileEditor() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save")
        }
        TextButton(
            onClick = { controller.cancelProfileEditor() },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Cancel")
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
        SettingAction("Open in browser", "Open the current page outside the in-app WebView", Icons.Default.OpenInBrowser) {
            controller.sheet = MilaSheet.NONE
            controller.openExternal(url)
        }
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
            onValueChange = { query = it; controller.findOnPage(it) },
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
    title: String,
    current: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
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
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(current)
                Icon(Icons.Default.ExpandMore, null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = { onSelect(option); expanded = false }
                    )
                }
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
