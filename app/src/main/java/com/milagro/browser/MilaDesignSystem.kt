package com.milagro.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The only semantic color palette used by Mila surfaces, text and controls. */
internal object MilaDesignColors {
    val defaultAccent = Color(0xFF356FCA)
    val lightBackground = Color(0xFFF8FAF8)
    val lightSurface = Color(0xFFFFFFFF)
    val lightSurfaceVariant = Color(0xFFF1F4F2)
    val lightOnSurface = Color(0xFF202124)
    val lightOnSurfaceVariant = Color(0xFF687078)
    val lightOutline = Color(0xFFB8C1BC)
    val lightOutlineVariant = Color(0xFFE4E9E7)
    val darkBackground = Color(0xFF111512)
    val darkSurface = Color(0xFF1B211E)
    val darkSurfaceVariant = Color(0xFF252D29)
    val darkOnSurface = Color(0xFFEAF0EC)
    val darkOnSurfaceVariant = Color(0xFFADB8B1)
    val darkOutline = Color(0xFF6B7770)
    val darkOutlineVariant = Color(0xFF414A44)
    val amoledBackground = Color.Black
    val amoledSurface = Color(0xFF050505)
    val amoledSurfaceVariant = Color(0xFF111111)
    val readerLightBackground = Color(0xFFF8F6F0)
    val readerLightText = Color(0xFF25282A)
    val readerDarkBackground = Color(0xFF151719)
    val readerDarkText = Color(0xFFE8EAED)
    val success = Color(0xFF18864B)
    val warning = Color(0xFFB36B24)
    val errorLight = Color(0xFFB3261E)
    val errorDark = Color(0xFFFFB4AB)
    val onErrorDark = Color(0xFF601410)
}

internal object MilaOrbMetrics {
    val micro = MilaDimensions.dp14
    val tiny = MilaDimensions.dp16
    val small = MilaDimensions.dp18
    val medium = MilaDimensions.dp24
    val compact = MilaDimensions.dp22
    val standard = MilaDimensions.dp27
    val toolbar = MilaDimensions.dp30
    val panel = MilaDimensions.dp34
    val large = MilaDimensions.dp36
    val tinyGlyph = MilaDimensions.dp8
    val microGlyph = MilaDimensions.dp9
    val smallGlyph = MilaDimensions.dp13
    val compactGlyph = MilaDimensions.dp11
    val standardGlyph = MilaDimensions.dp15
    val largeGlyph = MilaDimensions.dp18
    val borderWidth = MilaDimensions.dp0_8
}

internal object MilaControlMetrics {
    val actionHeight = MilaDimensions.dp42
    val compactActionHeight = MilaDimensions.dp28
    val actionCornerRadius = MilaDimensions.dp12
    val compactActionCornerRadius = MilaDimensions.dp8
    val actionIconSize = MilaDimensions.dp16
    val compactActionIconSize = MilaDimensions.dp11
    val actionHorizontalPadding = MilaDimensions.dp4
    val compactActionHorizontalPadding = MilaDimensions.dp1
    val actionIconGap = MilaDimensions.dp4
    val compactActionIconGap = MilaDimensions.dp2
}


