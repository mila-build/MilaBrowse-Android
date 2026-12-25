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
import androidx.compose.animation.AnimatedVisibility as ComposeAnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Shapes
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val MilaFastSheetMotionScheme = object : MotionScheme by MotionScheme.standard() {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
        tween(durationMillis = 160)
}

private val LocalMilaCompactUi = compositionLocalOf { true }
private val LocalMilaAnimationsEnabled = compositionLocalOf { false }
private val LocalMilaActionLabels = compositionLocalOf { false }
private val LocalMilaIconScale = compositionLocalOf { 0.88f }
private val LocalMilaCornerScale = compositionLocalOf { 1f }
private val LocalHistoryProfileAccent = compositionLocalOf { Color(0xFF356FCA) }
private val LocalMilaProfileAccent = compositionLocalOf { Color(0xFF356FCA) }
private val LocalMilaProfileOrbEnabled = compositionLocalOf { true }


private fun Modifier.milaButtonAction(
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
private fun MilaIconActionButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconSize: androidx.compose.ui.unit.Dp = 18.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier.size(48.dp).milaButtonAction(label, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MilaIconOrb(
            icon = icon,
            tint = LocalMilaProfileAccent.current,
            size = 30.dp,
            iconSize = iconSize,
            orbEnabled = LocalMilaProfileOrbEnabled.current,
            iconTint = tint
        )
    }
}

