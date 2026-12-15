package com.milagro.browser


import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ProfileEditorSheet(controller: BrowserController) {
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
internal fun BrowserMenuSheet(controller: BrowserController) {
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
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
internal fun ProfilesSheet(controller: BrowserController) {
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

