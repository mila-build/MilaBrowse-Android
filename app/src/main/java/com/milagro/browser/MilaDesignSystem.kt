@file:Suppress("ModifierParameter")
package com.milagro.browser

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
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

/** The single source of truth for Mila colors, metrics, layout, typography and motion. */
internal object MilaTokens {
    /** Semantic color roles shared by screens and controls. */
    object Colors {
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

    object Orb {
    val micro = MilaTokens.Space.dp14
    val tiny = MilaTokens.Space.dp16
    val small = MilaTokens.Space.dp18
    val medium = MilaTokens.Space.dp24
    val compact = MilaTokens.Space.dp22
    val standard = MilaTokens.Space.dp27
    val toolbar = MilaTokens.Space.dp30
    val panel = MilaTokens.Space.dp34
    val large = MilaTokens.Space.dp36
    val tinyGlyph = MilaTokens.Space.dp8
    val microGlyph = MilaTokens.Space.dp9
    val smallGlyph = MilaTokens.Space.dp13
    val compactGlyph = MilaTokens.Space.dp11
    val standardGlyph = MilaTokens.Space.dp15
    val largeGlyph = MilaTokens.Space.dp18
    val borderWidth = MilaTokens.Space.dp1_1
}

    object Control {
    val actionHeight = MilaTokens.Space.dp42
    val compactActionHeight = MilaTokens.Space.dp28
    val actionCornerRadius = MilaTokens.Space.dp12
    val compactActionCornerRadius = MilaTokens.Space.dp8
    val actionIconSize = MilaTokens.Space.dp16
    val compactActionIconSize = MilaTokens.Space.dp11
    val actionHorizontalPadding = MilaTokens.Space.dp4
    val compactActionHorizontalPadding = MilaTokens.Space.dp1
    val actionIconGap = MilaTokens.Space.dp4
    val compactActionIconGap = MilaTokens.Space.dp2
}


/** Named spacing values preserve one repeatable compact rhythm. */
/** Distinct screen families share one layout vocabulary without being forced into one layout. */
    object Layout {
    object Profile {
        val sheetInset = MilaTokens.Space.dp14
        val sheetMaxHeight = MilaTokens.Space.dp420
        val sheetBottomInset = MilaTokens.Space.dp16
        val fullScreenInset = MilaTokens.Space.dp18
        val fullScreenTopInset = MilaTokens.Space.dp6
        val toolbarHeight = MilaTokens.Space.dp44
        val headerActionSize = MilaTokens.Space.dp40
        val headerActionGap = MilaTokens.Space.dp4
        val managerActionSize = MilaTokens.Space.dp28
        val managerActionGlyphSize = MilaTokens.Space.dp12
        val managerActionGap = MilaTokens.Space.dp2
        val selectorRowHeight = MilaTokens.Space.dp42
        val selectorGap = MilaTokens.Space.dp4
        val editorInset = MilaTokens.Space.dp20
        val editorMaxHeight = MilaTokens.Space.dp600
        val editorBottomInset = MilaTokens.Space.dp12
        val editorSectionGap = MilaTokens.Space.dp10
        val editorRowGap = MilaTokens.Space.dp7
        val editorFieldHeight = MilaTokens.Space.dp44
        val pickerPillHeight = MilaTokens.Space.dp42
        val pickerPillCornerRadius = MilaTokens.Space.dp13
        val pickerPillHorizontalPadding = MilaTokens.Space.dp4
        val pickerPillContentGap = MilaTokens.Space.dp5
        val pickerPillIconSlot = MilaTokens.Space.dp18
        val orbPreferenceHeight = MilaTokens.Space.dp34
        val orbPreferenceGap = MilaTokens.Space.dp5
        val orbPreferenceHorizontalPadding = MilaTokens.Space.dp8
        val orbPreferenceOrbSize = MilaTokens.Space.dp19
        val orbPreferenceGlyphSize = MilaTokens.Space.dp11
        val chipHeight = MilaTokens.Space.dp28
        val chipHeightCompact = MilaTokens.Space.dp28
        val chipHeightComfortable = MilaTokens.Space.dp32
        val chipHeightSpacious = MilaTokens.Space.dp36
        val chipMaxWidth = MilaTokens.Space.dp120
        val chipHorizontalPadding = MilaTokens.Space.dp5
        val chipOrbSize = MilaTokens.Space.dp17
        val chipOrbSizeComfortable = MilaTokens.Space.dp19
        val chipOrbSizeSpacious = MilaTokens.Space.dp21
        val chipGlyphSize = MilaTokens.Space.dp10
        val chipGap = MilaTokens.Space.dp3
        val chipLabelMaxWidth = MilaTokens.Space.dp92
    }
    object Settings {
        val screenInset = MilaTokens.Space.dp18
        val sectionGap = MilaTokens.Space.dp12
        val controlMinHeight = MilaTokens.Space.dp48
        val controlComfortableMinHeight = MilaTokens.Space.dp52
        val controlSpaciousMinHeight = MilaTokens.Space.dp60
        val controlCornerRadius = MilaTokens.Space.dp15
        val controlStartInset = MilaTokens.Space.dp9
        val controlEndInset = MilaTokens.Space.dp6
        val controlVerticalInset = MilaTokens.Space.dp3
        val controlGap = MilaTokens.Space.dp4
        val controlIconGap = MilaTokens.Space.dp8
        val controlIconSize = MilaTokens.Space.dp28
        val controlIconGlyphSize = MilaTokens.Space.dp16
        val controlTextGap = MilaTokens.Space.dp1
        val helpActionSize = MilaTokens.Space.dp34
        val choiceMinHeight = MilaTokens.Space.dp50
        val choiceComfortableMinHeight = MilaTokens.Space.dp54
        val choiceSpaciousMinHeight = MilaTokens.Space.dp60
        val choiceCornerRadius = MilaTokens.Space.dp14
        val choiceStartInset = MilaTokens.Space.dp10
        val choiceEndInset = MilaTokens.Space.dp5
        val choiceVerticalInset = MilaTokens.Space.dp4
        val choiceGap = MilaTokens.Space.dp5
        val choiceActionMinHeight = MilaTokens.Space.dp42
        val choiceActionComfortableMinHeight = MilaTokens.Space.dp46
        val choiceActionSpaciousMinHeight = MilaTokens.Space.dp52
        val choiceActionCornerRadius = MilaTokens.Space.dp10
        val choiceActionHorizontalPadding = MilaTokens.Space.dp5
        val choiceContentGap = MilaTokens.Space.dp8
        val categoryCornerRadius = MilaTokens.Space.dp18
        val categoryMinHeight = MilaTokens.Space.dp68
        val categoryHeaderHorizontalPadding = MilaTokens.Space.dp14
        val categoryHeaderVerticalPadding = MilaTokens.Space.dp11
        val categoryHeaderGap = MilaTokens.Space.dp12
        val categoryIconSize = MilaTokens.Space.dp34
        val categoryIconGlyphSize = MilaTokens.Space.dp17
        val categoryContentHorizontalInset = MilaTokens.Space.dp12
        val categoryContentTopInset = MilaTokens.Space.dp10
        val categoryContentBottomInset = MilaTokens.Space.dp14
        val categoryContentGap = MilaTokens.Space.dp9
        val sectionTitleTopCompact = MilaTokens.Space.dp11
        val sectionTitleTop = MilaTokens.Space.dp15
        val sectionTitleBottomCompact = MilaTokens.Space.dp4
        val sectionTitleBottom = MilaTokens.Space.dp6
        val sectionTitleStart = MilaTokens.Space.dp2
    }
    object Dialog {
        val maxWidth = MilaTokens.Space.dp360
        val maxContentHeight = MilaTokens.Space.dp420
        val horizontalPadding = MilaTokens.Space.dp20
        val verticalPadding = MilaTokens.Space.dp16
        val contentGap = MilaTokens.Space.dp10
        val headerGap = MilaTokens.Space.dp10
        val footerGap = MilaTokens.Space.dp12
        val cornerRadius = MilaTokens.Space.dp24
        val buttonGap = MilaTokens.Space.dp8
        val dismissActionSize = MilaTokens.Space.dp40
        val headerIconSize = MilaTokens.Space.dp40
        val headerIconGlyphSize = MilaTokens.Space.dp19
        val optionHeight = MilaTokens.Space.dp50
        val optionCornerRadius = MilaTokens.Space.dp16
        val optionHorizontalPadding = MilaTokens.Space.dp12
        val optionVerticalPadding = MilaTokens.Space.dp7
        val optionContentGap = MilaTokens.Space.dp10
        val optionIconSize = MilaTokens.Space.dp30
        val optionIconGlyphSize = MilaTokens.Space.dp15
        val borderWidth = MilaTokens.Space.dp0_8
        val elevation = MilaTokens.Space.dp2
    }
    object Omnibox {
        val searchHeight = MilaTokens.Space.dp56
        val addressHeight = MilaTokens.Space.dp44
        val searchCorner = MilaTokens.Space.dp28
        val addressCorner = MilaTokens.Space.dp18
    }
}