@Composable
private fun MilaAnimatedVisibility(
    visible: Boolean,
    enter: EnterTransition = fadeIn(tween(90)),
    exit: ExitTransition = fadeOut(tween(70)),
    content: @Composable () -> Unit
) {
    val animationsEnabled = LocalMilaAnimationsEnabled.current
    ComposeAnimatedVisibility(
        visible = visible,
        enter = if (animationsEnabled) enter else EnterTransition.None,
        exit = if (animationsEnabled) exit else ExitTransition.None
    ) {
        content()
    }
}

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
            .semantics(mergeDescendants = true) {
                contentDescription = actionLabel
                role = Role.Button
                this.selected = expanded
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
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
    milaButtonAction("Select $label", onClick = onSelect)


private fun blendColor(base: Color, accent: Color, amount: Float): Color {
    val blend = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red * (1f - blend) + accent.red * blend,
        green = base.green * (1f - blend) + accent.green * blend,
        blue = base.blue * (1f - blend) + accent.blue * blend,
        alpha = base.alpha
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val lightVariant = if (controller.dynamicPalette) blendColor(Color(0xFFF1F4F2), accent, 0.10f) else Color(0xFFF1F4F2)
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
            !suppressToolsSheetReturn
        ) {
            // A swipe-dismiss callback can switch back to Profiles while the
            // hide animation is still settling. Always retarget the same state
            // to Expanded; guarding on isVisible races that in-flight animation
            // and can leave the Profiles sheet half-dismissed or unresponsive.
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

    LaunchedEffect(controller.toastText, controller.toastActionLabel) {
        val message = controller.toastText
        if (message.isNotBlank()) {
            toastHostState.currentSnackbarData?.dismiss()
            val result = toastHostState.showSnackbar(
                message = compactToastMessage(message),
                actionLabel = controller.toastActionLabel.takeIf { it.isNotBlank() },
                withDismissAction = true,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) controller.performToastAction()
            else controller.consumeToast()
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

    val milaCornerScale = milaCornerScaleForStyle(controller.cornerStyle)
    val milaShapes = Shapes(
        extraSmall = RoundedCornerShape((12f * milaCornerScale).dp),
        small = RoundedCornerShape((16f * milaCornerScale).dp),
        medium = RoundedCornerShape((20f * milaCornerScale).dp),
        large = RoundedCornerShape((24f * milaCornerScale).dp),
        extraLarge = RoundedCornerShape((28f * milaCornerScale).dp)
    )
    MaterialTheme(colorScheme = screenScheme, shapes = milaShapes) {
        CompositionLocalProvider(
            LocalMilaCompactUi provides (controller.interfaceDensity == "Compact"),
            LocalMilaAnimationsEnabled provides !controller.reducedMotionEnabled,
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
                MilaAnimatedVisibility(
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
            MaterialTheme(motionScheme = MilaFastSheetMotionScheme) {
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

@Composable
private fun MilaFeedbackHosts(
    toastHostState: SnackbarHostState,
    snackbarHostState: SnackbarHostState,
    profileAccent: Color,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        SnackbarHost(
            hostState = toastHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 356.dp)
                .padding(horizontal = 12.dp)
                .navigationBarsPadding()
                .padding(bottom = 82.dp),
            snackbar = { data ->
                MilaFloatingFeedback(
                    message = compactToastMessage(data.visuals.message),
                    profileAccent = profileAccent,
                    actionLabel = data.visuals.actionLabel,
                    onAction = { data.performAction() },
                    onDismiss = if (data.visuals.withDismissAction) ({ data.dismiss() }) else null
                )
            }
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 356.dp)
                .padding(horizontal = 12.dp)
                .navigationBarsPadding()
                .padding(bottom = 132.dp),
            snackbar = { data ->
                MilaFloatingFeedback(
                    message = compactToastMessage(data.visuals.message),
                    profileAccent = profileAccent,
                    actionLabel = data.visuals.actionLabel,
                    onAction = { data.performAction() },
                    onDismiss = if (data.visuals.withDismissAction) ({ data.dismiss() }) else null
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
    Surface(
        modifier = Modifier.widthIn(max = 356.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 7.dp,
        border = androidx.compose.foundation.BorderStroke(0.8.dp, profileAccent.copy(alpha = 0.24f))
    ) {
        Row(
            modifier = Modifier.heightIn(min = 42.dp).padding(
                start = 12.dp, end = 5.dp, top = 4.dp, bottom = 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(profileAccent))
            Text(
                compactToastMessage(message),
                modifier = Modifier.weight(1f, fill = false),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Text(
                    actionLabel,
                    modifier = Modifier.clip(CircleShape)
                        .milaButtonAction(actionLabel, onClick = onAction)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    color = profileAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            if (onDismiss != null) {
                Box(
                    modifier = Modifier.size(30.dp).clip(CircleShape)
                        .milaButtonAction("Dismiss notification", onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun Modifier.milaAnimateContentSize(enabled: Boolean): Modifier =
    if (enabled) animateContentSize(animationSpec = tween(durationMillis = 120)) else this

@Composable
private fun OmniboxLoadingIndicator(
    progress: Float,
    style: String,
    accent: Color,
    gradient: MilaGradientPalette,
    modifier: Modifier = Modifier
) {
    // Use a stationary indeterminate segment. A continuously moving shimmer
    // adds a permanent animation clock to every loading WebView.
    val travel = 0f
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
    val refreshIndicatorColor = MaterialTheme.colorScheme.primary.toArgb()
    val refreshTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f).toArgb()
    var addressEditing by rememberSaveable(tab?.id) { mutableStateOf(false) }
    val pageFocusManager = LocalFocusManager.current

    LaunchedEffect(controller.screen) {
        if (controller.screen == MilaScreen.BROWSER) {
            // Resume only when returning from a destination screen. Tab selection
            // itself is handled by the persistent WebView host.
            controller.refreshActiveWebViewAfterOverlay()
        } else {
            controller.pauseActiveWebViewForOverlay()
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
            // The refresh container keeps ownership of a downward pull once it starts.
            // Reversing direction updates the pill until release; only the release point
            // decides whether the page reloads.
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    MilaPullRefreshLayout(
                        context = context,
                        canChildScrollUp = controller::canActiveWebViewScrollUp,
                        onRefresh = {
                            if (controller.swipeToRefreshEnabled && !controller.pageRefreshActive) {
                                controller.reload()
                            }
                        }
                    ).apply {
                        contentHost.apply {
                            clipChildren = true
                            clipToPadding = true
                            setBackgroundColor(
                                if (controller.darkMode) android.graphics.Color.rgb(17, 21, 18)
                                else android.graphics.Color.rgb(248, 250, 248)
                            )
                        }
                    }
                },
                update = { refreshLayout ->
                    val host = refreshLayout.contentHost
                    refreshLayout.isEnabled = controller.swipeToRefreshEnabled && !isNewTab
                    refreshLayout.setIndicatorColors(refreshIndicatorColor, refreshTrackColor)
                    refreshLayout.setRefreshing(controller.pageRefreshActive)
                    host.visibility = if (isBrowserScreen) android.view.View.VISIBLE else android.view.View.INVISIBLE
                    host.alpha = 1f
                    host.setBackgroundColor(controller.webSurfaceColor)
                    controller.bindWebViewHost(host, tab?.id.orEmpty(), openTabs)
                }
            )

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
            .milaAnimateContentSize(LocalMilaAnimationsEnabled.current)
            .clip(pillShape)
            .background(accent.copy(alpha = 0.08f))
            .border(1.dp, accent.copy(alpha = 0.20f), pillShape)
            .milaButtonAction("Switch profile: ${profileName}", onClick = controller::openProfiles)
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
            IconButton(onClick = controller::openBrowserMenu, modifier = Modifier.size(48.dp)) {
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
[showing lines 1-1944; pass offset to read more]