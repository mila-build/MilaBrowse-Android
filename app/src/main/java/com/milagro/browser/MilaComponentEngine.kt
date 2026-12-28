package com.milagro.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/** Profile selectors keep their own chip layout, but use the shared engines. */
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

/** Per-profile ORB/HALO selector; both previews use the same icon renderer. */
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
