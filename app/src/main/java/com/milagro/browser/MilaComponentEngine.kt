@file:Suppress("ModifierParameter")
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
import androidx.compose.ui.graphics.Brush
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
            .then(maxWidth?.let { Modifier.widthIn(max = it) } ?: Modifier)
            .fillMaxWidth()
            .height(chipHeight)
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
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(MilaTokens.Layout.Profile.chipHeight)
            .widthIn(max = MilaTokens.Layout.Profile.chipMaxWidth)
            .clip(CircleShape)
            .milaButtonAction(
                "$name profile",
                enabled = enabled,
                selected = selected,
                onClick = onClick
            ),
        color = accent.copy(alpha = if (selected) 0.12f else 0.045f),
        shape = CircleShape,
        border = BorderStroke(
            if (selected) MilaTokens.Space.dp0_8 else MilaTokens.Space.dp0_6,
            accent.copy(alpha = if (selected) 0.46f else 0.22f)
        )
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = MilaTokens.Layout.Profile.chipHorizontalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileIconMark(
                icon,
                tint = accent,
                orbEnabled = orbEnabled,
                size = MilaTokens.Layout.Profile.chipOrbSize,
                iconSize = MilaTokens.Layout.Profile.chipGlyphSize
            )
            Spacer(Modifier.width(MilaTokens.Layout.Profile.chipGap))
            Text(
                name,
                modifier = Modifier.widthIn(max = MilaTokens.Layout.Profile.chipLabelMaxWidth),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = MilaTokens.Type.tiny,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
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
    Surface(
        modifier = modifier
            .height(MilaTokens.Layout.Profile.orbPreferenceHeight)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
                contentDescription = "Profile icon orb"
                role = Role.Switch
                stateDescription = if (checked) "On" else "Off"
            }
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = null,
                indication = null,
                onValueChange = onCheckedChange
            ),
        shape = CircleShape,
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(
            MilaTokens.Space.dp0_8,
            tint.copy(alpha = if (checked) 0.62f else 0.34f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MilaTokens.Layout.Profile.orbPreferenceHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.orbPreferenceGap)
        ) {
            MilaIconOrb(
                icon = icon,
                tint = tint,
                size = MilaTokens.Layout.Profile.orbPreferenceOrbSize,
                iconSize = MilaTokens.Layout.Profile.orbPreferenceGlyphSize,
                style = if (checked) MilaOrbStyle.ORB else MilaOrbStyle.HALO
            )
            Text("Orbs", fontSize = MilaTokens.Type.tiny, fontWeight = FontWeight.SemiBold)
            Text(
                if (checked) "On" else "Off",
                fontSize = MilaTokens.Type.microPlus,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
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
    val softUi = LocalMilaSoftUi.current
    Surface(
        modifier = modifier.widthIn(max = MilaTokens.Layout.Dialog.maxWidth),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(
            MilaTokens.Layout.Dialog.borderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (softUi) 0.92f else 0.38f)
        ),
        shadowElevation = MilaTokens.Layout.Dialog.elevation,
        tonalElevation = MilaTokens.Space.dp0
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.055f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            content()
        }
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
        // Tab search is a rounded pill, not a boxed field: it matches the
        // search bar language used on Home and in the omnibox.
        MilaInputSurfaceStyle.TAB_SEARCH -> milaCorner(MilaTokens.Space.dp24)
    }
    val fill = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> milaBlendColor(
            MaterialTheme.colorScheme.surfaceVariant,
            profileAccent,
            0.06f
        )
        MilaInputSurfaceStyle.OMNIBOX -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
        MilaInputSurfaceStyle.TAB_SEARCH -> milaBlendColor(
            MaterialTheme.colorScheme.surfaceVariant,
            profileAccent,
            0.06f
        )
    }
    val height = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> MilaTokens.Layout.Omnibox.searchHeight
        MilaInputSurfaceStyle.OMNIBOX -> MilaTokens.Layout.Omnibox.addressHeight
        MilaInputSurfaceStyle.TAB_SEARCH -> MilaTokens.Space.dp46
    }
    val stroke = if (style == MilaInputSurfaceStyle.TAB_SEARCH && focused) {
        profileAccent.copy(alpha = 0.82f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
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
