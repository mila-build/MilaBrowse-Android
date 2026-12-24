package com.milagro.browser

import android.graphics.BitmapFactory
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import android.provider.Settings as AndroidSettings
import android.os.Build
import android.Manifest
import android.speech.RecognizerIntent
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.floor
import java.util.Locale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val MilaBackground = Color(0xFFF8FAF8)
private val MilaSurface = Color(0xFFFFFFFF)
private val MilaText = Color(0xFF202124)
private val MilaMuted = Color(0xFF687078)
private val MilaStroke = Color(0xFFE4E9E7)

private val LocalMilaCompactUi = compositionLocalOf { true }
private val LocalMilaActionLabels = compositionLocalOf { false }
private val LocalMilaIconScale = compositionLocalOf { 0.88f }
private val LocalMilaCornerScale = compositionLocalOf { 1f }
private val LocalHistoryProfileAccent = compositionLocalOf { Color(0xFF356FCA) }
private val LocalMilaProfileAccent = compositionLocalOf { Color(0xFF356FCA) }
private val LocalMilaProfileOrbEnabled = compositionLocalOf { true }

@Composable
private fun milaIconSize(base: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
    base * LocalMilaIconScale.current

/**
 * Soft profile-accent halo for the non-orb state, finished with its quiet circular edge.
 * The border stays flat: no specular reflection, refraction, or broken light arcs.
 */
@Composable
private fun MilaIconHalo(
    icon: ImageVector,
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 27.dp,
    iconSize: androidx.compose.ui.unit.Dp = 15.dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    iconTint: Color? = null
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        tint.copy(alpha = 0.24f),
                        tint.copy(alpha = 0.12f),
                        tint.copy(alpha = 0.045f)
                    )
                )
            )
            .border(
                androidx.compose.foundation.BorderStroke(0.7.dp, tint.copy(alpha = 0.30f)),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        MaterialIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint ?: tint,
            modifier = Modifier.size(milaIconSize(iconSize))
        )
    }
}

@Composable
private fun MilaIconOrb(
    icon: ImageVector,
    tint: Color = LocalMilaProfileAccent.current,
    size: androidx.compose.ui.unit.Dp = 27.dp,
    iconSize: androidx.compose.ui.unit.Dp = 15.dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    orbEnabled: Boolean = LocalMilaProfileOrbEnabled.current,
    iconTint: Color? = null
) {
    if (!orbEnabled) {
        MilaIconHalo(
            icon = icon,
            tint = tint,
            size = size,
            iconSize = iconSize,
            modifier = modifier,
            contentDescription = contentDescription,
            iconTint = iconTint
        )
    } else {
    Box(
        modifier = modifier.size(size).clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        tint.copy(alpha = 0.28f),
                        tint.copy(alpha = 0.13f),
                        tint.copy(alpha = 0.045f)
                    )
                )
            )
            .border(
                androidx.compose.foundation.BorderStroke(
                    0.8.dp,
                    Brush.sweepGradient(
                        listOf(
                            tint.copy(alpha = 0.48f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            tint.copy(alpha = 0.18f),
                            tint.copy(alpha = 0.48f)
                        )
                    )
                ),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.align(Alignment.TopStart).padding(size * 0.16f).size(size * 0.19f)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.54f), CircleShape)
        )
        MaterialIcon(imageVector = icon, contentDescription = contentDescription, tint = iconTint ?: tint,
            modifier = Modifier.size(milaIconSize(iconSize)))
    }
    }
}

@Composable
private fun ProfileIconMark(
    icon: ImageVector,
    tint: Color,
    orbEnabled: Boolean,
    size: androidx.compose.ui.unit.Dp = 27.dp,
    iconSize: androidx.compose.ui.unit.Dp = 15.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    if (orbEnabled) {
        MilaIconOrb(
            icon = icon,
            tint = tint,
            size = size,
            iconSize = iconSize,
            contentDescription = contentDescription,
            modifier = modifier,
            orbEnabled = true
        )
    } else {
        MilaIconHalo(
            icon = icon,
            tint = tint,
            size = size,
            iconSize = iconSize,
            modifier = modifier,
            contentDescription = contentDescription
        )
    }
}

/**
 * Route regular app action glyphs through the active profile's refractive orb.
 * Dedicated profile/group marks keep their own halo treatment in ProfileIconMark.
 */
@Composable
private fun Icon(
    imageVector: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    MilaIconOrb(
        icon = imageVector,
        tint = LocalMilaProfileAccent.current,
        size = 26.dp,
        iconSize = 14.dp,
        modifier = modifier,
        contentDescription = contentDescription,
        orbEnabled = LocalMilaProfileOrbEnabled.current,
        iconTint = tint
    )
}

@Composable
private fun ProfileEditorPickerPill(
    label: String,
    accessibilityLabel: String,
    accent: Color,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    leadingContent: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val actionLabel = if (expanded) "Collapse $accessibilityLabel" else "Expand $accessibilityLabel"
    Surface(
        modifier = modifier.height(34.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick)
            .semantics {
                contentDescription = actionLabel
                this.selected = expanded
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            },
        shape = CircleShape,
        color = accent.copy(alpha = if (expanded) 0.22f else 0.13f),
        border = androidx.compose.foundation.BorderStroke(
            if (expanded) 1.dp else 0.8.dp, accent.copy(alpha = if (expanded) 0.64f else 0.38f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                leadingContent()
            }
            Text(
                label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TabGroupBadge(
    groupName: String,
    groupIconKey: String?,
    accent: Color,
    orbEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.12f),
        shape = CircleShape,
        border = androidx.compose.foundation.BorderStroke(0.6.dp, accent.copy(alpha = 0.25f))
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ProfileIconMark(
                profileGlyph(groupIconKey?.takeIf { it in profileIconKeys } ?: "folder"),
                tint = accent,
                orbEnabled = orbEnabled,
                size = 14.dp,
                iconSize = 8.dp
            )
            Text(
                groupName,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 7.sp,
                lineHeight = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun milaCorner(base: androidx.compose.ui.unit.Dp): RoundedCornerShape =
    RoundedCornerShape(base * LocalMilaCornerScale.current)

@Composable
private fun MilaCompactDialog(
    onDismissRequest: () -> Unit,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    shape: androidx.compose.ui.graphics.Shape = milaCorner(20.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp),
            shape = shape,
            color = containerColor,
            contentColor = titleContentColor,
            tonalElevation = 5.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (title != null) {
                    CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                        Box(Modifier.fillMaxWidth()) { title() }
                    }
                }
                if (text != null) {
                    CompositionLocalProvider(LocalContentColor provides textContentColor) {
                        Box(
                            Modifier.fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            text()
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

private fun profileGlyph(key: String): ImageVector = when (key) {
    "work" -> Icons.Default.Work
    "school" -> Icons.Default.School
    "shopping" -> Icons.Default.ShoppingBag
    "travel" -> Icons.Default.Flight
    "media" -> Icons.Default.MusicNote
    "code" -> Icons.Default.Code
    "secure" -> Icons.Default.Security
    "games" -> Icons.Default.SportsEsports
    "reading" -> Icons.Default.MenuBook
    "fitness" -> Icons.Default.FitnessCenter
    "food" -> Icons.Default.Restaurant
    "pets" -> Icons.Default.Pets
    "photos" -> Icons.Default.PhotoCamera
    "business" -> Icons.Default.Business
    "science" -> Icons.Default.Science
    "world" -> Icons.Default.Public
    "favorite" -> Icons.Default.Favorite
    "car" -> Icons.Default.DirectionsCar
    "home" -> Icons.Default.Home
    "folder" -> Icons.Default.Folder
    "bookmark" -> Icons.Default.BookmarkBorder
    "tabs" -> Icons.Default.Tab
    "web" -> Icons.Default.Web
    "download" -> Icons.Default.Download
    else -> Icons.Default.Person
}

private fun Modifier.longPressReorderTarget(
    itemId: String,
    bounds: MutableMap<String, Rect>,
    onMove: (String, String) -> Unit
): Modifier = this
    .onGloballyPositioned { bounds[itemId] = it.boundsInRoot() }
    .pointerInput(itemId) {
        var pointerInRoot = Offset.Zero
        var lastTarget = itemId
        detectDragGesturesAfterLongPress(
            onDragStart = { start ->
                pointerInRoot = (bounds[itemId]?.topLeft ?: Offset.Zero) + start
                lastTarget = itemId
            },
            onDrag = { change, dragAmount ->
                change.consume()
                pointerInRoot += dragAmount
                val targetId = bounds.entries.firstOrNull { it.value.contains(pointerInRoot) }?.key
                if (targetId != null && targetId != lastTarget) {
                    onMove(itemId, targetId)
                    lastTarget = targetId
                }
            }
        )
    }

/**
 * Expose each gradient/palette swatch as one standard Compose button.
 * Pointer and accessibility activation invoke the same callback.
 */
private fun Modifier.accessibleSwatch(label: String, onSelect: () -> Unit): Modifier =
    clickable(
        onClickLabel = "Select $label",
        role = Role.Button,
        onClick = onSelect
    ).semantics {
        contentDescription = label
    }

private fun blendColor(base: Color, accent: Color, amount: Float): Color {
    val blend = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red * (1f - blend) + accent.red * blend,
        green = base.green * (1f - blend) + accent.green * blend,
        blue = base.blue * (1f - blend) + accent.blue * blend,
        alpha = base.alpha
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MilaBrowseApp(controller: BrowserController, activity: ComponentActivity) {
    val context = LocalContext.current
    val globalPaletteAccent = milaPalettes[controller.paletteIndex.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
    val baseAccent = Color(globalPaletteAccent)
    val accent = Color(accentColorForStrength(baseAccent.toArgb(), controller.accentStrength))
    val amoledTheme = controller.themeMode == "AMOLED"
    val dynamicLightBackground = if (controller.dynamicPalette) blendColor(MilaBackground, accent, 0.065f) else MilaBackground
    val dynamicLightSurface = if (controller.dynamicPalette) blendColor(MilaSurface, accent, 0.045f) else MilaSurface
    // AMOLED keeps the main canvas truly black. Dynamic palette remains active
    // on elevated surfaces and controls without tinting the OLED black backdrop.
    val darkBackgroundBase = if (amoledTheme) Color.Black else Color(0xFF111512)
    val darkSurfaceBase = if (amoledTheme) Color(0xFF050505) else Color(0xFF1B211E)
    val darkVariantBase = if (amoledTheme) Color(0xFF111111) else Color(0xFF252D29)
    val dynamicDarkBackground = if (amoledTheme) Color.Black
        else if (controller.dynamicPalette) blendColor(darkBackgroundBase, accent, 0.10f) else darkBackgroundBase
    val dynamicDarkSurface = if (controller.dynamicPalette) {
        blendColor(darkSurfaceBase, accent, if (amoledTheme) 0.055f else 0.12f)
    } else darkSurfaceBase
    val lightVariant = if (controller.dynamicPalette) blendColor(Color(0xFFF1F4F2), accent, 0.18f) else Color(0xFFF1F4F2)
    val darkVariant = if (controller.dynamicPalette) {
        blendColor(darkVariantBase, accent, if (amoledTheme) 0.075f else 0.22f)
    } else darkVariantBase
    val scheme = if (controller.darkMode) {
        darkColorScheme(
            primary = accent,
            secondary = accent,
            background = dynamicDarkBackground,
            surface = dynamicDarkSurface,
            surfaceVariant = darkVariant,
            onPrimary = Color.White,
            onSurface = Color(0xFFEAF0EC),
            onBackground = Color(0xFFEAF0EC)
        )
    } else {
        lightColorScheme(
            primary = accent,
            secondary = accent,
            background = dynamicLightBackground,
            surface = dynamicLightSurface,
            surfaceVariant = lightVariant,
            onPrimary = Color.White,
            onSurface = MilaText,
            onBackground = MilaText
        )
    }
    // Apply global strength only at render time, preserving each profile's saved color.
    val profileBaseAccent = controller.activeProfile?.accent?.let(::Color) ?: accent
    val profileAccent = if (controller.privateMode || controller.activeProfile == null) accent
        else Color(accentColorForStrength(profileBaseAccent.toArgb(), controller.accentStrength))
    val profileScheme = scheme.copy(
        primary = profileAccent,
        secondary = profileAccent,
        tertiary = profileAccent
    )
    val screenScheme = if (controller.screen == MilaScreen.SETTINGS) scheme else profileScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snackbarHostState = remember { SnackbarHostState() }
    val toastHostState = remember { SnackbarHostState() }
    val sheetScope = rememberCoroutineScope()
    var suppressToolsSheetReturn by remember { mutableStateOf(false) }
    val navigateFromToolsSheet: (MilaScreen) -> Unit = { destination ->
        sheetScope.launch {
            suppressToolsSheetReturn = true
            try {
                if (sheetState.isVisible) sheetState.hide()
            } finally {
                controller.sheet = MilaSheet.NONE
                suppressToolsSheetReturn = false
            }
            controller.navigateToScreen(destination)
        }
    }
    var previousSheet by remember { mutableStateOf(controller.sheet) }
    LaunchedEffect(controller.sheet) {
        val wasToolsSheet = previousSheet == MilaSheet.PROFILE_TOOLS ||
            previousSheet == MilaSheet.BROWSER_MENU
        previousSheet = controller.sheet
        // ModalBottomSheet keeps its state object after a swipe hides it. When
        // the shared Tools surface returns to Profiles, explicitly show that
        // same sheet again; otherwise the overlay stays invisibly dismissed.
        if (wasToolsSheet && controller.sheet == MilaSheet.PROFILES &&
            !sheetState.isVisible && !suppressToolsSheetReturn
        ) {
            sheetState.show()
        }
    }
    BackHandler(enabled = controller.shouldInterceptSystemBack) {
        if (!controller.handleBack()) activity.finish()
    }

    // A focused WebView can register its own default-priority predictive Back
    // callback. While the in-Activity context menu is visible, give that overlay
    // first refusal so the same edge gesture cannot dismiss the menu and navigate
    // the page underneath it.
    DisposableEffect(activity, controller.sheet, controller.pageContextMenu) {
        if (
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            controller.sheet == MilaSheet.PAGE_CONTEXT_MENU &&
            controller.pageContextMenu != null
        ) {
            val contextMenuBack = android.window.OnBackInvokedCallback {
                controller.dismissPageContextMenu()
            }
            activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                contextMenuBack
            )
            onDispose {
                activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(contextMenuBack)
            }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(controller.sheet, controller.pageContextMenu) {
        if (controller.sheet == MilaSheet.PAGE_CONTEXT_MENU && controller.pageContextMenu == null) {
            controller.dismissPageContextMenu()
        }
    }

    LaunchedEffect(controller.toastText) {
        val message = controller.toastText
        if (message.isNotBlank()) {
            toastHostState.currentSnackbarData?.dismiss()
            toastHostState.showSnackbar(
                message = compactToastMessage(message),
                withDismissAction = true,
                duration = SnackbarDuration.Short
            )
            controller.consumeToast()
        }
    }

    LaunchedEffect(controller.undoVersion) {
        if (controller.pendingUndoCount > 0 && controller.undoMessage.isNotBlank()) {
            val result = snackbarHostState.showSnackbar(
                message = controller.undoMessage,
                actionLabel = "Undo",
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                controller.undoLastAction()
            } else {
                controller.commitPendingUndoActions()
            }
        }
    }

    LaunchedEffect(controller.darkMode, controller.themeMode) {
        // Re-run when Dark changes to AMOLED even though both resolve to dark;
        // their WebView backing surfaces are intentionally different.
        controller.setWebSurfaceColor(
            resolveMilaSurfaceColor(controller.themeMode, systemIsDark = controller.darkMode)
        )
        androidx.core.view.WindowInsetsControllerCompat(
            activity.window,
            activity.window.decorView
        ).apply {
            isAppearanceLightStatusBars = !controller.darkMode
            isAppearanceLightNavigationBars = !controller.darkMode
        }
    }

    MaterialTheme(colorScheme = screenScheme) {
        CompositionLocalProvider(
            LocalMilaCompactUi provides (controller.interfaceDensity == "Compact"),
            LocalMilaActionLabels provides (controller.actionLabelMode == "Small labels"),
            LocalMilaIconScale provides milaIconScaleForMode(controller.iconSizeMode),
            LocalMilaCornerScale provides milaCornerScaleForStyle(controller.cornerStyle),
            LocalMilaProfileAccent provides profileAccent,
            LocalMilaProfileOrbEnabled provides (controller.activeProfile?.iconOrbEnabled ?: true),
            LocalHistoryProfileAccent provides profileAccent
        ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background
        ) {
            val density = LocalDensity.current
            val statusBarInsetTop = WindowInsets.statusBars.getTop(density)
            // Some API 31 WebView/emulator combinations report a zero Compose
            // status-bar inset even while the system status bar is visible.
            // Fall back to Android's real status_bar_height resource only in
            // that case; valid inset values remain authoritative and are never
            // applied twice.
            val fallbackStatusBarPadding = if (statusBarInsetTop == 0) {
                val statusBarResource = context.resources.getIdentifier(
                    "status_bar_height", "dimen", "android"
                )
                if (statusBarResource != 0) {
                    with(density) { context.resources.getDimensionPixelSize(statusBarResource).toDp() }
                } else {
                    24.dp
                }
            } else {
                0.dp
            }
            val browserRootModifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = fallbackStatusBarPadding)
                .navigationBarsPadding()
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = browserRootModifier) {
                BrowserScreen(controller)
                val enterScreen = if (controller.reducedMotionEnabled) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 36 }
                }
                val exitScreen = if (controller.reducedMotionEnabled) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 48 }
                }
                AnimatedVisibility(
                    visible = controller.screen != MilaScreen.BROWSER,
                    enter = enterScreen,
                    exit = exitScreen
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = scheme.background
                    ) {
                        when (controller.screen) {
                            MilaScreen.BROWSER -> Unit
                            MilaScreen.TABS -> TabsManagerScreen(controller)
                            MilaScreen.SETTINGS -> SettingsScreen(controller)
                            MilaScreen.SCRIPTS -> ScriptsScreen(controller)
                            MilaScreen.BOOKMARKS -> BookmarksScreen(controller)
                            MilaScreen.HISTORY -> HistoryScreen(controller)
                            MilaScreen.DOWNLOADS -> DownloadsScreen(controller)
                            MilaScreen.SITE_PERMISSIONS -> SitePermissionsScreen(controller)
                            MilaScreen.READER -> ReaderModeScreen(controller)
                            MilaScreen.READING_LIST -> ReadingListScreen(controller)
                        }
                    }
                }
            }


            if (controller.sheet == MilaSheet.PAGE_CONTEXT_MENU && controller.pageContextMenu != null) {
                val contextTarget = controller.pageContextMenu!!
                val density = LocalDensity.current
                var overlayOrigin by remember(contextTarget.contextId) { mutableStateOf(Offset.Zero) }
                var measuredPopupHeight by remember(contextTarget.contextId) { mutableIntStateOf(0) }
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .zIndex(10f)
                        .onGloballyPositioned { overlayOrigin = it.positionInWindow() }
                ) {
                    val safeInset = 8.dp
                    val anchorGap = 12.dp
                    val popupWidth = minOf(320.dp, (maxWidth - safeInset * 2).coerceAtLeast(220.dp))
                    val maxPopupHeight = (maxHeight - safeInset * 2).coerceAtLeast(160.dp)
                    val popupWidthPx = with(density) { popupWidth.roundToPx() }
                    val safeInsetPx = with(density) { safeInset.roundToPx() }
                    val anchorGapPx = with(density) { anchorGap.roundToPx() }
                    val overlayWidthPx = constraints.maxWidth
                    val overlayHeightPx = constraints.maxHeight
                    val anchorX = (contextTarget.anchorX - overlayOrigin.x.toInt())
                        .coerceIn(safeInsetPx, (overlayWidthPx - safeInsetPx).coerceAtLeast(safeInsetPx))
                    val anchorY = (contextTarget.anchorY - overlayOrigin.y.toInt())
                        .coerceIn(safeInsetPx, (overlayHeightPx - safeInsetPx).coerceAtLeast(safeInsetPx))
                    val popupHeightPx = measuredPopupHeight.takeIf { it > 0 }
                        ?: with(density) { maxPopupHeight.roundToPx() }
                    val availableBelow = overlayHeightPx - anchorY - anchorGapPx - safeInsetPx
                    val availableAbove = anchorY - anchorGapPx - safeInsetPx
                    val openAbove = availableBelow < popupHeightPx && availableAbove > availableBelow
                    val popupY = if (openAbove) {
                        (anchorY - anchorGapPx - popupHeightPx).coerceAtLeast(safeInsetPx)
                    } else {
                        (anchorY + anchorGapPx).coerceAtMost(
                            (overlayHeightPx - popupHeightPx - safeInsetPx).coerceAtLeast(safeInsetPx)
                        )
                    }
                    val popupX = (anchorX - popupWidthPx / 2)
                        .coerceIn(safeInsetPx, (overlayWidthPx - popupWidthPx - safeInsetPx).coerceAtLeast(safeInsetPx))

                    // Keep the menu in the Activity window. A focusable Compose Popup
                    // owns a separate window and can let an edge-back gesture reach the
                    // WebView instead of the browser's central BackHandler.
                    Box(Modifier.fillMaxSize()) {
                        // The transparent hit layer preserves tap-outside dismissal
                        // without intercepting taps inside the menu surface above it.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(controller.pageContextMenu) {
                                    detectTapGestures { controller.dismissPageContextMenu() }
                                }
                        )
                        Surface(
                            modifier = Modifier
                                .offset { IntOffset(popupX, popupY) }
                                .width(popupWidth)
                                .heightIn(max = maxPopupHeight)
                                .onGloballyPositioned { measuredPopupHeight = it.size.height }
                                .zIndex(1f),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 14.dp,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MilaStroke)
                        ) {
                            Box(Modifier.heightIn(max = maxPopupHeight).verticalScroll(rememberScrollState())) {
                                PageContextMenuSheet(controller)
                            }
                        }
                    }
                }
            }
            }
        }

        if (controller.sheet != MilaSheet.NONE && controller.sheet != MilaSheet.PAGE_CONTEXT_MENU) {
            ModalBottomSheet(
                onDismissRequest = {
                    if (suppressToolsSheetReturn) {
                        controller.sheet = MilaSheet.NONE
                    } else when (controller.sheet) {
                        MilaSheet.SITE_PERMISSION -> controller.denySitePermission()
                        MilaSheet.PAGE_CONTEXT_MENU -> controller.dismissPageContextMenu()
                        MilaSheet.CLOSE_TAB -> controller.cancelCloseTab()
                        MilaSheet.PROFILE_EDITOR -> controller.cancelProfileEditor()
                        // Only the Tools panel opened from Profiles returns there.
                        // The toolbar's independent three-dot menu closes to Browser.
                        MilaSheet.PROFILE_TOOLS, MilaSheet.TABS_TOOLS, MilaSheet.BROWSER_MENU ->
                            controller.sheet = toolsExitDestination(controller.sheet)
                        else -> controller.sheet = MilaSheet.NONE
                    }
                },
                sheetState = sheetState,
                containerColor = scheme.surface,
                contentColor = scheme.onSurface,
                dragHandle = {
                    Box(
                        Modifier
                            .padding(top = 10.dp, bottom = 8.dp)
                            .size(width = 38.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(scheme.onSurface.copy(alpha = 0.22f))
                    )
                }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 720.dp)
                ) {
                    SharedSheetContent(controller, navigateFromToolsSheet)
                    MilaFeedbackHosts(
                        toastHostState = toastHostState,
                        snackbarHostState = snackbarHostState,
                        profileAccent = profileAccent,
                        modifier = Modifier.matchParentSize().zIndex(50f)
                    )
                }
            }
        }

        if (controller.sheet == MilaSheet.NONE || controller.sheet == MilaSheet.PAGE_CONTEXT_MENU) {
            MilaFeedbackHosts(
                toastHostState = toastHostState,
                snackbarHostState = snackbarHostState,
                profileAccent = profileAccent,
                modifier = Modifier.fillMaxSize().zIndex(50f)
            )
        }
        }
    }
}

private fun compactToastMessage(message: String): String {
    val trimmed = message.trim().replace(Regex("\\s+"), " ")
    val concise = when {
        trimmed.startsWith("Profile website storage was separated") ->
            "Profiles isolated · sign in again"
        trimmed.startsWith("WebView HTTP cache cleared") ->
            "Shared cache cleared"
        trimmed.startsWith("Selected browsing data cleared for") ->
            "Browsing data cleared"
        trimmed.startsWith("Website data could not be cleared for") ->
            "Couldn't clear website data"
        trimmed.startsWith("Private browsing data is cleared") ->
            "Private data clears on exit"
        trimmed.startsWith("This Android System WebView cannot open isolated profiles") ||
            trimmed.startsWith("This Android System WebView does not support isolated profiles") ||
            trimmed.startsWith("Full site-data clearing needs an updated Android System WebView") ->
            "Update Android System WebView"
        trimmed.startsWith("This profile's isolated storage is unavailable") ->
            "Profile storage unavailable"
        trimmed.startsWith("Site-data clearing isn't supported by this WebView") ->
            "Site data unavailable"
        else -> trimmed.trimEnd('.', '!', ' ')
    }
    if (concise.length <= 42) return concise
    val prefix = concise.take(39)
    val wordBoundary = prefix.lastIndexOf(' ')
    return (if (wordBoundary >= 22) prefix.take(wordBoundary) else prefix).trimEnd() + "…"
}