    object Space {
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
    val dp68 = 68.dp
    val dp80 = 80.dp
    val dp82 = 82.dp
    val dp92 = 92.dp
    val dp112 = 112.dp
    val dp120 = 120.dp
    val dp128 = 128.dp
    val dp136 = 136.dp
    val dp144 = 144.dp
    val dp160 = 160.dp
    val dp190 = 190.dp
    val dp220 = 220.dp
    val dp240 = 240.dp
    val dp260 = 260.dp
    val dp280 = 280.dp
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
    object Type {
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
    val homeDisplay = 28.sp
}

    object Shape {
    fun corner(radius: Dp, scale: Float) = RoundedCornerShape(radius * scale)
    fun material(scale: Float) = Shapes(
        extraSmall = RoundedCornerShape(MilaTokens.Space.dp12 * scale),
        small = RoundedCornerShape(MilaTokens.Space.dp16 * scale),
        medium = RoundedCornerShape(MilaTokens.Space.dp20 * scale),
        large = RoundedCornerShape(MilaTokens.Space.dp24 * scale),
        extraLarge = RoundedCornerShape(MilaTokens.Space.dp28 * scale)
    )
    }

    /** All interactive and screen transitions use this shared timing scale. */
    object Motion {
        // One duration and one spring profile drive browser, tab, toolbar and sheets.
        // Reduced-motion mode remains effectively instant.
        const val reduceMotionByDefault = false
        const val none = 1
        // A quick, confident shared transition for route, sheet, toolbar and tab UI.
        // 200 ms reads as responsive; slower values make every tap feel delayed.
        const val transition = 200
        const val springStiffness = 650f
    }
}

internal object MilaThemeFactory {
    fun contentOn(accent: Color) =
        if (accent.luminance() >= 0.56f) MilaTokens.Colors.lightOnSurface else MilaTokens.Colors.lightSurface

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
     * Overlay palette for sheets, dialogs, menus and feedback. Normal mode keeps
     * the base surface roles unchanged. Soft UI mode adds a light accent tint
     * while keeping surfaces and borders clearly separated in both themes.
     */
    fun profileOverlay(scheme: ColorScheme, accent: Color, softUi: Boolean = false): ColorScheme {
        val accented = withAccent(scheme, accent)
        if (!softUi) return accented
        return accented.copy(
            surface = milaBlendColor(accented.surface, accent, 0.04f),
            surfaceVariant = milaBlendColor(accented.surfaceVariant, accent, 0.06f),
            outlineVariant = milaBlendColor(accented.outlineVariant, accent, 0.08f),
            primaryContainer = milaBlendColor(accented.primaryContainer, accent, 0.16f),
            secondaryContainer = milaBlendColor(accented.secondaryContainer, accent, 0.10f),
            surfaceTint = accent
        )
    }