/** Named spacing values preserve one repeatable compact rhythm. */
/** Distinct screen families share one layout vocabulary without being forced into one layout. */
internal object MilaLayoutTokens {
    object Profile {
        val sheetInset = MilaDimensions.dp14
        val sheetMaxHeight = MilaDimensions.dp420
        val sheetBottomInset = MilaDimensions.dp16
        val fullScreenInset = MilaDimensions.dp18
        val fullScreenTopInset = MilaDimensions.dp6
        val toolbarHeight = MilaDimensions.dp36
        val headerActionSize = MilaDimensions.dp30
        val headerActionGap = MilaDimensions.dp2
        val selectorRowHeight = MilaDimensions.dp34
        val selectorGap = MilaDimensions.dp4
        val editorInset = MilaDimensions.dp20
        val editorMaxHeight = MilaDimensions.dp600
        val editorBottomInset = MilaDimensions.dp12
        val editorSectionGap = MilaDimensions.dp10
        val editorRowGap = MilaDimensions.dp7
        val editorFieldHeight = MilaDimensions.dp44
        val pickerPillHeight = MilaDimensions.dp42
        val pickerPillCornerRadius = MilaDimensions.dp13
        val pickerPillHorizontalPadding = MilaDimensions.dp4
        val pickerPillContentGap = MilaDimensions.dp5
        val pickerPillIconSlot = MilaDimensions.dp18
        val orbPreferenceHeight = MilaDimensions.dp34
        val orbPreferenceGap = MilaDimensions.dp5
        val orbPreferenceHorizontalPadding = MilaDimensions.dp8
        val orbPreferenceOrbSize = MilaDimensions.dp19
        val orbPreferenceGlyphSize = MilaDimensions.dp11
        val chipHeight = MilaDimensions.dp28
        val chipMaxWidth = MilaDimensions.dp120
        val chipHorizontalPadding = MilaDimensions.dp5
        val chipOrbSize = MilaDimensions.dp17
        val chipGlyphSize = MilaDimensions.dp10
        val chipGap = MilaDimensions.dp3
        val chipLabelMaxWidth = MilaDimensions.dp92
    }
    object Settings {
        val screenInset = MilaDimensions.dp18
        val sectionGap = MilaDimensions.dp8
        val controlMinHeight = MilaDimensions.dp48
        val controlComfortableMinHeight = MilaDimensions.dp52
        val controlCornerRadius = MilaDimensions.dp15
        val controlStartInset = MilaDimensions.dp9
        val controlEndInset = MilaDimensions.dp6
        val controlVerticalInset = MilaDimensions.dp3
        val controlGap = MilaDimensions.dp4
        val controlIconGap = MilaDimensions.dp8
        val controlIconSize = MilaDimensions.dp28
        val controlIconGlyphSize = MilaDimensions.dp16
        val controlTextGap = MilaDimensions.dp1
        val helpActionSize = MilaDimensions.dp34
        val choiceMinHeight = MilaDimensions.dp50
        val choiceCornerRadius = MilaDimensions.dp14
        val choiceStartInset = MilaDimensions.dp10
        val choiceEndInset = MilaDimensions.dp5
        val choiceVerticalInset = MilaDimensions.dp4
        val choiceGap = MilaDimensions.dp5
        val choiceActionMinHeight = MilaDimensions.dp42
        val choiceActionCornerRadius = MilaDimensions.dp10
        val choiceActionHorizontalPadding = MilaDimensions.dp5
        val choiceContentGap = MilaDimensions.dp8
        val categoryCornerRadius = MilaDimensions.dp18
        val categoryMinHeight = MilaDimensions.dp56
        val categoryHeaderHorizontalPadding = MilaDimensions.dp12
        val categoryHeaderVerticalPadding = MilaDimensions.dp7
        val categoryHeaderGap = MilaDimensions.dp10
        val categoryIconSize = MilaDimensions.dp32
        val categoryIconGlyphSize = MilaDimensions.dp17
        val categoryContentHorizontalInset = MilaDimensions.dp10
        val categoryContentBottomInset = MilaDimensions.dp10
        val categoryContentGap = MilaDimensions.dp7
        val sectionTitleTopCompact = MilaDimensions.dp11
        val sectionTitleTop = MilaDimensions.dp15
        val sectionTitleBottomCompact = MilaDimensions.dp4
        val sectionTitleBottom = MilaDimensions.dp6
        val sectionTitleStart = MilaDimensions.dp2
    }
    object Dialog {
        val maxWidth = MilaDimensions.dp360
        val maxContentHeight = MilaDimensions.dp420
        val horizontalPadding = MilaDimensions.dp18
        val verticalPadding = MilaDimensions.dp10
        val contentGap = MilaDimensions.dp8
        val headerGap = MilaDimensions.dp8
        val footerGap = MilaDimensions.dp10
        val cornerRadius = MilaDimensions.dp24
        val buttonGap = MilaDimensions.dp8
        val dismissActionSize = MilaDimensions.dp32
        val headerIconSize = MilaDimensions.dp38
        val headerIconGlyphSize = MilaDimensions.dp18
        val optionHeight = MilaDimensions.dp50
        val optionCornerRadius = MilaDimensions.dp14
        val optionHorizontalPadding = MilaDimensions.dp10
        val optionVerticalPadding = MilaDimensions.dp6
        val optionContentGap = MilaDimensions.dp10
        val optionIconSize = MilaDimensions.dp30
        val optionIconGlyphSize = MilaDimensions.dp15
        val borderWidth = MilaDimensions.dp0_9
        val elevation = MilaDimensions.dp4
    }
    object Omnibox {
        val searchHeight = MilaDimensions.dp56
        val addressHeight = MilaDimensions.dp44
        val searchCorner = MilaDimensions.dp28
        val addressCorner = MilaDimensions.dp18
    }
}

