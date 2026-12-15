package com.milagro.browser


import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Info
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Web
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.Canvas
import android.net.Uri
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.filled.MoreVert
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun BrowserScreen(controller: BrowserController) {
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
                // Keep the WebView's native bounds stable while the IME overlays
                // the lower part of the page. M139+ receives native IME insets and
                // shrinks only the visual viewport; older providers cannot report
                // that occlusion, so never resize their layout viewport here.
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
internal fun TabPreviewCard(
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
internal fun AddTabCard(onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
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