    /**
     * Soft UI uses gentle surface separation and clearer borders. Each role stays
     * distinct in light, dark and AMOLED themes so cards, menus and buttons remain
     * visible. Normal mode never calls this function.
     */
    fun softUi(scheme: ColorScheme, dark: Boolean, amoled: Boolean): ColorScheme {
        val background = if (amoled) scheme.background else milaBlendColor(
            scheme.background, scheme.surfaceVariant, if (dark) 0.35f else 0.45f
        )
        val surface = if (amoled) scheme.surface else milaBlendColor(
            scheme.surface, scheme.surfaceVariant, if (dark) 0.10f else 0.06f
        )
        val variant = milaBlendColor(
            scheme.surfaceVariant, scheme.surface, if (dark) 0.18f else 0.26f
        )
        val outline = milaBlendColor(
            scheme.outline, scheme.onSurfaceVariant, if (dark) 0.22f else 0.26f
        )
        val outlineVariant = milaBlendColor(
            scheme.outlineVariant, scheme.outline, if (dark) 0.55f else 0.60f
        )
        return scheme.copy(
            background = background,
            surface = surface,
            surfaceVariant = variant,
            outline = outline,
            outlineVariant = outlineVariant
        )
    }

    fun colorScheme(accent: Color, dark: Boolean, dynamicPalette: Boolean, amoled: Boolean): ColorScheme {
        val backgroundBase = when {
            !dark -> MilaTokens.Colors.lightBackground
            amoled -> MilaTokens.Colors.amoledBackground
            else -> MilaTokens.Colors.darkBackground
        }
        val surfaceBase = when {
            !dark -> MilaTokens.Colors.lightSurface
            amoled -> MilaTokens.Colors.amoledSurface
            else -> MilaTokens.Colors.darkSurface
        }
        val variantBase = when {
            !dark -> MilaTokens.Colors.lightSurfaceVariant
            amoled -> MilaTokens.Colors.amoledSurfaceVariant
            else -> MilaTokens.Colors.darkSurfaceVariant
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
        val onSurface = if (dark) MilaTokens.Colors.darkOnSurface else MilaTokens.Colors.lightOnSurface
        val onVariant = if (dark) MilaTokens.Colors.darkOnSurfaceVariant else MilaTokens.Colors.lightOnSurfaceVariant
        val outline = if (dark) MilaTokens.Colors.darkOutline else MilaTokens.Colors.lightOutline
        val outlineVariant = if (dark) MilaTokens.Colors.darkOutlineVariant else MilaTokens.Colors.lightOutlineVariant
        val onAccent = contentOn(accent)
        val inverseSurface = if (dark) MilaTokens.Colors.lightSurface else MilaTokens.Colors.darkSurface
        val error = if (dark) MilaTokens.Colors.errorDark else MilaTokens.Colors.errorLight
        val containerLowest = when {
            !dark -> MilaTokens.Colors.lightSurface
            amoled -> MilaTokens.Colors.amoledBackground
            else -> background
        }
        val containerLow = milaBlendColor(background, surface, 0.5f)
        val container = surface
        val containerHigh = milaBlendColor(surface, variant, 0.55f)
        val containerHighest = variant
        return if (dark) darkColorScheme(
            primary = accent, onPrimary = onAccent,
            secondary = accent, onSecondary = onAccent,
            tertiary = accent, onTertiary = onAccent,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = variant, onSurfaceVariant = onVariant,
            surfaceContainerLowest = containerLowest,
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            outline = outline, outlineVariant = outlineVariant,
            error = error, onError = MilaTokens.Colors.onErrorDark,
            inverseSurface = inverseSurface, inverseOnSurface = MilaTokens.Colors.lightOnSurface,
            inversePrimary = accent, surfaceTint = accent
        ) else lightColorScheme(
            primary = accent, onPrimary = onAccent,
            secondary = accent, onSecondary = onAccent,
            tertiary = accent, onTertiary = onAccent,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = variant, onSurfaceVariant = onVariant,
            surfaceContainerLowest = containerLowest,
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            outline = outline, outlineVariant = outlineVariant,
            error = error, onError = MilaTokens.Colors.lightSurface,
            inverseSurface = inverseSurface, inverseOnSurface = MilaTokens.Colors.lightOnSurface,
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
    accent: Color = MilaTokens.Colors.defaultAccent,
    softUi: Boolean = false
): Int {
    val dark = when (themeMode) {
        "Light" -> false
        "Dark", "AMOLED" -> true
        else -> systemIsDark
    }
    val scheme = MilaThemeFactory.colorScheme(
        accent = accent,
        dark = dark,
        dynamicPalette = dynamicPalette,
        amoled = themeMode == "AMOLED"
    )
    val resolved = if (softUi) {
        MilaThemeFactory.softUi(scheme, dark, themeMode == "AMOLED")
    } else scheme
    return resolved.background.toArgb()
}

internal val LocalMilaIconScale = compositionLocalOf { 0.88f }
internal val LocalMilaCornerScale = compositionLocalOf { 1f }
internal val LocalMilaProfileAccent = compositionLocalOf { MilaTokens.Colors.defaultAccent }
internal val LocalMilaUiDensity = compositionLocalOf { "Comfortable" }
internal val LocalMilaAnimationsEnabled = compositionLocalOf { false }
internal val LocalMilaSoftUi = compositionLocalOf { false }
/** One token for every orb-rendered icon: the active profile's "Orbs" preference. */
internal val LocalMilaIconOrbEnabled = compositionLocalOf { true }

internal fun Modifier.milaButtonAction(
    label: String,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animationsEnabled = LocalMilaAnimationsEnabled.current
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled && animationsEnabled) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 1100f),
        label = "Mila press feedback"
    )
    Modifier
        .semantics(mergeDescendants = true) {
            contentDescription = label
            role = Role.Button
            if (!enabled) disabled()
            if (selected != null) this.selected = selected
        }
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClickLabel = label,
            onClick = onClick
        )
}

@Composable
internal fun Modifier.milaPressModifier(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val animationsEnabled = LocalMilaAnimationsEnabled.current
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled && animationsEnabled) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 1100f),
        label = "Mila press scale"
    )
    return this.graphicsLayer {
        scaleX = pressScale
        scaleY = pressScale
    }
}

