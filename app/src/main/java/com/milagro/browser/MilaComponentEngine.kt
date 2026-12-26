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
            .height(MilaLayoutTokens.Profile.chipHeight)
            .widthIn(max = MilaLayoutTokens.Profile.chipMaxWidth)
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
            if (selected) MilaDimensions.dp0_8 else MilaDimensions.dp0_6,
            accent.copy(alpha = if (selected) 0.46f else 0.22f)
        )
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = MilaLayoutTokens.Profile.chipHorizontalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileIconMark(
                icon,
                tint = accent,
                orbEnabled = orbEnabled,
                size = MilaLayoutTokens.Profile.chipOrbSize,
                iconSize = MilaLayoutTokens.Profile.chipGlyphSize
            )
            Spacer(Modifier.width(MilaLayoutTokens.Profile.chipGap))
            Text(
                name,
                modifier = Modifier.widthIn(max = MilaLayoutTokens.Profile.chipLabelMaxWidth),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = MilaTypeScale.tiny,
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
            .height(MilaLayoutTokens.Profile.orbPreferenceHeight)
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
            MilaDimensions.dp0_8,
            tint.copy(alpha = if (checked) 0.62f else 0.34f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MilaLayoutTokens.Profile.orbPreferenceHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaLayoutTokens.Profile.orbPreferenceGap)
        ) {
            MilaIconOrb(
                icon = icon,
                tint = tint,
                size = MilaLayoutTokens.Profile.orbPreferenceOrbSize,
                iconSize = MilaLayoutTokens.Profile.orbPreferenceGlyphSize,
                style = if (checked) MilaOrbStyle.ORB else MilaOrbStyle.HALO
            )
            Text("Orbs", fontSize = MilaTypeScale.tiny, fontWeight = FontWeight.SemiBold)
            Text(
                if (checked) "On" else "Off",
                fontSize = MilaTypeScale.microPlus,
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
        modifier = modifier.widthIn(max = MilaLayoutTokens.Dialog.maxWidth),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(
            MilaLayoutTokens.Dialog.borderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.74f)
        ),
        tonalElevation = MilaLayoutTokens.Dialog.elevation
    ) {
        content()
    }
}

/** Home search and the browser address field share one input-surface engine. */
internal enum class MilaInputSurfaceStyle { HOME_SEARCH, OMNIBOX }

@Composable
internal fun MilaInputSurface(
    style: MilaInputSurfaceStyle,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> milaCorner(MilaLayoutTokens.Omnibox.searchCorner)
        MilaInputSurfaceStyle.OMNIBOX -> milaCorner(MilaLayoutTokens.Omnibox.addressCorner)
    }
    val fill = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> milaBlendColor(
            MaterialTheme.colorScheme.surfaceVariant,
            LocalMilaProfileAccent.current,
            0.06f
        )
        MilaInputSurfaceStyle.OMNIBOX -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
    }
    val height = when (style) {
        MilaInputSurfaceStyle.HOME_SEARCH -> MilaLayoutTokens.Omnibox.searchHeight
        MilaInputSurfaceStyle.OMNIBOX -> MilaLayoutTokens.Omnibox.addressHeight
    }
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(fill)
            .border(MilaDimensions.dp1, MaterialTheme.colorScheme.outlineVariant, shape),
        content = content
    )
}
