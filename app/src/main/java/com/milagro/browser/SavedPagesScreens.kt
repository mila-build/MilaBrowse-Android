package com.milagro.browser

import android.graphics.BitmapFactory
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import android.provider.Settings as AndroidSettings
import android.os.Build
import android.Manifest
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
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun BookmarksScreen(controller: BrowserController) {
    val context = LocalContext.current
    val bookmarks = controller.bookmarksForCurrentProfile()
    val folders = controller.bookmarkFoldersForCurrentProfile
    var selectedFolder by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf("Recent") }
    var showNewFolder by rememberSaveable { mutableStateOf(false) }
    var newFolderName by rememberSaveable { mutableStateOf("") }
    var editingBookmark by remember { mutableStateOf<MilaBookmark?>(null) }
    var editTitle by rememberSaveable { mutableStateOf("") }
    var editUrl by rememberSaveable { mutableStateOf("") }
    // Imported HTML can be up to 2 MB. Keep it in memory rather than
    // serializing it into Android's saved-instance-state Bundle.
    var pendingBookmarkImport by remember { mutableStateOf<String?>(null) }
    var importTargetProfileId by rememberSaveable { mutableStateOf(controller.activeProfileId) }
    val importableProfiles = controller.profiles.filterNot { it.id == "private" }
    val importCandidates = remember(pendingBookmarkImport, importTargetProfileId) {
        pendingBookmarkImport?.let { parseBookmarkHtml(it, importTargetProfileId) }.orEmpty()
    }
    val uniqueImportCandidates = uniqueBookmarksForImport(
        importCandidates,
        controller.bookmarks.filter { it.profileId == importTargetProfileId }
    )
    val duplicateImportCount = (importCandidates.size - uniqueImportCandidates.size).coerceAtLeast(0)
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
                if (controller.privateMode) {
                    controller.notifyToast("Bookmarks cannot be imported into Private Mode")
                } else if (parseBookmarkHtml(data, controller.activeProfileId).isEmpty()) {
                    controller.notifyToast("No valid web bookmarks found; saved bookmarks were left unchanged")
                } else {
                    importTargetProfileId = controller.activeProfileId
                    pendingBookmarkImport = data
                }
            }.onFailure { controller.notifyToast(it.message ?: "Couldn't read bookmark file") }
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
            "Profile-saved pages. Search and folder controls are kept out of the content until requested."
        ) { controller.navigateToScreen(MilaScreen.BROWSER) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { searchExpanded = !searchExpanded; if (!searchExpanded) query = "" },
                modifier = Modifier.size(48.dp)) {
                Icon(if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = if (searchExpanded) "Close bookmark search" else "Search bookmarks",
                    modifier = Modifier.size(milaIconSize(18.dp)))
            }
            IconButton(onClick = { showNewFolder = true }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "New bookmark folder",
                    modifier = Modifier.size(milaIconSize(18.dp)))
            }
            IconButton(
                onClick = { picker.launch(arrayOf("text/html", "text/*", "application/x-netscape-bookmark")) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Default.FileUpload, contentDescription = "Import bookmarks",
                    modifier = Modifier.size(milaIconSize(18.dp)))
            }
            if (bookmarks.isNotEmpty()) {
                IconButton(onClick = controller::shareBookmarkExport, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Share, contentDescription = "Export bookmarks",
                        modifier = Modifier.size(milaIconSize(18.dp)))
                }
            }
        }
        AnimatedVisibility(visible = searchExpanded && bookmarks.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                placeholder = { Text("Search bookmarks", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(milaIconSize(17.dp))) }
            )
        }
        if (bookmarks.isNotEmpty()) {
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
    val pendingImport = pendingBookmarkImport
    if (pendingImport != null) {
        AlertDialog(
            onDismissRequest = { pendingBookmarkImport = null },
            title = { Text("Preview bookmark import") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(
                        "Choose which profile receives these bookmarks. Nothing is saved until you confirm.",
                        color = MilaMuted,
                        fontSize = 12.sp
                    )
                    Text("Profile", fontWeight = FontWeight.Medium, fontSize = 12.sp)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        importableProfiles.forEach { profile ->
                            FilterChip(
                                selected = importTargetProfileId == profile.id,
                                onClick = { importTargetProfileId = profile.id },
                                label = { Text(profile.name, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column {
                            Text("${importCandidates.size}", fontWeight = FontWeight.SemiBold)
                            Text("Valid", color = MilaMuted, fontSize = 10.sp)
                        }
                        Column {
                            Text("${uniqueImportCandidates.size}", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            Text("To import", color = MilaMuted, fontSize = 10.sp)
                        }
                        Column {
                            Text("$duplicateImportCount", fontWeight = FontWeight.SemiBold)
                            Text("Duplicates", color = MilaMuted, fontSize = 10.sp)
                        }
                    }
                    HorizontalDivider(color = MilaStroke)
                    Text("Preview", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    if (uniqueImportCandidates.isEmpty()) {
                        Text(
                            "There are no new bookmarks for this profile. Existing bookmarks will remain unchanged.",
                            color = MilaMuted,
                            fontSize = 12.sp
                        )
                    } else {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            uniqueImportCandidates.take(6).forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.title, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.url, fontSize = 10.sp, color = MilaMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.folder, fontSize = 10.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (uniqueImportCandidates.size > 6) {
                                Text("+${uniqueImportCandidates.size - 6} more", fontSize = 10.sp, color = MilaMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = uniqueImportCandidates.isNotEmpty() &&
                        importableProfiles.any { it.id == importTargetProfileId },
                    onClick = {
                        controller.importBookmarkHtml(pendingImport, importTargetProfileId)
                        selectedFolder = "All"
                        pendingBookmarkImport = null
                    }
                ) { Text("Import ${uniqueImportCandidates.size}") }
            },
            dismissButton = {
                TextButton(onClick = { pendingBookmarkImport = null }) { Text("Cancel") }
            }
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
internal fun HistoryScreen(controller: BrowserController) {
    val history = controller.historyForCurrentProfile()
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val visibleHistory = filterHistoryItems(history, query)
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(
            "History",
            "Recent pages from this profile"
        ) { controller.navigateToScreen(MilaScreen.BROWSER) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { searchExpanded = !searchExpanded; if (!searchExpanded) query = "" },
                modifier = Modifier.size(48.dp)) {
                Icon(if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = if (searchExpanded) "Close history search" else "Search history",
                    modifier = Modifier.size(milaIconSize(18.dp)))
            }
            if (history.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear this profile's history",
                        modifier = Modifier.size(milaIconSize(18.dp)))
                }
            }
        }
        if (history.isEmpty()) {
            EmptyState("No history", "Pages you visit will appear here", Icons.Default.History) { controller.navigateToScreen(MilaScreen.BROWSER) }
        } else {
            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(milaIconSize(17.dp))) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(milaIconSize(16.dp)))
                            }
                        }
                    },
                    placeholder = { Text("Search title or address", fontSize = 11.sp) }
                )
            }
            Spacer(Modifier.height(5.dp))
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
internal fun ReadingListScreen(controller: BrowserController) {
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
                        IconButton(onClick = { controller.shareOfflinePage(page.id) }, modifier = Modifier.size(48.dp)) {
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
internal fun ReaderModeScreen(controller: BrowserController) {
    val article = controller.readerDocument
    val fontScale = controller.readerTextScale
    val lineSpacing = controller.readerLineSpacing
    val readerTheme = controller.readerTheme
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
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { controller.updateReaderTextScale(fontScale - 10) },
                    enabled = fontScale > 80,
                    modifier = Modifier.size(48.dp)
                ) {
                    Text("A−", fontSize = 11.sp, color = pageText)
                }
                Text("$fontScale%", fontSize = 9.sp, color = pageText)
                IconButton(
                    onClick = { controller.updateReaderTextScale(fontScale + 10) },
                    enabled = fontScale < 180,
                    modifier = Modifier.size(48.dp)
                ) {
                    Text("A+", fontSize = 11.sp, color = pageText)
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        controller.updateReaderLineSpacing(
                            when (lineSpacing) {
                                130 -> 150
                                150 -> 175
                                175 -> 200
                                else -> 130
                            }
                        )
                    },
                    label = { Text("$lineSpacing%", fontSize = 9.sp) },
                    leadingIcon = { Icon(Icons.Default.Tune, null, modifier = Modifier.size(milaIconSize(14.dp))) }
                )
                IconButton(
                    onClick = { controller.updateReaderTheme(if (dark) "Light" else "Dark") },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Switch Reader theme",
                        modifier = Modifier.size(milaIconSize(17.dp)),
                        tint = pageText
                    )
                }
                IconButton(onClick = { showHelp = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.HelpOutline, contentDescription = "Reader controls help",
                        modifier = Modifier.size(milaIconSize(17.dp)), tint = pageText)
                }
            }
            Text(
                article.title,
                style = MaterialTheme.typography.titleLarge,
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