@Composable
internal fun milaIconSize(base: Dp): Dp = base * LocalMilaIconScale.current

@Composable
internal fun milaCorner(base: Dp): RoundedCornerShape =
    MilaTokens.Shape.corner(base, LocalMilaCornerScale.current)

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
    size: Dp = MilaTokens.Orb.standard,
    iconSize: Dp = MilaTokens.Space.dp15,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    iconTint: Color? = null,
    style: MilaOrbStyle? = null
) {
    val resolvedStyle = style ?: if (LocalMilaIconOrbEnabled.current) {
        MilaOrbStyle.ORB
    } else {
        MilaOrbStyle.HALO
    }
    val isOrb = resolvedStyle == MilaOrbStyle.ORB
    val fill = if (isOrb) {
        Brush.radialGradient(
            listOf(
                tint.copy(alpha = 0.22f),
                tint.copy(alpha = 0.12f),
                tint.copy(alpha = 0.04f)
            )
        )
    } else {
        Brush.radialGradient(
            listOf(
                tint.copy(alpha = 0.12f),
                tint.copy(alpha = 0.06f),
                tint.copy(alpha = 0.02f)
            )
        )
    }
    val border = if (isOrb) {
        BorderStroke(
            MilaTokens.Orb.borderWidth,
            Brush.sweepGradient(
                listOf(
                    tint.copy(alpha = 0.55f),
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    tint.copy(alpha = 0.30f),
                    tint.copy(alpha = 0.55f)
                )
            )
        )
    } else {
        BorderStroke(MilaTokens.Space.dp0_7, tint.copy(alpha = 0.28f))
    }
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (isOrb) MilaTokens.Space.dp1 else MilaTokens.Space.dp0,
                shape = CircleShape,
                clip = false,
                ambientColor = tint.copy(alpha = 0.30f),
                spotColor = tint.copy(alpha = 0.30f)
            )
            .clip(CircleShape)
            .background(fill)
            .border(border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isOrb) {
            Box(
                Modifier.align(Alignment.TopStart).padding(size * 0.18f).size(size * 0.24f)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.40f), CircleShape)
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
    size: Dp = MilaTokens.Orb.standard,
    iconSize: Dp = MilaTokens.Space.dp15,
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
    size: Dp = MilaTokens.Orb.toolbar,
    iconSize: Dp = MilaTokens.Space.dp15,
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
