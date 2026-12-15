package com.milagro.browser


import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SettingsScreen(controller: BrowserController) {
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
            listOf("Google", "Bing", "DuckDuckGo", "Brave", "Yahoo")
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