private fun toastForegroundColor(accent: Color): Color {
    fun linearSrgb(channel: Float): Double {
        val value = channel.toDouble()
        return if (value <= 0.04045) value / 12.92
        else Math.pow((value + 0.055) / 1.055, 2.4)
    }

    val luminance = 0.2126 * linearSrgb(accent.red) +
        0.7152 * linearSrgb(accent.green) +
        0.0722 * linearSrgb(accent.blue)
    return if (luminance > 0.179) Color.Black else Color.White
}

@Composable
private fun MilaFeedbackHosts(
    toastHostState: SnackbarHostState,
    snackbarHostState: SnackbarHostState,
    profileAccent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter
    ) {
        SnackbarHost(
            hostState = toastHostState,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                .navigationBarsPadding().padding(bottom = 10.dp),
            snackbar = { data ->
                MilaFloatingFeedback(
                    message = compactToastMessage(data.visuals.message),
                    profileAccent = profileAccent,
                    onDismiss = if (data.visuals.withDismissAction) {
                        { data.dismiss() }
                    } else null
                )
            }
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                .navigationBarsPadding().padding(bottom = 56.dp),
            snackbar = { data ->
                MilaFloatingFeedback(
                    message = compactToastMessage(data.visuals.message),
                    profileAccent = profileAccent,
                    actionLabel = data.visuals.actionLabel,
                    onAction = { data.performAction() },
                    onDismiss = if (data.visuals.withDismissAction) {
                        { data.dismiss() }
                    } else null
                )
            }
        )
    }
}