internal object MilaDimensions {
    val dp0 = 0.dp
    val dp0_6 = 0.6.dp
    val dp0_7 = 0.7.dp
    val dp0_8 = 0.8.dp
    val dp0_9 = 0.9.dp
    val dp1 = 1.dp
    val dp1_1 = 1.1.dp
    val dp1_4 = 1.4.dp
    val dp1_5 = 1.5.dp
    val dp2 = 2.dp
    val dp3 = 3.dp
    val dp4 = 4.dp
    val dp5 = 5.dp
    val dp6 = 6.dp
    val dp7 = 7.dp
    val dp8 = 8.dp
    val dp9 = 9.dp
    val dp10 = 10.dp
    val dp11 = 11.dp
    val dp12 = 12.dp
    val dp13 = 13.dp
    val dp14 = 14.dp
    val dp15 = 15.dp
    val dp16 = 16.dp
    val dp17 = 17.dp
    val dp18 = 18.dp
    val dp19 = 19.dp
    val dp20 = 20.dp
    val dp21 = 21.dp
    val dp22 = 22.dp
    val dp23 = 23.dp
    val dp24 = 24.dp
    val dp25 = 25.dp
    val dp26 = 26.dp
    val dp27 = 27.dp
    val dp28 = 28.dp
    val dp29 = 29.dp
    val dp30 = 30.dp
    val dp31 = 31.dp
    val dp32 = 32.dp
    val dp34 = 34.dp
    val dp35 = 35.dp
    val dp36 = 36.dp
    val dp38 = 38.dp
    val dp40 = 40.dp
    val dp42 = 42.dp
    val dp43 = 43.dp
    val dp44 = 44.dp
    val dp46 = 46.dp
    val dp48 = 48.dp
    val dp50 = 50.dp
    val dp52 = 52.dp
    val dp54 = 54.dp
    val dp56 = 56.dp
    val dp60 = 60.dp
    val dp64 = 64.dp
    val dp82 = 82.dp
    val dp92 = 92.dp
    val dp112 = 112.dp
    val dp120 = 120.dp
    val dp128 = 128.dp
    val dp144 = 144.dp
    val dp160 = 160.dp
    val dp190 = 190.dp
    val dp220 = 220.dp
    val dp260 = 260.dp
    val dp320 = 320.dp
    val dp356 = 356.dp
    val dp360 = 360.dp
    val dp420 = 420.dp
    val dp430 = 430.dp
    val dp520 = 520.dp
    val dp600 = 600.dp
    val dp720 = 720.dp
    val dp104 = 104.dp
}

/** Named typography scale shared by all app screens and controls. */
internal object MilaTypeScale {
    val fractional045 = 0.45.sp
    val fractional075 = 0.75.sp
    val fractional09 = 0.9.sp
    val micro = 7.sp
    val microPlus = 8.sp
    val microStrong = 8.5.sp
    val tiny = 9.sp
    val tinyStrong = 9.5.sp
    val caption = 10.sp
    val captionStrong = 10.5.sp
    val label = 11.sp
    val labelStrong = 11.5.sp
    val bodySmall = 12.sp
    val body = 13.sp
    val bodyLarge = 14.sp
    val titleSmall = 15.sp
    val title = 16.sp
    val titleLarge = 17.sp
    val headline = 18.sp
    val displaySmall = 21.sp
    val display = 22.sp
}

internal object MilaShapeTokens {
    fun corner(radius: Dp, scale: Float) = RoundedCornerShape(radius * scale)
    fun material(scale: Float) = Shapes(
        extraSmall = RoundedCornerShape(MilaDimensions.dp12 * scale),
        small = RoundedCornerShape(MilaDimensions.dp16 * scale),
        medium = RoundedCornerShape(MilaDimensions.dp20 * scale),
        large = RoundedCornerShape(MilaDimensions.dp24 * scale),
        extraLarge = RoundedCornerShape(MilaDimensions.dp28 * scale)
    )
}

internal object MilaThemeFactory {
    fun contentOn(accent: Color) =
        if (accent.luminance() >= 0.56f) MilaDesignColors.lightOnSurface else MilaDesignColors.lightSurface

