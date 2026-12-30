package com.milagro.browser

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/**
 * Canonical compact pill surface for profile selectors, profile tools and editor
 * pickers. Each screen supplies only its leading mark and action; sizing, shape,
 * accent, selection and typography stay identical.
 */
@Composable
internal fun MilaPillAction(
    label: String,
    accent: Color,
    selected: Boolean = false,
    enabled: Boolean = true,
    accessibilityLabel: String = label,
    modifier: Modifier = Modifier,
    height: Dp? = null,
    maxWidth: Dp? = MilaTokens.Layout.Profile.chipMaxWidth,
    labelFontSize: TextUnit = MilaTokens.Type.tiny,
    labelLineHeight: TextUnit = MilaTokens.Type.label,
    labelMaxLines: Int = 1,
    horizontalPadding: Dp? = null,
    contentGap: Dp? = null,
    leadingContent: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val density = LocalMilaUiDensity.current
    val animationDuration = if (LocalMilaAnimationsEnabled.current) MilaTokens.Motion.transition else MilaTokens.Motion.none
    val chipHeight = height ?: when (density) {
        "Spacious" -> MilaTokens.Layout.Profile.chipHeightSpacious
        "Comfortable" -> MilaTokens.Layout.Profile.chipHeightComfortable
        else -> MilaTokens.Layout.Profile.chipHeightCompact
    }
    val containerTarget = accent.copy(alpha = if (selected) 0.12f else 0.045f)
    val borderTarget = accent.copy(alpha = if (selected) 0.46f else 0.22f)
    val containerColor by animateColorAsState(
        targetValue = containerTarget,
        animationSpec = tween(animationDuration, easing = FastOutSlowInEasing),
        label = "Mila pill container"
    )
    val borderColor by animateColorAsState(
        targetValue = borderTarget,
        animationSpec = tween(animationDuration, easing = FastOutSlowInEasing),
        label = "Mila pill border"
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(chipHeight)
            .then(maxWidth?.let { Modifier.widthIn(max = it) } ?: Modifier)
            .clip(CircleShape)
            .milaButtonAction(
                accessibilityLabel,
                enabled = enabled,
                selected = selected,
                onClick = onClick
            ),
        color = containerColor,
        shape = CircleShape,
        border = BorderStroke(
            if (selected) MilaTokens.Space.dp0_8 else MilaTokens.Space.dp0_6,
            borderColor
        )
    ) {
        Row(
            Modifier.fillMaxSize().padding(
                horizontal = horizontalPadding ?: MilaTokens.Layout.Profile.chipHorizontalPadding
            ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingContent()
            Spacer(Modifier.width(contentGap ?: MilaTokens.Layout.Profile.chipGap))
            Text(
                label,
                modifier = Modifier.widthIn(max = MilaTokens.Layout.Profile.chipLabelMaxWidth),
                overflow = TextOverflow.Ellipsis,
                fontSize = labelFontSize,
                lineHeight = labelLineHeight,
                maxLines = labelMaxLines,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
            )
        }
    }
}

@Composable
internal fun MilaProfileChip(
    name: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    orbEnabled: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    maxWidth: Dp? = MilaTokens.Layout.Profile.chipMaxWidth,
    accessibilityLabel: String = "$name profile",
    onClick: () -> Unit
) {
    val density = LocalMilaUiDensity.current
    val orbSize = when (density) {
        "Spacious" -> MilaTokens.Layout.Profile.chipOrbSizeSpacious
        "Comfortable" -> MilaTokens.Layout.Profile.chipOrbSizeComfortable
        else -> MilaTokens.Layout.Profile.chipOrbSize
    }
    MilaPillAction(
        label = name,
        accent = accent,
        selected = selected,
        enabled = enabled,
        accessibilityLabel = accessibilityLabel,
        modifier = modifier,
        maxWidth = maxWidth,
        leadingContent = {
            ProfileIconMark(
                icon,
                tint = accent,
                orbEnabled = orbEnabled,
                size = orbSize,
                iconSize = if (density == "Spacious") MilaTokens.Space.dp12 else MilaTokens.Layout.Profile.chipGlyphSize
            )
        },
        onClick = onClick
    )
}

/**
 * Shared Settings action row. Appearance, density, color, icon scale and
 * typography resolve from the same Mila design-system locals as all other
 * browser controls.
 */
@Composable
internal fun MilaSettingAction(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val density = LocalMilaUiDensity.current
    val accent = LocalMilaProfileAccent.current
    val minHeight = when (density) {
        "Spacious" -> MilaTokens.Layout.Settings.controlSpaciousMinHeight
        "Comfortable" -> MilaTokens.Layout.Settings.controlComfortableMinHeight
        else -> MilaTokens.Layout.Settings.controlMinHeight
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(CircleShape)
            .milaButtonAction(title, onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = BorderStroke(
            MilaTokens.Space.dp0_7,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = MilaTokens.Space.dp10,
                vertical = MilaTokens.Space.dp5
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
        ) {
            MilaIconOrb(
                icon,
                tint = accent,
                size = MilaTokens.Space.dp29,
                iconSize = MilaTokens.Space.dp16
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp1)
            ) {
                Text(
                    title,
                    fontSize = when (density) {
                        "Spacious" -> MilaTokens.Type.bodySmall
                        "Comfortable" -> MilaTokens.Type.label
                        else -> MilaTokens.Type.caption
                    },
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        fontSize = MilaTokens.Type.microPlus,
                        lineHeight = MilaTokens.Type.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            MaterialIcon(
                Icons.Default.ArrowForward,
                contentDescription = null,
                tint = accent
            )
        }
    }
}

/** One switch engine for all switch-shaped controls across the app. */
@Composable
internal fun MilaSwitchControl(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.58f),
            checkedBorderColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            disabledCheckedThumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            disabledCheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
        )
    )
}