@Composable
private fun MilaFloatingFeedback(
    message: String,
    profileAccent: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val foreground = toastForegroundColor(profileAccent)
    Surface(
        modifier = Modifier.widthIn(max = 356.dp),
        shape = CircleShape,
        color = profileAccent,
        shadowElevation = 5.dp,
        border = androidx.compose.foundation.BorderStroke(0.8.dp, foreground.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.heightIn(min = 36.dp).padding(
                start = 12.dp,
                end = 4.dp,
                top = 3.dp,
                bottom = 3.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(6.dp).clip(CircleShape)
                    .background(foreground.copy(alpha = 0.9f))
            )
            Text(
                compactToastMessage(message),
                modifier = Modifier.weight(1f, fill = false),
                color = foreground,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Text(
                    actionLabel,
                    modifier = Modifier.clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    color = foreground,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            if (onDismiss != null) {
                Box(
                    modifier = Modifier.size(28.dp).clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = foreground,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

private fun Modifier.milaAnimateContentSize(enabled: Boolean): Modifier =
    if (enabled) animateContentSize(animationSpec = tween(durationMillis = 180)) else this

private fun geometricLoadingShape(center: Offset, radius: Float, sides: Int, innerRadius: Float? = null): Path {
    val count = if (innerRadius == null) sides else sides * 2
    return Path().apply {
        for (index in 0 until count) {
            val pointRadius = if (innerRadius != null && index % 2 == 1) innerRadius else radius
            val angle = -Math.PI / 2.0 + index * 2.0 * Math.PI / count
            val x = center.x + cos(angle).toFloat() * pointRadius
            val y = center.y + sin(angle).toFloat() * pointRadius
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

@Composable
private fun PlayStoreMorphLoader(
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 27.dp,
    accent: Color,
    gradient: MilaGradientPalette,
    animate: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "play-store-geometric-loader")
    val rotation by transition.animateFloat(initialValue = 0f, targetValue = if (animate) 360f else 0f,
        animationSpec = infiniteRepeatable(tween(if (animate) 1850 else 0, easing = LinearEasing),
            repeatMode = RepeatMode.Restart), label = "geometric-loader-rotation")
    val morph by transition.animateFloat(initialValue = 0f, targetValue = if (animate) 8f else 0f,
        animationSpec = infiniteRepeatable(tween(if (animate) 2300 else 0, easing = LinearEasing),
            repeatMode = RepeatMode.Restart), label = "geometric-loader-morph")
    val colors = listOf(accent, Color(gradient.startColor.toInt()), Color(gradient.endColor.toInt()),
        Color(milaPalettes[2].color.toInt()), Color(milaPalettes[4].color.toInt()),
        Color(milaPalettes[5].color.toInt()), Color(milaPalettes[8].color.toInt()),
        Color(milaPalettes[10].color.toInt()))
    Canvas(modifier.size(size).semantics { contentDescription = "Play Store-style geometric loading" }) {
        val diameter = minOf(this.size.width, this.size.height)
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val orbit = diameter * 0.29f
        val extent = diameter * 0.105f
        colors.forEachIndexed { index, color ->
            val angle = Math.toRadians((rotation + index * (360f / colors.size)).toDouble())
            val point = Offset(center.x + cos(angle).toFloat() * orbit, center.y + sin(angle).toFloat() * orbit)
            when (floor((morph + index * 0.91f) % 8f).toInt()) {
                0 -> drawCircle(color, radius = extent, center = point)
                1 -> drawRect(color, topLeft = Offset(point.x - extent, point.y - extent),
                    size = Size(extent * 2f, extent * 2f))
                2 -> drawRoundRect(color, topLeft = Offset(point.x - extent, point.y - extent),
                    size = Size(extent * 2f, extent * 2f), cornerRadius = CornerRadius(extent * 0.38f))
                3 -> drawPath(geometricLoadingShape(point, extent, 5, extent * 0.44f), color)
                4 -> drawPath(geometricLoadingShape(point, extent, 3), color)
                5 -> drawPath(geometricLoadingShape(point, extent, 4), color)
                6 -> drawPath(geometricLoadingShape(point, extent, 6), color)
                else -> {
                    drawRoundRect(color, topLeft = Offset(point.x - extent, point.y - extent * 0.24f),
                        size = Size(extent * 2f, extent * 0.48f), cornerRadius = CornerRadius(extent * 0.24f))
                    drawRoundRect(color, topLeft = Offset(point.x - extent * 0.24f, point.y - extent),
                        size = Size(extent * 0.48f, extent * 2f), cornerRadius = CornerRadius(extent * 0.24f))
                }
            }
        }
    }
}

@Composable
private fun OmniboxLoadingIndicator(
    progress: Float,
    style: String,
    accent: Color,
    gradient: MilaGradientPalette,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "omnibox-pill-progress")
    val travel by transition.animateFloat(initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1250, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "omnibox-pill-progress-travel")
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
    Canvas(modifier.fillMaxSize().clip(milaCorner(18.dp)).semantics {
        contentDescription = "Full-width omnibox loading progress"
    }) {
        val normalized = progress.coerceIn(0f, 1f)
        val indeterminate = normalized <= 0.005f
        val fraction = when {
            normalized >= 0.995f -> 1f
            indeterminate -> 0.34f
            else -> normalized
        }
        val fillWidth = (size.width * fraction).coerceIn(1f, size.width)
        val startX = if (indeterminate) (size.width - fillWidth) * travel else 0f
        val radius = CornerRadius(minOf(size.height / 2f, 18.dp.toPx()))
        drawRoundRect(color = trackColor,
            size = Size(size.width, size.height), cornerRadius = radius)
        val fillBrush: Brush = when (style) {
            "Mila accent" -> SolidColor(accent.copy(alpha = 0.34f))
            "Minimal" -> SolidColor(accent.copy(alpha = 0.18f))
            else -> Brush.horizontalGradient(
                colors = listOf(Color(gradient.startColor.toInt()).copy(alpha = 0.36f),
                    Color(gradient.endColor.toInt()).copy(alpha = 0.42f)),
                startX = startX, endX = (startX + fillWidth).coerceAtLeast(startX + 1f))
        }
        drawRoundRect(brush = fillBrush, topLeft = Offset(startX, 0f),
            size = Size(fillWidth, size.height), cornerRadius = radius)
        if (!indeterminate && normalized < 0.995f) {
            val edgeWidth = 2.dp.toPx()
            drawRoundRect(color = accent.copy(alpha = 0.72f),
                topLeft = Offset((fillWidth - edgeWidth).coerceAtLeast(0f), size.height * 0.12f),
                size = Size(edgeWidth, size.height * 0.76f), cornerRadius = CornerRadius(edgeWidth))
        }
    }
}

@Composable
private fun BrowserScreen(controller: BrowserController) {
    val tab = controller.activeTab
    val isNewTab = tab == null || (tab.url == "about:blank" && !tab.isPopup)
    val isBrowserScreen = controller.screen == MilaScreen.BROWSER
    val openTabs = controller.tabs.toList()
    val toolbarOnTop = controller.toolbarPosition == "Top"
    val toolbarOnBottom = controller.toolbarPosition == "Bottom"
    val splitToolbar = controller.toolbarPosition == "Split floating"
    var addressEditing by rememberSaveable(tab?.id) { mutableStateOf(false) }
    var showRefreshCancelled by remember(tab?.id) { mutableStateOf(false) }
    val pageFocusManager = LocalFocusManager.current

    LaunchedEffect(controller.screen, tab?.id) {
        if (controller.screen == MilaScreen.BROWSER && !isNewTab) {
            // Let the outgoing Settings/Reader overlay finish its exit transition
            // before asking WebView to publish its restored accessibility tree.
            // Older API 31 WebView providers can otherwise return an empty virtual
            // node subtree when the content-change event races the overlay animation.
            kotlinx.coroutines.delay(260)
            if (controller.screen == MilaScreen.BROWSER) {
                controller.refreshActiveWebViewAfterOverlay()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (isBrowserScreen && !isNewTab && (toolbarOnTop || splitToolbar)) {
            key(tab?.id ?: "no-active-tab") {
                AddressToolbar(
                    controller = controller,
                    editingAddress = addressEditing,
                    onEditingAddressChange = { addressEditing = it },
                    showNavigationActions = !splitToolbar
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.background)
                .pointerInput(addressEditing) {
                    if (addressEditing) {
                        detectTapGestures(
                            onTap = {
                                if (shouldDismissAddressEditorOnGesture(0f, viewConfiguration.touchSlop)) {
                                    addressEditing = false
                                    pageFocusManager.clearFocus()
                                }
                            }
                        )
                    }
                }
        ) {
            // Keep every tab's WebView in one stable host. Inactive pages remain
            // attached and alive so their document and scroll state are not reloaded.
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
                    host.alpha = if (isNewTab) 0f else 1f
                    controller.bindWebViewHost(host, tab?.id.orEmpty(), openTabs)
                }
            )

            val refreshVisualProgress by animateFloatAsState(
                targetValue = controller.pullToRefreshProgress,
                animationSpec = tween(durationMillis = 110),
                label = "pull-to-refresh-progress"
            )
            LaunchedEffect(controller.pullToRefreshCancelled, tab?.id) {
                if (controller.pullToRefreshCancelled) {
                    showRefreshCancelled = true
                    // Keep this brief status visible long enough for users
                    // and device accessibility services to observe it.
                    kotlinx.coroutines.delay(3_000)
                    showRefreshCancelled = false
                } else {
                    showRefreshCancelled = false
                }
            }
            val refreshCancelled = showRefreshCancelled || controller.pullToRefreshCancelled
            if (!isNewTab && (
                    refreshVisualProgress > 0.01f ||
                    controller.pageRefreshActive ||
                    refreshCancelled
                )
            ) {
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter)
                    .zIndex(12f)
                    .padding(top = 10.dp)
                    .semantics {
                        contentDescription = when {
                            controller.pageRefreshActive -> "Refreshing page"
                            controller.pullToRefreshReady -> "Release to refresh"
                            refreshCancelled -> "Refresh cancelled"
                            refreshVisualProgress > 0.01f -> "Pull down to refresh"
                            else -> "Release to cancel refresh"
                        }
                    },
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.99f),
                    shape = CircleShape,
                    shadowElevation = 7.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (refreshCancelled) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                PlayStoreMorphLoader(
                                    size = 29.dp,
                                    accent = LocalMilaProfileAccent.current,
                                    gradient = milaGradients[controller.activeToolbarGradientIndex],
                                    animate = !controller.reducedMotionEnabled
                                )
                            }
                            Text(
                                when {
                                    controller.pageRefreshActive -> "Refreshing"
                                    controller.pullToRefreshReady -> "Release to refresh"
                                    refreshCancelled -> "Refresh cancelled"
                                    else -> "Pull to refresh"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (!refreshCancelled) {
                            if (controller.pageRefreshActive) {
                                LinearProgressIndicator(
                                    modifier = Modifier.width(96.dp).height(3.dp)
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { refreshVisualProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.width(96.dp).height(3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isNewTab) {
                // Keep New Tab composed while the editor owns focus. A swipe or
                // keyboard dismissal only changes visibility; it never recreates
                // the underlying Home viewport or its remembered scroll state.
                NewTabPage(
                    controller,
                    Modifier.fillMaxSize()
                        .alpha(if (addressEditing) 0f else 1f)
                )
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
                            MilaIconOrb(Icons.Default.Info, size = 27.dp, iconSize = 15.dp)
                            Text(visibleError, Modifier.weight(1f), fontSize = 13.sp)
                            TextButton(onClick = { controller.reload() }) { Text("Reload") }
                        }
                    }
                }
            }
        }

        if (isBrowserScreen && !isNewTab && toolbarOnBottom) {
            key(tab?.id ?: "no-active-tab") {
                AddressToolbar(
                    controller = controller,
                    editingAddress = addressEditing,
                    onEditingAddressChange = { addressEditing = it }
                )
            }
        } else if (isBrowserScreen && !isNewTab && splitToolbar) {
            BrowserActionsPill(controller) {
                addressEditing = false
                pageFocusManager.clearFocus()
            }
        }
    }

    val pendingAppLink = controller.pendingExternalAppLink
    if (pendingAppLink != null) {
        val parsedLink = Uri.parse(pendingAppLink)
        MilaCompactDialog(
            onDismissRequest = controller::dismissPendingExternalAppLink,
            title = { Text("Open in another app?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "This link wants to leave Mila Browse and open a supported app.",
                        fontSize = 11.sp
                    )
                    Text(
                        pendingAppLink,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Link type: ${parsedLink.scheme ?: "external"}",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = controller::confirmPendingExternalAppLink) {
                    Text("Open app")
                }
            },
            dismissButton = {
                TextButton(onClick = controller::dismissPendingExternalAppLink) {
                    Text("Stay in Mila")
                }
            }
        )
    }
}

@Composable
private fun TabGroupSwitcher(controller: BrowserController) {
    val groups = controller.tabsForCurrentProfile()
        .mapNotNull { tab -> tab.groupName?.let { it to tab } }
        .groupBy({ it.first }, { it.second })
        .toSortedMap()
    var expanded by rememberSaveable(controller.activeProfileId) { mutableStateOf(false) }
    if (groups.isEmpty()) return
    val accent = LocalMilaProfileAccent.current
    val activeGroup = controller.activeTab?.groupName
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(34.dp).semantics {
                contentDescription = activeGroup?.let { "Switch tab group, current $it" } ?: "Switch tab group"
            }
        ) {
            ProfileIconMark(
                profileGlyph(controller.groupIconFor(controller.activeProfileId, activeGroup.orEmpty())),
                tint = accent,
                orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true,
                size = 22.dp,
                iconSize = 12.dp
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            groups.forEach { (name, _) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            name,
                            fontSize = 11.sp,
                            fontWeight = if (name == activeGroup) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        ProfileIconMark(profileGlyph(controller.groupIconFor(controller.activeProfileId, name)), tint = accent, orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true, size = 25.dp, iconSize = 13.dp)
                    },
                    trailingIcon = {
                        if (name == activeGroup) {
                            Icon(Icons.Default.Check, contentDescription = "Current group", tint = accent,
                                modifier = Modifier.size(16.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        controller.switchToTabGroup(name)
                    }
                )
            }
        }
    }
}

@Composable
private fun ProfileSwitcherButton(controller: BrowserController) {
    val privateMode = controller.privateMode
    val accent = LocalMilaProfileAccent.current
    val profileName = if (privateMode) {
        "Private"
    } else {
        controller.activeProfile?.name?.takeIf { it.isNotBlank() } ?: "Personal"
    }
    val profile = controller.activeProfile
    val profileIcon = if (privateMode) Icons.Default.VisibilityOff
        else profileGlyph(profile?.iconKey ?: "person")
    val pillShape = RoundedCornerShape(50)

    Row(
        modifier = Modifier
            .height(36.dp)
            .animateContentSize()
            .clip(pillShape)
            .background(accent.copy(alpha = 0.08f))
            .border(1.dp, accent.copy(alpha = 0.20f), pillShape)
            .clickable(role = Role.Button, onClick = controller::openProfiles)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (privateMode) {
            MilaIconOrb(
                profileIcon,
                contentDescription = "Profiles",
                tint = MaterialTheme.colorScheme.primary,
                size = 21.dp,
                iconSize = 12.dp
            )
        } else {
            ProfileIconMark(
                profileIcon,
                tint = accent,
                orbEnabled = profile?.iconOrbEnabled ?: true,
                size = 21.dp,
                iconSize = 12.dp,
                contentDescription = "Profiles"
            )
        }
        Text(
            text = profileName,
            modifier = Modifier.widthIn(max = 82.dp),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}


@Composable
private fun NewTabPage(controller: BrowserController, modifier: Modifier = Modifier) {
    val compact = controller.newTabDensity == "Compact"
    val sectionSpacing = if (compact) 10.dp else 14.dp
    val savedPages = if (controller.showHomeSavedPages) {
        newTabSavedPages(controller.bookmarksForCurrentProfile(), controller.activeProfileId)
    } else emptyList()
    val recentPages = if (controller.showHomeRecentPages) {
        newTabRecentPages(controller.historyForCurrentProfile(), controller.activeProfileId)
    } else emptyList()
    val hasHomeSections = controller.showHomeQuickLinks || savedPages.isNotEmpty() || recentPages.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileSwitcherButton(controller)
            Spacer(Modifier.weight(1f))
            TabsCounterButton(controller.tabsForCurrentProfile().size) {
                controller.openTabsManager()
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = controller::openBrowserMenu,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "More tools",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.mila_logo),
                    contentDescription = "Mila Browse",
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    "Mila Browse",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(20.dp))
                SearchField(
                    searchEngine = controller.searchEngine,
                    resetKey = controller.activeTabId,
                    onSubmit = { controller.navigate(it) },
                    placeholder = "Search with Mila Browse",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (hasHomeSections) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(sectionSpacing)
            ) {
                if (controller.showHomeQuickLinks) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(
                            if (compact) 5.dp else 9.dp,
                            Alignment.CenterHorizontally
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MilaIconAction(
                            label = "History",
                            icon = Icons.Default.History,
                            modifier = Modifier.width(if (compact) 62.dp else 72.dp)
                        ) { controller.navigateToScreen(MilaScreen.HISTORY) }
                        MilaIconAction(
                            label = "Tabs",
                            icon = Icons.Default.Tab,
                            modifier = Modifier.width(if (compact) 62.dp else 72.dp)
                        ) { controller.openTabsManager() }
                        MilaIconAction(
                            label = "Downloads",
                            icon = Icons.Default.Download,
                            modifier = Modifier.width(if (compact) 62.dp else 72.dp)
                        ) { controller.navigateToScreen(MilaScreen.DOWNLOADS) }
                    }
                }

                if (savedPages.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)
                    ) {
                        Text(
                            "Saved pages",
                            fontSize = if (compact) 10.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        savedPages.forEach { bookmark ->
                            NewTabPageEntryRow(
                                title = bookmark.title.ifBlank { newTabAddressLabel(bookmark.url) },
                                url = bookmark.url,
                                icon = Icons.Default.BookmarkBorder,
                                compact = compact
                            ) { controller.openBookmark(bookmark) }
                        }
                    }
                }

                if (recentPages.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)
                    ) {
                        Text(
                            "Recently visited",
                            fontSize = if (compact) 10.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        recentPages.forEach { item ->
                            NewTabPageEntryRow(
                                title = item.title.ifBlank { newTabAddressLabel(item.url) },
                                url = item.url,
                                icon = Icons.Default.History,
                                compact = compact
                            ) { controller.openHistory(item) }
                        }
                    }
                }
            }
        }
    }
}

private fun newTabAddressLabel(url: String): String =
    runCatching { Uri.parse(url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() } }
        .getOrNull() ?: url

@Composable
private fun NewTabPageEntryRow(
    title: String,
    url: String,
    icon: ImageVector,
    compact: Boolean,
    onClick: () -> Unit
) {
    val accent = LocalMilaProfileAccent.current
    val rowShape = milaCorner(if (compact) 12.dp else 15.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 43.dp else 52.dp)
            .clip(rowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .border(0.7.dp, accent.copy(alpha = 0.20f), rowShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 11.dp, vertical = if (compact) 5.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)
    ) {
        MilaIconOrb(
            icon,
            tint = accent,
            size = if (compact) 27.dp else 31.dp,
            iconSize = if (compact) 14.dp else 16.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                title,
                fontSize = if (compact) 10.sp else 11.sp,
                lineHeight = if (compact) 12.sp else 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                newTabAddressLabel(url),
                fontSize = if (compact) 8.sp else 9.sp,
                lineHeight = if (compact) 10.sp else 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun toolbarAddressDisplayText(tab: BrowserTab, mode: String): String {
    if (tab.url == "about:blank") return ""
    val host = runCatching { Uri.parse(tab.url).host }
        .getOrNull()?.lowercase()?.removePrefix("www.")?.trimEnd('.')
        ?.takeIf { it.isNotBlank() }
    val title = tab.title.takeIf { it.isNotBlank() && it != tab.url }
    return when (mode) {
        "Page title" -> title ?: host ?: "Search or type URL"
        "Subdomain" -> host ?: title ?: "Search or type URL"
        else -> {
            if (host == null) title ?: "Search or type URL"
            else if (host.matches(Regex("""^\d{1,3}(?:\.\d{1,3}){3}$"""))) host
            else {
                val labels = host.split('.').filter { it.isNotBlank() }
                val multiLabelSuffixes = setOf(
                    "co.uk", "org.uk", "gov.uk", "ac.uk",
                    "com.au", "net.au", "org.au", "co.in",
                    "com.ng", "com.br", "co.jp", "co.nz", "com.sg"
                )
                val suffix = labels.takeLast(2).joinToString(".")
                val count = if (labels.size >= 3 && suffix in multiLabelSuffixes) 3 else 2
                labels.takeLast(count.coerceAtMost(labels.size)).joinToString(".")
            }
        }
    }
}

@Composable
private fun AddressToolbar(
    controller: BrowserController,
    editingAddress: Boolean,
    onEditingAddressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showNavigationActions: Boolean = true
) {
    val tab = controller.activeTab ?: return
    var addressQuery by rememberSaveable(tab.id) { mutableStateOf("") }
    var searchEngineMenuExpanded by rememberSaveable(tab.id) { mutableStateOf(false) }
    val suggestions = if (editingAddress && controller.addressSuggestionsEnabled) {
        buildList {
            controller.localOmniboxSuggestions(addressQuery).forEach(::add)
            addressQuery.trim().takeIf { it.isNotBlank() }?.let { query ->
                add(
                    0,
                    MilaOmniboxSuggestion(
                        title = "Search with ${controller.searchEngine}",
                        url = query,
                        source = "Search"
                    )
                )
            }
        }
    } else emptyList()
    val focusManager = LocalFocusManager.current
    val addressDisplayText = toolbarAddressDisplayText(tab, controller.addressDisplayMode)
    val context = LocalContext.current
    val addressTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val addressHintColor = MilaMuted.toArgb()
    val addressInput = remember(tab.id) {
        EditText(context).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_URI or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            textSize = 13f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 0)
            background = null
            isFocusable = true
            isFocusableInTouchMode = true
            isCursorVisible = false
            isLongClickable = false
            setText(addressDisplayText)
        }
    }

    // Entering address-edit mode changes the toolbar composition (Go/voice actions,
    // suggestions and the editor's width). Request focus after that composition has
    // settled; a synchronous request from the click listener can be lost during the
    // AndroidView/Compose layout pass on Android 12 and newer.
    LaunchedEffect(editingAddress, tab.id) {
        if (editingAddress) {
            addressInput.post {
                addressInput.requestFocus()
                addressInput.setSelection(addressInput.text.length)
            }
        } else if (addressInput.hasFocus()) {
            addressInput.clearFocus()
        }
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                addressInput.setText(spoken)
                addressInput.setSelection(addressInput.text.length)
                onEditingAddressChange(true)
            }
        }
    }
    DisposableEffect(addressInput) {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { addressQuery = s?.toString().orEmpty() }
        }
        addressInput.addTextChangedListener(watcher)
        onDispose { addressInput.removeTextChangedListener(watcher) }
    }
    val exitAddressEditing = {
        onEditingAddressChange(false)
        searchEngineMenuExpanded = false
        addressInput.clearFocus()
        focusManager.clearFocus()
    }
    val chooseSuggestion: (MilaOmniboxSuggestion) -> Unit = { suggestion ->
        if (suggestion.source == "Search") {
            controller.navigate(suggestion.url)
        } else {
            val existing = controller.tabsForCurrentProfile().firstOrNull { it.url == suggestion.url }
            if (existing != null) controller.selectTab(existing.id) else controller.navigate(suggestion.url)
        }
        exitAddressEditing()
        addressQuery = ""
    }
    val beginAddressEditing = {
        if (!editingAddress) {
            addressInput.setText(tab.url.takeUnless { it == "about:blank" }.orEmpty())
            addressInput.setSelection(addressInput.text.length)
            onEditingAddressChange(true)
        }
    }
    val submitAddress = {
        val input = addressInput.text.toString()
        if (input.isNotBlank()) controller.navigate(input)
        exitAddressEditing()
        addressQuery = ""
    }
    BackHandler(enabled = editingAddress) {
        exitAddressEditing()
        addressQuery = ""
    }

    val compactToolbar = controller.activeToolbarDensity == "Compact"
    val splitFloating = controller.toolbarPosition == "Split floating"
    val toolbarHeight = if (compactToolbar) 52.dp else 60.dp
    val selectedGradient = milaGradients[controller.activeToolbarGradientIndex]
    val omniboxAccent = LocalMilaProfileAccent.current
    val toolbarBorderBrush = Brush.horizontalGradient(
        listOf(
            Color(selectedGradient.startColor.toInt()).copy(alpha = 0.42f),
            Color(selectedGradient.endColor.toInt()).copy(alpha = 0.42f)
        )
    )
    val engineOptions = listOf("Google", "Bing", "DuckDuckGo", "Brave")
    val toolbarNavigationActionsVisible = shouldShowAddressToolbarNavigationActions(showNavigationActions, editingAddress)

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(if (splitFloating) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.weight(1f).milaAnimateContentSize(!controller.reducedMotionEnabled)
                .semantics { contentDescription = "Browser toolbar" },
            shape = milaCorner(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
            shadowElevation = if (splitFloating) 4.dp else 1.dp,
            border = androidx.compose.foundation.BorderStroke(0.8.dp, toolbarBorderBrush)
        ) {
            Column(
                Modifier.fillMaxWidth().background(
                    Brush.linearGradient(
                        listOf(
                            Color(selectedGradient.startColor.toInt()).copy(alpha = 0.07f),
                            Color(selectedGradient.endColor.toInt()).copy(alpha = 0.07f)
                        )
                    )
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(toolbarHeight).padding(start = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowHome) {
                        IconButton(onClick = { exitAddressEditing(); controller.goHome() }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Outlined.Home, contentDescription = "Home",
                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(milaIconSize(22.dp)))
                        }
                    }
                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowBack) {
                        IconButton(onClick = { exitAddressEditing(); controller.goBackOrPreviousTab() }, enabled = controller.canNavigateBack, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(milaIconSize(20.dp)))
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f).height(44.dp)
                            .clip(milaCorner(18.dp))
                            // The native EditText owns address-edit taps. Keep the
                            // parent non-clickable so the nested provider IconButton
                            // receives its taps instead of the address field stealing them.
                            .semantics { contentDescription = "Address bar" },
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        shape = milaCorner(18.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().height(44.dp)) {
                            if (tab.loading && !editingAddress) {
                                OmniboxLoadingIndicator(
                                    progress = (tab.progress / 100f).coerceIn(0f, 1f),
                                    style = controller.activeOmniboxLoadingStyle,
                                    accent = omniboxAccent,
                                    gradient = selectedGradient,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                            Row(Modifier.fillMaxSize().padding(start = 5.dp, end = 5.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                IconButton(
                                    onClick = { searchEngineMenuExpanded = true },
                                    modifier = Modifier.size(40.dp).semantics(mergeDescendants = true) {
                                        contentDescription = "${controller.searchEngine} search engine"
                                        role = Role.Button
                                    }
                                ) {
                                    SearchEngineMark(
                                        controller.searchEngine,
                                        size = 19.dp,
                                        contentDescription = null
                                    )
                                }
                                DropdownMenu(
                                    expanded = searchEngineMenuExpanded,
                                    onDismissRequest = { searchEngineMenuExpanded = false }
                                ) {
                                    engineOptions.forEach { engine ->
                                        DropdownMenuItem(
                                            text = { Text(engine) },
                                            leadingIcon = { SearchEngineMark(engine) },
                                            onClick = {
                                                controller.updateSearchEngine(engine)
                                                searchEngineMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            AndroidView(
                                factory = { addressInput },
                                modifier = Modifier.weight(1f).heightIn(min = 32.dp),
                                update = { view ->
                                    view.setTextColor(addressTextColor)
                                    view.setHintTextColor(addressHintColor)
                                    // Keep the compact toolbar's placeholder distinct from
                                    // the New Tab page's larger search field.
                                    view.hint = if (tab.url == "about:blank") {
                                        "Search or type URL"
                                    } else {
                                        "Search or enter address"
                                    }
                                    view.isCursorVisible = editingAddress
                                    view.isLongClickable = editingAddress
                                    // AndroidView's native EditText can consume a tap without
                                    // propagating it to the enclosing Compose Surface.clickable.
                                    // Handle the field tap directly so address editing always enters
                                    // the same native focus/IME path on Android 12 and newer.
                                    view.setOnClickListener {
                                        if (!editingAddress) beginAddressEditing()
                                        view.requestFocus()
                                        view.setSelection(view.text.length)
                                    }
                                    view.setOnFocusChangeListener { _, hasFocus ->
                                        if (hasFocus && !editingAddress) beginAddressEditing()
                                    }
                                    view.setOnEditorActionListener { _, _, _ -> submitAddress(); true }
                                    if (!editingAddress && !view.hasFocus() &&
                                        view.text.toString() != addressDisplayText
                                    ) {
                                        view.setText(addressDisplayText)
                                        view.setSelection(view.text.length)
                                    }
                                }
                            )

                            if (editingAddress && addressQuery.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        addressInput.text.clear()
                                        addressInput.requestFocus()
                                    },
                                    modifier = Modifier.size(30.dp).semantics {
                                        contentDescription = "Clear address text"
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(milaIconSize(15.dp))
                                    )
                                }
                            }
                            if (editingAddress) {
                                IconButton(
                                    onClick = {
                                        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a search or web address")
                                        }
                                        runCatching { voiceLauncher.launch(speechIntent) }
                                            .onFailure {
                                                controller.notifyToast("Voice input isn't available on this device")
                                            }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = "Voice input", modifier = Modifier.size(milaIconSize(17.dp)))
                                }
                            }
                            }
                        }
                    }

                    if (!editingAddress && controller.showTabGroupInOmnibox) {
                        TabGroupSwitcher(controller)
                    }

                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowPageIcon &&
                        tab.url != "about:blank" && !editingAddress
                    ) {
                        val currentFavicon = remember(tab.id, controller.pageFaviconRevision) {
                            controller.pageFaviconForTab(tab.id)
                        }
                        if (currentFavicon != null) {
                            Image(
                                bitmap = currentFavicon.asImageBitmap(),
                                contentDescription = "Current website icon",
                                modifier = Modifier.size(milaIconSize(18.dp)).clip(CircleShape)
                            )
                        }
                    }

                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowReload &&
                        tab.url != "about:blank" && !editingAddress
                    ) {
                        IconButton(
                            onClick = { exitAddressEditing(); controller.reload() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload",
                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(milaIconSize(18.dp)))
                        }
                    }

                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowTabs) {
                        TabsCounterButton(controller.tabsForCurrentProfile().size) {
                            exitAddressEditing()
                            controller.openTabsManager()
                        }
                    }
                    if (toolbarNavigationActionsVisible) {
                        IconButton(onClick = { exitAddressEditing(); controller.openBrowserMenu() }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More tools",
                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(milaIconSize(20.dp)))
                        }
                    }
                }

                AnimatedVisibility(
                    visible = editingAddress && suggestions.isNotEmpty(),
                    enter = if (controller.reducedMotionEnabled) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(120)) + slideInVertically(tween(120)) { it / 12 }
                    },
                    exit = if (controller.reducedMotionEnabled) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(90)) + slideOutVertically(tween(90)) { it / 16 }
                    }
                ) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 220.dp).milaAnimateContentSize(!controller.reducedMotionEnabled)
                            .verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        suggestions.forEach { suggestion ->
                            Row(
                                Modifier.fillMaxWidth().clip(milaCorner(12.dp))
                                    .clickable { chooseSuggestion(suggestion) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                when (suggestion.source) {
                                    "Search" -> SearchEngineMark(controller.searchEngine)
                                    "Bookmark" -> Icon(
                                        Icons.Default.BookmarkBorder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(milaIconSize(17.dp))
                                    )
                                    "Open tab" -> Icon(
                                        Icons.Default.Tab,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(milaIconSize(17.dp))
                                    )
                                    else -> Icon(
                                        Icons.Default.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(milaIconSize(17.dp))
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(suggestion.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(suggestion.url, fontSize = 10.sp, color = MilaMuted,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabsCounterButton(count: Int, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.size(width = 44.dp, height = 40.dp)
            .clip(milaCorner(11.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Tabs, $count open" },
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.28f),
        shape = milaCorner(11.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                count.toString(),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BrowserActionsPill(controller: BrowserController, onLeaveAddressEdit: () -> Unit) {
    val tab = controller.activeTab
    val compact = controller.activeToolbarDensity == "Compact"
    val height = if (compact) 50.dp else 56.dp
    val gradient = milaGradients[controller.activeToolbarGradientIndex]
    val borderBrush = Brush.horizontalGradient(
        listOf(Color(gradient.startColor.toInt()), Color(gradient.endColor.toInt()))
    )
    val fillBrush = Brush.linearGradient(
        listOf(
            Color(gradient.startColor.toInt()).copy(alpha = 0.07f),
            Color(gradient.endColor.toInt()).copy(alpha = 0.07f)
        )
    )
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
            .milaAnimateContentSize(!controller.reducedMotionEnabled)
            .semantics { contentDescription = "Floating browser actions toolbar" },
        shape = milaCorner(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 5.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderBrush)
    ) {
        Row(
            Modifier.fillMaxWidth().height(height).background(fillBrush).padding(horizontal = 9.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (controller.activeToolbarShowHome) IconButton(
                onClick = { onLeaveAddressEdit(); controller.goHome() },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Outlined.Home, contentDescription = "Home", modifier = Modifier.size(milaIconSize(19.dp)))
            }
            if (controller.activeToolbarShowBack) {
                IconButton(
                    onClick = { onLeaveAddressEdit(); controller.goBackOrPreviousTab() },
                    enabled = controller.canNavigateBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back",
                        modifier = Modifier.size(milaIconSize(19.dp)))
                }
            }
            if (controller.activeToolbarShowReload && tab?.url != "about:blank") {
                IconButton(onClick = { onLeaveAddressEdit(); controller.reload() }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload",
                        modifier = Modifier.size(milaIconSize(18.dp)))
                }
            }
            if (controller.activeToolbarShowTabs) {
                TabsCounterButton(controller.tabsForCurrentProfile().size) {
                    onLeaveAddressEdit()
                    controller.openTabsManager()
                }
            }
            IconButton(onClick = { onLeaveAddressEdit(); controller.openBrowserMenu() }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.MoreVert, contentDescription = "More tools",
                    modifier = Modifier.size(milaIconSize(20.dp)))
            }
        }
    }
}

@Composable
private fun SearchEngineMark(
    engine: String,
    size: androidx.compose.ui.unit.Dp = 20.dp,
    contentDescription: String? = "$engine search engine"
) {
    val logo = when (engine.lowercase()) {
        "google" -> R.drawable.mila_search_provider_google
        "bing" -> R.drawable.mila_search_provider_bing
        "duckduckgo" -> R.drawable.mila_search_provider_duckduckgo
        "brave" -> R.drawable.mila_search_provider_brave
        else -> R.drawable.mila_search_provider_google
    }
    Image(
        painter = painterResource(id = logo),
        contentDescription = contentDescription,
        modifier = Modifier.size(size * LocalMilaIconScale.current)
    )
}

@Composable
private fun milaSearchFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = Color(0xFFEAF3FF),
    unfocusedContainerColor = Color(0xFFF1F7FF),
    focusedBorderColor = Color(0xFF8CB8F4),
    unfocusedBorderColor = Color(0xFFC6DBFA),
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
    unfocusedLeadingIconColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
)

@Composable
private fun SearchField(
    searchEngine: String,
    resetKey: String,
    onSubmit: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val searchHintColor = MilaMuted.toArgb()
    val searchInput = remember {
        EditText(context).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 0)
            background = null
            isFocusable = true
            isFocusableInTouchMode = true
            hint = placeholder
        }
    }
    val submitSearch = {
        val query = searchInput.text.toString()
        if (query.isNotBlank()) {
            // Dismiss the Home keyboard before navigation replaces its page.
            // A still-focused native editor can otherwise leave the IME over
            // the browser toolbar and steal taps from provider/tabs/menu actions.
            keyboardController?.hide()
            searchInput.clearFocus()
            focusManager.clearFocus(force = true)
            onSubmit(query)
        }
    }
    LaunchedEffect(resetKey) { searchInput.text.clear() }
    val searchShape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier.height(56.dp)
            .clip(searchShape)
            .background(Color(0xFFEAF3FF))
            .border(1.dp, Color(0xFFC6DBFA), searchShape)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SearchEngineMark(searchEngine, size = 21.dp)
            AndroidView(
                factory = { searchInput },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                update = { view ->
                    view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    view.setTextColor(searchTextColor)
                    view.setHintTextColor(searchHintColor)
                    view.hint = placeholder
                    view.isCursorVisible = true
                    view.setOnEditorActionListener { _, _, _ -> submitSearch(); true }
                }
            )
            IconButton(
                onClick = submitSearch,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun MilaIconAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    containerColor: Color? = null,
    iconSize: androidx.compose.ui.unit.Dp? = null,
    onClick: () -> Unit
) {
    val compact = LocalMilaCompactUi.current
    val showLabel = LocalMilaActionLabels.current
    val tileSize = if (compact) 32.dp else 38.dp
    Column(
        modifier = modifier
            .heightIn(min = if (showLabel) if (compact) 52.dp else 62.dp else 48.dp)
            .clip(milaCorner(if (compact) 13.dp else 16.dp))
            .background(
                containerColor ?: if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 5.dp, vertical = if (compact) 4.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Surface(
            modifier = Modifier.size(tileSize),
            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            shape = milaCorner(if (compact) 11.dp else 13.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                MilaIconOrb(
                    icon,
                    size = tileSize - 4.dp,
                    iconSize = iconSize ?: if (compact) 18.dp else 21.dp
                )
            }
        }
        if (showLabel) {
            Text(
                label,
                fontSize = if (compact) 9.sp else 10.sp,
                lineHeight = if (compact) 10.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    MilaIconAction(
        label = label,
        icon = icon,
        modifier = Modifier.width(if (LocalMilaCompactUi.current) 62.dp else 70.dp),
        onClick = onClick
    )
}

@Composable
private fun MilaHomeTabPreview() {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.mila_logo),
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Text(
                "Mila Browse",
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(7.dp))
        Surface(
            modifier = Modifier.fillMaxWidth().height(25.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.075f),
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(
                0.7.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            )
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    "Search with Mila Browse",
                    fontSize = 7.sp,
                    lineHeight = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TabPreviewCard(
    tab: BrowserTab,
    showPreview: Boolean,
    previewSize: String,
    onClick: () -> Unit,
    onClose: () -> Unit,
    isCurrent: Boolean = false,
    isPinned: Boolean = false,
    groupName: String? = null,
    groupIconKey: String? = null,
    groupAccent: Color = MaterialTheme.colorScheme.primary,
    groupOrbEnabled: Boolean = true,
    selectionMode: Boolean = false,
    isRecentlyClosed: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onTogglePin: () -> Unit = {},
    dragModifier: Modifier = Modifier,
    animate: Boolean = true
) {
    val blankTab = tab.url == "about:blank"
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, tab.thumbnailPath, tab.url, showPreview) {
        val previewPath = tab.thumbnailPath
        value = if (showPreview && !blankTab && !previewPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(previewPath, bounds)
                    var sampleSize = 1
                    while (bounds.outWidth / sampleSize > 720 || bounds.outHeight / sampleSize > 1100) {
                        sampleSize *= 2
                    }
                    BitmapFactory.decodeFile(
                        previewPath,
                        BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    )?.asImageBitmap()
                }.getOrNull()
            }
        } else null
    }
    val cardHeight = tabGridCardHeightDp(previewSize).dp
    val compactCardHeight = tabGridCompactCardHeightDp(previewSize).dp
    val previewHeight = tabGridPreviewHeightDp(previewSize).dp
    val thumbnailWidth = when (previewSize) {
        "Spacious" -> 144.dp
        "Comfortable" -> 128.dp
        else -> 112.dp
    }
    val domain = remember(tab.url) {
        if (blankTab) "Mila Home"
        else runCatching { Uri.parse(tab.url).host?.removePrefix("www.") }
            .getOrNull().orEmpty().ifBlank { "Web page" }
    }
    val pageTitle = tab.title.trim().takeIf {
        !blankTab && it.isNotBlank() && it != tab.url && it != "New tab" && it != domain
    }
    val previewTitle = pageTitle ?: domain
    // The active screen scheme resolves to the active profile's accent.
    // Keep tab-card actions visually tied to that profile in both grid layouts.
    val tabActionTint = MaterialTheme.colorScheme.primary
    val outline = when {
        isSelected -> MaterialTheme.colorScheme.tertiary
        isCurrent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val cardSurface = MaterialTheme.colorScheme.surface
    val container = when {
        isSelected -> blendColor(cardSurface, MaterialTheme.colorScheme.tertiary, 0.10f)
        isCurrent -> blendColor(cardSurface, MaterialTheme.colorScheme.primary, 0.07f)
        else -> cardSurface
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compactGrid = maxWidth < 260.dp
        Card(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compactGrid) compactCardHeight else cardHeight)
                .milaAnimateContentSize(animate)
                .then(dragModifier)
                .semantics { contentDescription = "Preview of $previewTitle ($domain)" }
                .border(
                    if (isCurrent || isSelected) 1.4.dp else 0.7.dp,
                    outline,
                    milaCorner(18.dp)
                )
                ,
            shape = milaCorner(18.dp),
            colors = CardDefaults.cardColors(containerColor = container),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isCurrent || isSelected) 1.dp else 0.dp)
        ) {
            if (compactGrid) {
                Column(
                    Modifier.fillMaxSize().padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(milaCorner(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.64f))
                            ,
                        contentAlignment = Alignment.Center
                    ) {
                        if (blankTab) {
                            MilaHomeTabPreview()
                        } else if (bitmap != null) {
                            Image(
                                bitmap!!,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                alignment = Alignment.TopCenter
                            )
                        } else {
                            MilaIconOrb(Icons.Default.Public, size = 36.dp, iconSize = 21.dp)
                        }
                        if (tab.loading) {
                            LinearProgressIndicator(
                                progress = { tab.progress.coerceIn(0, 100) / 100f },
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)
                            )
                        }
                        if (isCurrent || !groupName.isNullOrBlank()) {
                            Row(
                                Modifier.align(Alignment.TopStart).padding(5.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isCurrent) Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        "CURRENT",
                                        Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontSize = 7.sp,
                                        lineHeight = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (!groupName.isNullOrBlank()) {
                                    TabGroupBadge(groupName, groupIconKey, groupAccent, groupOrbEnabled)
                                }
                            }
                        }
                        if (isPinned) {
                            MilaIconOrb(
                                Icons.Default.Bookmark,
                                contentDescription = "Pinned tab",
                                tint = MaterialTheme.colorScheme.primary,
                                size = 20.dp,
                                iconSize = 11.dp,
                                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                            )
                        }
                        Surface(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
                            shape = CircleShape,
                            shadowElevation = 1.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        ) {
                            Row(
                                Modifier.padding(horizontal = 1.dp, vertical = 1.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectionMode) {
                                    TabSelectionOrb(
                                        isSelected = isSelected,
                                        tint = tabActionTint,
                                        onToggleSelection = onToggleSelection
                                    )
                                } else {
                                    if (!isRecentlyClosed) {
                                        TabPreviewActionButton(
                                            description = if (isPinned) "Unpin tab" else "Pin tab",
                                            icon = if (isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            tint = tabActionTint,
                                            onClick = onTogglePin
                                        )
                                    }
                                    TabPreviewActionButton(
                                        description = if (isRecentlyClosed) "Restore closed tab" else "Close tab",
                                        icon = if (isRecentlyClosed) Icons.Default.History else Icons.Default.Close,
                                        tint = tabActionTint,
                                        onClick = onClose
                                    )
                                }
                            }
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().height(30.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            pageTitle?.let {
                                Text(
                                    it,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                domain,
                                fontWeight = FontWeight.Medium,
                                fontSize = 8.sp,
                                lineHeight = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier
                            .width(thumbnailWidth)
                            .height(previewHeight)
                            .clip(milaCorner(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.64f))
                            ,
                        contentAlignment = Alignment.Center
                    ) {
                        if (blankTab) {
                            MilaHomeTabPreview()
                        } else if (bitmap != null) {
                            Image(
                                bitmap!!,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                alignment = Alignment.TopCenter
                            )
                        } else {
                            MilaIconOrb(Icons.Default.Public, size = 36.dp, iconSize = 21.dp)
                        }
                        if (tab.loading) LinearProgressIndicator(
                            progress = { tab.progress.coerceIn(0, 100) / 100f },
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)
                        )
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        pageTitle?.let {
                            Text(
                                it,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            domain,
                            fontWeight = FontWeight.Medium,
                            fontSize = 8.sp,
                            lineHeight = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isCurrent || !groupName.isNullOrBlank() || isPinned) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isCurrent) Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        "Current",
                                        Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontSize = 7.sp,
                                        lineHeight = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (!groupName.isNullOrBlank()) {
                                    TabGroupBadge(groupName, groupIconKey, groupAccent, groupOrbEnabled)
                                }
                                if (isPinned) MilaIconOrb(
                                    Icons.Default.Bookmark,
                                    contentDescription = "Pinned tab",
                                    tint = MaterialTheme.colorScheme.primary,
                                    size = 19.dp,
                                    iconSize = 11.dp
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectionMode) {
                                TabSelectionOrb(
                                    isSelected = isSelected,
                                    tint = tabActionTint,
                                    onToggleSelection = onToggleSelection
                                )
                            } else {
                                if (!isRecentlyClosed) {
                                    TabPreviewActionButton(
                                        description = if (isPinned) "Unpin tab" else "Pin tab",
                                        icon = if (isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        tint = tabActionTint,
                                        onClick = onTogglePin
                                    )
                                }
                                TabPreviewActionButton(
                                    description = if (isRecentlyClosed) "Restore closed tab" else "Close tab",
                                    icon = if (isRecentlyClosed) Icons.Default.History else Icons.Default.Close,
                                    tint = tabActionTint,
                                    onClick = onClose
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPreviewActionButton(
    description: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        MilaIconOrb(icon, tint = tint, size = 27.dp, iconSize = 14.dp)
    }
}
@Composable
private fun AddTabCard(previewSize: String, onClick: () -> Unit, animate: Boolean = true) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Match the actual tab card mode and height for this grid cell. In
        // particular, wide/tablet cells use the compact horizontal card height
        // instead of leaving a tall New tab tile beside short tab previews.
        val compactGrid = maxWidth < 260.dp
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth()
                .height(
                    (if (compactGrid) tabGridCompactCardHeightDp(previewSize)
                    else tabGridCardHeightDp(previewSize)).dp
                )
                .milaAnimateContentSize(animate)
                .semantics { contentDescription = "New tab" },
            shape = milaCorner(15.dp),
            colors = CardDefaults.cardColors(
                containerColor = blendColor(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.primary,
                    0.05f
                )
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            if (compactGrid) {
                Column(
                    Modifier.fillMaxSize().padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(milaCorner(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.26f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MilaIconOrb(Icons.Default.Add, size = 34.dp, iconSize = 19.dp)
                            Text(
                                "Open new tab",
                                fontSize = 8.sp,
                                lineHeight = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().height(28.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "New tab",
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            "Start page",
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().height(48.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TabPreviewActionButton(
                            description = "Create new tab",
                            icon = Icons.Default.Add,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onClick
                        )
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MilaIconOrb(Icons.Default.Add, size = 48.dp, iconSize = 24.dp)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "New tab",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Open a fresh page",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEditorSheet(controller: BrowserController) {
    var expandedProfilePicker by rememberSaveable(controller.profileEditorId) { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    val profileAccent = Color(
        milaPalettes[controller.profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
    )
    CompositionLocalProvider(
        LocalMilaProfileAccent provides profileAccent,
        LocalMilaProfileOrbEnabled provides controller.profileDraftIconOrbEnabled
    ) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 600.dp)
            .padding(horizontal = 20.dp)
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (controller.profileEditorId == null) "Create profile" else "Edit profile",
                modifier = Modifier.weight(1f),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                modifier = Modifier.height(30.dp).clip(CircleShape)
                    .toggleable(
                        value = controller.profileDraftIconOrbEnabled,
                        role = Role.Switch,
                        onValueChange = { controller.profileDraftIconOrbEnabled = it }
                    )
                    .semantics {
                        contentDescription = "Profile icon orb"
                        stateDescription = if (controller.profileDraftIconOrbEnabled) "On" else "Off"
                    },
                shape = CircleShape,
                color = profileAccent.copy(alpha = 0.12f),
                border = androidx.compose.foundation.BorderStroke(
                    0.8.dp,
                    profileAccent.copy(alpha = if (controller.profileDraftIconOrbEnabled) 0.62f else 0.34f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MilaIconOrb(
                        icon = profileGlyph(controller.profileDraftIconKey),
                        tint = profileAccent,
                        size = 19.dp,
                        iconSize = 11.dp,
                        orbEnabled = controller.profileDraftIconOrbEnabled
                    )
                    Text("Orbs", fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (controller.profileDraftIconOrbEnabled) "On" else "Off",
                        fontSize = 8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        BasicTextField(
            value = controller.profileDraftName,
            onValueChange = { controller.profileDraftName = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(profileAccent),
            modifier = Modifier.fillMaxWidth().height(44.dp),
            decorationBox = { innerTextField ->
                Row(
                    Modifier.fillMaxSize()
                        .clip(milaCorner(13.dp))
                        .background(profileAccent.copy(alpha = 0.075f))
                        .border(1.dp, profileAccent.copy(alpha = 0.27f), milaCorner(13.dp))
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (controller.profileDraftName.isBlank()) {
                            Text(
                                "Name",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        innerTextField()
                    }
                }
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileEditorPickerPill("Icon", "Profile icon", profileAccent, expandedProfilePicker == "icons",
                Modifier.weight(1f), leadingContent = {
                    ProfileIconMark(profileGlyph(controller.profileDraftIconKey), tint = profileAccent,
                        orbEnabled = controller.profileDraftIconOrbEnabled, size = 16.dp, iconSize = 9.dp)
                }) {
                if (expandedProfilePicker != "icons") focusManager.clearFocus()
                expandedProfilePicker = if (expandedProfilePicker == "icons") "" else "icons"
            }
            ProfileEditorPickerPill("Color", "Profile color", profileAccent, expandedProfilePicker == "colors",
                Modifier.weight(1f), leadingContent = {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(profileAccent)
                        .border(0.7.dp, profileAccent.copy(alpha = 0.78f), CircleShape))
                }) {
                if (expandedProfilePicker != "colors") focusManager.clearFocus()
                expandedProfilePicker = if (expandedProfilePicker == "colors") "" else "colors"
            }
            ProfileEditorPickerPill("Group", "Group icon", profileAccent, expandedProfilePicker == "group-icons",
                Modifier.weight(1f), leadingContent = {
                    ProfileIconMark(profileGlyph(controller.profileDraftGroupIconKey), tint = profileAccent,
                        orbEnabled = controller.profileDraftIconOrbEnabled, size = 16.dp, iconSize = 9.dp)
                }) {
                if (expandedProfilePicker != "group-icons") focusManager.clearFocus()
                expandedProfilePicker = if (expandedProfilePicker == "group-icons") "" else "group-icons"
            }
            val draftGradient = milaGradients[
                controller.profileDraftToolbarGradientIndex.coerceIn(0, milaGradients.lastIndex)
            ]
            ProfileEditorPickerPill("Gradient", "Pill gradient", profileAccent, expandedProfilePicker == "pill-gradient",
                Modifier.weight(1f), leadingContent = {
                    Box(Modifier.size(15.dp).clip(CircleShape).background(Brush.linearGradient(listOf(
                        Color(draftGradient.startColor.toInt()), Color(draftGradient.endColor.toInt())
                    ))))
                }) {
                if (expandedProfilePicker != "pill-gradient") focusManager.clearFocus()
                expandedProfilePicker = if (expandedProfilePicker == "pill-gradient") "" else "pill-gradient"
            }
        }
        AnimatedVisibility(visible = expandedProfilePicker == "icons") {
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = milaCorner(15.dp),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(0.8.dp, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Choose profile icon", fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                        color = profileAccent)
                    profileIconKeys.chunked(5).forEach { rowKeys ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically) {
                            rowKeys.forEach { key ->
                                val selected = controller.profileDraftIconKey == key
                                Box(
                                    modifier = Modifier.size(42.dp).clip(milaCorner(12.dp))
                                        .then(if (selected) Modifier.border(1.5.dp, profileAccent, milaCorner(12.dp)) else Modifier)
                                        .background(if (selected) profileAccent.copy(alpha = 0.15f) else Color.Transparent)
                                        .clickable(role = Role.Button, onClickLabel = "Choose $key profile icon") {
                                            controller.profileDraftIconKey = key
                                        }
                                        .semantics {
                                            contentDescription = "$key profile icon"
                                            this.selected = selected
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ProfileIconMark(
                                        profileGlyph(key),
                                        tint = profileAccent,
                                        orbEnabled = controller.profileDraftIconOrbEnabled,
                                        size = 25.dp,
                                        iconSize = 15.dp
                                    )
                                }
                            }
                            repeat(5 - rowKeys.size) { Spacer(Modifier.size(42.dp)) }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(visible = expandedProfilePicker == "group-icons") {
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = milaCorner(15.dp),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(0.8.dp, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Choose group icon", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = profileAccent)
                    profileIconKeys.chunked(5).forEach { rowKeys ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically) {
                            rowKeys.forEach { key ->
                                val selected = controller.profileDraftGroupIconKey == key
                                Box(
                                    modifier = Modifier.size(42.dp).clip(milaCorner(12.dp))
                                        .then(if (selected) Modifier.border(1.5.dp, profileAccent, milaCorner(12.dp)) else Modifier)
                                        .background(if (selected) profileAccent.copy(alpha = 0.15f) else Color.Transparent)
                                        .clickable(role = Role.Button, onClickLabel = "Choose $key group icon") {
                                            controller.profileDraftGroupIconKey = key
                                        }
                                        .semantics {
                                            contentDescription = "$key group icon"
                                            this.selected = selected
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ProfileIconMark(
                                        profileGlyph(key),
                                        tint = profileAccent,
                                        orbEnabled = controller.profileDraftIconOrbEnabled,
                                        size = 25.dp,
                                        iconSize = 15.dp
                                    )
                                }
                            }
                            repeat(5 - rowKeys.size) { Spacer(Modifier.size(42.dp)) }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(visible = expandedProfilePicker == "pill-gradient") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = milaCorner(14.dp),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(0.8.dp, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Omnibox loading fill",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "Pill gradient · ${milaGradients[controller.profileDraftToolbarGradientIndex.coerceIn(0, milaGradients.lastIndex)].name}",
                            fontSize = 8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        pageLoadingStyleOptions.forEach { style ->
                            FilterChip(
                                selected = controller.profileDraftOmniboxLoadingStyle == style,
                                onClick = { controller.profileDraftOmniboxLoadingStyle = style },
                                label = { Text(style, fontSize = 8.sp, maxLines = 1) },
                                modifier = Modifier.height(27.dp)
                            )
                        }
                    }
                    milaGradients.chunked(7).forEachIndexed { rowIndex, rowGradients ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowGradients.forEachIndexed { indexInRow, gradient ->
                                val index = rowIndex * 7 + indexInRow
                                val selected = controller.profileDraftToolbarGradientIndex == index
                                Box(
                                    modifier = Modifier.size(30.dp)
                                        .clickable(role = Role.Button, onClickLabel = "Choose ${gradient.name} pill gradient") {
                                            controller.profileDraftToolbarGradientIndex = index
                                        }
                                        .semantics {
                                            contentDescription = "${gradient.name} pill gradient"
                                            this.selected = selected
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier.size(22.dp).clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(
                                                Color(gradient.startColor.toInt()), Color(gradient.endColor.toInt())
                                            )))
                                            .then(
                                                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier.border(0.8.dp, profileAccent.copy(alpha = 0.28f), CircleShape)
                                            )
                                    )
                                    if (selected) {
                                        MaterialIcon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                            repeat(7 - rowGradients.size) { Spacer(Modifier.size(30.dp)) }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(visible = expandedProfilePicker == "colors") {
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = milaCorner(15.dp),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(0.8.dp, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Choose profile color", fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                            color = profileAccent)
                        Spacer(Modifier.weight(1f))
                        Text(milaPalettes[controller.profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].name,
                            fontSize = 10.sp, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    milaPalettes.chunked(5).forEachIndexed { rowIndex, rowPalettes ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            rowPalettes.forEachIndexed { indexInRow, palette ->
                                val index = rowIndex * 5 + indexInRow
                                Box(
                                    modifier = Modifier.size(42.dp).accessibleSwatch("Profile color ${palette.name}") {
                                        controller.profileDraftAccent = index
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier.size(23.dp).clip(CircleShape)
                                            .background(Color(palette.color.toInt()))
                                            .then(if (controller.profileDraftAccent == index)
                                                Modifier.border(2.dp, profileAccent, CircleShape) else Modifier),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (controller.profileDraftAccent == index) {
                                            Icon(Icons.Default.Check, null, tint = Color.White,
                                                modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                            }
                            repeat(5 - rowPalettes.size) { Spacer(Modifier.size(42.dp)) }
                        }
                    }
                }
            }
        }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = { controller.cancelProfileEditor() },
                    modifier = Modifier.size(48.dp).semantics {
                        contentDescription = "Cancel profile editing"
                    }
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(milaIconSize(18.dp))
                    )
                }
                if (LocalMilaActionLabels.current) {
                    Text("Cancel", fontSize = 8.sp, lineHeight = 9.sp)
                }
            }
            Spacer(Modifier.width(4.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = { controller.saveProfileDraft() },
                    enabled = controller.profileDraftName.isNotBlank(),
                    modifier = Modifier.size(48.dp).semantics {
                        contentDescription = "Save profile"
                    }
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(milaIconSize(19.dp))
                    )
                }
                if (LocalMilaActionLabels.current) {
                    Text("Save", fontSize = 8.sp, lineHeight = 9.sp)
                }
            }
        }
    }
    }
}


@Composable
private fun SettingsCategoryAccordion(
    title: String,
    summary: String,
    icon: ImageVector,
    expanded: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = milaCorner(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(tween(durationMillis = 210))
            .clip(shape)
            .background(
                if (expanded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
            )
            .border(
                if (expanded) 1.dp else 0.7.dp,
                if (expanded) accent.copy(alpha = 0.40f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                shape
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = "$title. $summary. ${if (expanded) "Expanded" else "Collapsed"}"
                    this.selected = expanded
                }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MilaIconOrb(icon, tint = accent, size = 32.dp, iconSize = 17.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    summary,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (expanded) {
                Box(Modifier.size(7.dp).background(accent, CircleShape))
            }
        }
        AnimatedVisibility(visible = expanded) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, bottom = 9.dp),
                shape = milaCorner(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                border = androidx.compose.foundation.BorderStroke(
                    0.6.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                )
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingCheckOption(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f))
            .border(
                0.6.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                CircleShape
            )
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onChange
            )
            .padding(start = 10.dp, end = 5.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MilaIconOrb(
            icon,
            tint = if (checked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            size = 28.dp,
            iconSize = 16.dp
        )
        Text(
            title,
            modifier = Modifier.weight(1f),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsScreen(controller: BrowserController) {
    var expandedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val searchKeyboardController = LocalSoftwareKeyboardController.current
    var showClearData by rememberSaveable { mutableStateOf(false) }
    val searchableSettingsGroups = remember {
        listOf(
            "Appearance" to listOf(
                "theme mode system light dark amoled oled black",
                "dynamic palette mila palette accent strength",
                "interface density action labels icon size corner style",
                "floating toolbar toolbar placement address label toolbar size visible toolbar actions back button home button tabs button reload button website icon",
                "app animations reduce page blur restore appearance browser layout defaults"
            ),
            "Search & home" to listOf(
                "search engine google bing duckduckgo brave provider",
                "address suggestions",
                "quick links saved pages recently visited new tab density"
            ),
            "Browsing & websites" to listOf(
                "website behavior javascript pop up windows load images",
                "tabs tab card size tab previews confirm closing tabs swipe to refresh",
                "interaction feedback haptic vibration vibrate sound profile switch touch feedback",
                "open links in apps external apps app links intent tel mailto stay in mila block apps ask before opening",
                "default browser make mila browse browser app open link handler",
                "webpage text size reader text size reader line spacing reader theme light dark"
            ),
            "Privacy & security" to listOf(
                "safe browsing protection",
                "third party cookies",
                "site permissions profile access",
                "clear browsing data history cookies cache site data downloaded files offline reading list"
            ),
            "Performance" to listOf(
                "data saver data saving image requests",
                "page cache resource reuse",
                "ad blocker block ads advertisements easylist easyprivacy trackers tracking filter lists filter refresh network performance do not track dnt privacy signal website tracking preference"
            ),
            "About" to listOf("mila browse version application information")
        )
    }
    val matchingCategories = remember(filter) {
        matchingSettingsCategories(filter, searchableSettingsGroups)
    }
    LaunchedEffect(filter, matchingCategories) {
        if (filter.isNotBlank()) {
            // Keep the open accordion in sync with the current query. A previous
            // single-match result must not remain expanded for a later multi-match
            // or no-match query.
            expandedCategory = matchingCategories.singleOrNull()
        }
    }
    LaunchedEffect(searchActive) {
        if (searchActive) {
            searchFocusRequester.requestFocus()
            searchKeyboardController?.show()
        } else {
            searchKeyboardController?.hide()
        }
    }

    BackHandler(
        enabled = (expandedCategory != null || searchActive) && controller.sheet == MilaSheet.NONE
    ) {
        if (searchActive) {
            searchActive = false
            filter = ""
        } else {
            expandedCategory = null
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader(
            title = "Settings",
            subtitle = "Five focused areas for browser settings, plus About.",
            actionIcon = Icons.Default.Search,
            actionIconDescription = "Search settings",
            onAction = {
                searchActive = !searchActive
                if (!searchActive) filter = ""
            }
        ) {
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(visible = searchActive) {
                OutlinedTextField(
                    colors = milaSearchFieldColors(),
                    value = filter,
                    onValueChange = { filter = it },
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                        .focusRequester(searchFocusRequester),
                    singleLine = true,
                    shape = CircleShape,
                    textStyle = MaterialTheme.typography.bodySmall,
                    placeholder = { Text("Search all settings", fontSize = 11.sp) },
                    leadingIcon = {
                        MilaIconOrb(Icons.Default.Search, size = 24.dp, iconSize = 13.dp)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                filter = ""
                                searchActive = false
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close settings search",
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                )
            }

            if (filter.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.66f),
                    border = androidx.compose.foundation.BorderStroke(
                        0.6.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    )
                ) {
                    Text(
                        if (matchingCategories.isEmpty()) "No matching settings"
                        else "${matchingCategories.size} matching settings areas",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            if ("Appearance" in matchingCategories) {
                SettingsCategoryAccordion(
                    title = "Appearance",
                    summary = "Theme, Mila colors, interface and toolbar layout",
                    icon = Icons.Default.Tune,
                    expanded = expandedCategory == "Appearance",
                    onClick = { expandedCategory = toggleSettingsCategory(expandedCategory, "Appearance") }
                ) {
                    AppearanceSettingsContent(controller)
                }
            }

            if ("Search & home" in matchingCategories) {
                SettingsCategoryAccordion(
                    title = "Search & home",
                    summary = "Search provider, address suggestions and New Tab content",
                    icon = Icons.Default.Search,
                    expanded = expandedCategory == "Search & home",
                    onClick = { expandedCategory = toggleSettingsCategory(expandedCategory, "Search & home") }
                ) {
                    SectionTitle("Search")
                    SettingChoice(
                        "Search engine",
                        controller.searchEngine,
                        listOf("Google", "Bing", "DuckDuckGo", "Brave"),
                        helpText = "Choose which search provider receives searches entered without a web address."
                    ) { controller.updateSearchEngine(it) }
                    SettingSwitch(
                        "Address suggestions",
                        null,
                        controller.addressSuggestionsEnabled,
                        onChange = controller::updateAddressSuggestionsEnabled,
                        helpText = "Show suggestions while editing the address or search field."
                    )
                    SectionTitle("New Tab layout")
                    SettingSwitch("Quick links", null, controller.showHomeQuickLinks, onChange = controller::updateHomeQuickLinks)
                    SettingSwitch("Saved pages", null, controller.showHomeSavedPages, onChange = controller::updateHomeSavedPages)
                    SettingSwitch("Recently visited", null, controller.showHomeRecentPages, onChange = controller::updateHomeRecentPages)
                    SettingChoice("New Tab density", controller.newTabDensity, listOf("Compact", "Comfortable")) {
                        controller.updateNewTabDensity(it)
                    }
                }
            }

            if ("Browsing & websites" in matchingCategories) {
                SettingsCategoryAccordion(
                    title = "Browsing & websites",
                    summary = "Website behavior, tabs, page text and Reader Mode",
                    icon = Icons.Default.Web,
                    expanded = expandedCategory == "Browsing & websites",
                    onClick = { expandedCategory = toggleSettingsCategory(expandedCategory, "Browsing & websites") }
                ) {
                    SectionTitle("Website content")
                    SettingSwitch(
                        "JavaScript", null, controller.websiteJavaScriptEnabled,
                        onChange = controller::updateWebsiteJavaScriptEnabled,
                        helpText = "Allow websites to execute JavaScript. Some sites may not work when disabled."
                    )
                    SettingSwitch(
                        "Pop-up windows", null, controller.popupsEnabled,
                        onChange = controller::updatePopupsEnabled,
                        helpText = "Allow websites to request opening additional windows and tabs."
                    )
                    SettingSwitch(
                        "Load images", null, controller.imagesEnabled,
                        onChange = controller::updateImagesEnabled,
                        helpText = "Allow ordinary page images to load. Turning this off blocks all network images, so it is not used as a Data Saver mode."
                    )
                    SectionTitle("App links")
                    SettingChoice(
                        "Open links in apps",
                        controller.externalAppLinkMode,
                        externalAppLinkModeOptions,
                        helpText = "Choose whether links such as mailto, tel, intent and supported app schemes can leave Mila Browse. HTTP and HTTPS links always stay in Mila Browse."
                    ) { controller.updateExternalAppLinkMode(it) }
                    SettingActionHelpRow(
                        "Default browser",
                        Icons.Default.OpenInBrowser,
                        if (controller.isDefaultBrowser) {
                            "Mila Browse is selected to open web links by default."
                        } else {
                            "Make Mila Browse the app that opens HTTP and HTTPS links."
                        }
                    ) { controller.requestDefaultBrowser() }
                    SectionTitle("Tabs & browsing")
                    SettingChoice("Tab card size", controller.tabPreviewSize, listOf("Compact", "Comfortable", "Spacious")) {
                        controller.updateTabPreviewSize(it)
                    }
                    SettingSwitch("Tab previews", null, controller.showTabPreviews, onChange = controller::setPreviews)
                    SettingSwitch("Confirm closing tabs", null, controller.confirmCloseTabs, onChange = controller::setConfirmClose)
                    SettingSwitch("Swipe to refresh", null, controller.swipeToRefreshEnabled, onChange = controller::updateSwipeToRefreshEnabled)
                    SectionTitle("Interaction feedback")
                    SettingSwitch(
                        "Haptic feedback",
                        "Vibrate for important actions such as closing tabs or profiles, clearing data and refreshing pages.",
                        controller.hapticFeedbackEnabled,
                        onChange = controller::updateHapticFeedbackEnabled
                    )
                    SettingSwitch(
                        "Profile switch sound",
                        "Play a very short, quiet click when switching between profiles.",
                        controller.profileSwitchSoundEnabled,
                        onChange = controller::updateProfileSwitchSoundEnabled
                    )
                    SectionTitle("Page text & Reader Mode")
                    SettingChoice(
                        "Webpage text size",
                        "${controller.pageTextSize}%",
                        listOf("80%", "90%", "100%", "110%", "125%", "150%")
                    ) {
                        controller.updatePageTextSize(it.removeSuffix("%").toIntOrNull() ?: 100)
                    }
                    SettingChoice(
                        "Reader text size",
                        "${controller.readerTextScale}%",
                        listOf("80%", "90%", "100%", "110%", "125%", "150%", "180%")
                    ) {
                        controller.updateReaderTextScale(it.removeSuffix("%").toIntOrNull() ?: 100)
                    }
                    SettingChoice(
                        "Reader line spacing",
                        "${controller.readerLineSpacing}%",
                        listOf("130%", "150%", "175%", "200%")
                    ) {
                        controller.updateReaderLineSpacing(it.removeSuffix("%").toIntOrNull() ?: 150)
                    }
                    SettingChoice("Reader theme", controller.readerTheme, listOf("Light", "Dark")) {
                        controller.updateReaderTheme(it)
                    }
                }
            }

            if ("Privacy & security" in matchingCategories) {
                SettingsCategoryAccordion(
                    title = "Privacy & security",
                    summary = "Cookies, browser protection and profile site access",
                    icon = Icons.Default.Security,
                    expanded = expandedCategory == "Privacy & security",
                    onClick = { expandedCategory = toggleSettingsCategory(expandedCategory, "Privacy & security") }
                ) {
                    SectionTitle("Privacy and security")
                    SettingSwitch(
                        "Safe Browsing", null, controller.safeBrowsingEnabled,
                        onChange = controller::updateSafeBrowsingEnabled,
                        helpText = "Enable WebView Safe Browsing checks where supported by the installed provider."
                    )
                    SettingSwitch(
                        "Third-party cookies", null, controller.thirdPartyCookiesEnabled,
                        onChange = controller::updateThirdPartyCookiesEnabled,
                        helpText = "Allow or block third-party cookies across the browser's profiles. The choice applies to existing pages and newly opened tabs."
                    )
                    Text(
                        "Site permissions · ${controller.activeProfile?.name ?: "Personal"}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SitePermissionsContent(controller)
                    if (!controller.privateMode) {
                        SettingActionHelpRow(
                            "Clear browsing data",
                            Icons.Default.Delete,
                            "Choose which data to remove from " + (controller.activeProfile?.name ?: "this profile") +
                                ". Site data clearing includes cookies, cache and website storage. Download removal also deletes downloaded files."
                        ) { showClearData = true }
                    }
                }
            }

            if ("Performance" in matchingCategories) {
                SettingsCategoryAccordion(
                    title = "Performance",
                    summary = "Data Saver, page cache and ad blocking",
                    icon = Icons.Default.Speed,
                    expanded = expandedCategory == "Performance",
                    onClick = { expandedCategory = toggleSettingsCategory(expandedCategory, "Performance") }
                ) {
                    SectionTitle("Data saving")
                    SettingSwitch(
                        "Data Saver",
                        null,
                        controller.dataSaverEnabled,
                        onChange = controller::updateDataSaverEnabled,
                        helpText = "Skip automatic network image requests to reduce page data. Text, CSS, JavaScript and media continue normally. This is not a compression proxy and does not rewrite website content."
                    )
                    SectionTitle("Page performance")
                    SettingSwitch(
                        "Page cache",
                        null,
                        controller.pageCacheEnabled,
                        onChange = controller::updatePageCacheEnabled,
                        helpText = "Use Android WebView's managed cache to reuse permitted page resources and speed up repeat loads. Website cache headers and expiry rules still apply."
                    )
                    SettingSwitch(
                        "Ad blocker",
                        null,
                        controller.contentBlockerEnabled,
                        onChange = controller::updateContentBlocker,
                        helpText = "Blocks matching ad and tracking requests and hides supported ad placeholders using built-in rules, EasyList and EasyPrivacy. Update lists in Profiles > More tools > Protection."
                    )
                    SettingSwitch(
                        "Do Not Track",
                        "Sends a privacy preference signal to websites.",
                        controller.doNotTrackEnabled,
                        onChange = controller::updateDoNotTrack,
                        helpText = "Sends DNT: 1 on browser-initiated page loads and exposes navigator.doNotTrack as 1 before page scripts on supported WebView versions. Sites may ignore this signal; it does not block trackers."
                    )
                }
            }

            if ("About" in matchingCategories) {
                SettingsCategoryAccordion(
                    title = "About",
                    summary = "Mila Browse version and application information",
                    icon = Icons.Default.Info,
                    expanded = expandedCategory == "About",
                    onClick = { expandedCategory = toggleSettingsCategory(expandedCategory, "About") }
                ) {
                    SectionTitle("Application")
                    SettingAction("Mila Browse", "Version ${BuildConfig.VERSION_NAME}", Icons.Default.Info) {
                        controller.notifyToast("Mila Browse ${BuildConfig.VERSION_NAME}")
                    }
                }
            }
        }
    }
    if (showClearData) {
        ClearBrowsingDataDialog(controller) { showClearData = false }
    }
}

@Composable
private fun ClearBrowsingDataDialog(
    controller: BrowserController,
    onDismiss: () -> Unit
) {
    var clearHistory by rememberSaveable { mutableStateOf(true) }
    var clearSiteData by rememberSaveable { mutableStateOf(true) }
    var clearDownloads by rememberSaveable { mutableStateOf(false) }
    var clearOfflinePages by rememberSaveable { mutableStateOf(false) }

    MilaCompactDialog(
        onDismissRequest = onDismiss,
        shape = milaCorner(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text("Clear browsing data", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SettingCheckOption("History", Icons.Default.History, clearHistory) { clearHistory = it }
                SettingCheckOption(
                    "Cookies, cache & site data",
                    Icons.Default.Security,
                    clearSiteData
                ) { clearSiteData = it }
                SettingCheckOption("Downloaded files", Icons.Default.Download, clearDownloads) {
                    clearDownloads = it
                }
                SettingCheckOption("Offline reading list", Icons.Default.Article, clearOfflinePages) {
                    clearOfflinePages = it
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = clearHistory || clearSiteData || clearDownloads || clearOfflinePages,
                shape = CircleShape,
                onClick = {
                    onDismiss()
                    controller.clearCurrentProfileBrowsingData(
                        clearHistory = clearHistory,
                        clearSiteData = clearSiteData,
                        clearDownloads = clearDownloads,
                        clearOfflinePages = clearOfflinePages
                    )
                }
            ) { Text("Clear selected") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = CircleShape) { Text("Cancel") }
        }
    )
}

@Composable
private fun AppearanceSettingsContent(controller: BrowserController) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        SectionTitle("Theme")
        SettingChoice(
            "Theme mode",
            controller.themeMode,
            milaThemeModeOptions,
            helpText = "System follows Android. Light and Dark use the standard Mila surfaces. AMOLED uses a true black app and WebView backdrop."
        ) { controller.updateThemeMode(it) }
        SettingSwitch(
            "Dynamic palette",
            "Tint app surfaces with your selected Mila palette.",
            controller.dynamicPalette,
            onChange = controller::updateDynamicPalette,
            helpText = "Dynamic palette remains available in every theme. In AMOLED mode, the main backdrop stays pure black while elevated surfaces and controls can carry a subtle palette tint."
        )

        SectionTitle("Mila palette & accent")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            milaPalettes.forEachIndexed { index, palette ->
                Box(
                    modifier = Modifier.size(46.dp).accessibleSwatch("Palette ${palette.name}") {
                        controller.setPalette(index)
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(25.dp).clip(CircleShape)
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
            "App palette · ${milaPalettes[controller.activePaletteIndex.coerceIn(0, milaPalettes.lastIndex)].name}",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SettingChoice("Accent strength", controller.accentStrength, accentStrengthOptions) {
            controller.updateAccentStrength(it)
        }

        SectionTitle("Interface")
        SettingChoice("Interface density", controller.interfaceDensity, listOf("Compact", "Comfortable")) {
            controller.updateInterfaceDensity(it)
        }
        SettingChoice("Action labels", controller.actionLabelMode, listOf("Icons only", "Small labels")) {
            controller.updateActionLabelMode(it)
        }
        SettingChoice("Icon size", controller.iconSizeMode, listOf("Small", "Standard", "Large")) {
            controller.updateIconSizeMode(it)
        }
        SettingChoice("Corner style", controller.cornerStyle, listOf("Soft", "Rounded", "Square")) {
            controller.updateCornerStyle(it)
        }

        SectionTitle("Page loading & groups")
        SettingSwitch(
            "Show group icon in omnibox",
            "Show the active tab group switcher on web pages, not on New Tab.",
            controller.showTabGroupInOmnibox,
            onChange = controller::updateShowTabGroupInOmnibox
        )

        SectionTitle("Floating toolbar")
        SettingChoice(
            "Toolbar placement",
            if (controller.toolbarPosition == "Split floating") "Split" else controller.toolbarPosition,
            listOf("Top", "Bottom", "Split")
        ) { controller.updateToolbarPosition(it) }
        SettingChoice("Address label", controller.addressDisplayMode, listOf("Page title", "Domain", "Subdomain")) {
            controller.updateAddressDisplayMode(it)
        }
        SettingChoice("Toolbar size", controller.activeToolbarDensity, listOf("Compact", "Comfortable")) {
            controller.updateToolbarDensity(it)
        }
        SectionTitle("Visible toolbar actions")
        SettingSwitch("Back button", null, controller.activeToolbarShowBack, onChange = controller::updateToolbarShowBack)
        SettingSwitch("Home button", null, controller.activeToolbarShowHome, onChange = controller::updateToolbarShowHome)
        SettingSwitch("Tabs button", null, controller.activeToolbarShowTabs, onChange = controller::updateToolbarShowTabs)
        SettingSwitch("Reload button", null, controller.activeToolbarShowReload, onChange = controller::updateToolbarShowReload)
        SettingSwitch("Website icon", null, controller.activeToolbarShowPageIcon, onChange = controller::updateToolbarShowPageIcon)

        SectionTitle("Motion & surfaces")
        SettingSwitch(
            "App animations",
            null,
            !controller.reducedMotionEnabled,
            onChange = { enabled -> controller.updateReducedMotion(!enabled) }
        )
        SettingSwitch("Reduce page blur", null, controller.reduceBlurEnabled, onChange = controller::updateReduceBlur)
        SettingAction(
            "Restore appearance & browser layout defaults",
            null,
            Icons.Default.Refresh,
            onClick = controller::restoreToolbarDefaults
        )
    }
}

@Composable
private fun ScriptsScreen(controller: BrowserController) {
    val context = LocalContext.current
    var showScriptHelp by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                var displayName = "Imported script.txt"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                }
                val mimeType = context.contentResolver.getType(uri)
                if (!isSupportedUserScriptFileName(displayName) && !isTextMimeType(mimeType)) {
                    controller.notifyToast("Choose a text or JavaScript source file")
                } else {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("The selected file could not be opened")
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var tooLarge = false
                    input.use { stream ->
                        while (true) {
                            val read = stream.read(buffer)
                            if (read < 0) break
                            if (output.size() + read > 512_000) {
                                tooLarge = true
                                break
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    val sourceBytes = output.toByteArray()
                    val looksBinary = sourceBytes.any { it == 0.toByte() }
                    if (tooLarge) {
                        controller.notifyToast("Script files must be 512 KB or smaller")
                    } else if (looksBinary) {
                        controller.notifyToast("The selected file is binary, not text source")
                    } else {
                        controller.importScript(output.toString(Charsets.UTF_8.name()), displayName, mimeType)
                    }
                }
            } catch (_: Throwable) {
                controller.notifyToast("Could not read script file")
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScreenHeader(if (controller.isScriptEditorOpen) "User script" else "User scripts", "") {
            if (controller.isScriptEditorOpen) {
                controller.isScriptEditorOpen = false
                controller.scriptEditorId = null
            } else controller.navigateToScreen(MilaScreen.BROWSER)
        }
        if (controller.isScriptEditorOpen) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = controller.scriptDraftName,
                    onValueChange = { controller.scriptDraftName = it },
                    label = { Text("Script name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = controller.scriptDraftMatch,
                    onValueChange = {
                        controller.scriptDraftMatch = it
                        if (!isValidUserScriptMatchPattern(it)) controller.scriptDraftEnabled = false
                    },
                    label = { Text("Match pattern") },
                    isError = controller.scriptDraftMatch.isNotBlank() &&
                        !isValidUserScriptMatchPattern(controller.scriptDraftMatch),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = controller.scriptDraftCode,
                    onValueChange = { controller.scriptDraftCode = it },
                    label = { Text("JavaScript") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp),
                    minLines = 14,
                    maxLines = 30,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                )
                val scriptPatternValid = isValidUserScriptMatchPattern(controller.scriptDraftMatch)
                SettingSwitch(
                    "Enabled",
                    if (scriptPatternValid) null else "Choose a valid site match pattern first",
                    controller.scriptDraftEnabled,
                    enabled = scriptPatternValid,
                    onChange = { controller.scriptDraftEnabled = it }
                )
                SettingSwitch(
                    "Allow in Private Mode",
                    null,
                    controller.scriptDraftAllowPrivate,
                    onChange = { controller.scriptDraftAllowPrivate = it }
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = { showScriptHelp = !showScriptHelp }) {
                        MilaIconOrb(
                            Icons.Default.HelpOutline,
                            tint = LocalMilaProfileAccent.current,
                            size = 29.dp,
                            iconSize = 15.dp,
                            contentDescription = "Script editor help"
                        )
                    }
                }
                if (showScriptHelp) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = milaCorner(12.dp)
                    ) {
                        Text(
                            "Use a site match such as https://example.com/* or *://*.example.com/*. Imported scripts keep their source and metadata and start disabled. Scripts can read and change matching pages.",
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            controller.isScriptEditorOpen = false
                            controller.scriptEditorId = null
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        MilaIconOrb(
                            Icons.Default.Close,
                            tint = LocalMilaProfileAccent.current,
                            size = 29.dp,
                            iconSize = 15.dp,
                            contentDescription = "Cancel script editing"
                        )
                    }
                    IconButton(
                        onClick = { controller.saveScriptDraft() },
                        enabled = scriptPatternValid,
                        modifier = Modifier.size(48.dp)
                    ) {
                        MilaIconOrb(
                            Icons.Default.Check,
                            tint = if (scriptPatternValid) LocalMilaProfileAccent.current
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 29.dp,
                            iconSize = 15.dp,
                            contentDescription = "Save script"
                        )
                    }
                }
            }
        } else {
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { controller.openScriptEditor(null) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        MilaIconOrb(
                            Icons.Default.Add,
                            tint = LocalMilaProfileAccent.current,
                            size = 29.dp,
                            iconSize = 15.dp,
                            contentDescription = "Write a user script"
                        )
                    }
                    IconButton(
                        onClick = { picker.launch(arrayOf(
                            "text/*",
                            "application/javascript",
                            "application/x-javascript",
                            "application/json",
                            "application/xml",
                            "application/yaml",
                            "application/x-yaml",
                            "application/toml"
                        )) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        MilaIconOrb(
                            Icons.Default.FileUpload,
                            tint = LocalMilaProfileAccent.current,
                            size = 29.dp,
                            iconSize = 15.dp,
                            contentDescription = "Import a user script"
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                val scopedScripts = scriptsForProfile(controller.scripts, controller.activeProfileId)
                if (scopedScripts.isEmpty()) {
                    EmptyState("No user scripts", "Write or import a script", Icons.Default.Code) { controller.openScriptEditor(null) }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                        items(scopedScripts, key = { it.id }) { script ->
                            val scopeValid = isValidUserScriptMatchPattern(script.matchPattern)
                            PageListRow(
                                title = script.name,
                                url = if (scopeValid) script.matchPattern else "No site scope — edit before enabling",
                                icon = Icons.Default.Code,
                                onClick = { controller.openScriptEditor(script) },
                                onDelete = { controller.deleteUserScript(script.id) },
                                trailingContent = {
                                    Switch(
                                        checked = script.enabled && scopeValid,
                                        enabled = scopeValid,
                                        onCheckedChange = { controller.updateUserScript(script.copy(enabled = it)) }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksScreen(controller: BrowserController) {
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
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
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
                MilaIconOrb(
                    if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                    tint = LocalMilaProfileAccent.current,
                    size = 30.dp,
                    iconSize = 16.dp,
                    contentDescription = if (searchExpanded) "Close bookmark search" else "Search bookmarks"
                )
            }
            IconButton(onClick = { showNewFolder = true }, modifier = Modifier.size(48.dp)) {
                MilaIconOrb(
                    Icons.Default.CreateNewFolder,
                    tint = LocalMilaProfileAccent.current,
                    size = 30.dp,
                    iconSize = 16.dp,
                    contentDescription = "New bookmark folder"
                )
            }
            IconButton(
                onClick = { picker.launch(arrayOf("text/html", "text/*", "application/x-netscape-bookmark")) },
                modifier = Modifier.size(48.dp)
            ) {
                MilaIconOrb(
                    Icons.Default.FileUpload,
                    tint = LocalMilaProfileAccent.current,
                    size = 30.dp,
                    iconSize = 16.dp,
                    contentDescription = "Import bookmarks"
                )
            }
            if (bookmarks.isNotEmpty()) {
                IconButton(onClick = controller::shareBookmarkExport, modifier = Modifier.size(48.dp)) {
                    MilaIconOrb(
                        Icons.Default.Share,
                        tint = LocalMilaProfileAccent.current,
                        size = 30.dp,
                        iconSize = 16.dp,
                        contentDescription = "Export bookmarks"
                    )
                }
            }
        }
        AnimatedVisibility(visible = searchExpanded && bookmarks.isNotEmpty()) {
            OutlinedTextField(
                colors = milaSearchFieldColors(),
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                placeholder = { Text("Search bookmarks", fontSize = 11.sp) },
                leadingIcon = {
                    MilaIconOrb(Icons.Default.Search, tint = LocalMilaProfileAccent.current, size = 24.dp, iconSize = 13.dp)
                }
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
                                    MilaIconOrb(
                                        Icons.Default.MoreVert,
                                        tint = LocalMilaProfileAccent.current,
                                        size = 29.dp,
                                        iconSize = 15.dp,
                                        contentDescription = "Bookmark actions"
                                    )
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
        MilaCompactDialog(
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
        MilaCompactDialog(
            onDismissRequest = { pendingBookmarkImport = null },
            title = { Text("Preview bookmark import") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Import to", fontWeight = FontWeight.Medium, fontSize = 11.sp)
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
                    Text(
                        "${uniqueImportCandidates.size} new · $duplicateImportCount duplicates",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Preview", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    if (uniqueImportCandidates.isEmpty()) {
                        Text("No new bookmarks to import.", color = MilaMuted, fontSize = 11.sp)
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
        MilaCompactDialog(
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

private fun historySectionTitle(visitedAt: Long, today: LocalDate): String {
    val date = Instant.ofEpochMilli(visitedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    return when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        date.isAfter(today.minusDays(7)) -> "Previous 7 days"
        else -> date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    }
}

private fun formatHistoryVisitTime(visitedAt: Long, today: LocalDate): String {
    val visit = Instant.ofEpochMilli(visitedAt).atZone(ZoneId.systemDefault())
    val date = visit.toLocalDate()
    val time = visit.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    return when {
        date == today -> "Today · $time"
        date == today.minusDays(1) -> "Yesterday · $time"
        else -> visit.format(DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a", Locale.getDefault()))
    }
}

@Composable
private fun HistoryVisitRow(
    item: MilaHistoryItem,
    profileAccent: Color,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember(item.id) { mutableStateOf(false) }
    val host = Uri.parse(item.url).host.orEmpty().removePrefix("www.")
    val title = item.title.trim().ifBlank { host.ifBlank { item.url } }
    val rowShape = milaCorner(15.dp)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(rowShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        profileAccent.copy(alpha = 0.15f),
                        profileAccent.copy(alpha = 0.055f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    )
                )
            )
            .border(0.8.dp, profileAccent.copy(alpha = 0.24f), rowShape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = 9.dp, end = 5.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        MilaIconOrb(Icons.Default.History, tint = profileAccent, size = 35.dp, iconSize = 17.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                host.ifBlank { item.url },
                fontSize = 8.sp,
                lineHeight = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(color = profileAccent.copy(alpha = 0.11f), shape = milaCorner(7.dp)) {
                Text(
                    formatHistoryVisitTime(item.visitedAt, LocalDate.now()),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    fontSize = 7.sp,
                    lineHeight = 9.sp,
                    color = profileAccent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(40.dp)) {
                MilaIconOrb(
                    Icons.Default.MoreVert,
                    tint = profileAccent,
                    size = 29.dp,
                    iconSize = 15.dp,
                    contentDescription = "History actions for $title"
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("Open page") },
                    leadingIcon = {
                        MilaIconOrb(Icons.Default.OpenInBrowser, tint = profileAccent, size = 25.dp, iconSize = 13.dp)
                    },
                    onClick = { menuExpanded = false; onOpen() }
                )
                DropdownMenuItem(
                    text = { Text("Remove from history") },
                    leadingIcon = {
                        MilaIconOrb(
                            Icons.Default.Delete,
                            tint = MaterialTheme.colorScheme.error,
                            size = 25.dp,
                            iconSize = 13.dp
                        )
                    },
                    onClick = { menuExpanded = false; onRemove() }
                )
            }
        }
    }
}

@Composable
private fun HistoryScreen(controller: BrowserController) {
    val history = controller.historyForCurrentProfile()
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var historyMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val visibleHistory = filterHistoryItems(history, query)
    val today = LocalDate.now()
    val groupedHistory = remember(visibleHistory, today) {
        visibleHistory.sortedByDescending { it.visitedAt }
            .groupBy { historySectionTitle(it.visitedAt, today) }.toList()
    }
    val profileAccent = LocalMilaProfileAccent.current

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScreenHeader("History", "Recent pages saved in ${controller.activeProfile?.name ?: "this profile"}") {
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { searchExpanded = !searchExpanded; if (!searchExpanded) query = "" },
                modifier = Modifier.size(42.dp)
            ) {
                MilaIconOrb(
                    if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                    tint = profileAccent,
                    size = 30.dp,
                    iconSize = 15.dp,
                    contentDescription = if (searchExpanded) "Close history search" else "Search history"
                )
            }
            Surface(
                modifier = Modifier.weight(1f),
                color = profileAccent.copy(alpha = 0.10f),
                shape = milaCorner(10.dp),
                border = androidx.compose.foundation.BorderStroke(0.7.dp, profileAccent.copy(alpha = 0.20f))
            ) {
                Text(
                    "${visibleHistory.size} ${if (visibleHistory.size == 1) "visit" else "visits"}",
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = profileAccent,
                    maxLines = 1
                )
            }
            if (history.isNotEmpty()) {
                Box {
                    IconButton(onClick = { historyMenuExpanded = true }, modifier = Modifier.size(42.dp)) {
                        MilaIconOrb(
                            Icons.Default.MoreVert,
                            tint = profileAccent,
                            size = 30.dp,
                            iconSize = 15.dp,
                            contentDescription = "History options"
                        )
                    }
                    DropdownMenu(expanded = historyMenuExpanded, onDismissRequest = { historyMenuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Clear profile history") },
                            leadingIcon = {
                                MilaIconOrb(Icons.Default.Delete, tint = MaterialTheme.colorScheme.error,
                                    size = 25.dp, iconSize = 13.dp)
                            },
                            onClick = { historyMenuExpanded = false; confirmClear = true }
                        )
                    }
                }
            }
        }
        AnimatedVisibility(visible = searchExpanded) {
            OutlinedTextField(
                colors = milaSearchFieldColors(),
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                leadingIcon = {
                    MilaIconOrb(Icons.Default.Search, tint = profileAccent, size = 25.dp, iconSize = 14.dp)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search",
                            modifier = Modifier.size(milaIconSize(16.dp)))
                    }
                },
                placeholder = { Text("Search title or address", fontSize = 11.sp) }
            )
        }
        Spacer(Modifier.height(5.dp))
        when {
            history.isEmpty() -> EmptyState(
                "No history yet", "Pages you visit in this profile will appear here.", Icons.Default.History
            ) { controller.navigateToScreen(MilaScreen.BROWSER) }
            visibleHistory.isEmpty() -> EmptyState(
                "No matching pages", "Try another page title or web address.", Icons.Default.Search
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                groupedHistory.forEach { (section, entries) ->
                    item(key = "history-section-$section") {
                        Surface(
                            modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 2.dp),
                            shape = milaCorner(9.dp),
                            color = profileAccent.copy(alpha = 0.10f),
                            border = androidx.compose.foundation.BorderStroke(0.7.dp, profileAccent.copy(alpha = 0.20f))
                        ) {
                            Text(
                                section.uppercase(Locale.ROOT),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                fontSize = 8.sp,
                                letterSpacing = 0.75.sp,
                                fontWeight = FontWeight.Bold,
                                color = profileAccent
                            )
                        }
                    }
                    items(entries, key = { it.id }) { item ->
                        HistoryVisitRow(
                            item = item,
                            profileAccent = profileAccent,
                            onOpen = { controller.openHistory(item) },
                            onRemove = { controller.removeHistoryEntry(item.id) }
                        )
                    }
                }
            }
        }
    }
    if (confirmClear) {
        MilaCompactDialog(
            onDismissRequest = { confirmClear = false },
            shape = milaCorner(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Clear this profile's history?") },
            text = {
                Text("Only this profile's browsing history is cleared.", fontSize = 12.sp)
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    controller.clearCurrentProfileHistory()
                    query = ""
                }) { Text("Clear history") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ReadingListScreen(controller: BrowserController) {
    val pages = controller.offlinePagesForCurrentProfile()
    var renamePageId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameTitle by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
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
                            MilaIconOrb(
                                Icons.Default.Share,
                                tint = LocalMilaProfileAccent.current,
                                size = 29.dp,
                                iconSize = 15.dp,
                                contentDescription = "Share offline article"
                            )
                        }
                        IconButton(onClick = {
                            renamePageId = page.id
                            renameTitle = page.title
                        }) {
                            MilaIconOrb(
                                Icons.Default.Edit,
                                tint = LocalMilaProfileAccent.current,
                                size = 29.dp,
                                iconSize = 15.dp,
                                contentDescription = "Rename offline article"
                            )
                        }
                    }
                }
            }
        }
    }
    if (renamePageId != null) {
        MilaCompactDialog(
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
private fun ReaderModeScreen(controller: BrowserController) {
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
                    leadingIcon = { MilaIconOrb(Icons.Default.Tune, size = 22.dp, iconSize = 12.dp) }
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
        MilaCompactDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("Reader controls") },
            text = { Text("A− / A+  Text size\nLine  Spacing\nLight / Dark  Reading theme", fontSize = 12.sp, lineHeight = 18.sp) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun DownloadsScreen(controller: BrowserController) {
    val context = LocalContext.current
    var selectedProfileId by rememberSaveable(controller.privateMode, controller.activeProfileId) {
        mutableStateOf(controller.activeProfileId)
    }
    val selectedProfile = controller.profiles.firstOrNull { it.id == selectedProfileId }
        ?: controller.activeProfile
    val downloads = controller.downloadsForProfileId(selectedProfile?.id ?: controller.activeProfileId)
    var notificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var notificationPermissionRequested by rememberSaveable {
        mutableStateOf(false)
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        notificationPermissionRequested = true
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val notificationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val enableDownloadNotifications = {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !notificationPermissionRequested
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            notificationSettingsLauncher.launch(
                Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
            )
        }
    }
    val profileLabel = if (controller.privateMode) "Private session" else {
        selectedProfile?.name ?: "Personal"
    }
    val downloadProfileAccent = selectedProfile?.accent?.let {
        Color(accentColorForStrength(it, controller.accentStrength))
    } ?: LocalMilaProfileAccent.current
    val downloadColorScheme = MaterialTheme.colorScheme.copy(
        primary = downloadProfileAccent,
        secondary = downloadProfileAccent,
        tertiary = downloadProfileAccent
    )
    var showAddDownload by rememberSaveable { mutableStateOf(false) }
    var manualDownloadUrl by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable(selectedProfileId, controller.privateMode) {
        mutableStateOf("All")
    }
    var downloadsSearchExpanded by rememberSaveable(selectedProfileId, controller.privateMode) {
        mutableStateOf(false)
    }
    var downloadsSearchQuery by rememberSaveable(selectedProfileId, controller.privateMode) {
        mutableStateOf("")
    }
    var newestFirst by rememberSaveable(controller.activeProfileId, controller.privateMode) {
        mutableStateOf(true)
    }
    var deletingDownload by remember { mutableStateOf<MilaDownload?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showClearCompletedConfirmation by remember { mutableStateOf(false) }
    var showQueueSettings by remember { mutableStateOf(false) }
    var priorityMenuForId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(controller.screen, controller.privateMode) {
        if (!controller.privateMode) controller.profiles.forEach { controller.refreshDownloadsForProfile(it.id) }
    }
    LaunchedEffect(controller.screen, selectedProfileId) {
        while (controller.screen == MilaScreen.DOWNLOADS) {
            if (controller.privateMode) controller.refreshDownloadProgress()
            else controller.refreshDownloadsForProfile(selectedProfile?.id ?: selectedProfileId)
            delay(750)
        }
    }
    val filtered = downloads.filter { item ->
        val matchesStatus = when (statusFilter) {
            "Active" -> item.status in setOf("Queued", "Downloading")
            "Paused" -> item.status == "Paused"
            "Complete" -> item.status == "Complete"
            "Failed" -> item.status in setOf("Failed", "Cancelled")
            else -> true
        }
        val query = downloadsSearchQuery.trim()
        val matchesQuery = query.isBlank() ||
            item.title.contains(query, ignoreCase = true) ||
            item.url.contains(query, ignoreCase = true) ||
            item.status.contains(query, ignoreCase = true)
        matchesStatus && matchesQuery
    }.let { rows ->
        if (newestFirst) rows else rows.sortedBy { it.title.lowercase() }
    }

    CompositionLocalProvider(
        LocalMilaProfileAccent provides downloadProfileAccent,
        LocalMilaProfileOrbEnabled provides (selectedProfile?.iconOrbEnabled ?: true)
    ) {
        MaterialTheme(colorScheme = downloadColorScheme) {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScreenHeader(
            title = "Downloads",
            subtitle = profileLabel,
            actionIcon = Icons.Default.Add,
            actionIconDescription = "Add download",
            onAction = { showAddDownload = true }
        ) {
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        if (!controller.privateMode) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(top = 1.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                controller.profiles.forEach { profile ->
                    val selected = profile.id == (selectedProfile?.id ?: selectedProfileId)
                    val count = controller.downloadsForProfileId(profile.id).size
                    Surface(
                        modifier = Modifier.heightIn(min = 48.dp)
                            .clip(milaCorner(13.dp))
                            .clickable {
                                selectedProfileId = profile.id
                                statusFilter = "All"
                                downloadsSearchExpanded = false
                                downloadsSearchQuery = ""
                                controller.refreshDownloadsForProfile(profile.id)
                            },
                        color = if (selected) Color(profile.accent).copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        shape = milaCorner(14.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            if (selected) 1.dp else 0.7.dp,
                            if (selected) Color(profile.accent).copy(alpha = 0.58f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
                        )
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ProfileIconMark(
                                profileGlyph(profile.iconKey),
                                tint = Color(profile.accent),
                                orbEnabled = profile.iconOrbEnabled,
                                size = 21.dp,
                                iconSize = 12.dp
                            )
                            Text(
                                profile.name,
                                modifier = Modifier.widthIn(max = 82.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                            Text(count.toString(), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (!controller.privateMode && !notificationsEnabled) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp),
                shape = milaCorner(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MilaIconOrb(
                        Icons.Default.NotificationsOff,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 25.dp,
                        iconSize = 14.dp
                    )
                    Text(
                        "Download notifications are off",
                        modifier = Modifier.weight(1f),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = enableDownloadNotifications,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = "Enable download notifications",
                            modifier = Modifier.size(milaIconSize(18.dp))
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(top = 2.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("All", "Active", "Paused", "Complete", "Failed").forEach { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { statusFilter = filter },
                    label = { Text(filter, fontSize = 10.sp) },
                    modifier = Modifier.height(48.dp)
                )
            }
            IconButton(
                onClick = {
                    downloadsSearchExpanded = !downloadsSearchExpanded
                    if (!downloadsSearchExpanded) downloadsSearchQuery = ""
                },
                modifier = Modifier.size(48.dp)
            ) {
                MilaIconOrb(
                    if (downloadsSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                    tint = downloadProfileAccent,
                    size = 30.dp,
                    iconSize = 16.dp,
                    contentDescription = if (downloadsSearchExpanded) "Close download search" else "Search downloads"
                )
            }
            IconButton(onClick = { showQueueSettings = true }, modifier = Modifier.size(48.dp)) {
                MilaIconOrb(
                    Icons.Default.Tune,
                    tint = downloadProfileAccent,
                    size = 30.dp,
                    iconSize = 16.dp,
                    contentDescription = "Download queue settings"
                )
            }
            Box {
                IconButton(onClick = { sortMenuExpanded = true }, modifier = Modifier.size(48.dp)) {
                    MilaIconOrb(
                        Icons.Default.Sort,
                        tint = downloadProfileAccent,
                        size = 30.dp,
                        iconSize = 16.dp,
                        contentDescription = "Sort downloads"
                    )
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Newest first") },
                        onClick = { newestFirst = true; sortMenuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Name A–Z") },
                        onClick = { newestFirst = false; sortMenuExpanded = false }
                    )
                    if (downloads.any { it.status == "Complete" }) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            leadingIcon = { MilaIconOrb(Icons.Default.Delete, tint = MaterialTheme.colorScheme.error, size = 25.dp, iconSize = 13.dp) },
                            text = { Text("Clear completed") },
                            onClick = {
                                sortMenuExpanded = false
                                showClearCompletedConfirmation = true
                            }
                        )
                    }
                }
            }
        }
        AnimatedVisibility(visible = downloadsSearchExpanded) {
            OutlinedTextField(
                colors = milaSearchFieldColors(),
                value = downloadsSearchQuery,
                onValueChange = { downloadsSearchQuery = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                singleLine = true,
                placeholder = { Text("Search downloads", fontSize = 10.sp) },
                leadingIcon = {
                    MilaIconOrb(Icons.Default.Search, size = 24.dp, iconSize = 13.dp)
                },
                trailingIcon = {
                    IconButton(
                        onClick = { downloadsSearchQuery = "" },
                        modifier = Modifier.size(48.dp)
                    ) {
                        MilaIconOrb(
                            Icons.Default.Close,
                            tint = downloadProfileAccent,
                            size = 26.dp,
                            iconSize = 14.dp,
                            contentDescription = "Clear download search"
                        )
                    }
                },
                textStyle = MaterialTheme.typography.bodySmall
            )
        }
        if (filtered.isEmpty()) {
            EmptyState(
                title = if (downloadsSearchQuery.isNotBlank()) "No matching downloads" else when (statusFilter) {
                    "Active" -> "No active transfers"
                    "Paused" -> "No paused transfers"
                    "Complete" -> "No completed files"
                    "Failed" -> "No failed transfers"
                    else -> "No downloads"
                },
                subtitle = if (downloadsSearchQuery.isNotBlank()) {
                    "No file name, URL or status matches “${downloadsSearchQuery.trim()}”."
                } else {
                    "Files downloaded in $profileLabel appear here."
                },
                icon = Icons.Default.Download
            ) {
                showAddDownload = true
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
            ) {
                items(filtered, key = { "${it.profileId}:${it.source}:${it.id}" }) { item ->
                    val displayName = downloadDisplayName(item.title)
                    val extensionIndex = displayName.lastIndexOf('.')
                    val hasExtension = extensionIndex > 0 && extensionIndex < displayName.lastIndex
                    val fileTitle = if (hasExtension) displayName.substring(0, extensionIndex) else displayName
                    val fileExtension = if (hasExtension) displayName.substring(extensionIndex + 1).lowercase(Locale.ROOT) else ""
                    val fileIcon = when (fileExtension) {
                        "pdf" -> Icons.Default.PictureAsPdf
                        "png", "jpg", "jpeg", "gif", "webp", "svg", "avif", "bmp", "heic" -> Icons.Default.Image
                        "mp3", "wav", "ogg", "m4a", "aac" -> Icons.Default.MusicNote
                        "zip", "gz", "7z", "rar", "tar", "bz2" -> Icons.Default.Folder
                        "html", "htm", "txt", "md", "csv", "json", "xml" -> Icons.Default.Article
                        else -> Icons.Default.Download
                    }
                    val statusAccent = when (item.status) {
                        "Complete", "Downloading" -> downloadProfileAccent
                        "Failed", "Cancelled" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val statusFill = when (item.status) {
                        "Complete", "Downloading" -> downloadProfileAccent.copy(alpha = 0.12f)
                        "Failed", "Cancelled" -> MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    }
                    val bytesSummary = if (item.totalBytes > 0L) {
                        "${formatDownloadBytes(item.downloadedBytes)} / ${formatDownloadBytes(item.totalBytes)}"
                    } else {
                        "${formatDownloadBytes(item.downloadedBytes)} downloaded"
                    }
                    val speedSummary = item.speedBytesPerSecond.takeIf { it > 0L }
                        ?.let { "${formatDownloadBytes(it)}/s" }
                    val etaSummary = item.etaMillis.takeIf { it > 0L && item.status == "Downloading" }
                        ?.let { "ETA ${formatDownloadEta(it)}" }
                    val rowShape = milaCorner(15.dp)
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(rowShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        downloadProfileAccent.copy(alpha = 0.15f),
                                        downloadProfileAccent.copy(alpha = 0.055f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                                    )
                                )
                            )
                            .border(0.8.dp, downloadProfileAccent.copy(alpha = 0.24f), rowShape)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MilaIconOrb(
                                fileIcon,
                                tint = downloadProfileAccent,
                                size = 34.dp,
                                iconSize = 17.dp,
                                contentDescription = displayName
                            )
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    fileTitle,
                                    modifier = Modifier.weight(1f, fill = false),
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (hasExtension) {
                                    Surface(
                                        color = downloadProfileAccent.copy(alpha = 0.13f),
                                        shape = milaCorner(7.dp),
                                        border = androidx.compose.foundation.BorderStroke(
                                            0.6.dp,
                                            downloadProfileAccent.copy(alpha = 0.22f)
                                        )
                                    ) {
                                        Text(
                                            ".$fileExtension",
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                            fontSize = 8.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = downloadProfileAccent,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (item.status == "Complete") {
                                IconButton(onClick = { controller.openDownload(item) }, modifier = Modifier.size(40.dp)) {
                                    MilaIconOrb(
                                        Icons.Default.OpenInBrowser,
                                        tint = downloadProfileAccent,
                                        size = 29.dp,
                                        iconSize = 15.dp,
                                        contentDescription = "Open file"
                                    )
                                }
                            }
                            if (controller.canPauseDownload(item)) {
                                IconButton(onClick = { controller.pauseDownload(item) }, modifier = Modifier.size(40.dp)) {
                                    MilaIconOrb(
                                        Icons.Default.Pause,
                                        tint = downloadProfileAccent,
                                        size = 29.dp,
                                        iconSize = 15.dp,
                                        contentDescription = "Pause transfer"
                                    )
                                }
                            }
                            if (controller.canResumeDownload(item)) {
                                IconButton(onClick = { controller.resumeDownload(item) }, modifier = Modifier.size(40.dp)) {
                                    MilaIconOrb(
                                        Icons.Default.PlayArrow,
                                        tint = downloadProfileAccent,
                                        size = 29.dp,
                                        iconSize = 15.dp,
                                        contentDescription = "Resume transfer"
                                    )
                                }
                            }
                            if (controller.canCancelDownload(item)) {
                                IconButton(onClick = { controller.cancelDownload(item) }, modifier = Modifier.size(40.dp)) {
                                    MilaIconOrb(
                                        Icons.Default.Close,
                                        tint = MaterialTheme.colorScheme.error,
                                        size = 29.dp,
                                        iconSize = 15.dp,
                                        contentDescription = "Cancel transfer"
                                    )
                                }
                            }
                            if (item.source == "fetch" && !controller.privateMode) {
                                Box {
                                    IconButton(onClick = { priorityMenuForId = item.id }, modifier = Modifier.size(40.dp)) {
                                        MilaIconOrb(
                                            Icons.Default.MoreVert,
                                            tint = downloadProfileAccent,
                                            size = 29.dp,
                                            iconSize = 15.dp,
                                            contentDescription = "Download priority"
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = priorityMenuForId == item.id,
                                        onDismissRequest = { priorityMenuForId = null }
                                    ) {
                                        listOf("High", "Normal", "Low").forEach { priority ->
                                            DropdownMenuItem(
                                                text = { Text("$priority priority") },
                                                onClick = {
                                                    controller.updateDownloadPriority(item, priority)
                                                    priorityMenuForId = null
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            if (item.status == "Failed" || item.status == "Cancelled") {
                                IconButton(onClick = { controller.retryDownload(item) }, modifier = Modifier.size(40.dp)) {
                                    MilaIconOrb(
                                        Icons.Default.Refresh,
                                        tint = downloadProfileAccent,
                                        size = 29.dp,
                                        iconSize = 15.dp,
                                        contentDescription = "Retry transfer"
                                    )
                                }
                            }
                            IconButton(onClick = { deletingDownload = item }, modifier = Modifier.size(40.dp)) {
                                MilaIconOrb(
                                    Icons.Default.Delete,
                                    tint = MaterialTheme.colorScheme.error,
                                    size = 29.dp,
                                    iconSize = 15.dp,
                                    contentDescription = "Delete download"
                                )
                            }
                        }
                        if (item.status in setOf("Downloading", "Queued", "Paused")) {
                            item.progressPercent?.let { percent ->
                                LinearProgressIndicator(
                                    progress = { percent.coerceIn(0, 100) / 100f },
                                    modifier = Modifier.fillMaxWidth().padding(start = 40.dp, end = 4.dp).height(2.dp),
                                    color = downloadProfileAccent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                            } ?: if (item.status == "Downloading") {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().padding(start = 40.dp, end = 4.dp).height(2.dp),
                                    color = downloadProfileAccent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                            } else Unit
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 40.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Surface(
                                color = statusFill,
                                shape = milaCorner(7.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.6.dp,
                                    statusAccent.copy(alpha = 0.22f)
                                )
                            ) {
                                Text(
                                    item.status,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    fontSize = 7.sp,
                                    lineHeight = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusAccent,
                                    maxLines = 1
                                )
                            }
                            Text(
                                bytesSummary,
                                modifier = Modifier.weight(1f),
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            speedSummary?.let {
                                Text(
                                    it,
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = downloadProfileAccent,
                                    maxLines = 1
                                )
                            }
                            etaSummary?.let {
                                Text(
                                    it,
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }                }
            }
        }
    }
    if (showClearCompletedConfirmation) {
        MilaCompactDialog(
            onDismissRequest = { showClearCompletedConfirmation = false },
            title = { Text("Clear completed downloads?") },
            text = {
                Text("${downloads.count { it.status == "Complete" }} completed downloads will be removed.", fontSize = 12.sp)
            },
            confirmButton = {
                TextButton(onClick = {
                    downloads.filter { it.status == "Complete" }.forEach(controller::removeDownload)
                    showClearCompletedConfirmation = false
                }) { Text("Clear completed") }
            },
            dismissButton = {
                TextButton(onClick = { showClearCompletedConfirmation = false }) { Text("Cancel") }
            }
        )
    }
    if (showAddDownload) {
        MilaCompactDialog(
            onDismissRequest = { showAddDownload = false },
            title = { Text("New download") },
            text = {
                OutlinedTextField(
                    value = manualDownloadUrl,
                    onValueChange = { manualDownloadUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://example.com/file.zip", fontSize = 11.sp) },
                    leadingIcon = {
                    MilaIconOrb(Icons.Default.Link, tint = downloadProfileAccent, size = 24.dp, iconSize = 13.dp)
                }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.addManualDownload(selectedProfile?.id ?: selectedProfileId, manualDownloadUrl)
                    manualDownloadUrl = ""
                    showAddDownload = false
                }, enabled = manualDownloadUrl.isNotBlank()) { Text("Add to queue") }
            },
            dismissButton = { TextButton(onClick = { showAddDownload = false }) { Text("Cancel") } }
        )
    }
    deletingDownload?.let { item ->
        MilaCompactDialog(
            onDismissRequest = { deletingDownload = null },
            title = { Text("Delete download?") },
            text = { Text("Delete this download and its saved file?", fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    deletingDownload = null
                    controller.removeDownload(item)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingDownload = null }) { Text("Cancel") }
            }
        )
    }
    if (showQueueSettings) {
        MilaCompactDialog(
            onDismissRequest = { showQueueSettings = false },
            title = { Text("Download manager") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Concurrent transfers", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(1, 2, 4, 5, 8).forEach { limit ->
                            FilterChip(
                                selected = controller.downloadConcurrency == limit,
                                onClick = { controller.updateDownloadConcurrency(limit) },
                                label = { Text(limit.toString(), fontSize = 11.sp) }
                            )
                        }
                    }
                    Text(
                        "Per-file acceleration · up to 16 parts when supported",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Wi-Fi only", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        Switch(
                            checked = controller.wifiOnlyDownloads,
                            onCheckedChange = controller::updateWifiOnlyDownloads
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQueueSettings = false }) { Text("Done") }
            }
        )
    }
        }
    }

private fun formatDownloadEta(millis: Long): String {
    if (millis <= 0L) return "—"
    val seconds = (millis / 1000L).coerceAtLeast(1L)
    val hours = seconds / 3600L
    val minutes = (seconds % 3600L) / 60L
    val remainingSeconds = seconds % 60L
    return when {
        hours > 0L -> String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, minutes, remainingSeconds)
        minutes > 0L -> String.format(java.util.Locale.ROOT, "%d:%02d", minutes, remainingSeconds)
        else -> "${remainingSeconds}s"
    }
}

private fun formatDownloadBytes(bytes: Long): String {
    if (bytes < 0L) return "Unknown"
    if (bytes < 1024L) return "${bytes} B"
    val units = listOf("KB", "MB", "GB", "TB")
    var amount = bytes.toDouble()
    var unitIndex = -1
    do {
        amount /= 1024.0
        unitIndex++
    } while (amount >= 1024.0 && unitIndex < units.lastIndex)
    return String.format(java.util.Locale.ROOT, "%.1f %s", amount, units[unitIndex])
}

@Composable
private fun SitePermissionsContent(controller: BrowserController) {
    val permissions = controller.sitePermissionsForCurrentProfile()
    if (permissions.isEmpty()) {
        EmptyState(
            "No site permissions",
            "Camera, microphone and location choices for this profile will appear here.",
            Icons.Default.Security
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            permissions.forEach { item ->
                PageListRow(
                    item.origin,
                    "${item.permission} · ${if (item.allowed) "Allowed" else "Blocked"}",
                    Icons.Default.Security,
                    onDelete = { controller.removeSitePermission(item.id) }
                )
            }
        }
    }
}

@Composable
private fun SitePermissionsScreen(controller: BrowserController) {
    val profileName = controller.activeProfile?.name ?: "Personal"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        ScreenHeader(
            "Site permissions",
            "Saved for $profileName. Remove a row to clear Mila's saved decision; Location is cleared by origin in WebView. Camera and microphone are Android app-level permissions and must be revoked in system Settings."
        ) {
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        SitePermissionsContent(controller)
    }
}

@Composable
private fun BrowserMenuSheet(
    controller: BrowserController,
    onNavigateToScreen: (MilaScreen) -> Unit
) {
    val canBack = controller.canNavigateBack
    val canForward = controller.activeTab?.canGoForward == true
    val openedFromProfiles = controller.sheet == MilaSheet.PROFILE_TOOLS ||
        controller.sheet == MilaSheet.TABS_TOOLS
    val openedFromTabs = controller.sheet == MilaSheet.TABS_TOOLS
    var showTranslationPicker by rememberSaveable { mutableStateOf(false) }
    var showClearData by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 520.dp)
            .padding(horizontal = 14.dp).padding(bottom = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { controller.sheet = toolsExitDestination(controller.sheet) }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = when {
                        openedFromTabs -> "Back to tabs"
                        openedFromProfiles -> "Back to profiles"
                        else -> "Back to browser"
                    }
                )
            }
            Text("More tools", modifier = Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            if (!openedFromProfiles) {
                IconButton(
                    onClick = { onNavigateToScreen(MilaScreen.SETTINGS) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(milaIconSize(18.dp))
                    )
                }
            }
        }
        if (!openedFromProfiles) {
            SectionTitle("Navigation")
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The toolbar visibility setting only controls the standalone
                // toolbar icon. Keep Back available in the navigation menu so
                // hiding that icon never removes the browser's Back command.
                CompactNavigationAction(
                    "Back",
                    Icons.AutoMirrored.Filled.ArrowBack,
                    Modifier.weight(1f),
                    enabled = canBack
                ) {
                    controller.sheet = MilaSheet.NONE
                    if (canBack) controller.goBackOrPreviousTab()
                }
                CompactNavigationAction("Forward", Icons.AutoMirrored.Filled.ArrowForward, Modifier.weight(1f)) {
                    controller.sheet = MilaSheet.NONE
                    if (canForward) controller.goForward()
                }
                CompactNavigationAction("Home", Icons.Default.Home, Modifier.weight(1f)) {
                    controller.sheet = MilaSheet.NONE
                    controller.goHome()
                }
            }
        }
        if (openedFromProfiles) {
            ProfileMoreToolsContent(controller, onNavigateToScreen)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 6.dp)
            ) {
                item(key = "tools-profile-heading", span = { GridItemSpan(maxLineSpan) }) {
                    SectionTitle(if (controller.privateMode) "Private session" else "Page tools")
                }
                item(key = "tool-desktop-site") {
                    ToolIconAction(
                        if (controller.activeDesktopSite) "Mobile site" else "Desktop site",
                        Icons.Default.Web
                    ) {
                        controller.sheet = MilaSheet.NONE
                        controller.updateDesktopSite(!controller.activeDesktopSite)
                    }
                }
                if (controller.activeTab?.loading == true) {
                    item(key = "tool-stop-loading") {
                        ToolIconAction("Stop loading", Icons.Default.Pause) {
                            controller.stopCurrentPageLoading()
                        }
                    }
                }
                item(key = "tool-translate") {
                    ToolIconAction("Translate", Icons.Default.Translate) { showTranslationPicker = true }
                }
                item(key = "tool-add-home") {
                    ToolIconAction("Add to Home", Icons.Default.AddToHomeScreen) {
                        controller.sheet = MilaSheet.NONE
                        controller.addCurrentPageToHomeScreen()
                    }
                }
                item(key = "tool-reader") {
                    ToolIconAction("Reader mode", Icons.Default.Article) {
                        controller.sheet = MilaSheet.NONE
                        controller.openReaderMode()
                    }
                }
                item(key = "tool-save-offline") {
                    ToolIconAction("Save offline", Icons.Default.Download) {
                        controller.sheet = MilaSheet.NONE
                        controller.saveCurrentPageOffline()
                    }
                }
                item(key = "tool-share") {
                    ToolIconAction("Share page", Icons.Default.Share) {
                        controller.sheet = MilaSheet.NONE
                        controller.shareCurrentPage()
                    }
                }
                item(key = "tool-save-pdf") {
                    ToolIconAction("Save as PDF", Icons.Default.PictureAsPdf) {
                        controller.sheet = MilaSheet.NONE
                        controller.saveCurrentPageAsPdf()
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
                if (controller.privateMode) {
                    item(key = "tool-private-downloads") {
                        ToolIconAction("Downloads", Icons.Default.Download) {
                            onNavigateToScreen(MilaScreen.DOWNLOADS)
                        }
                    }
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
                item(key = "tools-browser-heading", span = { GridItemSpan(maxLineSpan) }) {
                    SectionTitle("Browser")
                }
                item(key = "tool-clear-cache") {
                    ToolIconAction(
                        "Clear cache",
                        Icons.Default.Refresh,
                        helpText = "Clears the shared temporary WebView resource cache across all profiles. It does not remove cookies, browsing history or website storage."
                    ) {
                        controller.clearWebViewResourceCache()
                    }
                }
                if (!controller.privateMode) {
                    item(key = "tool-clear-data") {
                        ToolIconAction("Clear data", Icons.Default.Delete) {
                            showClearData = true
                        }
                    }
                }
            }
        }
    }
    if (showClearData) {
        ClearBrowsingDataDialog(controller) { showClearData = false }
    }
    if (showTranslationPicker) {
        MilaCompactDialog(
            onDismissRequest = { showTranslationPicker = false },
            title = { Text("Translate page") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Language", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    listOf(
                        "English" to "en", "Spanish" to "es", "French" to "fr",
                        "German" to "de", "Portuguese" to "pt", "Hindi" to "hi",
                        "Japanese" to "ja", "Chinese" to "zh"
                    ).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (label, code) ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        showTranslationPicker = false
                                        controller.sheet = MilaSheet.NONE
                                        controller.openTranslation(code)
                                    },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTranslationPicker = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun ProfileMoreToolsContent(
    controller: BrowserController,
    onNavigateToScreen: (MilaScreen) -> Unit
) {
    val groups = listOf("Scripts", "Privacy", "Saved", "Activity", "Protection", "Do Not Track")
    var expandedGroup by rememberSaveable { mutableStateOf("") }
    var categoryHelp by rememberSaveable { mutableStateOf<String?>(null) }
    val profileAccent = LocalMilaProfileAccent.current
    val currentLocale = LocalConfiguration.current.locales[0]
    val categoryHelpText = when (expandedGroup) {
        "Scripts" -> "Import, write, edit and control user scripts for this browser profile."
        "Privacy" -> "Review saved site permissions for this profile and remove individual grants."
        "Saved" -> "Open this profile's bookmarks and offline reading list, or save the current page."
        "Activity" -> "View this profile's browsing history and downloads, or stop the current page."
        "Protection" -> "Control ad blocking and choose when links are allowed to open other apps."
        "Do Not Track" -> "Send the same Do Not Track preference from General Settings across regular and Private browsing."
        else -> "Choose an important profile category to reveal its actions here."
    }
    val actions = when (expandedGroup) {
        "Scripts" -> listOf(Triple("Scripts", Icons.Default.Code) { onNavigateToScreen(MilaScreen.SCRIPTS) })
        "Privacy" -> listOf(Triple("Permissions", Icons.Default.Security) { onNavigateToScreen(MilaScreen.SITE_PERMISSIONS) })
        "Saved" -> listOf(
            Triple("Bookmarks", Icons.Default.Bookmark) { onNavigateToScreen(MilaScreen.BOOKMARKS) },
            Triple("Reading list", Icons.Default.Article) { onNavigateToScreen(MilaScreen.READING_LIST) },
            Triple("Bookmark page", Icons.Default.BookmarkBorder) {
                controller.sheet = MilaSheet.NONE
                controller.addBookmark()
            }
        )
        "Activity" -> listOf(
            Triple("History", Icons.Default.History) { onNavigateToScreen(MilaScreen.HISTORY) },
            Triple("Downloads", Icons.Default.Download) { onNavigateToScreen(MilaScreen.DOWNLOADS) },
            Triple("Stop", Icons.Default.Pause) { controller.stopCurrentPageLoading() }
        )
        "Protection" -> emptyList()
        "Do Not Track" -> emptyList()
        else -> emptyList()
    }
    val icons = mapOf(
        "Scripts" to Icons.Default.Code,
        "Privacy" to Icons.Default.Security,
        "Saved" to Icons.Default.BookmarkBorder,
        "Activity" to Icons.Default.History,
        "Protection" to Icons.Default.Security,
        "Do Not Track" to Icons.Default.VisibilityOff
    )

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                controller.activeProfile?.name ?: "Current profile",
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = { categoryHelp = if (categoryHelp == expandedGroup) null else expandedGroup },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Default.HelpOutline,
                    contentDescription = "Guide for ${expandedGroup.ifBlank { "profile tools" }}",
                    modifier = Modifier.size(milaIconSize(16.dp))
                )
            }
        }

        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            groups.chunked(2).forEach { categoryRow ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    categoryRow.forEach { group ->
                        val selected = expandedGroup == group
                        val categoryTint = profileAccent
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (selected) "Collapse $group" else "Expand $group"
                                ) {
                                    expandedGroup = if (selected) "" else group
                                    categoryHelp = null
                                }
                                .semantics {
                                    contentDescription = "$group category"
                                    this.selected = selected
                                },
                            color = categoryTint.copy(alpha = if (selected) 0.16f else 0.075f),
                            shape = CircleShape,
                            border = androidx.compose.foundation.BorderStroke(
                                if (selected) 1.dp else 0.7.dp,
                                categoryTint.copy(alpha = if (selected) 0.58f else 0.26f)
                            )
                        ) {
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MilaIconOrb(
                                    icons[group] ?: Icons.Default.Tune,
                                    tint = categoryTint,
                                    size = 19.dp,
                                    iconSize = 11.dp
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    group,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) categoryTint
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (selected) {
                                    Spacer(Modifier.width(3.dp))
                                    Box(
                                        Modifier.size(5.dp).background(categoryTint, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                    if (categoryRow.size < 2) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expandedGroup.isNotBlank() || categoryHelp == "",
            enter = if (controller.reducedMotionEnabled) EnterTransition.None
                else fadeIn(tween(130)) + slideInVertically(tween(130)) { it / 14 },
            exit = if (controller.reducedMotionEnabled) ExitTransition.None
                else fadeOut(tween(90)) + slideOutVertically(tween(90)) { it / 16 }
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = milaCorner(15.dp),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(
                    0.7.dp, profileAccent.copy(alpha = 0.22f)
                )
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (categoryHelp == expandedGroup) {
                        Surface(
                            Modifier.fillMaxWidth(),
                            color = profileAccent.copy(alpha = 0.085f),
                            shape = milaCorner(12.dp)
                        ) {
                            Row(
                                Modifier.padding(start = 9.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                MilaIconOrb(
                                    Icons.Default.HelpOutline,
                                    tint = profileAccent,
                                    size = 23.dp,
                                    iconSize = 13.dp
                                )
                                Text(
                                    categoryHelpText,
                                    Modifier.weight(1f),
                                    fontSize = 9.sp,
                                    lineHeight = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { categoryHelp = null },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Close, "Close guide", modifier = Modifier.size(milaIconSize(14.dp)))
                                }
                            }
                        }
                    }
                    if (expandedGroup == "Protection") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingSwitch(
                                "Ad blocker",
                                "Applies across regular and Private browsing.",
                                controller.contentBlockerEnabled,
                                onChange = controller::updateContentBlocker,
                                helpText = "This is the same Ad blocker switch as General Settings. It blocks matching requests and hides supported ad placeholders across browser profiles."
                            )
                            Text(
                                if (controller.adBlockListsRefreshing) "Updating filter lists…"
                                else if (controller.adBlockListsUpdatedAt > 0L) {
                                    "${controller.adBlockFilterCount} rules · updated " +
                                        java.text.SimpleDateFormat("MMM d", currentLocale)
                                            .format(java.util.Date(controller.adBlockListsUpdatedAt))
                                } else {
                                    "${controller.adBlockFilterCount} built-in rules · filter lists not downloaded yet"
                                },
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (controller.adBlockListsError.isNotBlank()) {
                                Text(
                                    controller.adBlockListsError,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (controller.privateMode) {
                                Text(
                                    "Filter lists are shared. Updates run from regular browsing.",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                SettingActionHelpRow(
                                    "Update ad filters",
                                    Icons.Default.Refresh,
                                    "Download the latest EasyList and EasyPrivacy network filters. The last saved lists remain active if an update fails."
                                ) { controller.refreshAdBlockLists() }
                            }
                            SettingChoice(
                                "Open links in apps",
                                controller.externalAppLinkMode,
                                externalAppLinkModeOptions,
                                helpText = "Choose whether app links open automatically, ask first, or are blocked. HTTP and HTTPS links remain in Mila Browse."
                            ) { controller.updateExternalAppLinkMode(it) }
                        }
                    } else if (expandedGroup == "Do Not Track") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingSwitch(
                                "Do Not Track",
                                "Applies across regular and Private browsing.",
                                controller.doNotTrackEnabled,
                                onChange = controller::updateDoNotTrack,
                                helpText = "This is the same Do Not Track switch as General Settings > Performance. It sends a privacy preference signal where supported; websites may ignore it."
                            )
                        }
                    } else if (actions.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            actions.forEach { action ->
                                ProfileToolActionRow(
                                    label = action.first,
                                    icon = action.second,
                                    enabled = action.first != "Stop" || controller.activeTab?.loading == true,
                                    tint = profileAccent,
                                    modifier = Modifier.weight(1f),
                                    onClick = action.third
                                )
                            }
                        }
                    } else if (expandedGroup.isNotBlank() && expandedGroup != "Protection" && expandedGroup != "Do Not Track") {
                        Text(
                            "No action is available for this page yet.",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileToolActionRow(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = tint
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (!enabled) disabled()
            },
        shape = CircleShape,
        color = accent.copy(alpha = if (enabled) 0.075f else 0.035f),
        border = androidx.compose.foundation.BorderStroke(
            if (enabled) 0.7.dp else 0.5.dp,
            accent.copy(alpha = if (enabled) 0.26f else 0.12f)
        )
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MilaIconOrb(
                icon,
                tint = if (enabled) accent
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                size = 20.dp,
                iconSize = 12.dp
            )
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CompactNavigationAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        border = androidx.compose.foundation.BorderStroke(
            0.7.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MilaIconOrb(
                icon,
                tint = if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                size = 21.dp,
                iconSize = 13.dp
            )
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ToolIconAction(
    label: String,
    icon: ImageVector,
    helpText: String? = null,
    onClick: () -> Unit
) {
    var helpExpanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        border = androidx.compose.foundation.BorderStroke(
            0.7.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MilaIconOrb(icon, size = 27.dp, iconSize = 15.dp)
            Text(
                label,
                modifier = Modifier.weight(1f),
                fontSize = 10.5.sp,
                lineHeight = 12.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
            if (helpText != null) {
                Box {
                    IconButton(
                        onClick = { helpExpanded = !helpExpanded },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.HelpOutline,
                            contentDescription = "$label information",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = helpExpanded,
                        onDismissRequest = { helpExpanded = false },
                        modifier = Modifier.width(248.dp)
                    ) {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                "Shared temporary WebView cache",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                helpText,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabSelectionOrb(
    isSelected: Boolean,
    tint: Color,
    onToggleSelection: () -> Unit
) {
    val checkTint = if (isSelected) tint
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
    Box(
        modifier = Modifier.size(40.dp)
            .toggleable(
                value = isSelected,
                role = Role.Checkbox,
                onValueChange = { onToggleSelection() }
            )
            .semantics {
                contentDescription = if (isSelected) "Deselect tab" else "Select tab"
            },
        contentAlignment = Alignment.Center
    ) {
        MilaIconOrb(
            Icons.Default.Check,
            tint = checkTint,
            size = 25.dp,
            iconSize = 14.dp
        )
    }
}

@Composable
private fun TabSelectionAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.height(34.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (!enabled) disabled()
            },
        shape = CircleShape,
        color = tint.copy(alpha = if (enabled) 0.075f else 0.035f),
        border = androidx.compose.foundation.BorderStroke(0.7.dp, tint.copy(alpha = if (enabled) 0.28f else 0.12f))
    ) {
        Row(Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            MilaIconOrb(icon, tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                size = 21.dp, iconSize = 12.dp)
            Text(label, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TabsManagerScreen(controller: BrowserController) {
    ProfilesSheet(controller, fullScreen = false)
}

@Composable
private fun ProfilesSheet(controller: BrowserController, fullScreen: Boolean = false) {
    var deleteConfirmation by remember { mutableStateOf<BrowserProfile?>(null) }
    var groupDialogVisible by rememberSaveable { mutableStateOf(false) }
    var groupNameDraft by rememberSaveable { mutableStateOf("") }
    var tabSearchQuery by rememberSaveable { mutableStateOf("") }
    var tabSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedGroup by rememberSaveable { mutableStateOf("All") }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var showRecentlyClosed by rememberSaveable { mutableStateOf(false) }
    var keepSelectedConfirmation by rememberSaveable { mutableStateOf(false) }
    val selectedTabIds = remember { mutableStateListOf<String>() }
    val activeProfile = controller.activeProfile
    val profileAccent = LocalMilaProfileAccent.current
    val profileTabs = controller.tabsForCurrentProfile()
    val recentlyClosed = controller.recentlyClosedForCurrentProfile()
    val groupNames = profileTabs.mapNotNull { it.groupName }.distinct().sorted()
    val selectedTabItems = profileTabs.filter { it.id in selectedTabIds }
    val bookmarkableSelectedTabCount = selectedTabItems.count { tab ->
        tab.url != "about:blank" && controller.bookmarks.none {
            it.profileId == tab.profileId && it.url == tab.url
        }
    }
    val shareableSelectedTabCount = selectedTabItems.count { tab ->
        tab.url.startsWith("http://", ignoreCase = true) ||
            tab.url.startsWith("https://", ignoreCase = true)
    }
    val canKeepSelectedTabs = selectedTabItems.isNotEmpty() &&
        selectedTabItems.size < profileTabs.size
    val hasGroupedSelectedTabs = selectedTabItems.any { it.groupName != null }
    val orderedProfileTabs = orderPinnedTabsFirst(profileTabs, controller.activeProfileId)
    val visibleTabs = if (showRecentlyClosed) {
        recentlyClosed.filter { tab -> tabSearchQuery.isBlank() || tab.title.contains(tabSearchQuery, true) || tab.url.contains(tabSearchQuery, true) }
    } else {
        filterBrowserTabs(orderedProfileTabs, tabSearchQuery, selectedGroup.takeIf { it != "All" })
    }
    val profileBounds = remember { mutableMapOf<String, Rect>() }
    val tabBounds = remember { mutableMapOf<String, Rect>() }
    BackHandler(enabled = tabSearchExpanded && (fullScreen || controller.sheet != MilaSheet.NONE)) {
        tabSearchExpanded = false
        tabSearchQuery = ""
    }
    Column(
        if (fullScreen) Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 6.dp)
        else Modifier.fillMaxWidth().heightIn(max = 420.dp)
            .padding(horizontal = 14.dp).padding(bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            if (fullScreen) {
                IconButton(
                    onClick = { controller.navigateToScreen(MilaScreen.BROWSER) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to browser",
                        modifier = Modifier.size(milaIconSize(18.dp))
                    )
                }
            }
            Text(
                if (controller.privateMode) "Private" else "Profiles",
                modifier = Modifier.weight(1f),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                IconButton(
                    onClick = {
                        tabSearchExpanded = !tabSearchExpanded
                        if (!tabSearchExpanded) tabSearchQuery = ""
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        if (tabSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = if (tabSearchExpanded) "Close tab search" else "Search tabs",
                        modifier = Modifier.size(milaIconSize(16.dp))
                    )
                }
                if (!controller.privateMode) {
                    IconButton(
                        onClick = {
                            selectionMode = !selectionMode
                            selectedTabIds.clear()
                            showRecentlyClosed = false
                        },
                        enabled = !showRecentlyClosed,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Check,
                            tint = if (selectionMode) profileAccent else MaterialTheme.colorScheme.onSurface,
                            contentDescription = if (selectionMode) "Stop selecting tabs" else "Select multiple tabs",
                            modifier = Modifier.size(milaIconSize(16.dp))
                        )
                    }
                    IconButton(
                        onClick = {
                            showRecentlyClosed = !showRecentlyClosed
                            selectedTabIds.clear()
                            selectionMode = false
                            selectedGroup = "All"
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            if (showRecentlyClosed) Icons.Default.Tab else Icons.Default.History,
                            contentDescription = if (showRecentlyClosed) "Show open tabs" else "Show recently closed tabs",
                            modifier = Modifier.size(milaIconSize(16.dp))
                        )
                    }
                    IconButton(
                        enabled = activeProfile?.let {
                            canEditProfile(it, controller.profileIsolationAvailable)
                        } == true,
                        onClick = { activeProfile?.let(controller::openProfileEditor) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit profile",
                            modifier = Modifier.size(milaIconSize(16.dp)))
                    }
                    IconButton(
                        enabled = controller.profileIsolationAvailable,
                        onClick = { controller.openProfileEditor() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add profile",
                            modifier = Modifier.size(milaIconSize(17.dp)))
                    }
                    IconButton(
                        enabled = activeProfile != null && activeProfile.let {
                            canDeleteProfile(it, controller.profiles.size)
                        },
                        onClick = { deleteConfirmation = activeProfile },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete profile",
                            modifier = Modifier.size(milaIconSize(16.dp)))
                    }
                }
                IconButton(
                    onClick = {
                        if (fullScreen) controller.sheet = MilaSheet.TABS_TOOLS
                        else controller.openProfileTools()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    MilaIconOrb(
                        icon = Icons.Default.Tune,
                        tint = profileAccent,
                        size = 24.dp,
                        iconSize = 13.dp,
                        contentDescription = "More tools"
                    )
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(44.dp).padding(top = 3.dp, bottom = 6.dp)
        ) {
            if (!controller.privateMode) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 42.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    controller.profiles.forEach { profile ->
                        val selected = profile.id == controller.activeProfileId
                        val accent = Color(profile.accent)
                        val enabled = canOpenIsolatedProfile(profile, controller.profileIsolationAvailable)
                        Surface(
                            modifier = Modifier
                                .height(36.dp)
                                .widthIn(max = 132.dp)
                                .clip(CircleShape)
                                .clickable(
                                    enabled = enabled,
                                    role = Role.Button,
                                    onClick = { controller.switchProfile(profile.id) }
                                )
                                .semantics {
                                    contentDescription = "${profile.name} profile"
                                    this.selected = selected
                                }
                                .longPressReorderTarget(profile.id, profileBounds, controller::moveProfile),
                            color = accent.copy(alpha = if (selected) 0.16f else 0.075f),
                            shape = CircleShape,
                            border = androidx.compose.foundation.BorderStroke(
                                if (selected) 1.dp else 0.7.dp,
                                accent.copy(alpha = if (selected) 0.58f else 0.26f)
                            )
                        ) {
                            Row(
                                Modifier.padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProfileIconMark(
                                    profileGlyph(profile.iconKey),
                                    tint = accent,
                                    orbEnabled = profile.iconOrbEnabled,
                                    size = 21.dp,
                                    iconSize = 12.dp
                                )
                                Text(
                                    profile.name,
                                    modifier = Modifier.widthIn(max = 82.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            TabPreviewActionButton(
                description = "New tab",
                icon = Icons.Default.Add,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                controller.sheet = MilaSheet.NONE
                controller.createTab(profileId = controller.activeProfileId)
            }
        }

        AnimatedVisibility(visible = tabSearchExpanded) {
            OutlinedTextField(
                colors = milaSearchFieldColors(),
                value = tabSearchQuery,
                onValueChange = { tabSearchQuery = it },
                modifier = Modifier.fillMaxWidth().height(44.dp).padding(bottom = 4.dp),
                singleLine = true,
                placeholder = { Text(if (showRecentlyClosed) "Search closed tabs" else "Search tabs", fontSize = 11.sp) },
                leadingIcon = {
                    MilaIconOrb(Icons.Default.Search, tint = profileAccent, size = 25.dp, iconSize = 14.dp)
                },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            tabSearchQuery = ""
                            tabSearchExpanded = false
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close tab search",
                            modifier = Modifier.size(milaIconSize(17.dp)))
                    }
                },
                textStyle = MaterialTheme.typography.bodySmall
            )
        }
        if (!showRecentlyClosed && groupNames.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                (listOf("All") + groupNames).forEach { group ->
                    FilterChip(
                        selected = selectedGroup == group,
                        onClick = { selectedGroup = group },
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (group != "All") {
                                    ProfileIconMark(
                                        profileGlyph(controller.groupIconFor(controller.activeProfileId, group)),
                                        tint = profileAccent,
                                        orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true,
                                        size = 16.dp,
                                        iconSize = 9.dp
                                    )
                                }
                                Text(group, fontSize = 10.sp)
                            }
                        }
                    )
                }
            }
        }
        if (showRecentlyClosed) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 7.dp).clip(milaCorner(15.dp))
                    .background(profileAccent.copy(alpha = 0.075f))
                    .border(0.7.dp, profileAccent.copy(alpha = 0.24f), milaCorner(15.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                MilaIconOrb(Icons.Default.History, tint = profileAccent, size = 34.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Recently closed", fontSize = 11.sp, lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Text("${visibleTabs.size} ${if (visibleTabs.size == 1) "tab" else "tabs"} available to restore",
                        fontSize = 9.sp, lineHeight = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("RESTORE", fontSize = 8.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 0.55.sp, color = profileAccent)
            }
        }
        if (selectionMode && !showRecentlyClosed) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp),
                shape = milaCorner(15.dp),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(0.7.dp, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = profileAccent, modifier = Modifier.size(milaIconSize(17.dp)))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Select tabs", fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("${selectedTabIds.size} selected · ${visibleTabs.size} shown",
                                fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(
                            onClick = {
                                val visibleIds = visibleTabs.map { it.id }
                                if (visibleIds.isNotEmpty() && visibleIds.all { it in selectedTabIds }) {
                                    selectedTabIds.removeAll(visibleIds.toSet())
                                } else visibleIds.forEach { if (it !in selectedTabIds) selectedTabIds.add(it) }
                            },
                            enabled = visibleTabs.isNotEmpty(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(if (visibleTabs.isNotEmpty() && visibleTabs.all { it.id in selectedTabIds }) "Clear all" else "Select all",
                                fontSize = 9.sp)
                        }
                        TextButton(onClick = { selectedTabIds.clear(); selectionMode = false },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp, vertical = 3.dp)) {
                            Text("Done", fontSize = 9.sp)
                        }
                    }
                    if (selectedTabIds.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!controller.privateMode) {
                                TabSelectionAction("Group", Icons.Default.Folder, profileAccent) {
                                    groupNameDraft = selectedTabItems.mapNotNull { it.groupName }
                                        .distinct().singleOrNull().orEmpty()
                                    groupDialogVisible = true
                                }
                                TabSelectionAction(
                                    "Save",
                                    Icons.Default.BookmarkBorder,
                                    profileAccent,
                                    enabled = bookmarkableSelectedTabCount > 0
                                ) {
                                    controller.bookmarkTabs(selectedTabIds.toList())
                                    selectedTabIds.clear()
                                }
                            }
                            TabSelectionAction(
                                "Share",
                                Icons.Default.Share,
                                profileAccent,
                                enabled = shareableSelectedTabCount > 0
                            ) {
                                controller.shareTabs(selectedTabIds.toList())
                                selectedTabIds.clear()
                            }
                            TabSelectionAction("Close", Icons.Default.Delete, MaterialTheme.colorScheme.error) {
                                controller.closeTabs(selectedTabIds.toList())
                                selectedTabIds.clear()
                                selectionMode = false
                            }
                            if (!controller.privateMode) {
                                TabSelectionAction(
                                    "Keep",
                                    Icons.Default.Tab,
                                    profileAccent,
                                    enabled = canKeepSelectedTabs
                                ) {
                                    keepSelectedConfirmation = true
                                }
                            }
                        }
                    }
                }
            }
        }
        if (visibleTabs.isEmpty()) {
            EmptyState(
                when {
                    showRecentlyClosed && tabSearchQuery.isNotBlank() -> "No matching closed tabs"
                    showRecentlyClosed -> "No recently closed tabs"
                    tabSearchQuery.isNotBlank() -> "No matching tabs"
                    else -> "No open tabs"
                },
                when {
                    showRecentlyClosed -> "Tabs you close in this profile will appear here for quick restoration."
                    tabSearchQuery.isNotBlank() -> "Try another page title or web address."
                    else -> "Open a new tab to start browsing."
                },
                if (showRecentlyClosed) Icons.Default.History else Icons.Default.Tab
            )
        } else {
            val tabSections: List<Pair<String?, List<BrowserTab>>> = if (showRecentlyClosed) {
                listOf(null to visibleTabs)
            } else {
                buildList {
                    val ungroupedTabs = visibleTabs.filter { it.groupName.isNullOrBlank() }
                    if (ungroupedTabs.isNotEmpty()) add(null to ungroupedTabs)
                    visibleTabs.mapNotNull { it.groupName }.distinct().forEach { name ->
                        val members = visibleTabs.filter { it.groupName == name }
                        if (members.isNotEmpty()) add(name to members)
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
                tabSections.forEach { (_, sectionTabs) ->
                    gridItems(sectionTabs, key = { it.id }) { tab ->
                        val recentlyClosedItem = showRecentlyClosed
                        TabPreviewCard(
                            tab = tab,
                            showPreview = !recentlyClosedItem && controller.showTabPreviews,
                            previewSize = controller.tabPreviewSize,
                            animate = !controller.reducedMotionEnabled,
                            onClick = {
                                if (recentlyClosedItem) {
                                    controller.reopenRecentlyClosedTab(tab.id)
                                    showRecentlyClosed = false
                                } else if (selectionMode) {
                                    if (tab.id in selectedTabIds) selectedTabIds.remove(tab.id) else selectedTabIds.add(tab.id)
                                } else controller.selectTab(tab.id)
                            },
                            onClose = {
                                if (recentlyClosedItem) controller.reopenRecentlyClosedTab(tab.id)
                                else controller.requestCloseTab(tab.id)
                            },
                            isCurrent = !recentlyClosedItem && tab.id == controller.activeTabId,
                            isPinned = !recentlyClosedItem && tab.isPinned,
                            groupName = if (recentlyClosedItem) "Closed" else tab.groupName,
                            groupIconKey = if (recentlyClosedItem || tab.groupName.isNullOrBlank()) null
                                else tab.groupIconKey ?: controller.groupIconFor(controller.activeProfileId, tab.groupName),
                            groupAccent = profileAccent,
                            groupOrbEnabled = controller.activeProfile?.iconOrbEnabled ?: true,
                            selectionMode = selectionMode,
                            isRecentlyClosed = recentlyClosedItem,
                            isSelected = tab.id in selectedTabIds,
                            onToggleSelection = {
                                if (tab.id in selectedTabIds) selectedTabIds.remove(tab.id) else selectedTabIds.add(tab.id)
                            },
                            onTogglePin = { if (!recentlyClosedItem) controller.togglePinTab(tab.id) },
                            dragModifier = if (recentlyClosedItem) Modifier else
                                Modifier.longPressReorderTarget(tab.id, tabBounds) { fromId, toId ->
                                    controller.moveTabWithinProfile(controller.activeProfileId, fromId, toId)
                                }
                        )
                    }
                }
            }
        }
    }

    if (keepSelectedConfirmation) {
        MilaCompactDialog(
            onDismissRequest = { keepSelectedConfirmation = false },
            shape = milaCorner(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    MilaIconOrb(Icons.Default.Tab, tint = profileAccent, size = 34.dp, iconSize = 18.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Keep selected tabs?", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${selectedTabItems.size} selected · ${(profileTabs.size - selectedTabItems.size).coerceAtLeast(0)} will close",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.closeOtherTabs(selectedTabIds.toList())
                        selectedTabIds.clear()
                        selectionMode = false
                        keepSelectedConfirmation = false
                    },
                    shape = CircleShape
                ) { Text("Keep selected") }
            },
            dismissButton = {
                TextButton(onClick = { keepSelectedConfirmation = false }, shape = CircleShape) {
                    Text("Cancel")
                }
            }
        )
    }
    if (groupDialogVisible) {
        MilaCompactDialog(
            onDismissRequest = { groupDialogVisible = false },
            shape = milaCorner(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    MilaIconOrb(
                        Icons.Default.Folder,
                        tint = profileAccent,
                        size = 23.dp,
                        iconSize = 12.dp
                    )
                    Text(
                        "Group selected tabs",
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f),
                        shape = CircleShape
                    ) {
                        Text(
                            "${selectedTabItems.size} selected",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (groupNames.isNotEmpty()) {
                        Text("Use an existing group", fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            groupNames.forEach { group ->
                                FilterChip(
                                    selected = groupNameDraft.trim().equals(group, ignoreCase = true),
                                    onClick = { groupNameDraft = group },
                                    label = { Text(group, fontSize = 10.sp, maxLines = 1) }
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .height(46.dp)
                            .clip(milaCorner(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                            .border(
                                0.8.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f),
                                milaCorner(12.dp)
                            )
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            MaterialIcon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = profileAccent,
                                modifier = Modifier.size(17.dp)
                            )
                            BasicTextField(
                                value = groupNameDraft,
                                onValueChange = { groupNameDraft = it.take(32) },
                                modifier = Modifier.fillMaxWidth()
                                    .semantics { contentDescription = "Group name" },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (groupNameDraft.isBlank()) {
                                            Text(
                                                "Group name",
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (hasGroupedSelectedTabs) {
                        TextButton(
                            onClick = {
                                controller.setTabGroup(selectedTabIds.toList(), null)
                                groupDialogVisible = false
                                groupNameDraft = ""
                                selectedTabIds.clear()
                                selectionMode = false
                            }
                        ) { Text("Ungroup", fontSize = 11.sp) }
                    }
                    TextButton(
                        enabled = groupNameDraft.isNotBlank(),
                        onClick = {
                            controller.setTabGroup(selectedTabIds.toList(), groupNameDraft.trim())
                            groupDialogVisible = false
                            groupNameDraft = ""
                            selectedTabIds.clear()
                            selectionMode = false
                        }
                    ) { Text("Save group", fontSize = 11.sp) }
                }
            },
            dismissButton = {
                TextButton(onClick = { groupDialogVisible = false }) {
                    Text("Cancel", fontSize = 11.sp)
                }
            }
        )
    }
    deleteConfirmation?.let { profile ->
        MilaCompactDialog(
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

@Composable
private fun SharedSheetContent(
    controller: BrowserController,
    onNavigateToScreen: (MilaScreen) -> Unit
) {
    when (controller.sheet) {
        MilaSheet.PROFILES -> ProfilesSheet(controller)
        MilaSheet.PROFILE_TOOLS, MilaSheet.TABS_TOOLS, MilaSheet.BROWSER_MENU ->
            BrowserMenuSheet(controller, onNavigateToScreen)
        MilaSheet.SITE_INFO -> SiteInfoSheet(controller)
        MilaSheet.SITE_PERMISSION -> SitePermissionSheet(controller)
        MilaSheet.CLOSE_TAB -> CloseTabSheet(controller)
        MilaSheet.FIND_IN_PAGE -> FindSheet(controller)
        MilaSheet.PAGE_CONTEXT_MENU -> PageContextMenuSheet(controller)
        MilaSheet.PROFILE_EDITOR -> ProfileEditorSheet(controller)
        MilaSheet.NONE -> Unit
    }
}



@Composable
private fun PageContextMenuSheet(controller: BrowserController) {
    val context = controller.pageContextMenu
    var expandedGroup by rememberSaveable(context?.contextId) {
        mutableStateOf(
            when {
                context?.hasLink == true -> "Link"
                context?.hasVideo == true -> "Video"
                context?.hasImage == true -> "Image"
                else -> ""
            }
        )
    }
    if (context == null) {
        LaunchedEffect(Unit) { controller.dismissPageContextMenu() }
        return
    }
    val groups = buildList {
        if (context.hasLink) add("Link")
        if (context.hasVideo) add("Video")
        if (context.hasImage) add("Image")
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Open item", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            IconButton(onClick = controller::dismissPageContextMenu) {
                Icon(Icons.Default.Close, contentDescription = "Close context menu")
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            groups.forEach { group ->
                val icon = when (group) {
                    "Link" -> Icons.Default.Link
                    "Video" -> Icons.Default.PlayArrow
                    else -> Icons.Default.Image
                }
                FilterChip(
                    selected = expandedGroup == group,
                    onClick = { expandedGroup = if (expandedGroup == group) "" else group },
                    leadingIcon = {
                        MilaIconOrb(icon, tint = MaterialTheme.colorScheme.primary, size = 22.dp, iconSize = 12.dp)
                    },
                    label = { Text(group, fontSize = 12.sp) }
                )
            }
        }
        val previewTarget = when (expandedGroup) {
            "Link" -> context.linkUrl ?: context.imageUrl
            "Video" -> context.videoUrl
            "Image" -> context.imageUrl
            else -> context.linkUrl ?: context.videoUrl ?: context.imageUrl
        }
        if (!previewTarget.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = milaCorner(12.dp)
            ) {
                Column(Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) {
                    Text(
                        context.linkLabel?.takeIf { it.isNotBlank() }
                            ?: Uri.parse(previewTarget).host.orEmpty().ifBlank { "Selected page item" },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        previewTarget,
                        fontSize = 10.sp,
                        color = MilaMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        val linkTarget = context.linkUrl ?: context.imageUrl ?: context.videoUrl
        when (expandedGroup) {
            "Link" -> {
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Open", Icons.Default.OpenInBrowser) { controller.openContextInCurrentTab() },
                        ContextMenuAction("New tab", Icons.Default.Tab) { controller.openContextInNewTab() },
                        ContextMenuAction("Background", Icons.Default.OpenInBrowser) { controller.openContextInNewTab(background = true) },
                        ContextMenuAction("Private", Icons.Default.VisibilityOff) { controller.openContextInPrivate() }
                    )
                )
                ContextMenuActionRow(
                    actions = listOfNotNull(
                        context.linkLabel?.takeIf { it.isNotBlank() }?.let {
                            ContextMenuAction("Copy text", Icons.Default.ContentCopy) {
                                controller.copyContextTextOrLink(copyText = true)
                            }
                        },
                        ContextMenuAction("Copy link", Icons.Default.ContentCopy) {
                            controller.copyContextTextOrLink()
                        },
                        ContextMenuAction("Share", Icons.Default.Share) { controller.shareContextLink() },
                        ContextMenuAction("Download", Icons.Default.Download) { controller.downloadContextResource("Link") }
                    )
                )
            }
            "Video" -> {
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Play", Icons.Default.PlayArrow) { controller.playContextVideo() },
                        ContextMenuAction("Open", Icons.Default.OpenInBrowser) { controller.openContextInCurrentTab("Video") },
                        ContextMenuAction("New tab", Icons.Default.Tab) { controller.openContextInNewTab(kind = "Video") },
                        ContextMenuAction("Background", Icons.Default.OpenInBrowser) { controller.openContextInNewTab(background = true, kind = "Video") },
                        ContextMenuAction("Private", Icons.Default.VisibilityOff) { controller.openContextInPrivate("Video") }
                    )
                )
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Copy link", Icons.Default.ContentCopy) { controller.copyContextTextOrLink(kind = "Video") },
                        ContextMenuAction("Share", Icons.Default.Share) { controller.shareContextLink("Video") },
                        ContextMenuAction("Download", Icons.Default.Download) { controller.downloadContextResource("Video") }
                    )
                )
            }
            "Image" -> {
                ContextMenuActionRow(
                    actions = listOf(
                        ContextMenuAction("Open", Icons.Default.OpenInBrowser) { controller.openContextInCurrentTab("Image") },
                        ContextMenuAction("New tab", Icons.Default.Tab) { controller.openContextInNewTab(kind = "Image") },
                        ContextMenuAction("Background", Icons.Default.OpenInBrowser) { controller.openContextInNewTab(background = true, kind = "Image") },
                        ContextMenuAction("Private", Icons.Default.VisibilityOff) { controller.openContextInPrivate("Image") },
                        ContextMenuAction("Copy link", Icons.Default.ContentCopy) { controller.copyContextTextOrLink(kind = "Image") },
                        ContextMenuAction("Share", Icons.Default.Share) { controller.shareContextLink("Image") },
                        ContextMenuAction("Download", Icons.Default.Download) { controller.downloadContextResource("Image") }
                    )
                )
            }
            else -> Text("Choose Link, Video or Image", color = MilaMuted, fontSize = 12.sp)
        }
        if (linkTarget.isNullOrBlank()) {
            Text("This item is no longer available.", color = MilaMuted, fontSize = 11.sp)
        }
    }
}

private data class ContextMenuAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
private fun ContextMenuActionRow(actions: List<ContextMenuAction>) {
    actions.chunked(2).forEach { rowActions ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            rowActions.forEach { action ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = action.onClick)
                        .semantics { contentDescription = action.label },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                    border = androidx.compose.foundation.BorderStroke(
                        0.7.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
                    )
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MilaIconOrb(action.icon, size = 26.dp, iconSize = 14.dp)
                        Text(
                            action.label,
                            modifier = Modifier.weight(1f),
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            repeat(2 - rowActions.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SiteInfoSheet(controller: BrowserController) {
    val url = controller.activeTab?.url.orEmpty()
    val secure = url.startsWith("https://")
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Site information", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            MilaIconOrb(
                if (secure) Icons.Default.Lock else Icons.Default.Web,
                tint = if (secure) Color(0xFF18864B) else Color(0xFFB36B24),
                size = 32.dp,
                iconSize = 17.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Uri.parse(url).host ?: "New tab", fontWeight = FontWeight.SemiBold)
                Text(if (secure) "Connection uses HTTPS" else "Connection isn't using HTTPS", fontSize = 12.sp, color = MilaMuted)
            }
        }
        HorizontalDivider(color = MilaStroke)
        Text("Address", fontSize = 12.sp, color = MilaMuted)
        Text(url, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (secure) {
            val certificate = controller.activeTlsCertificate
            if (certificate != null) {
                HorizontalDivider(color = MilaStroke)
                Text("Certificate", fontSize = 12.sp, color = MilaMuted)
                Text("Issued to · ${certificate.issuedTo?.dName.orEmpty()}", fontSize = 12.sp)
                Text("Issued by · ${certificate.issuedBy?.dName.orEmpty()}", fontSize = 12.sp)
                certificate.validNotAfterDate?.let {
                    Text("Valid until · ${java.text.DateFormat.getDateInstance().format(it)}", fontSize = 12.sp)
                }
            } else {
                Text("TLS certificate details are unavailable from this WebView provider.", fontSize = 11.sp, color = MilaMuted)
            }
        }
        SettingAction("Clear this site's data", "Cookies and local storage for this origin", Icons.Default.Delete) { controller.clearCurrentSiteData() }
    }
}

@Composable
private fun SitePermissionSheet(controller: BrowserController) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MilaIconOrb(Icons.Default.Security, size = 32.dp, iconSize = 17.dp)
            Spacer(Modifier.width(10.dp))
            Text("Site permission", fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
        }
        Text(
            controller.pendingPermissionOrigin,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "This site is requesting access to your " + controller.pendingPermissionDescription.lowercase() + ".",
            fontSize = 14.sp
        )
        Text(
            "Android will show its own permission request. Mila Browse only passes access to this requesting site after you approve it.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = { controller.approveSitePermission() }, modifier = Modifier.fillMaxWidth()) {
            MilaIconOrb(Icons.Default.Check, size = 22.dp, iconSize = 13.dp)
            Spacer(Modifier.width(8.dp))
            Text("Allow")
        }
        TextButton(onClick = { controller.denySitePermission() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Deny")
        }
    }
}

@Composable
private fun CloseTabSheet(controller: BrowserController) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Close tab?", fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
        Text("This closes the selected tab.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { controller.confirmCloseTab() }, modifier = Modifier.fillMaxWidth()) { Text("Close tab") }
        TextButton(onClick = { controller.cancelCloseTab() }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel") }
    }
}

@Composable
private fun FindSheet(controller: BrowserController) {
    var query by rememberSaveable { mutableStateOf(controller.findText) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Find in page", fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
        OutlinedTextField(
            colors = milaSearchFieldColors(),
            value = query,
            onValueChange = {
                query = it
                if (it.isBlank()) controller.clearFind() else controller.findOnPage(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Text to find") }
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (controller.findMatchCount == 0) "0 matches"
                else "${controller.findActiveMatchIndex} of ${controller.findMatchCount}",
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                color = MilaMuted
            )
            IconButton(onClick = controller::findPrevious, enabled = controller.findMatchCount > 0) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous match")
            }
            IconButton(onClick = controller::findNext, enabled = controller.findMatchCount > 0) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next match")
            }
            TextButton(onClick = { controller.findOnPage(query); controller.sheet = MilaSheet.NONE }) {
                Text("Find")
            }
        }
    }
}


@Composable
private fun ScreenHeader(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    actionIconDescription: String = "Action",
    onAction: (() -> Unit)? = null,
    onBack: () -> Unit
) {
    val compact = LocalMilaCompactUi.current
    val accent = LocalMilaProfileAccent.current
    val resolvedActionIcon = actionIcon ?: when (actionLabel?.lowercase()) {
        "export", "share" -> Icons.Default.Share
        "clear", "delete" -> Icons.Default.Delete
        "undo" -> Icons.Default.Undo
        "edit" -> Icons.Default.Edit
        "add" -> Icons.Default.Add
        else -> null
    }
    val resolvedActionDescription = if (actionIcon != null) actionIconDescription
        else actionLabel ?: actionIconDescription

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 56.dp else 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            MilaIconOrb(
                Icons.AutoMirrored.Filled.ArrowBack,
                tint = accent,
                size = 30.dp,
                iconSize = 16.dp,
                contentDescription = "Back"
            )
        }
        Text(
            title,
            modifier = Modifier.weight(1f),
            fontWeight = FontWeight.SemiBold,
            fontSize = if (compact) 15.sp else 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (subtitle.isNotBlank()) SettingHelpIcon(title, subtitle)
        if (resolvedActionIcon != null && onAction != null) {
            IconButton(onClick = onAction, modifier = Modifier.size(48.dp)) {
                MilaIconOrb(
                    resolvedActionIcon,
                    tint = accent,
                    size = 30.dp,
                    iconSize = 16.dp,
                    contentDescription = resolvedActionDescription
                )
            }
        }
    }
}

private fun settingIconFor(title: String): ImageVector {
    val label = title.lowercase()
    return when {
        "back" in label -> Icons.AutoMirrored.Filled.ArrowBack
        "home" in label -> Icons.Default.Home
        "tab" in label -> Icons.Default.Tab
        "reload" in label || "refresh" in label -> Icons.Default.Refresh
        "suggest" in label || "search" in label -> Icons.Default.Search
        "address" in label -> Icons.Default.Web
        "appearance" in label || "palette" in label || "accent" in label -> Icons.Default.Tune
        "reader" in label || "spacing" in label || ("text size" in label && "webpage" !in label) -> Icons.Default.Article
        "image" in label || "icon" in label || "preview" in label -> Icons.Default.Image
        "cookie" in label || "permission" in label || "safe" in label || "security" in label -> Icons.Default.Security
        "script" in label || "javascript" in label -> Icons.Default.Code
        "download" in label -> Icons.Default.Download
        "history" in label || "activity" in label -> Icons.Default.History
        "bookmark" in label || "saved" in label -> Icons.Default.Bookmark
        "blur" in label || "animation" in label || "performance" in label -> Icons.Default.Tune
        "cache" in label -> Icons.Default.Refresh
        "page" in label || "website" in label || "site" in label -> Icons.Default.Web
        "close" in label -> Icons.Default.Close
        else -> Icons.Default.Settings
    }
}

@Composable
private fun SectionTitle(title: String) {
    val compact = LocalMilaCompactUi.current
    Text(
        title.uppercase(Locale.ROOT),
        modifier = Modifier.padding(
            top = if (compact) 11.dp else 15.dp,
            bottom = if (compact) 4.dp else 6.dp,
            start = 2.dp
        ),
        fontSize = 9.sp,
        letterSpacing = 0.9.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun SettingHelpIcon(title: String, message: String?) {
    val help = message?.trim()?.takeIf { it.isNotEmpty() } ?: return
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                Icons.Default.HelpOutline,
                contentDescription = "$title help",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(milaIconSize(17.dp))
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            Column(
                Modifier.width(260.dp).padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    help,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { expanded = false },
                    modifier = Modifier.align(Alignment.End),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("Done", fontSize = 10.sp) }
            }
        }
    }
}

private fun defaultSettingHelp(title: String): String? = when (title) {
    "Theme mode" -> "System follows Android's appearance. Light and Dark force Mila Browse controls and surfaces; website pages keep their own appearance."
    "Interface density" -> "Apply Compact or Comfortable spacing across browser screens, sheets, settings and action tiles."
    "Action labels" -> "Use a small caption under each icon, or hide visual captions while keeping full spoken accessibility names."
    "Icon size" -> "Scale visible interface glyphs across browser controls, screens, cards and action rows. The 48dp touch targets remain accessible."
    "Corner style" -> "Change the corner radius used by shared controls, pills, rows, cards and the browser toolbar."
    "Dynamic palette" -> "Blend the selected Mila accent into browser surfaces. This changes the app UI, not website colors."
    "Quick links" -> "Show or hide the New Tab shortcuts to History, Tabs and Downloads. Saved pages remain in their own section."
    "Saved pages" -> "Show or hide profile bookmarks on New Tab. The list only uses the current profile's saved pages."
    "Recently visited" -> "Show or hide the recent-pages list on New Tab. It only uses the current profile's browsing history."
    "New Tab density" -> "Choose tighter spacing and smaller saved-page cards, or a more comfortable layout with larger touch targets."
    "Toolbar placement" -> "Place the address toolbar at the top, bottom or in a split floating layout."
    "Address label" -> "Choose whether the compact toolbar shows the page title, domain or full subdomain host. Editing always reveals the full address."
    "Toolbar size" -> "Choose a compact toolbar or a taller, more comfortable touch layout."
    "Back button" -> "Show or hide the Back control in the address toolbar. Android system Back remains available."
    "Home button" -> "Show or hide the Home control in the address toolbar."
    "Tabs button" -> "Show or hide the tab and profile switcher shortcut in the address toolbar."
    "Reload button" -> "Show or hide the page reload control in the address toolbar."
    "Website icon" -> "Show or hide the current website's favicon or connection icon."
    "Address suggestions" -> "Show local matches from open tabs, bookmarks and history while editing. Typed text is not sent to a search provider before you submit it."
    "Tab card size" -> "Change the size of tab cards. The same size is used across profiles."
    "Tab previews" -> "Show or hide the saved visual preview on tab cards."
    "Confirm closing tabs" -> "Ask before closing a tab, helping prevent accidental loss of an open page."
    "Swipe to refresh" -> "Refresh the current page when you pull down from the top. Normal page scrolling is preserved."
    "App animations" -> "Enable or reduce non-essential transitions in Mila Browse. This does not control animations inside every website."
    "Reduce page blur" -> "Reduce CSS blur and backdrop-filter effects where the page override can do so safely. Some site styling may change."
    "Webpage text size" -> "Set the default text zoom for web pages. Individual sites may apply their own layout and font rules."
    "Reader text size" -> "Set the default text size used by Reader Mode."
    "Reader line spacing" -> "Set the vertical spacing between lines in Reader Mode."
    "Reader theme" -> "Choose the default light or dark colors for Reader Mode."
    "Accent strength" -> "Adjust how strongly the selected palette color appears in browser controls."
    "Search engine" -> "Choose which provider receives searches you explicitly submit from the address bar."
    "Page cache" -> "Use the cache behavior managed by Android WebView. Site cache headers and expiry rules still apply."
    "Ad blocker" -> "Block matching ads and trackers using built-in network rules plus EasyList and EasyPrivacy subscriptions. Filter updates are available in Profiles > More tools > Protection."
    "Open links in apps" -> "Choose whether supported app links are opened automatically, require your approval each time, or stay blocked. Ordinary HTTP and HTTPS links always remain in Mila Browse."
    "Safe Browsing" -> "Enable the installed WebView provider's Safe Browsing checks where supported."
    "Third-party cookies" -> "Allow or block third-party cookies across the browser's profiles. The choice applies to existing pages and newly opened tabs."
    "JavaScript" -> "Allow websites to execute JavaScript. Turning it off can break sign-in, media and interactive pages."
    "Pop-up windows" -> "Allow websites to request additional windows or tabs. The browser still manages where those windows open."
    "Load images" -> "Allow ordinary page images to load. Turning this off affects all network images; it is not selective image or data compression mode."
    else -> null
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
    helpText: String? = subtitle
) {
    val compact = LocalMilaCompactUi.current
    val accent = MaterialTheme.colorScheme.primary
    val guidance = helpText?.takeIf { it.isNotBlank() } ?: defaultSettingHelp(title)
    val rowShape = milaCorner(15.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 48.dp else 52.dp)
            .clip(rowShape)
            .background(
                if (checked) {
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.18f),
                            accent.copy(alpha = 0.075f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f)
                        )
                    )
                }
            )
            .border(
                if (checked) 0.9.dp else 0.6.dp,
                if (checked) accent.copy(alpha = 0.38f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                rowShape
            )
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onChange
            )
            .padding(start = 9.dp, end = 6.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MilaIconOrb(
            settingIconFor(title),
            tint = if (checked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            size = 28.dp,
            iconSize = 16.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                title,
                fontSize = if (compact) 10.sp else 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        SettingHelpIcon(title, guidance)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SettingChoice(
    title: String,
    current: String,
    options: List<String>,
    helpText: String? = null,
    onSelect: (String) -> Unit
) {
    val compact = LocalMilaCompactUi.current
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val guidance = helpText?.takeIf { it.isNotBlank() } ?: defaultSettingHelp(title)
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f))
                .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f), CircleShape)
                .clickable(role = Role.Button) { expanded = true }
                .semantics { contentDescription = "$title, current value $current" }
                .padding(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (title == "Search engine") {
                SearchEngineMark(current, size = 19.dp)
            } else {
                MilaIconOrb(settingIconFor(title), size = 27.dp, iconSize = 15.dp)
            }
            Text(
                title,
                modifier = Modifier.weight(1f),
                fontSize = if (compact) 11.sp else 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                shape = milaCorner(8.dp),
                border = androidx.compose.foundation.BorderStroke(
                    0.6.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                )
            ) {
                Text(
                    current,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            SettingHelpIcon(title, guidance)
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = "$title options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(milaIconSize(16.dp))
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "$title option $option"
                    },
                    text = { Text(option, fontSize = 11.sp) },
                    leadingIcon = if (title == "Search engine") {
                        { SearchEngineMark(option, size = 19.dp) }
                    } else if (option == current) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    trailingIcon = if (title == "Search engine" && option == current) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        expanded = false
                        if (option != current) onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingAction(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val compact = LocalMilaCompactUi.current
    val accent = LocalMilaProfileAccent.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 48.dp else 52.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .border(
                0.6.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                CircleShape
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MilaIconOrb(icon, tint = accent, size = 29.dp, iconSize = 16.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        MilaIconOrb(
            Icons.AutoMirrored.Filled.ArrowForward,
            tint = accent,
            size = 25.dp,
            iconSize = 13.dp,
            contentDescription = "Open $title"
        )
    }
}

@Composable
private fun SettingActionHelpRow(
    title: String,
    icon: ImageVector,
    helpText: String,
    onClick: () -> Unit
) {
    val accent = LocalMilaProfileAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .border(
                0.6.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                CircleShape
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MilaIconOrb(icon, tint = accent, size = 27.dp, iconSize = 15.dp)
        Text(title, Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        SettingHelpIcon(title, helpText)
        MilaIconOrb(
            Icons.AutoMirrored.Filled.ArrowForward,
            tint = accent,
            size = 25.dp,
            iconSize = 13.dp,
            contentDescription = "Open $title"
        )
    }
}

@Composable
private fun PageListRow(
    title: String,
    url: String,
    icon: ImageVector,
    onClick: (() -> Unit)? = null,
    onDelete: (() -> Unit)?,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val compact = LocalMilaCompactUi.current
    val accent = LocalMilaProfileAccent.current
    val rowShape = milaCorner(15.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 54.dp else 60.dp)
            .clip(rowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .border(
                0.7.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                rowShape
            )
            .then(
                onClick?.let { click ->
                    Modifier.clickable(role = Role.Button, onClick = click)
                } ?: Modifier
            )
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MilaIconOrb(
            icon,
            tint = accent,
            size = 34.dp,
            iconSize = 17.dp
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = if (compact) 10.sp else 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                url,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailingContent?.invoke()
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                MilaIconOrb(
                    Icons.Default.Delete,
                    tint = MaterialTheme.colorScheme.error,
                    size = 29.dp,
                    iconSize = 15.dp,
                    contentDescription = "Remove $title"
                )
            }
        }
    }
}

@Composable
private fun EmptyState(
    title: String,
    subtitle: String,
    icon: ImageVector,
    action: (() -> Unit)? = null
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 30.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MilaIconOrb(icon, size = 48.dp, iconSize = 22.dp)
        Text(
            title,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (action != null) {
            TextButton(onClick = action, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Open", fontSize = 10.sp)
            }
        }
    }
}