    fun withAccent(scheme: ColorScheme, accent: Color): ColorScheme = scheme.copy(
        primary = accent,
        onPrimary = contentOn(accent),
        secondary = accent,
        onSecondary = contentOn(accent),
        tertiary = accent,
        onTertiary = contentOn(accent),
        surfaceTint = accent
    )

    /**
     * Overlay palette for sheets, dialogs, menus and feedback. It keeps the
     * current light/dark/AMOLED surface roles while carrying the active
     * profile's accent through elevated surfaces and outlines.
     */
    fun profileOverlay(scheme: ColorScheme, accent: Color): ColorScheme =
        withAccent(scheme, accent).copy(
            surface = milaBlendColor(scheme.surface, accent, 0.045f),
            surfaceVariant = milaBlendColor(scheme.surfaceVariant, accent, 0.085f),
            outlineVariant = milaBlendColor(scheme.outlineVariant, accent, 0.20f),
            primaryContainer = milaBlendColor(scheme.primaryContainer, accent, 0.18f),
            secondaryContainer = milaBlendColor(scheme.secondaryContainer, accent, 0.12f),
            surfaceTint = accent
        )

    fun colorScheme(accent: Color, dark: Boolean, dynamicPalette: Boolean, amoled: Boolean): ColorScheme {
        val backgroundBase = when {
            !dark -> MilaDesignColors.lightBackground
            amoled -> MilaDesignColors.amoledBackground
            else -> MilaDesignColors.darkBackground
        }
        val surfaceBase = when {
            !dark -> MilaDesignColors.lightSurface
            amoled -> MilaDesignColors.amoledSurface
            else -> MilaDesignColors.darkSurface
        }
        val variantBase = when {
            !dark -> MilaDesignColors.lightSurfaceVariant
            amoled -> MilaDesignColors.amoledSurfaceVariant
            else -> MilaDesignColors.darkSurfaceVariant
        }
        val background = when {
            dynamicPalette && dark && !amoled -> milaBlendColor(backgroundBase, accent, 0.10f)
            dynamicPalette && !dark -> milaBlendColor(backgroundBase, accent, 0.035f)
            else -> backgroundBase
        }
        val surface = if (dynamicPalette) milaBlendColor(
            surfaceBase, accent, if (amoled) 0.035f else if (dark) 0.065f else 0.025f
        ) else surfaceBase
        val variant = if (dynamicPalette) milaBlendColor(
            variantBase, accent, if (amoled) 0.045f else if (dark) 0.12f else 0.045f
        ) else variantBase
        val onSurface = if (dark) MilaDesignColors.darkOnSurface else MilaDesignColors.lightOnSurface
        val onVariant = if (dark) MilaDesignColors.darkOnSurfaceVariant else MilaDesignColors.lightOnSurfaceVariant
        val outline = if (dark) MilaDesignColors.darkOutline else MilaDesignColors.lightOutline
        val outlineVariant = if (dark) MilaDesignColors.darkOutlineVariant else MilaDesignColors.lightOutlineVariant
        val onAccent = contentOn(accent)
        val inverseSurface = if (dark) MilaDesignColors.lightSurface else MilaDesignColors.darkSurface
        val error = if (dark) MilaDesignColors.errorDark else MilaDesignColors.errorLight
        return if (dark) darkColorScheme(
            primary = accent, onPrimary = onAccent,
            secondary = accent, onSecondary = onAccent,
            tertiary = accent, onTertiary = onAccent,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = variant, onSurfaceVariant = onVariant,
            outline = outline, outlineVariant = outlineVariant,
            error = error, onError = MilaDesignColors.onErrorDark,
            inverseSurface = inverseSurface, inverseOnSurface = MilaDesignColors.lightOnSurface,
            inversePrimary = accent, surfaceTint = accent
        ) else lightColorScheme(
            primary = accent, onPrimary = onAccent,
            secondary = accent, onSecondary = onAccent,
            tertiary = accent, onTertiary = onAccent,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = variant, onSurfaceVariant = onVariant,
            outline = outline, outlineVariant = outlineVariant,
            error = error, onError = MilaDesignColors.lightSurface,
            inverseSurface = inverseSurface, inverseOnSurface = MilaDesignColors.lightOnSurface,
            inversePrimary = accent, surfaceTint = accent
        )
    }
}

internal fun milaBlendColor(base: Color, accent: Color, amount: Float): Color {
    val blend = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red * (1f - blend) + accent.red * blend,
        green = base.green * (1f - blend) + accent.green * blend,
        blue = base.blue * (1f - blend) + accent.blue * blend,
        alpha = base.alpha
    )
}