/** One semantic checkbox renderer for all selectable settings options. */
@Composable
internal fun MilaCheckboxControl(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors = CheckboxDefaults.colors(
            checkedColor = MaterialTheme.colorScheme.primary,
            uncheckedColor = MaterialTheme.colorScheme.outline,
            checkmarkColor = MaterialTheme.colorScheme.onPrimary,
            disabledCheckedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            disabledUncheckedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
        )
    )
}

/** Small profile-editor pill for choosing ORB versus HALO icon rendering. */
@Composable
internal fun MilaProfileOrbPreference(
    icon: ImageVector,
    tint: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    MilaPillAction(
        label = "Icon",
        accent = tint,
        selected = checked,
        accessibilityLabel = "Profile icon style: ${if (checked) "Orb" else "Halo"}",
        modifier = modifier,
        leadingContent = {
            val density = LocalMilaUiDensity.current
            ProfileIconMark(
                icon = icon,
                tint = tint,
                orbEnabled = checked,
                size = when (density) {
                    "Spacious" -> MilaTokens.Layout.Profile.chipOrbSizeSpacious
                    "Comfortable" -> MilaTokens.Layout.Profile.chipOrbSizeComfortable
                    else -> MilaTokens.Layout.Profile.chipOrbSize
                },
                iconSize = if (density == "Spacious") MilaTokens.Space.dp12 else MilaTokens.Layout.Profile.chipGlyphSize
            )
        },
        onClick = { onCheckedChange(!checked) }
    )
}

/** Dialogs retain their own content layout while sharing the frame engine. */
@Composable
internal fun MilaDialogSurface(
    modifier: Modifier = Modifier,
    shape: Shape,
    containerColor: Color,
    contentColor: Color,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.widthIn(max = MilaTokens.Layout.Dialog.maxWidth),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(
            MilaTokens.Layout.Dialog.borderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.74f)
        ),
        tonalElevation = MilaTokens.Layout.Dialog.elevation
    ) {
        content()
    }
}

/** Shared input-frame renderer with purpose-specific proportions and surfaces. */
internal enum class MilaInputSurfaceStyle { HOME_SEARCH, OMNIBOX, TAB_SEARCH }

@Composable
internal fun MilaInputSurface(
    style: MilaInputSurfaceStyle,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val profileAccent = LocalMilaProfileAccent.current
    val shape = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> milaCorner(MilaTokens.Layout.Omnibox.searchCorner)
        MilaInputSurfaceStyle.OMNIBOX -> milaCorner(MilaTokens.Layout.Omnibox.addressCorner)
        MilaInputSurfaceStyle.TAB_SEARCH -> milaCorner(MilaTokens.Space.dp14)
    }
    val fill = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> milaBlendColor(
            MaterialTheme.colorScheme.surfaceVariant,
            profileAccent,
            0.06f
        )
        MilaInputSurfaceStyle.OMNIBOX -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
        MilaInputSurfaceStyle.TAB_SEARCH -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    }
    val height = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> MilaTokens.Layout.Omnibox.searchHeight
        MilaInputSurfaceStyle.OMNIBOX -> MilaTokens.Layout.Omnibox.addressHeight
        MilaInputSurfaceStyle.TAB_SEARCH -> MilaTokens.Space.dp42
    }
    val stroke = if (style == MilaInputSurfaceStyle.TAB_SEARCH && focused) {
        profileAccent.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(fill)
            .border(
                if (style == MilaInputSurfaceStyle.TAB_SEARCH && focused) MilaTokens.Space.dp1
                else MilaTokens.Space.dp0_7,
                stroke,
                shape
            ),
        content = content
    )
}