/** WebView backing pixels use the exact same theme factory as Compose surfaces. */
internal fun resolveMilaSurfaceColor(
    themeMode: String,
    systemIsDark: Boolean,
    dynamicPalette: Boolean = false,
    accent: Color = MilaDesignColors.defaultAccent
): Int {
    val dark = when (themeMode) {
        "Light" -> false
        "Dark", "AMOLED" -> true
        else -> systemIsDark
    }
    return MilaThemeFactory.colorScheme(
        accent = accent,
        dark = dark,
        dynamicPalette = dynamicPalette,
        amoled = themeMode == "AMOLED"
    ).background.toArgb()
}

internal val LocalMilaIconScale = compositionLocalOf { 0.88f }
internal val LocalMilaCornerScale = compositionLocalOf { 1f }
internal val LocalMilaProfileAccent = compositionLocalOf { MilaDesignColors.defaultAccent }

internal fun Modifier.milaButtonAction(
    label: String,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: () -> Unit
): Modifier = semantics(mergeDescendants = true) {
    contentDescription = label
    role = Role.Button
    if (!enabled) disabled()
    if (selected != null) this.selected = selected
}.clickable(
    enabled = enabled,
    role = Role.Button,
    onClickLabel = label,
    onClick = onClick
)

@Composable
internal fun milaIconSize(base: Dp): Dp = base * LocalMilaIconScale.current

@Composable
internal fun milaCorner(base: Dp): RoundedCornerShape =
    MilaShapeTokens.corner(base, LocalMilaCornerScale.current)

/** All profile, group and action icons share this single bordered orb renderer. */
internal enum class MilaOrbStyle {
    ORB,
    HALO
}

/** One icon engine; profiles select a visual treatment, not a different implementation. */
@Composable
internal fun MilaIconOrb(
    icon: ImageVector = Icons.Default.Person,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    size: Dp = MilaOrbMetrics.standard,
    iconSize: Dp = MilaDimensions.dp15,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    iconTint: Color? = null,
    style: MilaOrbStyle = MilaOrbStyle.ORB
) {
    val isOrb = style == MilaOrbStyle.ORB
    val fill = if (isOrb) {
        Brush.radialGradient(
            listOf(
                tint.copy(alpha = 0.14f),
                tint.copy(alpha = 0.06f),
                MaterialTheme.colorScheme.surface.copy(alpha = 0.02f)
            )
        )
    } else {
        Brush.radialGradient(
            listOf(
                tint.copy(alpha = 0.12f),
                tint.copy(alpha = 0.055f),
                tint.copy(alpha = 0.02f)
            )
        )
    }
    val border = if (isOrb) {
        BorderStroke(
            MilaOrbMetrics.borderWidth,
            Brush.sweepGradient(
                listOf(
                    tint.copy(alpha = 0.30f),
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tint.copy(alpha = 0.12f),
                    tint.copy(alpha = 0.30f)
                )
            )
        )
    } else {
        BorderStroke(MilaDimensions.dp0_7, tint.copy(alpha = 0.20f))
    }
    Box(
        modifier = modifier.size(size).clip(CircleShape)
            .background(fill)
            .border(border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isOrb) {
            Box(
                Modifier.align(Alignment.TopStart).padding(size * 0.16f).size(size * 0.19f)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.30f), CircleShape)
            )
        }
        MaterialIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint ?: tint,
            modifier = Modifier.size(milaIconSize(iconSize))
        )
    }
}

/** Profile identity retains its saved ORB/HALO preference through the shared icon engine. */
@Composable
internal fun ProfileIconMark(
    icon: ImageVector,
    tint: Color,
    orbEnabled: Boolean = true,
    size: Dp = MilaOrbMetrics.standard,
    iconSize: Dp = MilaDimensions.dp15,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    MilaIconOrb(
        icon = icon,
        tint = tint,
        size = size,
        iconSize = iconSize,
        contentDescription = contentDescription,
        modifier = modifier,
        style = if (orbEnabled) MilaOrbStyle.ORB else MilaOrbStyle.HALO
    )
}

@Composable
internal fun MilaOrbActionButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = MilaOrbMetrics.toolbar,
    iconSize: Dp = MilaDimensions.dp15,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape)
            .milaButtonAction(label, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MilaIconOrb(
            icon = icon,
            tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
            size = size,
            iconSize = iconSize
        )
    }
}
