@file:Suppress("ModifierParameter")
package com.milagro.browser

import android.graphics.BitmapFactory
import android.content.ClipData
import android.content.Context
import android.content.ClipboardManager
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import android.provider.Settings as AndroidSettings
import android.os.Build
import android.Manifest
import android.speech.RecognizerIntent
import android.net.Uri
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View

import android.util.LruCache
import android.widget.EditText
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically

import androidx.compose.animation.AnimatedVisibility as ComposeAnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut


import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Movie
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
import androidx.compose.material.icons.filled.Email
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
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
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.floor
import kotlin.math.roundToInt
import java.util.Locale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val MilaFastSheetMotionScheme = object : MotionScheme by MotionScheme.standard() {
    // One lightly expressive spring profile drives every Material modal-sheet
    // movement, keeping opening, dismissal and sheet retargeting coherent.
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.92f, stiffness = MilaTokens.Motion.springStiffness)

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.92f, stiffness = MilaTokens.Motion.springStiffness)

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.92f, stiffness = MilaTokens.Motion.springStiffness)

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
        tween(durationMillis = MilaTokens.Motion.transition, easing = FastOutSlowInEasing)

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
        tween(durationMillis = MilaTokens.Motion.transition, easing = FastOutSlowInEasing)

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> =
        tween(durationMillis = MilaTokens.Motion.transition, easing = FastOutSlowInEasing)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val MilaNoMotionScheme = object : MotionScheme by MotionScheme.standard() {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = tween(durationMillis = MilaTokens.Motion.none)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = tween(durationMillis = MilaTokens.Motion.none)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = tween(durationMillis = MilaTokens.Motion.none)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = tween(durationMillis = MilaTokens.Motion.none)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = tween(durationMillis = MilaTokens.Motion.none)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = tween(durationMillis = MilaTokens.Motion.none)
}

private val LocalMilaCompactUi = compositionLocalOf { true }
private val LocalMilaActionLabels = compositionLocalOf { false }
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val LocalMilaMotionScheme = compositionLocalOf<MotionScheme> { MotionScheme.standard() }


@Composable
private fun MilaIconActionButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconSize: androidx.compose.ui.unit.Dp = MilaTokens.Space.dp18,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier.size(MilaTokens.Space.dp48).clip(CircleShape).milaButtonAction(label, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MilaIconOrb(
            icon = icon,
            tint = tint,
            size = MilaTokens.Orb.standard,
            iconSize = iconSize
        )
    }
}

@Composable
private fun MilaAnimatedVisibility(
    visible: Boolean,
    enter: EnterTransition =
        fadeIn(tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top
            ),
    exit: ExitTransition =
        fadeOut(tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing)) +
            shrinkVertically(
                animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top
            ),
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

/** Only move content for a keyboard that is actually visible. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Modifier.milaImePadding(): Modifier {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    // Only Mila Browse's own window may claim the IME inset. A keyboard opened
    // for a floating app, or a website input, must not resize Mila's layout.
    val milaOwnsKeyboard = WindowInsets.isImeVisible &&
        activity != null &&
        activity.hasWindowFocus() &&
        activity.currentFocus != null
    return if (milaOwnsKeyboard) this.imePadding() else this
}

/**
 * Regular Material action glyphs stay crisp and neutral. The profile/group
 * identity marks keep their dedicated Mila orb/halo treatment.
 */
@Composable
private fun Icon(
    imageVector: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    MaterialIcon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
    )
}

@Composable
private fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = modifier.then(Modifier.milaPressModifier(interactionSource, enabled)),
        enabled = enabled,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
private fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        ButtonDefaults.TextButtonContentPadding,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = modifier.then(Modifier.milaPressModifier(interactionSource, enabled)),
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.textButtonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.085f),
            contentColor = MaterialTheme.colorScheme.primary,
            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        ),
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
private fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier.then(Modifier.milaPressModifier(interactionSource, enabled)),
        enabled = enabled,
        leadingIcon = leadingIcon,
        interactionSource = interactionSource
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
        modifier = modifier.height(MilaTokens.Layout.Profile.pickerPillHeight).clip(milaCorner(MilaTokens.Layout.Profile.pickerPillCornerRadius))
            .semantics(mergeDescendants = true) {
                contentDescription = actionLabel
                role = Role.Button
                this.selected = expanded
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
            .milaButtonAction(actionLabel, selected = expanded, onClick = onClick),
        shape = milaCorner(MilaTokens.Layout.Profile.pickerPillCornerRadius),
        color = accent.copy(alpha = if (expanded) 0.14f else 0.065f),
        border = androidx.compose.foundation.BorderStroke(
            if (expanded) MilaTokens.Space.dp1 else MilaTokens.Space.dp0_8, accent.copy(alpha = if (expanded) 0.46f else 0.24f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = MilaTokens.Layout.Profile.pickerPillHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.pickerPillContentGap, Alignment.CenterHorizontally)
        ) {
            Box(Modifier.size(MilaTokens.Layout.Profile.pickerPillIconSlot), contentAlignment = Alignment.Center) {
                leadingContent()
            }
            Text(
                label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = MilaTokens.Type.caption,
                lineHeight = MilaTokens.Type.bodySmall,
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
    orbEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.12f),
        shape = CircleShape,
        border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_6, accent.copy(alpha = 0.25f))
    ) {
        Row(
            Modifier.padding(horizontal = MilaTokens.Space.dp6, vertical = MilaTokens.Space.dp3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp3)
        ) {
            ProfileIconMark(
                profileGlyph(groupIconKey?.takeIf { it in profileIconKeys } ?: "folder"),
                tint = accent,
                orbEnabled = orbEnabled,
                size = MilaTokens.Space.dp14,
                iconSize = MilaTokens.Space.dp8
            )
            Text(
                groupName,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = MilaTokens.Type.micro,
                lineHeight = MilaTokens.Type.microPlus,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MilaCompactDialog(
    onDismissRequest: () -> Unit,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    shape: androidx.compose.ui.graphics.Shape = milaCorner(MilaTokens.Layout.Dialog.cornerRadius),
    containerColor: Color? = null,
    titleContentColor: Color? = null,
    textContentColor: Color? = null,
    headerIcon: ImageVector? = null,
    headerIconTint: Color? = null,
    headerSupportingText: String? = null
) {
    val dialogScheme = MilaThemeFactory.profileOverlay(
        MaterialTheme.colorScheme,
        LocalMilaProfileAccent.current,
        LocalMilaSoftUi.current
    )
    val resolvedContainerColor = containerColor ?: dialogScheme.surface
    val resolvedTitleColor = titleContentColor ?: dialogScheme.onSurface
    val resolvedTextColor = textContentColor ?: dialogScheme.onSurfaceVariant
    val resolvedHeaderIconTint = headerIconTint ?: dialogScheme.primary

    MaterialTheme(
        colorScheme = dialogScheme,
        motionScheme = LocalMilaMotionScheme.current
    ) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(
            decorFitsSystemWindows = false,
            usePlatformDefaultWidth = true
        )
    ) {
        MilaDialogSurface(
            modifier = Modifier.fillMaxWidth().milaImePadding(),
            shape = shape,
            containerColor = resolvedContainerColor,
            contentColor = resolvedTitleColor
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = MilaTokens.Layout.Dialog.horizontalPadding,
                    vertical = MilaTokens.Layout.Dialog.verticalPadding
                ),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.contentGap)
            ) {
                if (title != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.headerGap)
                    ) {
                        if (headerIcon != null) {
                            MilaIconOrb(
                                icon = headerIcon,
                                tint = resolvedHeaderIconTint,
                                size = MilaTokens.Layout.Dialog.headerIconSize,
                                iconSize = MilaTokens.Layout.Dialog.headerIconGlyphSize
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)
                        ) {
                            CompositionLocalProvider(
                                LocalContentColor provides resolvedTitleColor,
                                LocalTextStyle provides MaterialTheme.typography.titleMedium.copy(
                                    color = resolvedTitleColor,
                                    fontSize = MilaTokens.Type.title,
                                    lineHeight = MilaTokens.Type.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            ) {
                                Box(Modifier.fillMaxWidth()) { title() }
                            }
                            if (!headerSupportingText.isNullOrBlank()) {
                                Text(
                                    headerSupportingText,
                                    fontSize = MilaTokens.Type.captionStrong,
                                    lineHeight = MilaTokens.Type.label,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (text != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides resolvedTextColor,
                        LocalTextStyle provides MaterialTheme.typography.bodyMedium.copy(
                            color = resolvedTextColor,
                            fontSize = MilaTokens.Type.bodySmall,
                            lineHeight = MilaTokens.Type.titleSmall
                        )
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .heightIn(max = MilaTokens.Layout.Dialog.maxContentHeight)
                                .verticalScroll(rememberScrollState())
                        ) {
                            text()
                        }
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = MilaTokens.Space.dp2)
                        .heightIn(min = MilaTokens.Layout.Dialog.dismissActionSize),
                    horizontalArrangement = Arrangement.spacedBy(
                        MilaTokens.Layout.Dialog.buttonGap,
                        Alignment.End
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MilaDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    properties: PopupProperties = PopupProperties(),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val softUi = LocalMilaSoftUi.current
    val menuScheme = MilaThemeFactory.profileOverlay(
        MaterialTheme.colorScheme,
        LocalMilaProfileAccent.current,
        softUi
    )
    val menuShape = milaCorner(MilaTokens.Space.dp16)
    MaterialTheme(
        colorScheme = menuScheme,
        motionScheme = LocalMilaMotionScheme.current
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = Modifier.border(
                MilaTokens.Layout.Dialog.borderWidth,
                menuScheme.outlineVariant.copy(alpha = if (softUi) 0.92f else 0.55f),
                menuShape
            ),
            shape = menuShape,
            containerColor = menuScheme.surface,
            shadowElevation = MilaTokens.Layout.Dialog.elevation,
            properties = properties,
            content = content
        )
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
    clip(CircleShape).milaButtonAction("Select $label", onClick = onSelect)


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MilaBrowseApp(controller: BrowserController, activity: ComponentActivity) {
    val context = LocalContext.current
    val globalPaletteAccent = milaPalettes[controller.paletteIndex.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
    val baseAccent = Color(globalPaletteAccent)
    val accent = Color(milaSoftProfileAccent(baseAccent.toArgb(), controller.accentStrength))
    val amoledTheme = controller.themeMode == "AMOLED"
    val rawScheme = MilaThemeFactory.colorScheme(
        accent = accent,
        dark = controller.darkMode,
        dynamicPalette = controller.dynamicPalette,
        amoled = amoledTheme
    )
    val scheme = if (controller.softUiEnabled) {
        MilaThemeFactory.softUi(rawScheme, controller.darkMode, amoledTheme)
    } else rawScheme
    // Apply global strength only at render time, preserving each profile's saved color.
    val profileBaseAccent = controller.activeProfile?.accent?.let(::Color) ?: accent
    val profileAccent = if (controller.privateMode || controller.activeProfile == null) accent
        else Color(milaSoftProfileAccent(profileBaseAccent.toArgb(), controller.accentStrength))
    val profileScheme = MilaThemeFactory.withAccent(scheme, profileAccent)
    val screenScheme = if (controller.screen == MilaScreen.SETTINGS) scheme else profileScheme
    val overlayScheme = MilaThemeFactory.profileOverlay(
        screenScheme,
        profileAccent,
        controller.softUiEnabled
    )
    val activeMotionScheme = if (controller.reducedMotionEnabled) {
        MilaNoMotionScheme
    } else {
        MilaFastSheetMotionScheme
    }
    // Material animates the sheet away when the controller changes the sheet.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true }
    )
    val modalSheetRequested = controller.sheet != MilaSheet.NONE &&
        controller.sheet != MilaSheet.PAGE_CONTEXT_MENU
    var keepModalSheetMounted by remember { mutableStateOf(modalSheetRequested) }
    LaunchedEffect(modalSheetRequested) {
        if (modalSheetRequested) {
            keepModalSheetMounted = true
        } else if (keepModalSheetMounted) {
            // Keep the modal composed until its exit transition completes.
            // Directly removing ModalBottomSheet on sheet = NONE skips this motion.
            runCatching { sheetState.hide() }
            keepModalSheetMounted = false
        }
    }
    val rootFocusManager = LocalFocusManager.current
    val rootKeyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(controller.sheet) {
        // Menus and sheets that do not ask for text input must not keep a
        // keyboard (or its inset gap) open over the new surface.
        if (controller.sheet != MilaSheet.NONE &&
            controller.sheet != MilaSheet.PAGE_CONTEXT_MENU &&
            controller.sheet != MilaSheet.FIND_IN_PAGE
        ) {
            rootFocusManager.clearFocus()
            rootKeyboardController?.hide()
        }
    }
    val feedbackHostState = remember { SnackbarHostState() }
    val feedbackHostContent: @Composable (Modifier) -> Unit = { hostModifier ->
        MilaFeedbackHosts(
            feedbackHostState = feedbackHostState,
            profileAccent = profileAccent,
            modifier = hostModifier
        )
    }
    var suppressToolsSheetReturn by remember { mutableStateOf(false) }
    val navigateFromToolsSheet: (MilaScreen) -> Unit = { destination ->
        suppressToolsSheetReturn = true
        // Controller navigation sets sheet = NONE. Let the single modal-sheet
        // lifecycle effect run hide() once; calling it here as well retargeted
        // the same sheet twice and produced a shrinking ghost sheet.
        controller.navigateToScreen(destination)
    }
    var previousSheet by remember { mutableStateOf(controller.sheet) }
    LaunchedEffect(controller.sheet) {
        val wasToolsSheet = previousSheet == MilaSheet.PROFILE_TOOLS ||
            previousSheet == MilaSheet.BROWSER_MENU
        val suppressReturn = suppressToolsSheetReturn
        suppressToolsSheetReturn = false
        previousSheet = controller.sheet
        // ModalBottomSheet keeps its state object after a swipe hides it. When
        // the shared Tools surface returns to Profiles, explicitly show that
        // same sheet again; otherwise the overlay stays invisibly dismissed.
        if (wasToolsSheet && controller.sheet == MilaSheet.PROFILES && !suppressReturn &&
            sheetState.currentValue != SheetValue.Expanded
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

    LaunchedEffect(controller.toastText, controller.toastActionLabel, controller.undoVersion) {
        val message = controller.toastText
        if (message.isNotBlank()) {
            val hasAction = controller.toastActionLabel.isNotBlank()
            // An Undo snackbar takes priority over plain information toasts.
            // Without this, a toast written after offerUndo hides the only way
            // to undo a delete or a closed tab.
            val showToast = hasAction ||
                (controller.pendingUndoCount == 0 && controller.warningsEnabled &&
                    shouldShowMilaFeedback(message, false))
            if (!showToast) {
                controller.consumeToast()
                return@LaunchedEffect
            }
            feedbackHostState.currentSnackbarData?.dismiss()
            val result = feedbackHostState.showSnackbar(
                message = compactToastMessage(message),
                actionLabel = controller.toastActionLabel.takeIf { it.isNotBlank() },
                withDismissAction = true,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) controller.performToastAction()
            else controller.consumeToast()
            return@LaunchedEffect
        }

        if (controller.pendingUndoCount > 0 && controller.undoMessage.isNotBlank()) {
            val displayedUndoVersion = controller.undoVersion
            feedbackHostState.currentSnackbarData?.dismiss()
            val result = feedbackHostState.showSnackbar(
                message = controller.undoMessage,
                actionLabel = "Undo",
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) controller.undoLastAction()
            else if (controller.undoVersion == displayedUndoVersion) {
                controller.commitPendingUndoActions()
            }
        }
    }

    LaunchedEffect(controller.darkMode, controller.themeMode, screenScheme.background) {
        // Compose surfaces, native system bars and WebView backing pixels share
        // the same canonical color roles. Re-run for AMOLED as well as Light/Dark.
        controller.setWebSurfaceColor(
            resolveMilaSurfaceColor(
                themeMode = controller.themeMode,
                systemIsDark = controller.darkMode,
                dynamicPalette = controller.dynamicPalette,
                accent = accent,
                softUi = controller.softUiEnabled
            )
        )
        activity.window.statusBarColor = screenScheme.background.toArgb()
        activity.window.navigationBarColor = screenScheme.background.toArgb()
        androidx.core.view.WindowInsetsControllerCompat(
            activity.window,
            activity.window.decorView
        ).apply {
            isAppearanceLightStatusBars = !controller.darkMode
            isAppearanceLightNavigationBars = !controller.darkMode
        }
    }

    val baseCornerScale = milaCornerScaleForStyle(controller.cornerStyle)
    val milaCornerScale = if (controller.softUiEnabled) baseCornerScale * 1.08f else baseCornerScale
    val milaShapes = MilaTokens.Shape.material(milaCornerScale)
    MaterialTheme(
        colorScheme = screenScheme,
        shapes = milaShapes,
        motionScheme = activeMotionScheme
    ) {
        CompositionLocalProvider(
            LocalMilaCompactUi provides (controller.interfaceDensity == "Compact"),
            LocalMilaUiDensity provides controller.interfaceDensity,
            LocalMilaAnimationsEnabled provides !controller.reducedMotionEnabled,
            LocalMilaActionLabels provides (controller.actionLabelMode == "Small labels"),
            LocalMilaIconScale provides milaIconScaleForMode(controller.iconSizeMode),
            LocalMilaCornerScale provides milaCornerScale,
            LocalMilaProfileAccent provides profileAccent,
            LocalMilaMotionScheme provides activeMotionScheme,
            LocalMilaIconOrbEnabled provides (controller.activeProfile?.iconOrbEnabled ?: true),
            LocalMilaSoftUi provides controller.softUiEnabled,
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
                MilaTokens.Space.dp24
            } else {
                MilaTokens.Space.dp0
            }
            // The browser page handles IME inside its toolbar/New Tab surface. Keeping
            // root IME padding off the WebView avoids resizing and relaying out heavy
            // pages on every keyboard animation frame.
            val browserRootModifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = fallbackStatusBarPadding)
                .navigationBarsPadding()
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = browserRootModifier) {
                // Keep BrowserScreen composed underneath app destinations so its
                // AndroidView/WebView host is not recreated when routes change.
                BrowserScreen(controller)
                AnimatedContent(
                    targetState = controller.screen,
                    transitionSpec = {
                        if (controller.reducedMotionEnabled) {
                            (EnterTransition.None togetherWith ExitTransition.None)
                                .using(sizeTransform = null)
                        } else {
                            val duration = MilaTokens.Motion.transition.coerceAtMost(180)
                            (
                                fadeIn(tween(duration, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(duration / 2, easing = FastOutSlowInEasing))
                            ).using(sizeTransform = null)
                        }
                    },
                    label = "Mila screen"
                ) { destination ->
                    if (destination == MilaScreen.BROWSER) {
                        Box(Modifier.fillMaxSize())
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxSize().milaImePadding(),
                            color = scheme.background
                        ) {
                            when (destination) {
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
            }


            if (controller.sheet == MilaSheet.PAGE_CONTEXT_MENU && controller.pageContextMenu != null) {
                val contextTarget = controller.pageContextMenu!!
                val density = LocalDensity.current
                var overlayOrigin by remember(contextTarget.contextId) { mutableStateOf(Offset.Zero) }
                var measuredPopupHeight by remember(contextTarget.contextId) { mutableIntStateOf(0) }
                var lockedOpenAbove by remember(contextTarget.contextId) { mutableStateOf<Boolean?>(null) }
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .zIndex(10f)
                        .onGloballyPositioned { overlayOrigin = it.positionInWindow() }
                ) {
                    val safeInset = MilaTokens.Space.dp8
                    val anchorGap = MilaTokens.Space.dp8
                    val availablePopupWidth = (maxWidth - safeInset * 2).coerceAtLeast(MilaTokens.Space.dp1)
                    val availablePopupHeight = (maxHeight - safeInset * 2).coerceAtLeast(MilaTokens.Space.dp1)
                    val popupWidth = minOf(MilaTokens.Space.dp280, availablePopupWidth)
                    val popupWidthPx = with(density) { popupWidth.roundToPx() }
                    val safeInsetPx = with(density) { safeInset.roundToPx() }
                    val anchorGapPx = with(density) { anchorGap.roundToPx() }
                    val overlayWidthPx = constraints.maxWidth
                    val overlayHeightPx = constraints.maxHeight
                    val anchorX = (contextTarget.anchorX - overlayOrigin.x.toInt())
                        .coerceIn(safeInsetPx, (overlayWidthPx - safeInsetPx).coerceAtLeast(safeInsetPx))
                    val anchorY = (contextTarget.anchorY - overlayOrigin.y.toInt())
                        .coerceIn(safeInsetPx, (overlayHeightPx - safeInsetPx).coerceAtLeast(safeInsetPx))
                    val hasMeasuredPopup = measuredPopupHeight > 0
                    val popupHeightPx = measuredPopupHeight
                    val availableBelow = overlayHeightPx - anchorY - anchorGapPx - safeInsetPx
                    val availableAbove = anchorY - anchorGapPx - safeInsetPx
                    // Prefer the side with more available room, rather than always
                    // covering the page content below the long-press point.
                    val computedOpenAbove = hasMeasuredPopup &&
                        shouldOpenMilaContextMenuAbove(availableAbove, availableBelow)
                    LaunchedEffect(hasMeasuredPopup, contextTarget.contextId) {
                        if (hasMeasuredPopup && lockedOpenAbove == null) {
                            lockedOpenAbove = computedOpenAbove
                        }
                    }
                    val openAbove = lockedOpenAbove ?: computedOpenAbove
                    val maxPopupHeight = if (hasMeasuredPopup) {
                        with(density) {
                            (if (openAbove) availableAbove else availableBelow)
                                .coerceAtLeast(safeInsetPx)
                                .toDp()
                        }
                    } else {
                        availablePopupHeight
                    }
                    val targetPopupY = when {
                        !hasMeasuredPopup -> (anchorY + anchorGapPx).coerceAtMost(
                            (overlayHeightPx - safeInsetPx - 1).coerceAtLeast(safeInsetPx)
                        )
                        openAbove -> (anchorY - anchorGapPx - popupHeightPx).coerceAtLeast(safeInsetPx)
                        else -> (anchorY + anchorGapPx).coerceAtMost(
                            (overlayHeightPx - popupHeightPx - safeInsetPx).coerceAtLeast(safeInsetPx)
                        )
                    }
                    val popupY by animateIntAsState(
                        targetValue = targetPopupY,
                        animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing),
                        label = "Page context menu position"
                    )
                    val popupX = (anchorX - popupWidthPx / 2)
                        .coerceIn(safeInsetPx, (overlayWidthPx - popupWidthPx - safeInsetPx).coerceAtLeast(safeInsetPx))
                    // The menu fades and scales in with a short transition, matching
                    // the rest of Mila's motion scheme.
                    val popupAlphaTarget = if (hasMeasuredPopup) 1f else 0f
                    val popupAlpha by animateFloatAsState(
                        targetValue = popupAlphaTarget,
                        animationSpec = tween(120)
                    )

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
                                .alpha(popupAlpha)
                                .onGloballyPositioned { measuredPopupHeight = it.size.height }
                                .semantics { contentDescription = "Mila compact page context menu" }
                                .zIndex(1f),
                            shape = milaCorner(MilaTokens.Space.dp22),
                            color = overlayScheme.surface,
                            shadowElevation = MilaTokens.Space.dp3,
                            border = androidx.compose.foundation.BorderStroke(
                                MilaTokens.Space.dp0_8,
                                overlayScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                        ) {
                            Box(Modifier.heightIn(max = maxPopupHeight).verticalScroll(rememberScrollState())) {
                                MaterialTheme(
                                    colorScheme = overlayScheme,
                                    motionScheme = activeMotionScheme
                                ) {
                                    PageContextMenuSheet(controller)
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        if (keepModalSheetMounted) {
            MaterialTheme(
                colorScheme = overlayScheme,
                motionScheme = activeMotionScheme
            ) {
            ModalBottomSheet(
                onDismissRequest = {
                    // A swipe down or scrim tap exits the whole sheet. Only the
                    // in-sheet back arrow returns to the parent panel.
                    controller.dismissSheetFromUserGesture()
                    controller.sheet = MilaSheet.NONE
                },
                sheetState = sheetState,
                sheetGesturesEnabled = true,
                properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true, shouldDismissOnClickOutside = true),
                contentWindowInsets = { WindowInsets.navigationBars },
                containerColor = overlayScheme.surface,
                contentColor = overlayScheme.onSurface,
                dragHandle = {
                    Box(
                        Modifier
                            .padding(top = MilaTokens.Space.dp10, bottom = MilaTokens.Space.dp8)
                            .size(width = MilaTokens.Space.dp38, height = MilaTokens.Space.dp4)
                            .clip(CircleShape)
                            .background(overlayScheme.onSurface.copy(alpha = 0.22f))
                    )
                }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = MilaTokens.Space.dp720)
                        .milaImePadding()
                        .then(
                            if (LocalMilaAnimationsEnabled.current) Modifier.animateContentSize(
                                animationSpec = tween(
                                    durationMillis = MilaTokens.Motion.transition,
                                    easing = FastOutSlowInEasing
                                )
                            ) else Modifier
                        )
                ) {
                    SharedSheetContent(controller, navigateFromToolsSheet)
                    feedbackHostContent(Modifier.matchParentSize().zIndex(50f))
                }
            }
            }
        }

        if (!keepModalSheetMounted &&
            (controller.sheet == MilaSheet.NONE || controller.sheet == MilaSheet.PAGE_CONTEXT_MENU)
        ) {
            feedbackHostContent(Modifier.fillMaxSize().zIndex(50f))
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MilaFeedbackHosts(
    feedbackHostState: SnackbarHostState,
    profileAccent: Color,
    modifier: Modifier = Modifier
) {
    val feedbackScheme = MilaThemeFactory.profileOverlay(
        MaterialTheme.colorScheme,
        profileAccent,
        LocalMilaSoftUi.current
    )
    MaterialTheme(
        colorScheme = feedbackScheme,
        motionScheme = LocalMilaMotionScheme.current
    ) {
    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        SnackbarHost(
            hostState = feedbackHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = MilaTokens.Space.dp12)
                .padding(bottom = MilaTokens.Space.dp104),
            snackbar = { data ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    MilaFloatingFeedback(
                        message = compactToastMessage(data.visuals.message),
                        profileAccent = profileAccent,
                        actionLabel = data.visuals.actionLabel,
                        dismissLabel = if (data.visuals.message.contains("opened in", ignoreCase = true)) "Stay" else "Done",
                        onAction = { data.performAction() },
                        onDismiss = if (data.visuals.withDismissAction) ({ data.dismiss() }) else null
                    )
                }
            }
        )
    }
    }
}

@Composable
private fun MilaFloatingFeedback(
    message: String,
    profileAccent: Color,
    actionLabel: String? = null,
    dismissLabel: String = "Done",
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.widthIn(max = MilaTokens.Space.dp356).fillMaxWidth(),
        shape = milaCorner(MilaTokens.Space.dp18),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = MilaTokens.Space.dp4,
        border = androidx.compose.foundation.BorderStroke(
            MilaTokens.Space.dp0_8,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
        )
    ) {
        Row(
            modifier = Modifier.heightIn(min = MilaTokens.Space.dp42).padding(
                start = MilaTokens.Space.dp12, end = MilaTokens.Space.dp5, top = MilaTokens.Space.dp4, bottom = MilaTokens.Space.dp4
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
        ) {
            Box(Modifier.size(MilaTokens.Space.dp6).clip(CircleShape).background(profileAccent.copy(alpha = 0.72f)))
            Text(
                compactToastMessage(message),
                modifier = Modifier.weight(1f, fill = false),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = MilaTokens.Type.bodySmall,
                lineHeight = MilaTokens.Type.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Text(
                    actionLabel,
                    modifier = Modifier.clip(CircleShape)
                        .milaButtonAction(actionLabel, onClick = onAction)
                        .background(profileAccent.copy(alpha = 0.09f), CircleShape)
                        .padding(horizontal = MilaTokens.Space.dp9, vertical = MilaTokens.Space.dp7),
                    color = profileAccent,
                    fontSize = MilaTokens.Type.label,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            if (onDismiss != null) {
                Text(
                    dismissLabel,
                    modifier = Modifier.clip(CircleShape)
                        .milaButtonAction(
                            if (dismissLabel == "Stay") "Stay on this tab" else "Done",
                            onClick = onDismiss
                        )
                        .padding(horizontal = MilaTokens.Space.dp9, vertical = MilaTokens.Space.dp7),
                    color = profileAccent,
                    fontSize = MilaTokens.Type.label,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MilaErrorPageOverlay(
    errorCopy: MilaErrorPageCopy,
    onRetry: () -> Unit,
    onHome: () -> Unit
) {
    Box(
        Modifier.fillMaxSize()
            .zIndex(2f)
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { }, onLongPress = { })
            }
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                .padding(horizontal = MilaTokens.Space.dp24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
        ) {
            MilaIconOrb(
                Icons.Default.Public,
                tint = MaterialTheme.colorScheme.primary,
                size = MilaTokens.Orb.standard,
                iconSize = MilaTokens.Space.dp22,
                contentDescription = null
            )
            Text(
                errorCopy.title,
                fontSize = MilaTokens.Type.title,
                lineHeight = MilaTokens.Type.title,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Text(
                errorCopy.message,
                fontSize = MilaTokens.Type.bodySmall,
                lineHeight = MilaTokens.Type.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Text(
                errorCopy.code,
                fontSize = MilaTokens.Type.microPlus,
                lineHeight = MilaTokens.Type.microPlus,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onRetry) { Text("Try again") }
                TextButton(onClick = onHome) { Text("Go to Home") }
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
    // Use a stationary indeterminate segment. A continuously moving shimmer
    // adds a permanent animation clock to every loading WebView.
    val travel = 0.5f
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
    Canvas(modifier.fillMaxSize().clip(milaCorner(MilaTokens.Space.dp18)).semantics {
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
        // Loading fill is always the expand-panel gradient. Accent/minimal
        // variants were removed; style is accepted for call compatibility.
        val radius = CornerRadius(minOf(size.height / 2f, MilaTokens.Space.dp18.toPx()))
        drawRoundRect(color = trackColor,
            size = Size(size.width, size.height), cornerRadius = radius)
        val fillBrush = Brush.horizontalGradient(
            colors = listOf(
                Color(gradient.startColor.toInt()).copy(alpha = 0.36f),
                Color(gradient.endColor.toInt()).copy(alpha = 0.42f)
            ),
            startX = startX,
            endX = (startX + fillWidth).coerceAtLeast(startX + 1f)
        )
        drawRoundRect(brush = fillBrush, topLeft = Offset(startX, 0f),
            size = Size(fillWidth, size.height), cornerRadius = radius)
    }
}

@Composable
private fun BrowserScreen(controller: BrowserController) {
    val tab = controller.activeTab
    val isNewTab = tab == null || (tab.url == "about:blank" && !tab.isPopup)
    val isBrowserScreen = controller.screen == MilaScreen.BROWSER
    val toolbarOnTop = controller.toolbarPosition == "Top"
    val toolbarOnBottom = controller.toolbarPosition == "Bottom"
    val splitToolbar = controller.toolbarPosition == "Split floating"
    var addressEditing by rememberSaveable(tab?.id) { mutableStateOf(false) }
    val pageFocusManager = LocalFocusManager.current
    val pullIndicatorAccent = LocalMilaProfileAccent.current
    val pullIndicatorSurface = MaterialTheme.colorScheme.surface
    val showWebPage = shouldKeepBrowserWebViewAttached(
        isBrowserScreen = isBrowserScreen,
        isNewTab = isNewTab
    )
    val pullRefreshEnabled = shouldEnableBrowserPullRefresh(
        swipeRefreshEnabled = controller.swipeToRefreshEnabled,
        browserPageMounted = showWebPage,
        hasModalSheet = controller.sheet != MilaSheet.NONE
    )
    val pageRefreshInProgress = controller.pageRefreshActive
    val pullRefreshActive = controller.isPullRefreshActive
    val reducedMotionEnabled = controller.reducedMotionEnabled
    // The Material 3 indicator reads this state during layout/draw. Native drag
    // updates therefore invalidate the indicator, not the toolbar or browser route.
    val pullIndicatorScope = rememberCoroutineScope()
    val pullIndicatorState = remember { MilaPullRefreshIndicatorState(pullIndicatorScope) }
    LaunchedEffect(reducedMotionEnabled) {
        pullIndicatorState.setReducedMotionEnabled(reducedMotionEnabled)
    }
    LaunchedEffect(tab?.id, pullRefreshEnabled) {
        pullIndicatorState.updateDistanceFraction(0f)
    }
    // Home replaces the active document with about:blank. Make sure the
    // omnibox editor cannot stay active and hide the New Tab surface.
    LaunchedEffect(tab?.id, tab?.url) {
        if (tab == null || tab.url == "about:blank") addressEditing = false
    }

    val latestAddressEditing = androidx.compose.runtime.rememberUpdatedState(addressEditing)
    DisposableEffect(controller) {
        // A real page touch closes URL editing immediately, before WebView runs
        // any long-press probe or navigation work.
        controller.onPageTouch = {
            if (latestAddressEditing.value) {
                addressEditing = false
                pageFocusManager.clearFocus()
            }
        }
        onDispose {
            controller.onPageTouch = null
            controller.unbindWebViewHost()
        }
    }

    LaunchedEffect(controller.screen, tab?.id) {
        if (isBrowserScreen && showWebPage) {
            // Resume the same renderer/document after the overlay disappears.
            // Overlays never pause the WebView, so Back returns to a live page
            // instead of redrawing or reloading it.
            controller.refreshActiveWebViewAfterOverlay()
        }
    }

    LaunchedEffect(controller.sheet, controller.screen, tab?.id) {
        if (controller.sheet == MilaSheet.NONE && isBrowserScreen && showWebPage) {
            // A preview requested while a sheet was open was skipped. Capture it
            // shortly after the sheet closes so tab cards stay current.
            controller.captureActiveTabPreviewSoon()
        }
    }

    val bottomToolbarHeight = if (controller.activeToolbarDensity == "Compact") {
        MilaTokens.Space.dp52
    } else {
        MilaTokens.Space.dp60
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (isBrowserScreen && !isNewTab && (toolbarOnTop || splitToolbar)) {
            TopBrowserToolbarHost(
                controller = controller,
                editingAddress = addressEditing,
                onEditingAddressChange = { addressEditing = it },
                showNavigationActions = !splitToolbar
            )
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.background)
        ) {
            // Keep the native host attached. Routes and New Tab only hide
            // this same FrameLayout, preserving the selected WebView instance.
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    MilaPullRefreshLayout(
                        context = context,
                        canChildScrollUp = controller::canActiveWebViewScrollUp,
                        onRefresh = {
                            shouldStartMilaPullRefresh(
                                enabled = controller.swipeToRefreshEnabled,
                                refreshing = controller.pageRefreshActive
                            ) && controller.pullToRefresh()
                        },
                        onGestureStart = controller::resetActivePullRefreshProbe,
                        onPullProgress = pullIndicatorState::updateDistanceFraction,
                        onPullSettle = pullIndicatorState::animateToHiddenAsync
                    ).apply {
                        contentHost.apply {
                            clipChildren = true
                            clipToPadding = true
                            setBackgroundColor(controller.webSurfaceColor)
                        }
                    }
                },
                update = { refreshLayout ->
                    refreshLayout.visibility = if (showWebPage) View.VISIBLE else View.INVISIBLE
                    refreshLayout.isEnabled = pullRefreshEnabled
                    refreshLayout.syncRefreshing(
                        value = pageRefreshInProgress && showWebPage,
                        pullIndicatorOwned = pullRefreshActive && showWebPage
                    )
                    refreshLayout.contentHost.setBackgroundColor(controller.webSurfaceColor)
                    controller.bindWebViewHost(refreshLayout.contentHost, tab)
                }
            )
            if (addressEditing) {
                // While the omnibox is editing, the page must not receive taps.
                // This scrim closes editing without interacting with the page.
                Box(
                    Modifier.fillMaxSize().zIndex(2.5f).pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            // A drag or swipe must not end editing; only a real tap does.
                            if (shouldDismissAddressEditorOnGesture(0f, viewConfiguration.touchSlop)) {
                                addressEditing = false
                                pageFocusManager.clearFocus()
                            }
                        })
                    }
                )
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
            } else if (isBrowserScreen) {
                val visibleError = tab?.errorMessage
                if (!visibleError.isNullOrBlank()) {
                    val errorCopy = remember(visibleError) { milaErrorPageCopy(visibleError) }
                    MilaErrorPageOverlay(
                        errorCopy = errorCopy,
                        onRetry = { controller.reload() },
                        onHome = { controller.goHome() }
                    )
                }
            }
            if (isBrowserScreen && !isNewTab) {
                MilaPullRefreshMorphIndicator(
                    state = pullIndicatorState,
                    isRefreshing = pullRefreshActive && showWebPage,
                    reducedMotionEnabled = reducedMotionEnabled,
                    accent = pullIndicatorAccent,
                    surface = pullIndicatorSurface,
                    modifier = Modifier.align(Alignment.TopCenter).zIndex(3f)
                )
            }
        }

        if (isBrowserScreen && !isNewTab && (toolbarOnBottom || splitToolbar)) {
            Spacer(Modifier.height(bottomToolbarHeight + MilaTokens.Space.dp10))
        }
    }
    if (isBrowserScreen && !isNewTab && toolbarOnBottom) {
        BottomBrowserToolbarHost(
            controller = controller,
            editingAddress = addressEditing,
            onEditingAddressChange = { addressEditing = it }
        )
    } else if (isBrowserScreen && !isNewTab && splitToolbar) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            BrowserActionsPill(controller) {
                addressEditing = false
                pageFocusManager.clearFocus()
            }
        }
    }
    }

    val pendingAppLink = controller.pendingExternalAppLink
    if (isBrowserScreen && pendingAppLink != null && controller.dialogsEnabled) {
        MilaCompactDialog(
            onDismissRequest = controller::dismissPendingExternalAppLink,
            title = { Text("Open in another app?") },
            text = {
                Text(
                    "This link wants to leave Mila Browse and open a supported app.",
                    fontSize = MilaTokens.Type.label
                )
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

    val pendingDownload = controller.pendingDownloadConfirmation
    if (pendingDownload != null && controller.dialogsEnabled) {
        MilaCompactDialog(
            onDismissRequest = controller::dismissPendingDownload,
            headerIcon = Icons.Default.Download,
            title = { Text(pendingDownload.title) },
            headerSupportingText = "Download file",
            text = {
                Text(
                    "This file will be saved to your downloads.",
                    fontSize = MilaTokens.Type.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = controller::confirmPendingDownload) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = controller::dismissPendingDownload) {
                    Text("Cancel")
                }
            }
        )
    }

    val closingTabId = controller.pendingCloseTabId
    if (closingTabId != null && controller.dialogsEnabled) {
        val closingTab = controller.tabs.firstOrNull { it.id == closingTabId }
        MilaCompactDialog(
            onDismissRequest = controller::cancelCloseTab,
            headerIcon = Icons.Default.Tab,
            title = { Text("Close tab?") },
            headerSupportingText = closingTab?.title?.takeIf { it.isNotBlank() && it != "New tab" } ?: "Selected tab",
            text = {
                Text(
                    "This closes the selected tab.",
                    fontSize = MilaTokens.Type.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = controller::confirmCloseTab) { Text("Close tab") }
            },
            dismissButton = {
                TextButton(onClick = controller::cancelCloseTab) { Text("Cancel") }
            }
        )
    }

    val savedOfflinePage = controller.offlineSaveDialogPage
    if (savedOfflinePage != null && controller.dialogsEnabled) {
        MilaCompactDialog(
            onDismissRequest = controller::dismissOfflineSaveDialog,
            headerIcon = Icons.Default.Article,
            title = { Text("Saved offline") },
            headerSupportingText = savedOfflinePage.title,
            text = {
                Text(
                    "The article text is saved. Images and interactive content are not stored.",
                    fontSize = MilaTokens.Type.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = controller::viewSavedOfflinePage) { Text("View") }
            },
            dismissButton = {
                TextButton(onClick = controller::dismissOfflineSaveDialog) { Text("Close") }
            }
        )
    }

    if (controller.downloadProgressDialogVisible && controller.dialogsEnabled) {
        val activeDownload = controller.downloadProgressItemForCurrentProfile()
        if (activeDownload == null) {
            LaunchedEffect(Unit) {
                delay(1200L)
                controller.dismissDownloadProgressDialog()
            }
        } else {
            val finished = activeDownload.status in setOf("Complete", "Failed", "Cancelled")
            LaunchedEffect(activeDownload.id, activeDownload.status) {
                delay(if (finished) 1600L else 4500L)
                controller.dismissDownloadProgressDialog()
            }
            MilaCompactDialog(
                onDismissRequest = controller::dismissDownloadProgressDialog,
                headerIcon = Icons.Default.Download,
                title = { Text(downloadDisplayName(activeDownload.title)) },
                headerSupportingText = if (activeDownload.status == "Complete") "Download complete" else "Download in progress",
                text = {
                    val percent = (activeDownload.progressPercent ?: 0).coerceIn(0, 100)
                    Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)) {
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier.fillMaxWidth().height(MilaTokens.Space.dp5)
                        )
                        Text(
                            if (activeDownload.totalBytes > 0L) {
                                "${formatDownloadBytes(activeDownload.downloadedBytes)} / ${formatDownloadBytes(activeDownload.totalBytes)} · $percent%"
                            } else {
                                "${formatDownloadBytes(activeDownload.downloadedBytes)} downloaded"
                            },
                            fontSize = MilaTokens.Type.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        controller.dismissDownloadProgressDialog()
                        controller.navigateToScreen(MilaScreen.DOWNLOADS)
                    }) { Text("Details") }
                },
                dismissButton = {
                    TextButton(onClick = controller::dismissDownloadProgressDialog) { Text("Hide") }
                }
            )
        }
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
            modifier = Modifier.size(MilaTokens.Space.dp34).semantics {
                contentDescription = activeGroup?.let { "Switch tab group, current $it" } ?: "Switch tab group"
            }
        ) {
            ProfileIconMark(
                profileGlyph(controller.groupIconFor(controller.activeProfileId, activeGroup.orEmpty())),
                tint = accent,
                orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true,
                size = MilaTokens.Space.dp22,
                iconSize = MilaTokens.Space.dp12
            )
        }
        MilaDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            groups.forEach { (name, _) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            name,
                            fontSize = MilaTokens.Type.label,
                            fontWeight = if (name == activeGroup) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        ProfileIconMark(
                            profileGlyph(controller.groupIconFor(controller.activeProfileId, name)),
                            tint = accent,
                            orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true,
                            size = MilaTokens.Space.dp25,
                            iconSize = MilaTokens.Space.dp13
                        )
                    },
                    trailingIcon = {
                        if (name == activeGroup) {
                            Icon(Icons.Default.Check, contentDescription = "Current group", tint = accent,
                                modifier = Modifier.size(MilaTokens.Space.dp16))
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
    val pillShape = CircleShape

    Row(
        modifier = Modifier
            .height(MilaTokens.Space.dp36)
            .clip(pillShape)
            .background(accent.copy(alpha = 0.08f))
            .border(MilaTokens.Space.dp1, accent.copy(alpha = 0.20f), pillShape)
            .milaButtonAction("Switch profile: ${profileName}", onClick = controller::openProfiles)
            .padding(horizontal = MilaTokens.Space.dp8),
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (privateMode) {
            MilaIconOrb(
                profileIcon,
                contentDescription = "Profiles",
                tint = MaterialTheme.colorScheme.primary,
                size = MilaTokens.Space.dp21,
                iconSize = MilaTokens.Space.dp12
            )
        } else {
            ProfileIconMark(
                profileIcon,
                tint = accent,
                orbEnabled = profile?.iconOrbEnabled ?: true,
                size = MilaTokens.Space.dp21,
                iconSize = MilaTokens.Space.dp12,
                contentDescription = "Profiles"
            )
        }
        Text(
            text = profileName,
            modifier = Modifier.widthIn(max = MilaTokens.Space.dp82),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = MilaTokens.Type.bodySmall,
            lineHeight = MilaTokens.Type.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(MilaTokens.Space.dp16)
        )
    }
}


@Composable
private fun NewTabPage(controller: BrowserController, modifier: Modifier = Modifier) {
    var searchFocused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (searchFocused) Modifier.milaImePadding() else Modifier)
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = MilaTokens.Space.dp18),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = MilaTokens.Space.dp6),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileSwitcherButton(controller)
            Spacer(Modifier.weight(1f))
            TabsCounterButton(controller.tabsForCurrentProfile().size) {
                controller.openTabsManager()
            }
            Spacer(Modifier.width(MilaTokens.Space.dp4))
            IconButton(onClick = controller::openBrowserMenu, modifier = Modifier.size(MilaTokens.Space.dp48)) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "More tools",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(MilaTokens.Space.dp22)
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
                    modifier = Modifier.size(MilaTokens.Space.dp136)
                )
                Spacer(Modifier.height(MilaTokens.Space.dp20))
                Text(
                    "Mila Browse",
                    fontSize = MilaTokens.Type.homeDisplay,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(MilaTokens.Space.dp26))
                SearchField(
                    searchEngine = controller.searchEngine,
                    onSearchEngineChange = controller::updateSearchEngine,
                    resetKey = controller.activeTabId,
                    onSubmit = { controller.navigate(it) },
                    placeholder = "Search with Mila Browse",
                    onFocusChanged = { searchFocused = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun toolbarAddressDisplayText(tab: BrowserTab, mode: String): String {
    if (tab.url == "about:blank") return ""
    val host = runCatching { tab.url.toUri().host }
        .getOrNull()?.lowercase()?.removePrefix("www.")?.trimEnd('.')
        ?.takeIf { it.isNotBlank() }
    val title = tab.title.trim().takeIf { value ->
        value.isNotBlank() &&
            value != tab.url &&
            !value.startsWith("http://", ignoreCase = true) &&
            !value.startsWith("https://", ignoreCase = true) &&
            value != host
    }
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

/**
 * Single-line address field. Horizontal swipes use the native EditText cursor
 * drag so moving the cursor and selecting text stays responsive while editing.
 */
private class MilaAddressEditText(context: Context) : EditText(context)

@Composable
private fun AddressToolbarLoadingFill(
    controller: BrowserController,
    tabId: String,
    style: String,
    accent: Color,
    gradient: MilaGradientPalette,
    modifier: Modifier = Modifier
) {
    val progress = controller.tabPageProgress(tabId)
    OmniboxLoadingIndicator(
        progress = (progress / 100f).coerceIn(0f, 1f),
        style = style,
        accent = accent,
        gradient = gradient,
        modifier = modifier
    )
}

@Composable
private fun TopBrowserToolbarHost(
    controller: BrowserController,
    editingAddress: Boolean,
    onEditingAddressChange: (Boolean) -> Unit,
    showNavigationActions: Boolean
) {
    val hidden = controller.hideToolbarOnScroll && controller.isToolbarHiddenByScroll &&
        !editingAddress && controller.sheet == MilaSheet.NONE
    // Hide with a light vertical collapse so the WebView viewport settles smoothly.
    MilaAnimatedVisibility(
        visible = !hidden,
        enter = fadeIn(tween(160, easing = FastOutSlowInEasing)) +
            expandVertically(tween(180, easing = FastOutSlowInEasing), expandFrom = Alignment.Top),
        exit = fadeOut(tween(120, easing = FastOutSlowInEasing)) +
            shrinkVertically(tween(140, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top)
    ) {
        key("browser-toolbar") {
            AddressToolbar(
                controller = controller,
                editingAddress = editingAddress,
                onEditingAddressChange = onEditingAddressChange,
                showNavigationActions = showNavigationActions
            )
        }
    }
}

@Composable
private fun BoxScope.BottomBrowserToolbarHost(
    controller: BrowserController,
    editingAddress: Boolean,
    onEditingAddressChange: (Boolean) -> Unit
) {
    val hidden = controller.hideToolbarOnScroll && controller.isToolbarHiddenByScroll &&
        !editingAddress && controller.sheet == MilaSheet.NONE
    val density = LocalDensity.current
    // Slide only the overlay layer. No layout pass is needed for the WebView
    // while the bottom toolbar hides or returns during scrolling.
    val hiddenOffset by animateDpAsState(
        targetValue = if (hidden) MilaTokens.Space.dp104 else MilaTokens.Space.dp0,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "Bottom toolbar hide offset"
    )
    val hiddenAlpha by animateFloatAsState(
        targetValue = if (hidden) 0f else 1f,
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "Bottom toolbar hide alpha"
    )
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .graphicsLayer {
                translationY = with(density) { hiddenOffset.toPx() }
                alpha = hiddenAlpha
            }
    ) {
        key("browser-toolbar") {
            AddressToolbar(
                controller = controller,
                editingAddress = editingAddress,
                onEditingAddressChange = onEditingAddressChange,
                // Only lift the toolbar for its own address editor. A website
                // input must not push the browser chrome above the keyboard.
                modifier = Modifier.fillMaxWidth().then(
                    if (editingAddress) Modifier.milaImePadding() else Modifier
                )
            )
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
    // Kept in a State holder so typing recomposes only the suggestions popup and
    // clear button, not the entire toolbar/AndroidView on every key.
    val addressQueryState = remember(tab.id) { mutableStateOf("") }
    var searchEngineMenuExpanded by rememberSaveable(tab.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val addressDisplayText = toolbarAddressDisplayText(tab, controller.addressDisplayMode)
    val currentFavicon = remember(tab.id, controller.pageFaviconRevision) {
        controller.pageFaviconForTab(tab.id)
    }
    val context = LocalContext.current
    val addressTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val addressHintColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val addressInput = remember(tab.id) {
        MilaAddressEditText(context).apply {
            setSingleLine(true)
            setHorizontallyScrolling(true)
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

    var addressEditRequestPending by remember(tab.id) { mutableStateOf(false) }
    var addressSelectAllPending by remember(tab.id) { mutableStateOf(false) }
    var addressSubmitHandled by remember(tab.id) { mutableStateOf(false) }
    val latestEditingAddress = rememberUpdatedState(editingAddress)

    // Focus only after edit mode has been measured and placed. The keyed effect
    // cancels a pending focus request when the user exits or changes tabs.
    LaunchedEffect(editingAddress, tab.id) {
        if (editingAddress) {
            addressEditRequestPending = false
            if (latestEditingAddress.value && addressInput.isAttachedToWindow) {
                addressInput.requestFocus()
                if (addressSelectAllPending) {
                    addressInput.setSelection(0, addressInput.text.length)
                    addressSelectAllPending = false
                } else {
                    addressInput.setSelection(addressInput.text.length)
                }
            }
        } else {
            addressEditRequestPending = false
            addressSubmitHandled = false
            if (addressInput.hasFocus()) addressInput.clearFocus()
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
            override fun afterTextChanged(s: Editable?) { addressQueryState.value = s?.toString().orEmpty() }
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
        addressQueryState.value = ""
    }
    val beginAddressEditing = {
        if (!editingAddress && !addressEditRequestPending) {
            addressEditRequestPending = true
            addressSelectAllPending = true
            addressInput.setText(tab.url.takeUnless { it == "about:blank" }.orEmpty())
            addressInput.setSelection(0, addressInput.text.length)
            if (addressInput.isAttachedToWindow) {
                addressInput.requestFocus()
            }
            onEditingAddressChange(true)
        }
    }
    val submitAddress = {
        if (!addressSubmitHandled) {
            addressSubmitHandled = true
            val input = addressInput.text.toString()
            if (input.isNotBlank()) controller.navigate(input)
            exitAddressEditing()
            addressQueryState.value = ""
        }
    }
    val latestBeginAddressEditing = rememberUpdatedState(beginAddressEditing)
    val latestSubmitAddress = rememberUpdatedState(submitAddress)
    BackHandler(enabled = editingAddress) {
        exitAddressEditing()
        addressQueryState.value = ""
    }

    val compactToolbar = controller.activeToolbarDensity == "Compact"
    val splitFloating = controller.toolbarPosition == "Split floating"
    val toolbarHeight = if (compactToolbar) MilaTokens.Space.dp52 else MilaTokens.Space.dp60
    val selectedGradient = milaGradients[controller.activeToolbarGradientIndex]
    val omniboxAccent = LocalMilaProfileAccent.current
    val toolbarBorderBrush = remember(selectedGradient) {
        Brush.horizontalGradient(
            listOf(
                Color(selectedGradient.startColor.toInt()).copy(alpha = 0.42f),
                Color(selectedGradient.endColor.toInt()).copy(alpha = 0.42f)
            )
        )
    }
    val toolbarSurfaceBrush = remember(selectedGradient) {
        Brush.linearGradient(
            listOf(
                Color(selectedGradient.startColor.toInt()).copy(alpha = 0.07f),
                Color(selectedGradient.endColor.toInt()).copy(alpha = 0.07f)
            )
        )
    }
    val engineOptions = remember {
        listOf("Google", "Bing", "DuckDuckGo", "Brave", "Yahoo", "Yandex", "Startpage")
    }
    val toolbarNavigationActionsVisible = shouldShowAddressToolbarNavigationActions(showNavigationActions, editingAddress)
    var toolbarWidthPx by remember { mutableIntStateOf(0) }
    var toolbarBoundsInWindow by remember { mutableStateOf<Rect?>(null) }
    val toolbarDensity = LocalDensity.current
    val suggestionsOpenBelow = controller.toolbarPosition != "Bottom"
    val suggestionsOverlapPx = with(toolbarDensity) { MilaTokens.Space.dp4.roundToPx() }
    val suggestionsPositionProvider = remember(
        toolbarBoundsInWindow,
        suggestionsOpenBelow,
        suggestionsOverlapPx
    ) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val bounds = toolbarBoundsInWindow
                val left = bounds?.left?.roundToInt() ?: anchorBounds.left
                val top = bounds?.top?.roundToInt() ?: anchorBounds.top
                val bottom = bounds?.bottom?.roundToInt() ?: anchorBounds.bottom
                val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
                val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
                val y = if (suggestionsOpenBelow) {
                    bottom - suggestionsOverlapPx
                } else {
                    top + suggestionsOverlapPx - popupContentSize.height
                }
                return IntOffset(left.coerceIn(0, maxX), y.coerceIn(0, maxY))
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp16, vertical = MilaTokens.Space.dp5),
            horizontalArrangement = Arrangement.spacedBy(if (splitFloating) MilaTokens.Space.dp8 else MilaTokens.Space.dp0),
            verticalAlignment = Alignment.CenterVertically
        ) {
        Surface(
            modifier = Modifier.semantics { contentDescription = "Browser toolbar" }
                .onGloballyPositioned {
                    toolbarWidthPx = it.size.width
                    toolbarBoundsInWindow = it.boundsInWindow()
                },
            shape = milaCorner(MilaTokens.Space.dp26),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
            shadowElevation = if (splitFloating) MilaTokens.Space.dp4 else MilaTokens.Space.dp1,
            border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_8, toolbarBorderBrush)
        ) {
            Column(
                Modifier.fillMaxWidth().background(toolbarSurfaceBrush)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(toolbarHeight).padding(start = MilaTokens.Space.dp8, end = MilaTokens.Space.dp8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp3)
                ) {
                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowHome) {
                        IconButton(onClick = { exitAddressEditing(); controller.goHome() }, modifier = Modifier.size(MilaTokens.Space.dp44)) {
                            Icon(Icons.Outlined.Home, contentDescription = "Home",
                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp22)))
                        }
                    }
                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowBack) {
                        IconButton(onClick = { exitAddressEditing(); controller.goBackOrPreviousTab() }, enabled = controller.canNavigateBack, modifier = Modifier.size(MilaTokens.Space.dp38)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp20)))
                        }
                    }

                    MilaInputSurface(
                        style = MilaInputSurfaceStyle.OMNIBOX,
                        modifier = Modifier.weight(1f)
                            // The native EditText owns address-edit taps. Keep the
                            // parent non-clickable so the nested provider IconButton
                            // receives its taps instead of the address field stealing them.
                            .semantics { contentDescription = "Address bar" }
                    ) {
                        Box(Modifier.fillMaxWidth().height(MilaTokens.Space.dp44)) {
                            if (tab.loading && !editingAddress) {
                                AddressToolbarLoadingFill(
                                    controller = controller,
                                    tabId = tab.id,
                                    style = controller.activeOmniboxLoadingStyle,
                                    accent = omniboxAccent,
                                    gradient = selectedGradient,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                            Row(Modifier.fillMaxSize().padding(start = MilaTokens.Space.dp5, end = MilaTokens.Space.dp5),
                                verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                IconButton(
                                    onClick = { searchEngineMenuExpanded = true },
                                    modifier = Modifier.size(MilaTokens.Space.dp40).semantics(mergeDescendants = true) {
                                        contentDescription = "${controller.searchEngine} search engine"
                                        role = Role.Button
                                    }
                                ) {
                                    SearchEngineMark(
                                        controller.searchEngine,
                                        size = MilaTokens.Space.dp19,
                                        contentDescription = null
                                    )
                                }
                                MilaDropdownMenu(
                                    expanded = searchEngineMenuExpanded,
                                    onDismissRequest = { searchEngineMenuExpanded = false },
                                    properties = PopupProperties(focusable = false)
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
                                factory = {
                                    addressInput.apply {
                                        setOnClickListener {
                                            if (!latestEditingAddress.value) latestBeginAddressEditing.value()
                                        }
                                        setOnFocusChangeListener { _, hasFocus ->
                                            if (hasFocus && !latestEditingAddress.value) latestBeginAddressEditing.value()
                                        }
                                        setOnEditorActionListener { _, _, _ ->
                                            latestSubmitAddress.value()
                                            true
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = MilaTokens.Space.dp32),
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
                                    if (!editingAddress && !view.hasFocus() &&
                                        view.text.toString() != addressDisplayText
                                    ) {
                                        view.setText(addressDisplayText)
                                        view.setSelection(view.text.length)
                                    }
                                }
                            )

                            if (editingAddress) {
                                OmniboxClearButton(
                                    queryState = addressQueryState,
                                    onClear = {
                                        addressInput.text.clear()
                                        addressInput.requestFocus()
                                    }
                                )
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
                                    modifier = Modifier.size(MilaTokens.Space.dp30)
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = "Voice input", modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17)))
                                }
                            }
                            // The website icon sits inside the omnibox at its right end,
                            // mirroring the search engine icon on the left.
                            if (controller.activeToolbarShowPageIcon && tab.url != "about:blank") {
                                currentFavicon?.let { favicon ->
                                    Image(
                                        bitmap = favicon.asImageBitmap(),
                                        contentDescription = "Current website icon",
                                        modifier = Modifier.padding(horizontal = MilaTokens.Space.dp5)
                                            .size(milaIconSize(MilaTokens.Space.dp18)).clip(CircleShape)
                                    )
                                }
                            }
                            }
                        }
                    }

                    if (!editingAddress && controller.showTabGroupInOmnibox) {
                        TabGroupSwitcher(controller)
                    }

                    if (toolbarNavigationActionsVisible &&
                        tab.url != "about:blank" && !editingAddress
                    ) {
                        if (tab.loading && controller.showStopLoadingButton) {
                            IconButton(
                                onClick = {
                                    exitAddressEditing()
                                    controller.stopCurrentPageLoading()
                                },
                                modifier = Modifier.size(MilaTokens.Space.dp34)
                                    .semantics {
                                        contentDescription = if (tab.loading) "Stop loading" else "Reload"
                                    }
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp18))
                                )
                            }
                        } else if (controller.activeToolbarShowReload) {
                            IconButton(
                                onClick = {
                                    exitAddressEditing()
                                    controller.reload()
                                },
                                modifier = Modifier.size(MilaTokens.Space.dp34)
                                    .semantics {
                                        contentDescription = "Reload"
                                    }
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp18))
                                )
                            }
                        }
                    }

                    if (toolbarNavigationActionsVisible && controller.activeToolbarShowTabs) {
                        TabsCounterButton(controller.tabsForCurrentProfile().size) {
                            exitAddressEditing()
                            controller.openTabsManager()
                        }
                    }
                    if (toolbarNavigationActionsVisible) {
                        IconButton(onClick = { exitAddressEditing(); controller.openBrowserMenu() }, modifier = Modifier.size(MilaTokens.Space.dp34)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More tools",
                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp20)))
                        }
                    }
                }

            }
        }
        }
        OmniboxSuggestionsPopup(
            controller = controller,
            editingAddress = editingAddress,
            queryState = addressQueryState,
            toolbarWidthPx = toolbarWidthPx,
            toolbarDensity = toolbarDensity,
            positionProvider = suggestionsPositionProvider,
            toolbarBorderBrush = toolbarBorderBrush,
            toolbarSurfaceBrush = toolbarSurfaceBrush,
            onChoose = chooseSuggestion
        )
    }
}

@Composable
private fun OmniboxClearButton(
    queryState: androidx.compose.runtime.State<String>,
    onClear: () -> Unit
) {
    if (queryState.value.isBlank()) return
    IconButton(
        onClick = onClear,
        modifier = Modifier.size(MilaTokens.Space.dp30).semantics {
            contentDescription = "Clear address text"
        }
    ) {
        Icon(
            Icons.Default.Close,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp15))
        )
    }
}

@Composable
private fun OmniboxSuggestionsPopup(
    controller: BrowserController,
    editingAddress: Boolean,
    queryState: androidx.compose.runtime.State<String>,
    toolbarWidthPx: Int,
    toolbarDensity: androidx.compose.ui.unit.Density,
    positionProvider: PopupPositionProvider,
    toolbarBorderBrush: Brush,
    toolbarSurfaceBrush: Brush,
    onChoose: (MilaOmniboxSuggestion) -> Unit
) {
    val query = queryState.value
    val trimmedQuery = query.trim()
    val localSuggestions = remember(
        query,
        editingAddress,
        controller.addressSuggestionsEnabled,
        controller.activeProfileId
    ) {
        if (!editingAddress || !controller.addressSuggestionsEnabled || trimmedQuery.length < 2) {
            emptyList()
        } else {
            controller.localOmniboxSuggestions(query)
        }
    }
    val suggestionRequestKey = "$trimmedQuery|$editingAddress|${controller.addressSuggestionsEnabled}|${controller.searchEngine}"
    val remoteSuggestions by produceState(
        emptyList<String>(),
        suggestionRequestKey
    ) {
        value = if (
            editingAddress && controller.addressSuggestionsEnabled && trimmedQuery.length >= 2
        ) {
            fetchMilaSearchSuggestions(controller.searchEngine, trimmedQuery)
        } else {
            emptyList()
        }
    }
    val suggestions = remember(
        trimmedQuery,
        editingAddress,
        controller.addressSuggestionsEnabled,
        controller.searchEngine,
        localSuggestions,
        remoteSuggestions
    ) {
        if (!editingAddress || !controller.addressSuggestionsEnabled || query.isBlank()) {
            emptyList()
        } else {
            buildList {
                add(
                    MilaOmniboxSuggestion(
                        title = trimmedQuery,
                        url = trimmedQuery,
                        source = "Search",
                        subtitle = "Search with ${controller.searchEngine}"
                    )
                )
                remoteSuggestions.forEach { text ->
                    if (size < 6 && !text.equals(trimmedQuery, ignoreCase = true)) {
                        add(
                            MilaOmniboxSuggestion(
                                title = text,
                                url = milaSearchUrl(controller.searchEngine, text),
                                source = "Search",
                                subtitle = "Search with ${controller.searchEngine}"
                            )
                        )
                    }
                }
                localSuggestions.forEach(::add)
            }
        }
    }
    if (!editingAddress || suggestions.isEmpty() || toolbarWidthPx <= 0) return
    Popup(
        popupPositionProvider = positionProvider,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.width(with(toolbarDensity) { toolbarWidthPx.toDp() }),
            shape = milaCorner(MilaTokens.Space.dp22),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.99f),
            shadowElevation = MilaTokens.Space.dp3,
            border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_8, toolbarBorderBrush)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().background(toolbarSurfaceBrush)
                    .heightIn(max = MilaTokens.Space.dp280)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MilaTokens.Space.dp6, vertical = MilaTokens.Space.dp6)
            ) {
                suggestions.forEach { suggestion ->
                    Row(
                        Modifier.fillMaxWidth().clip(milaCorner(MilaTokens.Space.dp14))
                            .clickable { onChoose(suggestion) }
                            .padding(horizontal = MilaTokens.Space.dp10, vertical = MilaTokens.Space.dp9),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)
                    ) {
                        when (suggestion.source) {
                            "Search" -> SearchEngineMark(controller.searchEngine)
                            "Bookmark" -> Icon(
                                Icons.Default.BookmarkBorder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17))
                            )
                            else -> Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17))
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp1)) {
                            Text(
                                suggestion.title,
                                fontSize = MilaTokens.Type.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                suggestion.subtitle.ifBlank { suggestion.source },
                                fontSize = MilaTokens.Type.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun fetchMilaSearchSuggestions(engine: String, query: String): List<String> {
    // Short debounce: a new keystroke cancels this coroutine before the request.
    delay(110L)
    return withContext(Dispatchers.IO) {
        runCatching {
            val connection = (java.net.URL(milaSuggestUrl(engine, query)).openConnection()
                as java.net.HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MilaBrowse")
            }
            try {
                if (connection.responseCode in 200..299) {
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    parseMilaSuggestions(body, 6)
                } else {
                    emptyList()
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(emptyList())
    }
}

@Composable
private fun TabsCounterButton(count: Int, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.size(width = MilaTokens.Space.dp44, height = MilaTokens.Space.dp40)
            .clip(milaCorner(MilaTokens.Space.dp11))
            .milaButtonAction("Tabs, $count open", onClick = onClick),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.28f),
        shape = milaCorner(MilaTokens.Space.dp11),
        border = androidx.compose.foundation.BorderStroke(
            MilaTokens.Space.dp1, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                count.toString(),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = MilaTokens.Type.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BrowserActionsPill(controller: BrowserController, onLeaveAddressEdit: () -> Unit) {
    val tab = controller.activeTab
    val compact = controller.activeToolbarDensity == "Compact"
    val height = if (compact) MilaTokens.Space.dp52 else MilaTokens.Space.dp60
    val gradient = milaGradients[controller.activeToolbarGradientIndex]
    val borderBrush = Brush.horizontalGradient(
        listOf(
            Color(gradient.startColor.toInt()).copy(alpha = 0.42f),
            Color(gradient.endColor.toInt()).copy(alpha = 0.42f)
        )
    )
    val fillBrush = Brush.linearGradient(
        listOf(
            Color(gradient.startColor.toInt()).copy(alpha = 0.07f),
            Color(gradient.endColor.toInt()).copy(alpha = 0.07f)
        )
    )
    // Same surface, spacing and icon metrics as the address toolbar.
    Box(Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp16, vertical = MilaTokens.Space.dp5)) {
        Surface(
            modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "Floating browser actions toolbar" },
            shape = milaCorner(MilaTokens.Space.dp26),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
            shadowElevation = MilaTokens.Space.dp4,
            border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_8, borderBrush)
        ) {
            Row(
                Modifier.fillMaxWidth().height(height).background(fillBrush)
                    .padding(horizontal = MilaTokens.Space.dp8),
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp3),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (controller.activeToolbarShowHome) IconButton(
                    onClick = { onLeaveAddressEdit(); controller.goHome() },
                    modifier = Modifier.size(MilaTokens.Space.dp44)
                ) {
                    Icon(
                        Icons.Outlined.Home,
                        contentDescription = "Home",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp22))
                    )
                }
                if (controller.activeToolbarShowBack) {
                    IconButton(
                        onClick = { onLeaveAddressEdit(); controller.goBackOrPreviousTab() },
                        enabled = controller.canNavigateBack,
                        modifier = Modifier.size(MilaTokens.Space.dp38)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp20))
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                val showStopLoading = tab?.loading == true && controller.showStopLoadingButton
                if ((controller.activeToolbarShowReload || showStopLoading) &&
                    tab?.url != "about:blank"
                ) {
                    IconButton(
                        onClick = {
                            onLeaveAddressEdit()
                            if (showStopLoading) controller.stopCurrentPageLoading()
                            else controller.reload()
                        },
                        modifier = Modifier.size(MilaTokens.Space.dp34).semantics {
                            contentDescription = if (showStopLoading) "Stop loading" else "Reload"
                        }
                    ) {
                        Icon(
                            if (showStopLoading) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp18))
                        )
                    }
                }
                if (controller.activeToolbarShowTabs) {
                    TabsCounterButton(controller.tabsForCurrentProfile().size) {
                        onLeaveAddressEdit()
                        controller.openTabsManager()
                    }
                }
                IconButton(
                    onClick = { onLeaveAddressEdit(); controller.openBrowserMenu() },
                    modifier = Modifier.size(MilaTokens.Space.dp34)
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "More tools",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp20))
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchEngineMark(
    engine: String,
    size: androidx.compose.ui.unit.Dp = MilaTokens.Space.dp20,
    contentDescription: String? = "$engine search engine"
) {
    val logo = when (engine.lowercase()) {
        "google" -> R.drawable.mila_search_provider_google
        "bing" -> R.drawable.mila_search_provider_bing
        "duckduckgo" -> R.drawable.mila_search_provider_duckduckgo
        "brave" -> R.drawable.mila_search_provider_brave
        "yahoo" -> R.drawable.mila_search_provider_yahoo
        "yandex" -> R.drawable.mila_search_provider_yandex
        "startpage" -> R.drawable.mila_search_provider_startpage
        else -> R.drawable.mila_search_provider_google
    }
    Image(
        painter = painterResource(id = logo),
        contentDescription = contentDescription,
        modifier = Modifier.size(size * LocalMilaIconScale.current)
    )
}

@Composable
private fun MilaSearchInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    accent: Color = LocalMilaProfileAccent.current,
    clearDescription: String = "Clear search",
    onClear: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    var focused by remember { mutableStateOf(false) }
    MilaInputSurface(
        style = MilaInputSurfaceStyle.TAB_SEARCH,
        modifier = modifier,
        focused = focused
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(
                start = MilaTokens.Space.dp12,
                end = MilaTokens.Space.dp4
            ),
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(MilaTokens.Space.dp18)
            )
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .onFocusChanged { focused = it.isFocused },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    decorationBox = { innerTextField ->
                        Box {
                            if (value.isEmpty()) {
                                Text(
                                    placeholder,
                                    fontSize = MilaTokens.Type.body,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onClear?.invoke() ?: onValueChange("") },
                    modifier = Modifier.size(MilaTokens.Space.dp34)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = clearDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(MilaTokens.Space.dp17)
                    )
                }
            }
        }
    }
}

@Composable
private fun milaSearchFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = milaBlendColor(
        MaterialTheme.colorScheme.surfaceVariant, LocalMilaProfileAccent.current, 0.08f
    ),
    unfocusedContainerColor = milaBlendColor(
        MaterialTheme.colorScheme.surfaceVariant, LocalMilaProfileAccent.current, 0.035f
    ),
    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.70f),
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
    unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
)

private val milaSearchEngineOptions = listOf(
    "Google", "Bing", "DuckDuckGo", "Brave", "Yahoo", "Yandex", "Startpage"
)

@Composable
private fun SearchField(
    searchEngine: String,
    onSearchEngineChange: (String) -> Unit,
    resetKey: String,
    onSubmit: (String) -> Unit,
    placeholder: String,
    onFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentOnFocusChanged by rememberUpdatedState(onFocusChanged)
    val searchTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val searchHintColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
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
    var engineMenuExpanded by remember { mutableStateOf(false) }
    MilaInputSurface(
        style = MilaInputSurfaceStyle.HOME_SEARCH,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = MilaTokens.Space.dp16, end = MilaTokens.Space.dp4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp10)
        ) {
            Box {
                Box(
                    modifier = Modifier.size(MilaTokens.Space.dp34).clip(CircleShape)
                        .milaButtonAction("Search engine $searchEngine", onClick = {
                            engineMenuExpanded = true
                        }),
                    contentAlignment = Alignment.Center
                ) {
                    SearchEngineMark(searchEngine, size = MilaTokens.Space.dp21)
                }
                MilaDropdownMenu(
                    expanded = engineMenuExpanded,
                    onDismissRequest = { engineMenuExpanded = false },
                    properties = PopupProperties(focusable = false)
                ) {
                    milaSearchEngineOptions.forEach { engine ->
                        DropdownMenuItem(
                            text = { Text(engine) },
                            leadingIcon = { SearchEngineMark(engine) },
                            onClick = {
                                engineMenuExpanded = false
                                onSearchEngineChange(engine)
                            }
                        )
                    }
                }
            }
            AndroidView(
                factory = { searchInput },
                modifier = Modifier.weight(1f).heightIn(min = MilaTokens.Space.dp44),
                update = { view ->
                    view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    view.setTextColor(searchTextColor)
                    view.setHintTextColor(searchHintColor)
                    view.hint = placeholder
                    view.isCursorVisible = true
                    view.setOnFocusChangeListener { _, focused -> currentOnFocusChanged(focused) }
                    view.setOnEditorActionListener { _, _, _ -> submitSearch(); true }
                }
            )
            IconButton(
                onClick = submitSearch,
                modifier = Modifier.size(MilaTokens.Space.dp48)
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(MilaTokens.Space.dp24)
                )
            }
        }
    }
}

@Composable
private fun MilaHomeTabPreview() {
    Column(
        Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp5),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5)
        ) {
            Image(
                painter = painterResource(id = R.drawable.mila_logo),
                contentDescription = null,
                modifier = Modifier.size(MilaTokens.Space.dp19)
            )
            Text(
                "Mila Browse",
                fontSize = MilaTokens.Type.tiny,
                lineHeight = MilaTokens.Type.label,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(MilaTokens.Space.dp7))
        Surface(
            modifier = Modifier.fillMaxWidth().height(MilaTokens.Space.dp25),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.075f),
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(
                MilaTokens.Space.dp0_7, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            )
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5)
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(MilaTokens.Space.dp11)
                )
                Text(
                    "Search with Mila Browse",
                    fontSize = MilaTokens.Type.micro,
                    lineHeight = MilaTokens.Type.microPlus,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private object MilaTabPreviewBitmapCache {
    private val maxSizeBytes = (Runtime.getRuntime().maxMemory() / 16L)
        .coerceIn(6L * 1024L * 1024L, 16L * 1024L * 1024L)
        .toInt()
    private val cache = object : LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(maxSizeBytes) {
        override fun sizeOf(
            key: String,
            value: androidx.compose.ui.graphics.ImageBitmap
        ): Int = (value.width.toLong() * value.height.toLong() * 4L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
    }
    @Synchronized
    fun get(path: String): androidx.compose.ui.graphics.ImageBitmap? = cache.get(path)

    @Synchronized
    fun put(path: String, bitmap: androidx.compose.ui.graphics.ImageBitmap) {
        cache.put(path, bitmap)
    }
}

@Composable
private fun TabPreviewCard(
    tab: BrowserTab,
    controller: BrowserController,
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
    dragModifier: Modifier = Modifier
) {
    val blankTab = tab.url == "about:blank"
    val sharedMotionDuration = if (LocalMilaAnimationsEnabled.current) MilaTokens.Motion.transition else MilaTokens.Motion.none
    val pageProgress = controller.tabPageProgress(tab.id)
    val previewPath = tab.thumbnailPath
    val cachedPreview = remember(tab.id, previewPath, blankTab, showPreview) {
        if (showPreview && !blankTab) {
            previewPath?.takeIf { it.isNotBlank() }
                ?.let { path -> MilaTabPreviewBitmapCache.get(path) }
        } else null
    }
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = cachedPreview,
        cachedPreview, previewPath, tab.url, showPreview
    ) {
        if (!showPreview || blankTab) {
            value = null
            return@produceState
        }
        if (cachedPreview != null) {
            value = cachedPreview
            return@produceState
        }
        if (previewPath.isNullOrBlank()) {
            value = null
            return@produceState
        }
        val pathToDecode = previewPath
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                // Decode at the captured resolution so the card stays sharp.
                // The capture itself is small and JPEG-compressed for low memory use.
                val decodedBitmap = BitmapFactory.decodeFile(
                    pathToDecode,
                    BitmapFactory.Options().apply {
                        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                        inDither = true
                    }
                ) ?: return@runCatching null
                if (decodedBitmap.width <= 0 || decodedBitmap.height <= 0) {
                    decodedBitmap.recycle()
                    return@runCatching null
                }
                decodedBitmap.asImageBitmap().also {
                    MilaTabPreviewBitmapCache.put(pathToDecode, it)
                }
            }.getOrNull()
        }
        // Keep the previous preview while a fresh capture decodes, so cards
        // never flash to the placeholder during tab or profile switches.
        if (decoded != null) value = decoded
    }
    val cardHeight = tabGridCardHeightDp(previewSize).dp
    val compactCardHeight = tabGridCompactCardHeightDp(previewSize).dp
    val previewHeight = tabGridPreviewHeightDp(previewSize).dp
    val thumbnailWidth = when (previewSize) {
        "Spacious" -> MilaTokens.Space.dp144
        "Comfortable" -> MilaTokens.Space.dp128
        else -> MilaTokens.Space.dp112
    }
    val domain = remember(tab.url) {
        if (blankTab) "Mila Home"
        else runCatching { tab.url.toUri().host?.removePrefix("www.") }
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
        isSelected -> milaBlendColor(cardSurface, MaterialTheme.colorScheme.tertiary, 0.10f)
        isCurrent -> milaBlendColor(cardSurface, MaterialTheme.colorScheme.primary, 0.07f)
        else -> cardSurface
    }
    val animatedOutline by animateColorAsState(
        targetValue = outline,
        animationSpec = tween(sharedMotionDuration, easing = FastOutSlowInEasing),
        label = "Tab preview outline"
    )
    val animatedContainer by animateColorAsState(
        targetValue = container,
        animationSpec = tween(sharedMotionDuration, easing = FastOutSlowInEasing),
        label = "Tab preview surface"
    )

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compactGrid = maxWidth < MilaTokens.Space.dp260
        Card(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compactGrid) compactCardHeight else cardHeight)
                .then(dragModifier)
                .semantics { contentDescription = "Preview of $previewTitle ($domain)" }
                .border(
                    if (isCurrent || isSelected) MilaTokens.Space.dp1_4 else MilaTokens.Space.dp0_7,
                    animatedOutline,
                    milaCorner(MilaTokens.Space.dp18)
                )
                ,
            shape = milaCorner(MilaTokens.Space.dp18),
            colors = CardDefaults.cardColors(containerColor = animatedContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isCurrent || isSelected) MilaTokens.Space.dp1 else MilaTokens.Space.dp0)
        ) {
            if (compactGrid) {
                Column(
                    Modifier.fillMaxSize().padding(MilaTokens.Space.dp7),
                    verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(milaCorner(MilaTokens.Space.dp12))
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
                            MilaIconOrb(Icons.Default.Public, size = MilaTokens.Space.dp36, iconSize = MilaTokens.Space.dp21)
                        }
                        if (tab.loading) {
                            LinearProgressIndicator(
                                progress = { pageProgress.coerceIn(0, 100) / 100f },
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(MilaTokens.Space.dp2)
                            )
                        }
                        if (isCurrent || !groupName.isNullOrBlank()) {
                            Row(
                                Modifier.align(Alignment.TopStart).padding(MilaTokens.Space.dp5),
                                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isCurrent) Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        "CURRENT",
                                        Modifier.padding(horizontal = MilaTokens.Space.dp7, vertical = MilaTokens.Space.dp3),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontSize = MilaTokens.Type.micro,
                                        lineHeight = MilaTokens.Type.microPlus,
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
                                size = MilaTokens.Space.dp20,
                                iconSize = MilaTokens.Space.dp11,
                                modifier = Modifier.align(Alignment.TopEnd).padding(MilaTokens.Space.dp5)
                            )
                        }
                        Surface(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(MilaTokens.Space.dp3),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
                            shape = CircleShape,
                            shadowElevation = MilaTokens.Space.dp1,
                            border = androidx.compose.foundation.BorderStroke(
                                MilaTokens.Space.dp0_6, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        ) {
                            Row(
                                Modifier.padding(horizontal = MilaTokens.Space.dp1, vertical = MilaTokens.Space.dp1),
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
                        Modifier.fillMaxWidth().height(MilaTokens.Space.dp30),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp0)) {
                            pageTitle?.let {
                                Text(
                                    it,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = MilaTokens.Type.tiny,
                                    lineHeight = MilaTokens.Type.caption,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                domain,
                                fontWeight = FontWeight.Medium,
                                fontSize = MilaTokens.Type.microPlus,
                                lineHeight = MilaTokens.Type.tiny,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp10)
                ) {
                    Box(
                        Modifier
                            .width(thumbnailWidth)
                            .height(previewHeight)
                            .clip(milaCorner(MilaTokens.Space.dp12))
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
                            MilaIconOrb(Icons.Default.Public, size = MilaTokens.Space.dp36, iconSize = MilaTokens.Space.dp21)
                        }
                        if (tab.loading) LinearProgressIndicator(
                            progress = { pageProgress.coerceIn(0, 100) / 100f },
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(MilaTokens.Space.dp2)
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
                                fontSize = MilaTokens.Type.caption,
                                lineHeight = MilaTokens.Type.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            domain,
                            fontWeight = FontWeight.Medium,
                            fontSize = MilaTokens.Type.microPlus,
                            lineHeight = MilaTokens.Type.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isCurrent || !groupName.isNullOrBlank() || isPinned) {
                            Spacer(Modifier.height(MilaTokens.Space.dp6))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isCurrent) Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        "Current",
                                        Modifier.padding(horizontal = MilaTokens.Space.dp6, vertical = MilaTokens.Space.dp3),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontSize = MilaTokens.Type.micro,
                                        lineHeight = MilaTokens.Type.microPlus,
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
                                    size = MilaTokens.Space.dp19,
                                    iconSize = MilaTokens.Space.dp11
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
            .size(MilaTokens.Space.dp36)
            .clip(CircleShape)
            .milaButtonAction(description, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MilaIconOrb(icon, tint = tint, size = MilaTokens.Space.dp27, iconSize = MilaTokens.Space.dp14)
    }
}
@Composable
private fun AddTabCard(previewSize: String, onClick: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Match the actual tab card mode and height for this grid cell. In
        // particular, wide/tablet cells use the compact horizontal card height
        // instead of leaving a tall New tab tile beside short tab previews.
        val compactGrid = maxWidth < MilaTokens.Space.dp260
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth()
                .height(
                    (if (compactGrid) tabGridCompactCardHeightDp(previewSize)
                    else tabGridCardHeightDp(previewSize)).dp
                )
                .semantics { contentDescription = "New tab" },
            shape = milaCorner(MilaTokens.Space.dp15),
            colors = CardDefaults.cardColors(
                containerColor = milaBlendColor(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.primary,
                    0.05f
                )
            ),
            border = androidx.compose.foundation.BorderStroke(
                MilaTokens.Space.dp1, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = MilaTokens.Space.dp0)
        ) {
            if (compactGrid) {
                Column(
                    Modifier.fillMaxSize().padding(MilaTokens.Space.dp7),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    MilaIconOrb(Icons.Default.Add, size = MilaTokens.Space.dp32, iconSize = MilaTokens.Space.dp18)
                    Spacer(Modifier.height(MilaTokens.Space.dp5))
                    Text(
                        "New tab",
                        fontSize = MilaTokens.Type.captionStrong,
                        lineHeight = MilaTokens.Type.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        "Open a fresh page",
                        fontSize = MilaTokens.Type.microStrong,
                        lineHeight = MilaTokens.Type.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                Column(
                    Modifier.fillMaxSize().padding(MilaTokens.Space.dp10),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    MilaIconOrb(Icons.Default.Add, size = MilaTokens.Space.dp42, iconSize = MilaTokens.Space.dp23)
                    Spacer(Modifier.height(MilaTokens.Space.dp6))
                    Text(
                        "New tab",
                        fontSize = MilaTokens.Type.bodySmall,
                        lineHeight = MilaTokens.Type.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        "Open a fresh page",
                        fontSize = MilaTokens.Type.tiny,
                        lineHeight = MilaTokens.Type.label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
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
    ) {
    Column(
        Modifier
            .fillMaxWidth()
            // The sheet host already applies IME insets; adding them twice
            // made the editor jump while the keyboard opened and closed.
            .heightIn(max = MilaTokens.Layout.Profile.editorMaxHeight)
            .padding(horizontal = MilaTokens.Layout.Profile.editorInset)
            .padding(bottom = MilaTokens.Layout.Profile.editorBottomInset),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.editorSectionGap)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .then(if (LocalMilaAnimationsEnabled.current) Modifier.animateContentSize(
                    animationSpec = tween(
                        durationMillis = MilaTokens.Motion.transition,
                        easing = FastOutSlowInEasing
                    )
                ) else Modifier)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.editorSectionGap)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (controller.profileEditorId == null) "Create profile" else "Edit profile",
                modifier = Modifier.weight(1f),
                fontSize = MilaTokens.Type.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            MilaProfileOrbPreference(
                icon = profileGlyph(controller.profileDraftIconKey),
                tint = profileAccent,
                checked = controller.profileDraftIconOrbEnabled,
                onCheckedChange = { controller.profileDraftIconOrbEnabled = it }
            )
        }
        BasicTextField(
            value = controller.profileDraftName,
            onValueChange = { controller.profileDraftName = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = MilaTokens.Type.body,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(profileAccent),
            modifier = Modifier.fillMaxWidth().height(MilaTokens.Layout.Profile.editorFieldHeight),
            decorationBox = { innerTextField ->
                Row(
                    Modifier.fillMaxSize()
                        .clip(milaCorner(MilaTokens.Space.dp13))
                        .background(profileAccent.copy(alpha = 0.075f))
                        .border(MilaTokens.Space.dp1, profileAccent.copy(alpha = 0.27f), milaCorner(MilaTokens.Space.dp13))
                        .padding(horizontal = MilaTokens.Space.dp13),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (controller.profileDraftName.isBlank()) {
                            Text(
                                "Name",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = MilaTokens.Type.bodySmall
                            )
                        }
                        innerTextField()
                    }
                }
            }
        )
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.editorRowGap)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.editorRowGap),
                verticalAlignment = Alignment.CenterVertically) {
                ProfileEditorPickerPill(
                    "Icon", "Profile icon", profileAccent, expandedProfilePicker == "icons",
                    Modifier.weight(1f),
                    leadingContent = {
                        ProfileIconMark(profileGlyph(controller.profileDraftIconKey), tint = profileAccent, orbEnabled = controller.profileDraftIconOrbEnabled, size = MilaTokens.Space.dp17, iconSize = MilaTokens.Space.dp10)
                    }
                ) {
                    if (expandedProfilePicker != "icons") focusManager.clearFocus()
                    expandedProfilePicker = if (expandedProfilePicker == "icons") "" else "icons"
                }
                ProfileEditorPickerPill(
                    "Color", "Profile color", profileAccent, expandedProfilePicker == "colors",
                    Modifier.weight(1f),
                    leadingContent = {
                        Box(Modifier.size(MilaTokens.Space.dp15).clip(CircleShape).background(profileAccent)
                            .border(MilaTokens.Space.dp0_8, profileAccent.copy(alpha = 0.65f), CircleShape))
                    }
                ) {
                    if (expandedProfilePicker != "colors") focusManager.clearFocus()
                    expandedProfilePicker = if (expandedProfilePicker == "colors") "" else "colors"
                }
            }
            Row(Modifier.fillMaxWidth()) {
                val draftGradient = milaGradients[
                    controller.profileDraftToolbarGradientIndex.coerceIn(0, milaGradients.lastIndex)
                ]
                ProfileEditorPickerPill(
                    "Gradient", "Pill gradient", profileAccent,
                    expandedProfilePicker == "pill-gradient",
                    Modifier.fillMaxWidth(),
                    leadingContent = {
                        Box(Modifier.size(MilaTokens.Space.dp15).clip(CircleShape).background(Brush.linearGradient(listOf(
                            Color(draftGradient.startColor.toInt()), Color(draftGradient.endColor.toInt())
                        ))))
                    }
                ) {
                    if (expandedProfilePicker != "pill-gradient") focusManager.clearFocus()
                    expandedProfilePicker = if (expandedProfilePicker == "pill-gradient") "" else "pill-gradient"
                }
            }
        }
        if (expandedProfilePicker == "icons") {
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = milaCorner(MilaTokens.Space.dp15),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_8, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp7, vertical = MilaTokens.Space.dp7),
                    verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
                ) {
                    Text("Choose profile icon", fontSize = MilaTokens.Type.caption, fontWeight = FontWeight.SemiBold,
                        color = profileAccent)
                    profileIconKeys.chunked(5).forEach { rowKeys ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically) {
                            rowKeys.forEach { key ->
                                val selected = controller.profileDraftIconKey == key
                                Box(
                                    modifier = Modifier.size(MilaTokens.Space.dp42).clip(milaCorner(MilaTokens.Space.dp12))
                                        .then(if (selected) Modifier.border(MilaTokens.Space.dp1_5, profileAccent, milaCorner(MilaTokens.Space.dp12)) else Modifier)
                                        .background(if (selected) profileAccent.copy(alpha = 0.15f) else Color.Transparent)
                                        .milaButtonAction(
                                            "$key profile icon",
                                            selected = selected,
                                            onClick = { controller.profileDraftIconKey = key }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ProfileIconMark(
                                        profileGlyph(key),
                                        tint = profileAccent,
                                        orbEnabled = controller.profileDraftIconOrbEnabled,
                                        size = MilaTokens.Space.dp25,
                                        iconSize = MilaTokens.Space.dp15
                                    )
                                }
                            }
                            repeat(5 - rowKeys.size) { Spacer(Modifier.size(MilaTokens.Space.dp42)) }
                        }
                    }
                }
            }
        }
        if (expandedProfilePicker == "pill-gradient") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = milaCorner(MilaTokens.Space.dp14),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_8, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp8),
                    verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Omnibox gradient",
                            fontSize = MilaTokens.Type.tiny,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            milaGradients[controller.profileDraftToolbarGradientIndex.coerceIn(0, milaGradients.lastIndex)].name,
                            fontSize = MilaTokens.Type.microPlus,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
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
                                    modifier = Modifier.size(MilaTokens.Space.dp30).clip(CircleShape)
                                        .milaButtonAction(
                                            "${gradient.name} pill gradient",
                                            selected = selected,
                                            onClick = { controller.profileDraftToolbarGradientIndex = index }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier.size(MilaTokens.Space.dp22).clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(
                                                Color(gradient.startColor.toInt()), Color(gradient.endColor.toInt())
                                            )))
                                            .then(
                                                if (selected) Modifier.border(MilaTokens.Space.dp2, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier.border(MilaTokens.Space.dp0_8, profileAccent.copy(alpha = 0.28f), CircleShape)
                                            )
                                    )
                                    if (selected) {
                                        MaterialIcon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MilaTokens.Colors.lightSurface,
                                            modifier = Modifier.size(MilaTokens.Space.dp11)
                                        )
                                    }
                                }
                            }
                            repeat(7 - rowGradients.size) { Spacer(Modifier.size(MilaTokens.Space.dp30)) }
                        }
                    }
                }
            }
        }
        if (expandedProfilePicker == "colors") {
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = milaCorner(MilaTokens.Space.dp15),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_8, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp7, vertical = MilaTokens.Space.dp7),
                    verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Choose profile color", fontSize = MilaTokens.Type.caption, fontWeight = FontWeight.SemiBold,
                            color = profileAccent)
                        Spacer(Modifier.weight(1f))
                        Text(milaPalettes[controller.profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].name,
                            fontSize = MilaTokens.Type.caption, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    milaPalettes.chunked(5).forEachIndexed { rowIndex, rowPalettes ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            rowPalettes.forEachIndexed { indexInRow, palette ->
                                val index = rowIndex * 5 + indexInRow
                                Box(
                                    modifier = Modifier.size(MilaTokens.Space.dp42).accessibleSwatch("Profile color ${palette.name}") {
                                        controller.profileDraftAccent = index
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier.size(MilaTokens.Space.dp23).clip(CircleShape)
                                            .background(paletteBrush(palette))
                                            .then(if (controller.profileDraftAccent == index)
                                                Modifier.border(MilaTokens.Space.dp2, profileAccent, CircleShape) else Modifier),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (controller.profileDraftAccent == index) {
                                            Icon(Icons.Default.Check, null, tint = MilaTokens.Colors.lightSurface,
                                                modifier = Modifier.size(MilaTokens.Space.dp13))
                                        }
                                    }
                                }
                            }
                            repeat(5 - rowPalettes.size) { Spacer(Modifier.size(MilaTokens.Space.dp42)) }
                        }
                    }
                }
            }
        }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileManagerActionButton(
                "Cancel",
                "Cancel profile editing",
                Icons.Default.Close,
                Modifier.weight(1f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            ) { controller.cancelProfileEditor() }
            ProfileManagerActionButton(
                "Save",
                "Save profile",
                Icons.Default.Check,
                Modifier.weight(1f),
                enabled = controller.profileDraftName.isNotBlank()
            ) { controller.saveProfileDraft() }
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
    val shape = milaCorner(MilaTokens.Layout.Settings.categoryCornerRadius)
    val animationsEnabled = LocalMilaAnimationsEnabled.current
    val motion = if (animationsEnabled) MilaTokens.Motion.transition else MilaTokens.Motion.none
    val containerColor by animateColorAsState(
        targetValue = if (expanded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f),
        animationSpec = tween(motion, easing = FastOutSlowInEasing),
        label = "Settings category fill"
    )
    val borderColor by animateColorAsState(
        targetValue = if (expanded) accent.copy(alpha = 0.38f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
        animationSpec = tween(motion, easing = FastOutSlowInEasing),
        label = "Settings category border"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .border(
                if (expanded) MilaTokens.Space.dp1 else MilaTokens.Space.dp0_7,
                borderColor,
                shape
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MilaTokens.Layout.Settings.categoryMinHeight)
                .milaButtonAction(
                    "$title. $summary. ${if (expanded) "Expanded" else "Collapsed"}",
                    selected = expanded,
                    onClick = onClick
                )
                .padding(horizontal = MilaTokens.Layout.Settings.categoryHeaderHorizontalPadding, vertical = MilaTokens.Layout.Settings.categoryHeaderVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.categoryHeaderGap)
        ) {
            MilaIconOrb(icon, tint = accent, size = MilaTokens.Layout.Settings.categoryIconSize, iconSize = MilaTokens.Layout.Settings.categoryIconGlyphSize)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp3)) {
                Text(title, fontSize = MilaTokens.Type.bodySmall, lineHeight = MilaTokens.Type.bodyLarge, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(summary, fontSize = MilaTokens.Type.caption, lineHeight = MilaTokens.Type.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null, tint = accent, modifier = Modifier.size(MilaTokens.Space.dp19))
        }
        MilaAnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing))
        ) {
            Column(
                Modifier.fillMaxWidth().padding(
                    start = MilaTokens.Layout.Settings.categoryContentHorizontalInset,
                    end = MilaTokens.Layout.Settings.categoryContentHorizontalInset,
                    top = MilaTokens.Layout.Settings.categoryContentTopInset,
                    bottom = MilaTokens.Layout.Settings.categoryContentBottomInset
                ),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.categoryContentGap)
            ) { content() }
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
    val optionShape = milaCorner(MilaTokens.Layout.Dialog.optionCornerRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MilaTokens.Layout.Dialog.optionHeight)
            .clip(optionShape)
            .background(
                if (checked) accent.copy(alpha = 0.085f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
            )
            .border(
                MilaTokens.Space.dp0_8,
                if (checked) accent.copy(alpha = 0.38f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.46f),
                optionShape
            )
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onChange
            )
            .padding(
                horizontal = MilaTokens.Layout.Dialog.optionHorizontalPadding,
                vertical = MilaTokens.Layout.Dialog.optionVerticalPadding
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.optionContentGap)
    ) {
        MilaIconOrb(
            icon,
            tint = if (checked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            size = MilaTokens.Layout.Dialog.optionIconSize,
            iconSize = MilaTokens.Layout.Dialog.optionIconGlyphSize
        )
        Text(
            title,
            modifier = Modifier.weight(1f),
            fontSize = MilaTokens.Type.bodySmall,
            lineHeight = MilaTokens.Type.bodyLarge,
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
                "dynamic palette mila palette accent strength soft ui soft surfaces rounded borders",
                "interface density action labels icon size corner style",
                "floating toolbar toolbar placement hide toolbar while scrolling address label toolbar size visible toolbar actions back button home button tabs button reload button website icon",
                "app animations reduce page blur restore appearance browser layout defaults"
            ),
            "Search & home" to listOf(
                "search engine google bing duckduckgo brave yahoo yandex startpage provider",
                "address suggestions"
            ),
            "Browsing & websites" to listOf(
                "website behavior javascript pop up windows load images",
                "tabs tab card size tab previews confirm closing tabs swipe to refresh stop loading button cancel loading x button",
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
            "About" to listOf("mila browse version application information donate crypto evm ethereum base polygon email support")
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
            withFrameNanos { }
            if (searchActive) {
                searchFocusRequester.requestFocus()
                searchKeyboardController?.show()
            }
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

    Column(Modifier.fillMaxSize().padding(horizontal = MilaTokens.Layout.Settings.screenInset)) {
        ScreenHeader(
            title = "Settings",
            subtitle = "",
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
            verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.sectionGap)
        ) {
            MilaAnimatedVisibility(visible = searchActive) {
                MilaSearchInputField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = "Search all settings",
                    modifier = Modifier.fillMaxWidth(),
                    accent = MaterialTheme.colorScheme.primary,
                    clearDescription = "Close settings search",
                    onClear = {
                        filter = ""
                        searchActive = false
                    },
                    focusRequester = searchFocusRequester
                )
            }

            if (filter.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.66f),
                    border = androidx.compose.foundation.BorderStroke(
                        MilaTokens.Space.dp0_6,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    )
                ) {
                    Text(
                        if (matchingCategories.isEmpty()) "No matching settings"
                        else "${matchingCategories.size} matching settings areas",
                        modifier = Modifier.padding(horizontal = MilaTokens.Space.dp12, vertical = MilaTokens.Space.dp6),
                        fontSize = MilaTokens.Type.tiny,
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
                    summary = "Search provider and address suggestions",
                    icon = Icons.Default.Search,
                    expanded = expandedCategory == "Search & home",
                    onClick = { expandedCategory = toggleSettingsCategory(expandedCategory, "Search & home") }
                ) {
                    SectionTitle("Search")
                    SettingChoice(
                        "Search engine",
                        controller.searchEngine,
                        listOf("Google", "Bing", "DuckDuckGo", "Brave", "Yahoo", "Yandex", "Startpage"),
                        helpText = "Choose which search provider receives searches entered without a web address."
                    ) { controller.updateSearchEngine(it) }
                    SettingSwitch(
                        "Address suggestions",
                        null,
                        controller.addressSuggestionsEnabled,
                        onChange = controller::updateAddressSuggestionsEnabled,
                        helpText = "Show suggestions while editing the address or search field."
                    )
                    SectionTitle("Home & start page")
                    SettingChoice(
                        "Home button",
                        controller.homePageMode,
                        listOf("Home", "New tab", "Start page", "History"),
                        helpText = "Choose what the Home button opens. Home keeps the New Tab page in the current tab. Start page loads your own URL. History opens the History screen."
                    ) { controller.updateHomePageMode(it) }
                    if (controller.homePageMode == "Start page") {
                        OutlinedTextField(
                            colors = milaSearchFieldColors(),
                            value = controller.startPageUrl,
                            onValueChange = controller::updateStartPageUrl,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Start page URL", fontSize = MilaTokens.Type.label) },
                            placeholder = { Text("https://example.com", fontSize = MilaTokens.Type.label) }
                        )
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
                        "Dialogs", null, controller.dialogsEnabled,
                        onChange = controller::updateDialogsEnabled,
                        helpText = "Show in-app confirmation dialogs for downloads, external apps and other actions."
                    )
                    SettingSwitch(
                        "Warnings and notices", null, controller.warningsEnabled,
                        onChange = controller::updateWarningsEnabled,
                        helpText = "Show warning and status messages for actions and errors."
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
                    SettingSwitch(
                        "Stop loading button",
                        "Show an X in the toolbar to cancel page loading. Turn it off to hide the X.",
                        controller.showStopLoadingButton,
                        onChange = controller::updateShowStopLoadingButton
                    )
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
                        fontSize = MilaTokens.Type.label,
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
                    val aboutContext = LocalContext.current
                    SettingAction("Mila Browse", "Version ${BuildConfig.VERSION_NAME}", Icons.Default.Info) {
                        runCatching {
                            aboutContext.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/mila-build/MilaBrowse-Android"))
                            )
                        }
                    }
                    val donateContext = LocalContext.current
                    var showDonateGuide by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = MilaTokens.Space.dp48)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
                            .border(MilaTokens.Space.dp0_6, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f), CircleShape)
                            .milaButtonAction("Donate", onClick = { showDonateGuide = true })
                            .padding(horizontal = MilaTokens.Space.dp10, vertical = MilaTokens.Space.dp5),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
                    ) {
                        MilaIconOrb(Icons.Default.Favorite, tint = LocalMilaProfileAccent.current, size = MilaTokens.Space.dp29, iconSize = MilaTokens.Space.dp16)
                        Column(Modifier.weight(1f)) {
                            Text("Donate", fontSize = MilaTokens.Type.label, fontWeight = FontWeight.Medium)
                            Text(
                                "How to send crypto or contact me",
                                fontSize = MilaTokens.Type.microPlus,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            modifier = Modifier.size(MilaTokens.Space.dp34).clip(CircleShape)
                                .milaButtonAction("Donate guide", onClick = { showDonateGuide = true }),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            border = androidx.compose.foundation.BorderStroke(
                                MilaTokens.Space.dp0_8,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)
                            )
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.HelpOutline,
                                    contentDescription = "Donate guide",
                                    modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp16)),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (showDonateGuide) {
                        val donateAddress = "0x8A7cCD42cc151d0D62933B7f29A9e85082E54c2c"
                        MilaCompactDialog(
                            onDismissRequest = { showDonateGuide = false },
                            headerIcon = Icons.Default.Favorite,
                            title = { Text("Support Mila Browse") },
                            headerSupportingText = "Donate with crypto or send a message",
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)) {
                                    Text(
                                        "Mila Browse is free and has no ads or trackers. A donation is optional and any amount is welcome.",
                                        fontSize = MilaTokens.Type.bodySmall,
                                        lineHeight = MilaTokens.Type.titleSmall
                                    )
                                    Text(
                                        "Crypto",
                                        fontSize = MilaTokens.Type.label,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Send ETH or any token on an EVM network such as Ethereum, Base, Polygon, Arbitrum or BNB Chain to this address:",
                                        fontSize = MilaTokens.Type.label,
                                        lineHeight = MilaTokens.Type.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = milaCorner(MilaTokens.Space.dp14),
                                        color = LocalMilaProfileAccent.current.copy(alpha = 0.10f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            MilaTokens.Space.dp0_7,
                                            LocalMilaProfileAccent.current.copy(alpha = 0.30f)
                                        )
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                donateAddress,
                                                modifier = Modifier.fillMaxWidth().padding(MilaTokens.Space.dp10),
                                                fontSize = MilaTokens.Type.label,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MilaPillAction(
                                            label = "Copy address",
                                            accent = LocalMilaProfileAccent.current,
                                            modifier = Modifier.weight(1f),
                                            height = MilaTokens.Space.dp36,
                                            maxWidth = null,
                                            leadingContent = {
                                                MilaIconOrb(
                                                    Icons.Default.ContentCopy,
                                                    tint = LocalMilaProfileAccent.current,
                                                    size = MilaTokens.Space.dp22,
                                                    iconSize = MilaTokens.Space.dp12
                                                )
                                            }
                                        ) {
                                            val clipboard = donateContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("EVM address", donateAddress))
                                            controller.notifyToast("Crypto address copied")
                                        }
                                        MilaPillAction(
                                            label = "Email",
                                            accent = LocalMilaProfileAccent.current,
                                            modifier = Modifier.weight(1f),
                                            height = MilaTokens.Space.dp36,
                                            maxWidth = null,
                                            leadingContent = {
                                                MilaIconOrb(
                                                    Icons.Default.Email,
                                                    tint = LocalMilaProfileAccent.current,
                                                    size = MilaTokens.Space.dp22,
                                                    iconSize = MilaTokens.Space.dp12
                                                )
                                            }
                                        ) {
                                            runCatching {
                                                donateContext.startActivity(
                                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:gospelahaneku500@gmail.com"))
                                                )
                                            }.onFailure { controller.notifyToast("No email app is available") }
                                        }
                                    }
                                    Text(
                                        "Solana",
                                        fontSize = MilaTokens.Type.label,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Send SOL or any Solana token to this address:",
                                        fontSize = MilaTokens.Type.label,
                                        lineHeight = MilaTokens.Type.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = milaCorner(MilaTokens.Space.dp14),
                                        color = LocalMilaProfileAccent.current.copy(alpha = 0.10f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            MilaTokens.Space.dp0_7,
                                            LocalMilaProfileAccent.current.copy(alpha = 0.30f)
                                        )
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                "8QbuR28G8BvsXm7E4kKpd6idgte6UJ6M9EMSPPVrKgd3",
                                                modifier = Modifier.fillMaxWidth().padding(MilaTokens.Space.dp10),
                                                fontSize = MilaTokens.Type.label,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    MilaPillAction(
                                        label = "Copy Solana address",
                                        accent = LocalMilaProfileAccent.current,
                                        modifier = Modifier.fillMaxWidth(),
                                        height = MilaTokens.Space.dp36,
                                        maxWidth = null,
                                        leadingContent = {
                                            MilaIconOrb(
                                                Icons.Default.ContentCopy,
                                                tint = LocalMilaProfileAccent.current,
                                                size = MilaTokens.Space.dp22,
                                                iconSize = MilaTokens.Space.dp12
                                            )
                                        }
                                    ) {
                                        val clipboard = donateContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Solana address", "8QbuR28G8BvsXm7E4kKpd6idgte6UJ6M9EMSPPVrKgd3"))
                                        controller.notifyToast("Solana address copied")
                                    }
                                    Text(
                                        "Other ways",
                                        fontSize = MilaTokens.Type.label,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Email gospelahaneku500@gmail.com for questions or other donation methods. Check the address before you send. Crypto transfers cannot be reversed.",
                                        fontSize = MilaTokens.Type.label,
                                        lineHeight = MilaTokens.Type.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showDonateGuide = false }) { Text("Done") }
                            }
                        )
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
        headerIcon = Icons.Default.Delete,
        headerIconTint = MaterialTheme.colorScheme.error,
        headerSupportingText = "Choose what to remove from ${controller.activeProfile?.name ?: "this profile"}.",
        title = { Text("Clear browsing data") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.optionContentGap)) {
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
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AppearanceSettingsContent(controller: BrowserController) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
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
        SettingSwitch(
            "Soft UI",
            "Use soft surfaces, clear borders and rounder corners across the app.",
            controller.softUiEnabled,
            onChange = controller::updateSoftUiEnabled,
            helpText = "Applies soft tinted surfaces, clearer borders and rounder corners to cards, menus, sheets, dialogs and buttons. Turn it off to restore the standard Mila surfaces. AMOLED keeps its true black backdrop."
        )

        SectionTitle("Mila palette & accent")
        Column(
            Modifier.fillMaxWidth().padding(vertical = MilaTokens.Space.dp4),
            verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
        ) {
            milaPalettes.withIndex().toList().chunked(5).forEach { paletteRow ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    paletteRow.forEach { (index, palette) ->
                        Box(
                            modifier = Modifier.size(MilaTokens.Space.dp46).clip(CircleShape).milaButtonAction("Palette ${palette.name}", onClick = {
                                controller.setPalette(index)
                            }),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.size(MilaTokens.Space.dp25).clip(CircleShape)
                                    .background(paletteBrush(palette))
                                    .then(
                                        if (controller.activePaletteIndex == index) {
                                            Modifier.border(MilaTokens.Space.dp2, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (controller.activePaletteIndex == index) {
                                    MaterialIcon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MilaTokens.Colors.lightSurface,
                                        modifier = Modifier.size(MilaTokens.Space.dp13)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(
            "App palette · ${milaPalettes[controller.activePaletteIndex.coerceIn(0, milaPalettes.lastIndex)].name}",
            fontSize = MilaTokens.Type.caption,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SettingChoice("Accent strength", controller.accentStrength, accentStrengthOptions) {
            controller.updateAccentStrength(it)
        }

        SectionTitle("Interface")
        SettingChoice(
            "Interface density",
            controller.interfaceDensity,
            listOf("Compact", "Comfortable", "Spacious"),
            helpText = "Compact keeps controls tight; Comfortable balances space and readability; Spacious increases touch targets and breathing room."
        ) {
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
        SettingSwitch(
            "Hide toolbar while scrolling",
            "Hide the toolbar while you scroll down. Scroll up to show it again.",
            controller.hideToolbarOnScroll,
            onChange = controller::updateHideToolbarOnScroll
        )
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
    val importScope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            importScope.launch {
                val imported = runCatching {
                    withContext(Dispatchers.IO) {
                        var displayName = "Imported script.txt"
                        context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                        }
                        val mimeType = context.contentResolver.getType(uri)
                        if (!isSupportedUserScriptFileName(displayName) && !isTextMimeType(mimeType)) {
                            throw IllegalArgumentException("Choose a text or JavaScript source file")
                        }
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("The selected file could not be opened")
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        input.use { stream ->
                            while (true) {
                                val read = stream.read(buffer)
                                if (read < 0) break
                                if (output.size() + read > 512_000) {
                                    throw IllegalArgumentException("Script files must be 512 KB or smaller")
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                        val sourceBytes = output.toByteArray()
                        if (sourceBytes.any { it == 0.toByte() }) {
                            throw IllegalArgumentException("The selected file is binary, not text source")
                        }
                        Triple(output.toString(Charsets.UTF_8.name()), displayName, mimeType)
                    }
                }
                imported.onSuccess { (script, displayName, mimeType) ->
                    controller.importScript(script, displayName, mimeType)
                }.onFailure {
                    controller.notifyToast(it.message ?: "Could not read script file")
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp14)) {
        ScreenHeader(if (controller.isScriptEditorOpen) "User script" else "User scripts", "") {
            if (controller.isScriptEditorOpen) {
                controller.isScriptEditorOpen = false
                controller.scriptEditorId = null
            } else controller.navigateToScreen(MilaScreen.BROWSER)
        }
        if (controller.isScriptEditorOpen) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp12)
            ) {
                OutlinedTextField(
                    colors = milaSearchFieldColors(),
                    value = controller.scriptDraftName,
                    onValueChange = { controller.scriptDraftName = it },
                    label = { Text("Script name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    colors = milaSearchFieldColors(),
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
                    colors = milaSearchFieldColors(),
                    value = controller.scriptDraftCode,
                    onValueChange = { controller.scriptDraftCode = it },
                    label = { Text("JavaScript") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = MilaTokens.Space.dp260),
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
                            size = MilaTokens.Space.dp29,
                            iconSize = MilaTokens.Space.dp15,
                            contentDescription = "Script editor help"
                        )
                    }
                }
                if (showScriptHelp) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = milaCorner(MilaTokens.Space.dp12)
                    ) {
                        Text(
                            "Use a site match such as https://example.com/* or *://*.example.com/*. Imported scripts keep their source and metadata and start disabled. Scripts can read and change matching pages.",
                            modifier = Modifier.padding(MilaTokens.Space.dp12),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = MilaTokens.Type.bodySmall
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
                        modifier = Modifier.size(MilaTokens.Space.dp48)
                    ) {
                        MilaIconOrb(
                            Icons.Default.Close,
                            tint = LocalMilaProfileAccent.current,
                            size = MilaTokens.Space.dp29,
                            iconSize = MilaTokens.Space.dp15,
                            contentDescription = "Cancel script editing"
                        )
                    }
                    IconButton(
                        onClick = { controller.saveScriptDraft() },
                        enabled = scriptPatternValid,
                        modifier = Modifier.size(MilaTokens.Space.dp48)
                    ) {
                        MilaIconOrb(
                            Icons.Default.Check,
                            tint = if (scriptPatternValid) LocalMilaProfileAccent.current
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            size = MilaTokens.Space.dp29,
                            iconSize = MilaTokens.Space.dp15,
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
                        modifier = Modifier.size(MilaTokens.Space.dp48)
                    ) {
                        MilaIconOrb(
                            Icons.Default.Add,
                            tint = LocalMilaProfileAccent.current,
                            size = MilaTokens.Space.dp29,
                            iconSize = MilaTokens.Space.dp15,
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
                        modifier = Modifier.size(MilaTokens.Space.dp48)
                    ) {
                        MilaIconOrb(
                            Icons.Default.FileUpload,
                            tint = LocalMilaProfileAccent.current,
                            size = MilaTokens.Space.dp29,
                            iconSize = MilaTokens.Space.dp15,
                            contentDescription = "Import a user script"
                        )
                    }
                }
                Spacer(Modifier.height(MilaTokens.Space.dp14))
                val scopedScripts = scriptsForProfile(controller.scripts, controller.activeProfileId)
                if (scopedScripts.isEmpty()) {
                    EmptyState("No user scripts", "Write or import a script", Icons.Default.Code) { controller.openScriptEditor(null) }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = MilaTokens.Space.dp24)
                    ) {
                        items(scopedScripts, key = { it.id }) { script ->
                            val scopeValid = isValidUserScriptMatchPattern(script.matchPattern)
                            PageListRow(
                                title = script.name,
                                url = if (scopeValid) script.matchPattern else "No site scope — edit before enabling",
                                icon = Icons.Default.Code,
                                onClick = { controller.openScriptEditor(script) },
                                onDelete = { controller.deleteUserScript(script.id) },
                                trailingContent = {
                                    MilaSwitchControl(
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
    // serializing it into Android's saved-instance-state Bundle. Parsing and
    // duplicate detection run off-main and are recomputed if the target changes.
    var pendingBookmarkImport by remember { mutableStateOf<String?>(null) }
    var importTargetProfileId by rememberSaveable { mutableStateOf(controller.activeProfileId) }
    var uniqueImportCandidates by remember { mutableStateOf<List<MilaBookmark>>(emptyList()) }
    var importCandidateCount by remember { mutableIntStateOf(0) }
    var duplicateImportCount by remember { mutableIntStateOf(0) }
    var importPreviewReady by remember { mutableStateOf(false) }
    var importPreviewProfileId by remember { mutableStateOf("") }
    val allBookmarksSnapshot = controller.bookmarks.toList()
    val previewReadyForTarget = importPreviewReady && importPreviewProfileId == importTargetProfileId
    val importableProfiles = controller.profiles.filterNot { it.id == "private" }

    LaunchedEffect(pendingBookmarkImport, importTargetProfileId, allBookmarksSnapshot) {
        val pending = pendingBookmarkImport
        if (pending == null) {
            uniqueImportCandidates = emptyList()
            importCandidateCount = 0
            duplicateImportCount = 0
            importPreviewReady = false
            importPreviewProfileId = ""
            return@LaunchedEffect
        }
        val targetProfileId = importTargetProfileId
        importPreviewReady = false
        val preview = runCatching {
            withContext(Dispatchers.Default) {
                val parsed = parseBookmarkHtml(pending, targetProfileId)
                val existing = allBookmarksSnapshot.filter { it.profileId == targetProfileId }
                val unique = uniqueBookmarksForImport(parsed, existing)
                Triple(parsed.size, unique, (parsed.size - unique.size).coerceAtLeast(0))
            }
        }
        if (pendingBookmarkImport != pending || importTargetProfileId != targetProfileId) return@LaunchedEffect
        preview.onSuccess { (total, unique, duplicates) ->
            if (total == 0) {
                pendingBookmarkImport = null
                controller.notifyToast("No valid web bookmarks found; saved bookmarks were left unchanged")
            } else {
                importCandidateCount = total
                uniqueImportCandidates = unique
                duplicateImportCount = duplicates
                importPreviewProfileId = targetProfileId
                importPreviewReady = true
            }
        }.onFailure {
            pendingBookmarkImport = null
            controller.notifyToast(it.message ?: "Couldn't preview bookmark file")
        }
    }

    val importScope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            importScope.launch {
                val data = runCatching {
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Couldn't open this bookmark file")
                        stream.use { input ->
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
                    }
                }
                if (controller.privateMode) {
                    controller.notifyToast("Bookmarks cannot be imported into Private Mode")
                } else {
                    data.onSuccess { html ->
                        importTargetProfileId = controller.activeProfileId
                        pendingBookmarkImport = html
                    }.onFailure {
                        controller.notifyToast(it.message ?: "Couldn't read bookmark file")
                    }
                }
            }
        }
    }
    val visible = bookmarks.filter { bookmark ->
        (selectedFolder == "All" || bookmark.folder == selectedFolder) &&
            (query.isBlank() || bookmark.title.contains(query, true) || bookmark.url.contains(query, true))
    }
    val orderedVisible = if (sortMode == "A–Z") visible.sortedBy { it.title.lowercase() } else visible
    Column(Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp14)) {
        ScreenHeader(
            "Bookmarks",
            "Profile-saved pages. Search and folder controls are kept out of the content until requested."
        ) { controller.navigateToScreen(MilaScreen.BROWSER) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp5),
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { searchExpanded = !searchExpanded; if (!searchExpanded) query = "" },
                modifier = Modifier.size(MilaTokens.Space.dp48)) {
                MilaIconOrb(
                    if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                    tint = LocalMilaProfileAccent.current,
                    size = MilaTokens.Space.dp30,
                    iconSize = MilaTokens.Space.dp16,
                    contentDescription = if (searchExpanded) "Close bookmark search" else "Search bookmarks"
                )
            }
            IconButton(onClick = { showNewFolder = true }, modifier = Modifier.size(MilaTokens.Space.dp48)) {
                MilaIconOrb(
                    Icons.Default.CreateNewFolder,
                    tint = LocalMilaProfileAccent.current,
                    size = MilaTokens.Space.dp30,
                    iconSize = MilaTokens.Space.dp16,
                    contentDescription = "New bookmark folder"
                )
            }
            IconButton(
                onClick = { picker.launch(arrayOf("text/html", "text/*", "application/x-netscape-bookmark")) },
                modifier = Modifier.size(MilaTokens.Space.dp48)
            ) {
                MilaIconOrb(
                    Icons.Default.FileUpload,
                    tint = LocalMilaProfileAccent.current,
                    size = MilaTokens.Space.dp30,
                    iconSize = MilaTokens.Space.dp16,
                    contentDescription = "Import bookmarks"
                )
            }
            if (bookmarks.isNotEmpty()) {
                IconButton(onClick = controller::shareBookmarkExport, modifier = Modifier.size(MilaTokens.Space.dp48)) {
                    MilaIconOrb(
                        Icons.Default.Share,
                        tint = LocalMilaProfileAccent.current,
                        size = MilaTokens.Space.dp30,
                        iconSize = MilaTokens.Space.dp16,
                        contentDescription = "Export bookmarks"
                    )
                }
            }
        }
        MilaAnimatedVisibility(visible = searchExpanded && bookmarks.isNotEmpty()) {
            MilaSearchInputField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search bookmarks",
                modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp8),
                clearDescription = "Clear bookmark search"
            )
        }
        if (bookmarks.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
            ) {
                (listOf("All") + folders).distinct().forEach { folder ->
                    FilterChip(
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder },
                        label = { Text(folder, fontSize = MilaTokens.Type.label) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)) {
                FilterChip(
                    selected = sortMode == "Recent",
                    onClick = { sortMode = "Recent" },
                    label = { Text("Recent", fontSize = MilaTokens.Type.label) }
                )
                FilterChip(
                    selected = sortMode == "A–Z",
                    onClick = { sortMode = "A–Z" },
                    label = { Text("A–Z", fontSize = MilaTokens.Type.label) }
                )
            }
        }
        if (bookmarks.isEmpty()) {
            EmptyState("No bookmarks", "Saved pages will appear here", Icons.Default.BookmarkBorder)
        } else if (orderedVisible.isEmpty()) {
            EmptyState("No matching bookmarks", "Try another folder or search term", Icons.Default.Search)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
            ) {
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
                                        size = MilaTokens.Space.dp29,
                                        iconSize = MilaTokens.Space.dp15,
                                        contentDescription = "Bookmark actions"
                                    )
                                }
                                MilaDropdownMenu(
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
                    colors = milaSearchFieldColors(),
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
                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)) {
                    Text("Import to", fontWeight = FontWeight.Medium, fontSize = MilaTokens.Type.label)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
                    ) {
                        importableProfiles.forEach { profile ->
                            FilterChip(
                                selected = importTargetProfileId == profile.id,
                                onClick = { importTargetProfileId = profile.id },
                                label = { Text(profile.name, fontSize = MilaTokens.Type.label) }
                            )
                        }
                    }
                    Text(
                        if (previewReadyForTarget) {
                            "${uniqueImportCandidates.size} new · $duplicateImportCount duplicates"
                        } else {
                            "Preparing preview…"
                        },
                        fontSize = MilaTokens.Type.label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Preview", fontSize = MilaTokens.Type.label, fontWeight = FontWeight.Medium)
                    if (!previewReadyForTarget) {
                        Text("Checking bookmark titles and addresses off the main thread.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = MilaTokens.Type.label)
                    } else if (uniqueImportCandidates.isEmpty()) {
                        Text("No new bookmarks to import.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = MilaTokens.Type.label)
                    } else {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = MilaTokens.Space.dp190).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
                        ) {
                            uniqueImportCandidates.take(6).forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)) {
                                    Text(item.title, fontSize = MilaTokens.Type.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.url, fontSize = MilaTokens.Type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.folder, fontSize = MilaTokens.Type.caption, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (uniqueImportCandidates.size > 6) {
                                Text("+${uniqueImportCandidates.size - 6} more", fontSize = MilaTokens.Type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = previewReadyForTarget &&
                        uniqueImportCandidates.isNotEmpty() &&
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
                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)) {
                    OutlinedTextField(
                        colors = milaSearchFieldColors(),
                        value = editTitle,
                        onValueChange = { editTitle = it.take(120) },
                        singleLine = true,
                        label = { Text("Title") }
                    )
                    OutlinedTextField(
                        colors = milaSearchFieldColors(),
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
    onRemove: () -> Unit,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelection: () -> Unit
) {
    var menuExpanded by remember(item.id) { mutableStateOf(false) }
    val host = item.url.toUri().host.orEmpty().removePrefix("www.")
    val title = item.title.trim().ifBlank { host.ifBlank { item.url } }
    val rowShape = milaCorner(MilaTokens.Space.dp15)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(rowShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        profileAccent.copy(alpha = if (isSelected) 0.12f else 0.065f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                    )
                )
            )
            .border(
                if (isSelected) MilaTokens.Space.dp1 else MilaTokens.Space.dp0_7,
                profileAccent.copy(alpha = if (isSelected) 0.40f else 0.16f),
                rowShape
            )
            .semantics(mergeDescendants = true) {
                contentDescription = if (selectionMode) "Select history entry: $title" else "Open history entry: $title"
                role = Role.Button
                if (selectionMode) selected = isSelected
            }
            .clickable {
                if (selectionMode) onToggleSelection() else onOpen()
            }
            .padding(start = MilaTokens.Space.dp9, end = MilaTokens.Space.dp5, top = MilaTokens.Space.dp7, bottom = MilaTokens.Space.dp7),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)
    ) {
        MilaIconOrb(
            if (selectionMode && isSelected) Icons.Default.Check else Icons.Default.History,
            tint = profileAccent,
            size = MilaTokens.Space.dp35,
            iconSize = MilaTokens.Space.dp17
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)) {
            Text(
                title, fontSize = MilaTokens.Type.label, lineHeight = MilaTokens.Type.bodyLarge, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                host.ifBlank { item.url }, fontSize = MilaTokens.Type.microPlus, lineHeight = MilaTokens.Type.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Surface(color = profileAccent.copy(alpha = 0.08f), shape = milaCorner(MilaTokens.Space.dp7)) {
                Text(
                    formatHistoryVisitTime(item.visitedAt, LocalDate.now()),
                    modifier = Modifier.padding(horizontal = MilaTokens.Space.dp6, vertical = MilaTokens.Space.dp2),
                    fontSize = MilaTokens.Type.micro, lineHeight = MilaTokens.Type.tiny, color = profileAccent,
                    fontWeight = FontWeight.SemiBold, maxLines = 1
                )
            }
        }
        if (selectionMode) {
            MilaIconOrb(
                if (isSelected) Icons.Default.Check else Icons.Default.Add,
                tint = if (isSelected) profileAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                size = MilaTokens.Space.dp31,
                iconSize = MilaTokens.Space.dp15
            )
        } else {
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                    MilaIconOrb(
                        Icons.Default.MoreVert, tint = profileAccent, size = MilaTokens.Space.dp29, iconSize = MilaTokens.Space.dp15,
                        contentDescription = "History actions for $title"
                    )
                }
                MilaDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Open page") },
                        leadingIcon = { MilaIconOrb(Icons.Default.OpenInBrowser, tint = profileAccent, size = MilaTokens.Space.dp25, iconSize = MilaTokens.Space.dp13) },
                        onClick = { menuExpanded = false; onOpen() }
                    )
                    DropdownMenuItem(
                        text = { Text("Remove from history") },
                        leadingIcon = { MilaIconOrb(Icons.Default.Delete, tint = MaterialTheme.colorScheme.error, size = MilaTokens.Space.dp25, iconSize = MilaTokens.Space.dp13) },
                        onClick = { menuExpanded = false; onRemove() }
                    )
                }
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
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    val selectedHistoryIds = remember { mutableStateListOf<String>() }
    val visibleHistory = filterHistoryItems(history, query)
    val today = LocalDate.now()
    val groupedHistory = remember(visibleHistory, today) {
        visibleHistory.sortedByDescending { it.visitedAt }
            .groupBy { historySectionTitle(it.visitedAt, today) }.toList()
    }
    val profileAccent = LocalMilaProfileAccent.current

    Column(Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp14)) {
        ScreenHeader("History", "") {
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        Text(
            "Recent pages saved in ${controller.activeProfile?.name ?: "this profile"}",
            modifier = Modifier.padding(start = MilaTokens.Space.dp4, bottom = MilaTokens.Space.dp4),
            fontSize = MilaTokens.Type.tiny,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
        ) {
            MilaIconActionButton(
                if (searchExpanded) "Close history search" else "Search history",
                if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                modifier = Modifier.size(MilaTokens.Space.dp40), iconSize = MilaTokens.Space.dp16
            ) {
                searchExpanded = !searchExpanded
                if (!searchExpanded) query = ""
            }
            Surface(
                modifier = Modifier.weight(1f),
                color = profileAccent.copy(alpha = 0.075f),
                shape = milaCorner(MilaTokens.Space.dp10),
                border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_7, profileAccent.copy(alpha = 0.16f))
            ) {
                Text(
                    if (selectionMode) "${selectedHistoryIds.size} selected"
                    else "${visibleHistory.size} ${if (visibleHistory.size == 1) "visit" else "visits"}",
                    modifier = Modifier.padding(horizontal = MilaTokens.Space.dp9, vertical = MilaTokens.Space.dp6),
                    fontSize = MilaTokens.Type.tiny, fontWeight = FontWeight.SemiBold, color = profileAccent, maxLines = 1
                )
            }
            if (history.isNotEmpty()) {
                MilaIconActionButton(
                    if (selectionMode) "Exit history selection" else "Select history entries",
                    if (selectionMode) Icons.Default.Close else Icons.Default.Check,
                    modifier = Modifier.size(MilaTokens.Space.dp40), iconSize = MilaTokens.Space.dp16
                ) {
                    selectionMode = !selectionMode
                    selectedHistoryIds.clear()
                }
                Box {
                    IconButton(onClick = { historyMenuExpanded = true }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                        MilaIconOrb(Icons.Default.MoreVert, tint = profileAccent, size = MilaTokens.Space.dp30, iconSize = MilaTokens.Space.dp15,
                            contentDescription = "History options")
                    }
                    MilaDropdownMenu(expanded = historyMenuExpanded, onDismissRequest = { historyMenuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Clear profile history") },
                            leadingIcon = { MilaIconOrb(Icons.Default.Delete, tint = MaterialTheme.colorScheme.error, size = MilaTokens.Space.dp25, iconSize = MilaTokens.Space.dp13) },
                            onClick = { historyMenuExpanded = false; confirmClear = true }
                        )
                    }
                }
            }
        }
        MilaAnimatedVisibility(visible = searchExpanded) {
            MilaSearchInputField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search title or address",
                modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp8),
                accent = profileAccent,
                clearDescription = "Clear history search"
            )
        }
        MilaAnimatedVisibility(visible = selectionMode) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = MilaTokens.Space.dp3, bottom = MilaTokens.Space.dp7),
                shape = milaCorner(MilaTokens.Space.dp13),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_7, profileAccent.copy(alpha = 0.18f))
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp5),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5)
                ) {
                    Text(
                        "${selectedHistoryIds.size} selected",
                        modifier = Modifier.weight(1f), fontSize = MilaTokens.Type.tiny,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = {
                            val ids = visibleHistory.map { it.id }
                            if (ids.isNotEmpty() && ids.all { it in selectedHistoryIds }) {
                                selectedHistoryIds.removeAll(ids.toSet())
                            } else ids.forEach { if (it !in selectedHistoryIds) selectedHistoryIds.add(it) }
                        },
                        enabled = visibleHistory.isNotEmpty(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = MilaTokens.Space.dp7, vertical = MilaTokens.Space.dp3)
                    ) {
                        Text(if (visibleHistory.isNotEmpty() && visibleHistory.all { it.id in selectedHistoryIds }) "Clear all" else "Select all", fontSize = MilaTokens.Type.tiny)
                    }
                    TabSelectionAction("Delete", Icons.Default.Delete, MaterialTheme.colorScheme.error,
                        enabled = selectedHistoryIds.isNotEmpty()) {
                        controller.removeHistoryEntries(selectedHistoryIds.toList())
                        selectedHistoryIds.clear()
                        selectionMode = false
                    }
                }
            }
        }
        Spacer(Modifier.height(MilaTokens.Space.dp5))
        when {
            history.isEmpty() -> EmptyState(
                "No history yet", "Pages you visit in this profile will appear here.", Icons.Default.History
            ) { controller.navigateToScreen(MilaScreen.BROWSER) }
            visibleHistory.isEmpty() -> EmptyState(
                "No matching pages", "Try another page title or web address.", Icons.Default.Search
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = MilaTokens.Space.dp18),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
            ) {
                groupedHistory.forEach { (section, entries) ->
                    item(key = "history-section-$section") {
                        Surface(
                            modifier = Modifier.padding(start = MilaTokens.Space.dp2, top = MilaTokens.Space.dp8, bottom = MilaTokens.Space.dp2),
                            shape = milaCorner(MilaTokens.Space.dp9),
                            color = profileAccent.copy(alpha = 0.075f),
                            border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_7, profileAccent.copy(alpha = 0.16f))
                        ) {
                            Text(
                                section.uppercase(Locale.ROOT),
                                modifier = Modifier.padding(horizontal = MilaTokens.Space.dp9, vertical = MilaTokens.Space.dp4),
                                fontSize = MilaTokens.Type.microPlus, letterSpacing = MilaTokens.Type.fractional075,
                                fontWeight = FontWeight.Bold, color = profileAccent
                            )
                        }
                    }
                    items(entries, key = { it.id }) { item ->
                        HistoryVisitRow(
                            item = item,
                            profileAccent = profileAccent,
                            onOpen = { controller.openHistory(item) },
                            onRemove = { controller.removeHistoryEntry(item.id) },
                            selectionMode = selectionMode,
                            isSelected = item.id in selectedHistoryIds,
                            onToggleSelection = {
                                if (item.id in selectedHistoryIds) selectedHistoryIds.remove(item.id)
                                else selectedHistoryIds.add(item.id)
                            }
                        )
                    }
                }
            }
        }
    }
    if (confirmClear) {
        MilaCompactDialog(
            onDismissRequest = { confirmClear = false },
            headerIcon = Icons.Default.History,
            headerIconTint = MaterialTheme.colorScheme.error,
            title = { Text("Clear this profile's history?") },
            text = { Text("Only this profile's browsing history is cleared.", fontSize = MilaTokens.Type.bodySmall) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    controller.clearCurrentProfileHistory()
                    selectedHistoryIds.clear()
                    selectionMode = false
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
    Column(Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp14)) {
        ScreenHeader(
            "Reading list",
            "Offline reading stores extracted article text only. Embedded images, video, scripts and interactive page features are not archived."
        ) { controller.navigateToScreen(MilaScreen.BROWSER) }
        if (pages.isEmpty()) {
            EmptyState("No offline articles", "Use Save offline from the browser tools on a readable page", Icons.Default.Article)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
            ) {
                items(pages, key = { it.id }) { page ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            PageListRow(
                                page.title,
                                "Offline text · ${page.url.toUri().host.orEmpty()}",
                                Icons.Default.Article,
                                onClick = { controller.openOfflinePage(page.id) },
                                onDelete = { controller.removeOfflinePage(page.id) }
                            )
                        }
                        IconButton(onClick = { controller.shareOfflinePage(page.id) }, modifier = Modifier.size(MilaTokens.Space.dp48)) {
                            MilaIconOrb(
                                Icons.Default.Share,
                                tint = LocalMilaProfileAccent.current,
                                size = MilaTokens.Space.dp29,
                                iconSize = MilaTokens.Space.dp15,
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
                                size = MilaTokens.Space.dp29,
                                iconSize = MilaTokens.Space.dp15,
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
                    colors = milaSearchFieldColors(),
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
    val pageBackground = if (dark) MilaTokens.Colors.readerDarkBackground else MilaTokens.Colors.readerLightBackground
    val pageText = if (dark) MilaTokens.Colors.readerDarkText else MilaTokens.Colors.readerLightText
    val accent = LocalMilaProfileAccent.current
    Surface(modifier = Modifier.fillMaxSize(), color = pageBackground) {
        Column(Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp14)) {
            ScreenHeader("Reader mode", "") {
                controller.readerDocument = null
                controller.navigateToScreen(MilaScreen.BROWSER)
            }
            if (article == null) {
                EmptyState("No article", "This page has no readable content", Icons.Default.Article)
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = milaCorner(MilaTokens.Space.dp18),
                    color = pageText.copy(alpha = 0.055f),
                    border = androidx.compose.foundation.BorderStroke(
                        MilaTokens.Space.dp0_7,
                        pageText.copy(alpha = 0.16f)
                    )
                ) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp6),
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { controller.updateReaderTextScale(fontScale - 10) },
                            enabled = fontScale > 80,
                            modifier = Modifier.size(MilaTokens.Space.dp38).semantics {
                                contentDescription = "Decrease reader text size"
                            }
                        ) {
                            Text("A−", fontSize = MilaTokens.Type.label, color = pageText, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "$fontScale%",
                            modifier = Modifier.widthIn(min = MilaTokens.Space.dp34),
                            fontSize = MilaTokens.Type.tiny,
                            color = pageText,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = { controller.updateReaderTextScale(fontScale + 10) },
                            enabled = fontScale < 180,
                            modifier = Modifier.size(MilaTokens.Space.dp38).semantics {
                                contentDescription = "Increase reader text size"
                            }
                        ) {
                            Text("A+", fontSize = MilaTokens.Type.label, color = pageText, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.width(MilaTokens.Space.dp3))
                        MilaPillAction(
                            label = "Spacing $lineSpacing%",
                            accent = accent,
                            height = MilaTokens.Space.dp34,
                            maxWidth = null,
                            labelFontSize = MilaTokens.Type.tiny,
                            labelLineHeight = MilaTokens.Type.label,
                            leadingContent = {
                                MilaIconOrb(
                                    Icons.Default.Tune,
                                    tint = accent,
                                    size = MilaTokens.Space.dp20,
                                    iconSize = MilaTokens.Space.dp11
                                )
                            }
                        ) {
                            controller.updateReaderLineSpacing(
                                when (lineSpacing) {
                                    130 -> 150
                                    150 -> 175
                                    175 -> 200
                                    else -> 130
                                }
                            )
                        }
                        MilaPillAction(
                            label = if (dark) "Light" else "Dark",
                            accent = accent,
                            height = MilaTokens.Space.dp34,
                            maxWidth = null,
                            labelFontSize = MilaTokens.Type.tiny,
                            labelLineHeight = MilaTokens.Type.label,
                            leadingContent = {
                                MilaIconOrb(
                                    if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    tint = accent,
                                    size = MilaTokens.Space.dp20,
                                    iconSize = MilaTokens.Space.dp11
                                )
                            }
                        ) { controller.updateReaderTheme(if (dark) "Light" else "Dark") }
                        IconButton(onClick = { showHelp = true }, modifier = Modifier.size(MilaTokens.Space.dp38)) {
                            Icon(
                                Icons.Default.HelpOutline,
                                contentDescription = "Reader controls help",
                                modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17)),
                                tint = pageText
                            )
                        }
                    }
                }
                Spacer(Modifier.height(MilaTokens.Space.dp12))
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = MilaTokens.Space.dp30)
                ) {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp12)) {
                            Text(
                                article.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = pageText
                            )
                            Text(
                                article.text,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = MilaTokens.Type.headline * (fontScale / 100f),
                                    lineHeight = (MilaTokens.Type.headline * (fontScale / 100f)) * (lineSpacing / 100f)
                                ),
                                color = pageText
                            )
                        }
                    }
                }
            }
        }
    }
    if (showHelp) {
        MilaCompactDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("Reader controls") },
            text = {
                Text(
                    "A− / A+ changes the article text size. Spacing changes how far apart the lines sit. Light / Dark changes the reading theme. Long press the article text to select and copy it.",
                    fontSize = MilaTokens.Type.bodySmall,
                    lineHeight = MilaTokens.Type.headline
                )
            },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("Done") } }
        )
    }
}

private val milaImageExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "avif")

@Composable
private fun DownloadFileArtwork(
    item: MilaDownload,
    controller: BrowserController,
    fileIcon: ImageVector,
    tint: Color,
    contentDescription: String
) {
    val context = LocalContext.current
    val file = controller.resolveDownloadFile(item)
    val extension = contentDescription.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val isImage = extension in milaImageExtensions
    val isApk = extension == "apk"
    val artwork by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = file?.absolutePath,
        key2 = isImage,
        key3 = isApk
    ) {
        value = if (file == null) null else withContext(Dispatchers.IO) {
            runCatching {
                when {
                    isImage -> {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, bounds)
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                        var sample = 1
                        while (bounds.outWidth / sample > 96 || bounds.outHeight / sample > 96) sample *= 2
                        BitmapFactory.decodeFile(
                            file.absolutePath,
                            BitmapFactory.Options().apply {
                                inSampleSize = sample
                                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                            }
                        )?.asImageBitmap()
                    }
                    isApk -> {
                        val packageManager = context.packageManager
                        val info = packageManager.getPackageArchiveInfo(file.absolutePath, 0)
                            ?: return@runCatching null
                        val appInfo = info.applicationInfo ?: return@runCatching null
                        appInfo.sourceDir = file.absolutePath
                        appInfo.publicSourceDir = file.absolutePath
                        runCatching { appInfo.loadIcon(packageManager) }.getOrNull()?.let { drawable ->
                            val bitmap = android.graphics.Bitmap.createBitmap(
                                96, 96, android.graphics.Bitmap.Config.ARGB_8888
                            )
                            val canvas = android.graphics.Canvas(bitmap)
                            drawable.setBounds(0, 0, canvas.width, canvas.height)
                            drawable.draw(canvas)
                            bitmap.asImageBitmap()
                        }
                    }
                    else -> null
                }
            }.getOrNull()
        }
    }
    val displayed = artwork
    if (displayed != null) {
        Image(
            bitmap = displayed,
            contentDescription = contentDescription,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(MilaTokens.Space.dp34).clip(milaCorner(MilaTokens.Space.dp12))
        )
    } else {
        MilaIconOrb(
            if (isApk) Icons.Default.Android else fileIcon,
            tint = tint,
            size = MilaTokens.Space.dp34,
            iconSize = MilaTokens.Space.dp17,
            contentDescription = contentDescription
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
        Color(milaSoftProfileAccent(it, controller.accentStrength))
    } ?: LocalMilaProfileAccent.current
    val downloadColorScheme = MilaThemeFactory.withAccent(
        MaterialTheme.colorScheme,
        downloadProfileAccent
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
    LaunchedEffect(controller.screen, controller.privateMode, selectedProfileId) {
        if (controller.screen == MilaScreen.DOWNLOADS) {
            if (controller.privateMode) controller.refreshDownloadProgress()
            else controller.refreshDownloadsForProfile(selectedProfile?.id ?: selectedProfileId)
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
    ) {
        MaterialTheme(colorScheme = downloadColorScheme) {
            Column(Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp14)) {
        ScreenHeader(
            title = "Downloads",
            subtitle = "",
            actionIcon = Icons.Default.Add,
            actionIconDescription = "Add download",
            onAction = { showAddDownload = true }
        ) {
            controller.navigateToScreen(MilaScreen.BROWSER)
        }
        if (!controller.privateMode) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(top = MilaTokens.Space.dp1, bottom = MilaTokens.Space.dp8),
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7),
                verticalAlignment = Alignment.CenterVertically
            ) {
                controller.profiles.forEach { profile ->
                    val selected = profile.id == (selectedProfile?.id ?: selectedProfileId)
                    val count = controller.downloadsForProfileId(profile.id).size
                    Surface(
                        modifier = Modifier.heightIn(min = MilaTokens.Space.dp48)
                            .clip(milaCorner(MilaTokens.Space.dp13))
                            .clickable {
                                selectedProfileId = profile.id
                                statusFilter = "All"
                                downloadsSearchExpanded = false
                                downloadsSearchQuery = ""
                                controller.refreshDownloadsForProfile(profile.id)
                            },
                        color = if (selected) Color(milaSoftProfileAccent(profile.accent, controller.accentStrength)).copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        shape = milaCorner(MilaTokens.Space.dp14),
                        border = androidx.compose.foundation.BorderStroke(
                            if (selected) MilaTokens.Space.dp1 else MilaTokens.Space.dp0_7,
                            if (selected) Color(milaSoftProfileAccent(profile.accent, controller.accentStrength)).copy(alpha = 0.58f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
                        )
                    ) {
                        Row(
                            Modifier.padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp7),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
                        ) {
                            ProfileIconMark(
                                profileGlyph(profile.iconKey),
                                tint = Color(profile.accent).let { Color(milaSoftProfileAccent(it.toArgb(), controller.accentStrength)) },
                                orbEnabled = profile.iconOrbEnabled,
                                size = MilaTokens.Space.dp21,
                                iconSize = MilaTokens.Space.dp12
                            )
                            Text(
                                profile.name,
                                modifier = Modifier.widthIn(max = MilaTokens.Space.dp82),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = MilaTokens.Type.caption,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                            Text(count.toString(), fontSize = MilaTokens.Type.tiny, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (!controller.privateMode && !notificationsEnabled) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp7),
                shape = milaCorner(MilaTokens.Space.dp12),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp9, vertical = MilaTokens.Space.dp4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
                ) {
                    MilaIconOrb(
                        Icons.Default.NotificationsOff,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        size = MilaTokens.Space.dp25,
                        iconSize = MilaTokens.Space.dp14
                    )
                    Text(
                        "Download notifications are off",
                        modifier = Modifier.weight(1f),
                        fontSize = MilaTokens.Type.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = enableDownloadNotifications,
                        modifier = Modifier.size(MilaTokens.Space.dp48)
                    ) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = "Enable download notifications",
                            modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp18))
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(top = MilaTokens.Space.dp2, bottom = MilaTokens.Space.dp10),
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("All", "Active", "Paused", "Complete", "Failed").forEach { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { statusFilter = filter },
                    label = { Text(filter, fontSize = MilaTokens.Type.caption) },
                    modifier = Modifier.height(MilaTokens.Space.dp48)
                )
            }
            IconButton(
                onClick = {
                    downloadsSearchExpanded = !downloadsSearchExpanded
                    if (!downloadsSearchExpanded) downloadsSearchQuery = ""
                },
                modifier = Modifier.size(MilaTokens.Space.dp48)
            ) {
                MilaIconOrb(
                    if (downloadsSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                    tint = downloadProfileAccent,
                    size = MilaTokens.Space.dp30,
                    iconSize = MilaTokens.Space.dp16,
                    contentDescription = if (downloadsSearchExpanded) "Close download search" else "Search downloads"
                )
            }
            IconButton(onClick = { showQueueSettings = true }, modifier = Modifier.size(MilaTokens.Space.dp48)) {
                MilaIconOrb(
                    Icons.Default.Tune,
                    tint = downloadProfileAccent,
                    size = MilaTokens.Space.dp30,
                    iconSize = MilaTokens.Space.dp16,
                    contentDescription = "Download queue settings"
                )
            }
            Box {
                IconButton(onClick = { sortMenuExpanded = true }, modifier = Modifier.size(MilaTokens.Space.dp48)) {
                    MilaIconOrb(
                        Icons.Default.Sort,
                        tint = downloadProfileAccent,
                        size = MilaTokens.Space.dp30,
                        iconSize = MilaTokens.Space.dp16,
                        contentDescription = "Sort downloads"
                    )
                }
                MilaDropdownMenu(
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
                            leadingIcon = { MilaIconOrb(Icons.Default.Delete, tint = MaterialTheme.colorScheme.error, size = MilaTokens.Space.dp25, iconSize = MilaTokens.Space.dp13) },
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
        MilaAnimatedVisibility(visible = downloadsSearchExpanded) {
            MilaSearchInputField(
                value = downloadsSearchQuery,
                onValueChange = { downloadsSearchQuery = it },
                placeholder = "Search downloads",
                modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp8),
                accent = downloadProfileAccent,
                clearDescription = "Clear download search"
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
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = MilaTokens.Space.dp24)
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
                        "mp4", "mkv", "webm", "mov", "avi", "3gp" -> Icons.Default.Movie
                        "apk", "apks", "xapk" -> Icons.Default.Android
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
                    val rowShape = milaCorner(MilaTokens.Space.dp15)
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
                            .border(MilaTokens.Space.dp0_8, downloadProfileAccent.copy(alpha = 0.24f), rowShape)
                            .padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp6),
                        verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
                        ) {
                            DownloadFileArtwork(
                                item = item,
                                controller = controller,
                                fileIcon = fileIcon,
                                tint = downloadProfileAccent,
                                contentDescription = displayName
                            )
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5)
                            ) {
                                Text(
                                    fileTitle,
                                    modifier = Modifier.weight(1f, fill = false),
                                    fontSize = MilaTokens.Type.label,
                                    lineHeight = MilaTokens.Type.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (hasExtension) {
                                    Surface(
                                        color = downloadProfileAccent.copy(alpha = 0.13f),
                                        shape = milaCorner(MilaTokens.Space.dp7),
                                        border = androidx.compose.foundation.BorderStroke(
                                            MilaTokens.Space.dp0_6,
                                            downloadProfileAccent.copy(alpha = 0.22f)
                                        )
                                    ) {
                                        Text(
                                            ".$fileExtension",
                                            modifier = Modifier.padding(horizontal = MilaTokens.Space.dp6, vertical = MilaTokens.Space.dp3),
                                            fontSize = MilaTokens.Type.microPlus,
                                            lineHeight = MilaTokens.Type.caption,
                                            fontWeight = FontWeight.Bold,
                                            color = downloadProfileAccent,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (controller.canPauseDownload(item)) {
                                IconButton(onClick = { controller.pauseDownload(item) }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                                    MilaIconOrb(
                                        Icons.Default.Pause,
                                        tint = downloadProfileAccent,
                                        size = MilaTokens.Space.dp29,
                                        iconSize = MilaTokens.Space.dp15,
                                        contentDescription = "Pause transfer"
                                    )
                                }
                            }
                            if (controller.canResumeDownload(item)) {
                                IconButton(onClick = { controller.resumeDownload(item) }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                                    MilaIconOrb(
                                        Icons.Default.PlayArrow,
                                        tint = downloadProfileAccent,
                                        size = MilaTokens.Space.dp29,
                                        iconSize = MilaTokens.Space.dp15,
                                        contentDescription = "Resume transfer"
                                    )
                                }
                            }
                            if (controller.canCancelDownload(item)) {
                                IconButton(onClick = { controller.cancelDownload(item) }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                                    MilaIconOrb(
                                        Icons.Default.Close,
                                        tint = MaterialTheme.colorScheme.error,
                                        size = MilaTokens.Space.dp29,
                                        iconSize = MilaTokens.Space.dp15,
                                        contentDescription = "Cancel transfer"
                                    )
                                }
                            }
                            if (item.source == "fetch" && !controller.privateMode) {
                                Box {
                                    IconButton(onClick = { priorityMenuForId = item.id }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                                        MilaIconOrb(
                                            Icons.Default.MoreVert,
                                            tint = downloadProfileAccent,
                                            size = MilaTokens.Space.dp29,
                                            iconSize = MilaTokens.Space.dp15,
                                            contentDescription = "Download priority"
                                        )
                                    }
                                    MilaDropdownMenu(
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
                                IconButton(onClick = { controller.retryDownload(item) }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                                    MilaIconOrb(
                                        Icons.Default.Refresh,
                                        tint = downloadProfileAccent,
                                        size = MilaTokens.Space.dp29,
                                        iconSize = MilaTokens.Space.dp15,
                                        contentDescription = "Retry transfer"
                                    )
                                }
                            }
                            if (item.status in setOf("Complete", "Failed", "Cancelled")) {
                                IconButton(onClick = { deletingDownload = item }, modifier = Modifier.size(MilaTokens.Space.dp40)) {
                                    MilaIconOrb(
                                        Icons.Default.Delete,
                                        tint = MaterialTheme.colorScheme.error,
                                        size = MilaTokens.Space.dp29,
                                        iconSize = MilaTokens.Space.dp15,
                                        contentDescription = "Delete download"
                                    )
                                }
                            }
                        }
                        if (item.status in setOf("Downloading", "Queued", "Paused")) {
                            item.progressPercent?.let { percent ->
                                LinearProgressIndicator(
                                    progress = { percent.coerceIn(0, 100) / 100f },
                                    modifier = Modifier.fillMaxWidth().padding(start = MilaTokens.Space.dp40, end = MilaTokens.Space.dp4).height(MilaTokens.Space.dp2),
                                    color = downloadProfileAccent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                            } ?: if (item.status == "Downloading") {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().padding(start = MilaTokens.Space.dp40, end = MilaTokens.Space.dp4).height(MilaTokens.Space.dp2),
                                    color = downloadProfileAccent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                            } else Unit
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = MilaTokens.Space.dp40, end = MilaTokens.Space.dp4),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
                        ) {
                            Surface(
                                color = statusFill,
                                shape = milaCorner(MilaTokens.Space.dp7),
                                border = androidx.compose.foundation.BorderStroke(
                                    MilaTokens.Space.dp0_6,
                                    statusAccent.copy(alpha = 0.22f)
                                )
                            ) {
                                Text(
                                    item.status,
                                    modifier = Modifier.padding(horizontal = MilaTokens.Space.dp6, vertical = MilaTokens.Space.dp3),
                                    fontSize = MilaTokens.Type.micro,
                                    lineHeight = MilaTokens.Type.tiny,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusAccent,
                                    maxLines = 1
                                )
                            }
                            Text(
                                bytesSummary,
                                modifier = Modifier.weight(1f),
                                fontSize = MilaTokens.Type.microPlus,
                                lineHeight = MilaTokens.Type.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            speedSummary?.let {
                                Text(
                                    it,
                                    fontSize = MilaTokens.Type.microPlus,
                                    lineHeight = MilaTokens.Type.caption,
                                    fontWeight = FontWeight.Medium,
                                    color = downloadProfileAccent,
                                    maxLines = 1
                                )
                            }
                            etaSummary?.let {
                                Text(
                                    it,
                                    fontSize = MilaTokens.Type.microPlus,
                                    lineHeight = MilaTokens.Type.caption,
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
            headerIcon = Icons.Default.Delete,
            headerIconTint = MaterialTheme.colorScheme.error,
            title = { Text("Clear completed downloads") },
            text = {
                Text("${downloads.count { it.status == "Complete" }} completed downloads will be removed.", fontSize = MilaTokens.Type.bodySmall)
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
                    colors = milaSearchFieldColors(),
                    value = manualDownloadUrl,
                    onValueChange = { manualDownloadUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://example.com/file.zip", fontSize = MilaTokens.Type.label) },
                    leadingIcon = {
                    MilaIconOrb(Icons.Default.Link, tint = downloadProfileAccent, size = MilaTokens.Space.dp24, iconSize = MilaTokens.Space.dp13)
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
            headerIcon = Icons.Default.Delete,
            headerIconTint = MaterialTheme.colorScheme.error,
            title = { Text("Delete download") },
            text = { Text("Delete this download and its saved file.", fontSize = MilaTokens.Type.bodySmall) },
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
            title = { Text("Mila Advanced Download Manager") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)) {
                    Text("Concurrent transfers", fontSize = MilaTokens.Type.bodySmall, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(1, 2, 4, 5, 8).forEach { limit ->
                            FilterChip(
                                selected = controller.downloadConcurrency == limit,
                                onClick = { controller.updateDownloadConcurrency(limit) },
                                label = { Text(limit.toString(), fontSize = MilaTokens.Type.label) }
                            )
                        }
                    }
                    Text(
                        "Per-file acceleration · up to 16 parts when supported",
                        fontSize = MilaTokens.Type.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp1)) {
                            Text("Wi-Fi only", fontSize = MilaTokens.Type.bodySmall, fontWeight = FontWeight.Medium)
                        }
                        MilaSwitchControl(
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
        Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)) {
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = MilaTokens.Space.dp14)) {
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
    sheet: MilaSheet,
    onNavigateToScreen: (MilaScreen) -> Unit
) {
    val canBack = controller.canNavigateBack
    val canForward = controller.activeTab?.canGoForward == true
    val openedFromProfiles = sheet == MilaSheet.PROFILE_TOOLS ||
        sheet == MilaSheet.TABS_TOOLS
    val openedFromTabs = sheet == MilaSheet.TABS_TOOLS
    var showTranslationPicker by rememberSaveable { mutableStateOf(false) }
    var showClearData by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().heightIn(max = MilaTokens.Space.dp520)
            .padding(horizontal = MilaTokens.Space.dp14).padding(bottom = MilaTokens.Space.dp18)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(MilaTokens.Space.dp44),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { controller.sheet = toolsExitDestination(sheet) }) {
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
                fontWeight = FontWeight.SemiBold, fontSize = MilaTokens.Type.title)
            if (!openedFromProfiles) {
                IconButton(
                    onClick = { onNavigateToScreen(MilaScreen.DOWNLOADS) },
                    modifier = Modifier.size(MilaTokens.Space.dp36)
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = "Downloads",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp18))
                    )
                }
                IconButton(
                    onClick = { onNavigateToScreen(MilaScreen.SETTINGS) },
                    modifier = Modifier.size(MilaTokens.Space.dp36)
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp18))
                    )
                }
            }
        }
        if (!openedFromProfiles) {
            SectionTitle("Navigation")
            Row(
                Modifier.fillMaxWidth().padding(vertical = MilaTokens.Space.dp6),
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6),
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
            Column(
                Modifier.fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                ProfileMoreToolsContent(controller, onNavigateToScreen)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = MilaTokens.Space.dp160),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = MilaTokens.Space.dp6)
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
                        helpText = if (controller.privateMode) {
                            "Clears temporary cached page resources for this Private session only. It does not remove profiles, cookies, history or website storage."
                        } else {
                            "Clears temporary cached page resources only. It does not remove profiles, cookies, history or website storage."
                        }
                    ) {
                        controller.sheet = MilaSheet.NONE
                        controller.clearWebViewResourceCache()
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
                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5)) {
                    Text("Language", fontSize = MilaTokens.Type.label, fontWeight = FontWeight.Medium)
                    listOf(
                        "English" to "en", "Spanish" to "es", "French" to "fr",
                        "German" to "de", "Portuguese" to "pt", "Hindi" to "hi",
                        "Japanese" to "ja", "Chinese" to "zh"
                    ).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)) {
                            row.forEach { (label, code) ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        showTranslationPicker = false
                                        controller.sheet = MilaSheet.NONE
                                        controller.openTranslation(code)
                                    },
                                    label = { Text(label, fontSize = MilaTokens.Type.label) }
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
    var lastExpandedGroup by rememberSaveable { mutableStateOf("") }
    val profileAccent = LocalMilaProfileAccent.current
    val currentLocale = LocalConfiguration.current.locales[0]
    val actions = when (lastExpandedGroup) {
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
        "Activity" -> buildList {
            add(Triple("History", Icons.Default.History) { onNavigateToScreen(MilaScreen.HISTORY) })
            add(Triple("Downloads", Icons.Default.Download) { onNavigateToScreen(MilaScreen.DOWNLOADS) })
            // Keep the profile-scoped Stop action discoverable in Activity even
            // when the current page has finished loading; the tap is a no-op then.
            add(Triple("Stop loading", Icons.Default.Pause) {
                if (controller.activeTab?.loading == true) controller.stopCurrentPageLoading()
            })
        }
        "Do Not Track" -> emptyList()
        else -> emptyList()
    }
    val icons = remember {
        mapOf(
        "Scripts" to Icons.Default.Code,
        "Privacy" to Icons.Default.Lock,
        "Saved" to Icons.Default.BookmarkBorder,
        "Activity" to Icons.Default.History,
        "Protection" to Icons.Default.Security,
        "Do Not Track" to Icons.Default.VisibilityOff
        )
    }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
    ) {
        Text(
            controller.activeProfile?.name ?: "Current profile",
            modifier = Modifier.padding(start = MilaTokens.Space.dp2),
            fontSize = MilaTokens.Type.body,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)) {
            groups.chunked(2).forEach { categoryRow ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    categoryRow.forEach { group ->
                        val selected = expandedGroup == group
                        val pillFill by animateColorAsState(
                            targetValue = profileAccent.copy(alpha = if (selected) 0.13f else 0.055f),
                            animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing),
                            label = "Profile tool category fill"
                        )
                        val pillBorder by animateColorAsState(
                            targetValue = profileAccent.copy(alpha = if (selected) 0.58f else 0.26f),
                            animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing),
                            label = "Profile tool category border"
                        )
                        val pillLabel by animateColorAsState(
                            targetValue = if (selected) profileAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing),
                            label = "Profile tool category label"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(MilaTokens.Space.dp40)
                                .clip(CircleShape)
                                .milaButtonAction(
                                    "$group category",
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected) "" else group
                                        expandedGroup = next
                                        if (next.isNotBlank()) lastExpandedGroup = next
                                    }
                                ),
                            color = pillFill,
                            shape = CircleShape,
                            border = androidx.compose.foundation.BorderStroke(
                                if (selected) MilaTokens.Space.dp1 else MilaTokens.Space.dp0_7,
                                pillBorder
                            )
                        ) {
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp5),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MilaIconOrb(
                                    icons[group] ?: Icons.Default.Tune,
                                    tint = profileAccent,
                                    size = MilaTokens.Space.dp19,
                                    iconSize = MilaTokens.Space.dp11
                                )
                                Spacer(Modifier.width(MilaTokens.Space.dp5))
                                Text(
                                    group,
                                    fontSize = MilaTokens.Type.caption,
                                    lineHeight = MilaTokens.Type.labelStrong,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = pillLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (selected) {
                                    Spacer(Modifier.width(MilaTokens.Space.dp3))
                                    Box(Modifier.size(MilaTokens.Space.dp5).background(profileAccent, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }

        MilaAnimatedVisibility(
            visible = expandedGroup.isNotBlank(),
            enter = fadeIn(tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(MilaTokens.Motion.transition, easing = FastOutSlowInEasing))
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = milaCorner(MilaTokens.Space.dp15),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_7, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(MilaTokens.Space.dp7),
                    verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
                ) {
                    when (lastExpandedGroup) {
                        "Protection" -> {
                            SettingSwitch(
                                "Ad blocker",
                                "Applies across regular and Private browsing.",
                                controller.contentBlockerEnabled,
                                onChange = controller::updateContentBlocker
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
                                fontSize = MilaTokens.Type.tiny,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${controller.adBlockBlockedCountForCurrentProfile()} ads and trackers blocked in this profile",
                                fontSize = MilaTokens.Type.tiny,
                                fontWeight = FontWeight.Medium,
                                color = profileAccent
                            )
                            if (controller.adBlockListsError.isNotBlank()) {
                                Text(
                                    controller.adBlockListsError,
                                    fontSize = MilaTokens.Type.tiny,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (controller.privateMode) {
                                Text(
                                    "Filter lists are shared. Updates run from regular browsing.",
                                    fontSize = MilaTokens.Type.tiny,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                SettingActionHelpRow(
                                    "Update ad filters",
                                    Icons.Default.Refresh,
                                    "Download the latest EasyList and EasyPrivacy network filters. The last saved lists remain active if an update fails."
                                ) { controller.refreshAdBlockLists() }
                            }
                            // Protection owns both shared browser-wide link policies.
                            SettingChoice(
                                "Open links in apps",
                                controller.externalAppLinkMode,
                                externalAppLinkModeOptions
                            ) { controller.updateExternalAppLinkMode(it) }
                        }
                        else -> {
                            if (lastExpandedGroup == "Do Not Track") {
                                SettingSwitch(
                                    "Do Not Track",
                                    "Applies across regular and Private browsing.",
                                    controller.doNotTrackEnabled,
                                    onChange = controller::updateDoNotTrack
                                )
                            }
                            if (actions.isNotEmpty()) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    actions.forEach { action ->
                                        ProfileToolActionRow(
                                            label = action.first,
                                            icon = action.second,
                                            enabled = action.first != "Stop loading" || controller.activeTab?.loading == true,
                                            tint = profileAccent,
                                            modifier = Modifier.weight(1f),
                                            onClick = action.third
                                        )
                                    }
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
private fun MilaCenteredIconLabelContent(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    orbSize: androidx.compose.ui.unit.Dp = MilaTokens.Orb.medium,
    iconSize: androidx.compose.ui.unit.Dp = MilaTokens.Orb.smallGlyph,
    labelFontSize: androidx.compose.ui.unit.TextUnit = MilaTokens.Type.tinyStrong,
    labelLineHeight: androidx.compose.ui.unit.TextUnit = MilaTokens.Type.label,
    maxLabelLines: Int = 1,
    enabled: Boolean = true
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = MilaTokens.Space.dp4, vertical = MilaTokens.Space.dp2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        MilaIconOrb(
            icon,
            tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f),
            size = orbSize,
            iconSize = iconSize
        )
        Spacer(Modifier.height(MilaTokens.Space.dp2))
        Text(
            label,
            modifier = Modifier.fillMaxWidth(),
            fontSize = labelFontSize,
            lineHeight = labelLineHeight,
            maxLines = maxLabelLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
            fontWeight = FontWeight.Medium
        )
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
    val shape = milaCorner(MilaTokens.Space.dp13)
    Surface(
        modifier = modifier.fillMaxWidth().height(MilaTokens.Space.dp50).clip(shape)
            .milaButtonAction(label, enabled = enabled, onClick = onClick),
        shape = shape,
        color = tint.copy(alpha = if (enabled) 0.06f else 0.025f),
        border = androidx.compose.foundation.BorderStroke(
            if (enabled) MilaTokens.Space.dp0_8 else MilaTokens.Space.dp0_6,
            tint.copy(alpha = if (enabled) 0.24f else 0.10f)
        )
    ) {
        MilaCenteredIconLabelContent(
            label = label,
            icon = icon,
            tint = tint,
            orbSize = MilaTokens.Space.dp20,
            iconSize = MilaTokens.Space.dp11,
            labelFontSize = MilaTokens.Type.tiny,
            labelLineHeight = MilaTokens.Type.label,
            maxLabelLines = 1,
            enabled = enabled
        )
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
        modifier = modifier.heightIn(min = MilaTokens.Space.dp42).clip(CircleShape)
            .milaButtonAction(label, enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        border = androidx.compose.foundation.BorderStroke(
            MilaTokens.Space.dp0_7,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp5),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MilaIconOrb(
                icon,
                tint = if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                size = MilaTokens.Space.dp21,
                iconSize = MilaTokens.Space.dp13
            )
            Spacer(Modifier.width(MilaTokens.Space.dp5))
            Text(
                label,
                fontSize = MilaTokens.Type.tiny,
                lineHeight = MilaTokens.Type.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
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
    val accent = LocalMilaProfileAccent.current
    var helpExpanded by rememberSaveable(label) { mutableStateOf(false) }
    val hasHelp = !helpText.isNullOrBlank()
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = MilaTokens.Space.dp48).clip(CircleShape)
            .milaButtonAction(label, onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        border = androidx.compose.foundation.BorderStroke(
            MilaTokens.Space.dp0_7,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        )
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().heightIn(min = MilaTokens.Space.dp48).padding(horizontal = MilaTokens.Space.dp8)
        ) {
            val availableWidth = maxWidth
            val trailingReserve = if (hasHelp) MilaTokens.Space.dp32 else MilaTokens.Space.dp0
            Row(
                modifier = Modifier.align(Alignment.Center).padding(end = trailingReserve),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MilaIconOrb(icon, tint = accent, size = MilaTokens.Space.dp25, iconSize = MilaTokens.Space.dp14)
                Spacer(Modifier.width(MilaTokens.Space.dp7))
                Text(
                    label,
                    modifier = Modifier.widthIn(max = availableWidth - MilaTokens.Space.dp43 - trailingReserve),
                    fontSize = MilaTokens.Type.caption,
                    lineHeight = MilaTokens.Type.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
            }
            if (hasHelp) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterEnd).size(MilaTokens.Space.dp26).clip(CircleShape)
                        .milaButtonAction("$label guide", onClick = { helpExpanded = true }),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                    border = androidx.compose.foundation.BorderStroke(
                        MilaTokens.Space.dp0_8,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)
                    )
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        MaterialIcon(
                            Icons.Default.HelpOutline,
                            contentDescription = "$label guide",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp16))
                        )
                    }
                }
            }
        }
    }
    if (hasHelp && helpExpanded) {
        MilaCompactDialog(
            onDismissRequest = { helpExpanded = false },
            title = { Text(label, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    helpText.orEmpty(),
                    fontSize = MilaTokens.Type.label,
                    lineHeight = MilaTokens.Type.title,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { helpExpanded = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun ProfileManagerActionButton(
    label: String,
    accessibilityLabel: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val shape = milaCorner(
        if (compact) MilaTokens.Control.compactActionCornerRadius else MilaTokens.Control.actionCornerRadius
    )
    Surface(
        modifier = modifier.height(
            if (compact) MilaTokens.Control.compactActionHeight else MilaTokens.Control.actionHeight
        ).clip(shape)
            .milaButtonAction(accessibilityLabel, enabled = enabled, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.30f else 0.14f),
        border = androidx.compose.foundation.BorderStroke(
            MilaTokens.Space.dp0_8,
            if (enabled) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.64f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
        )
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = if (compact) MilaTokens.Control.compactActionHorizontalPadding else MilaTokens.Control.actionHorizontalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MaterialIcon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(if (compact) MilaTokens.Control.compactActionIconSize else MilaTokens.Control.actionIconSize)
            )
            Spacer(Modifier.width(if (compact) MilaTokens.Control.compactActionIconGap else MilaTokens.Control.actionIconGap))
            Text(
                label,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                fontSize = if (compact) MilaTokens.Type.microPlus else MilaTokens.Type.tiny,
                lineHeight = if (compact) MilaTokens.Type.tiny else MilaTokens.Type.label,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun TabSelectionOrb(
    isSelected: Boolean,
    tint: Color,
    onToggleSelection: () -> Unit
) {
    Box(
        modifier = Modifier.size(MilaTokens.Space.dp40).clip(CircleShape)
            .semantics(mergeDescendants = true) {
                contentDescription = if (isSelected) "Deselect tab" else "Select tab"
                role = Role.Checkbox
                stateDescription = if (isSelected) "Selected" else "Not selected"
            }
            .toggleable(
                value = isSelected,
                role = Role.Checkbox,
                onValueChange = { onToggleSelection() }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            MilaIconOrb(
                Icons.Default.Check,
                tint = tint,
                size = MilaTokens.Space.dp25,
                iconSize = MilaTokens.Space.dp14
            )
        } else {
            Box(
                Modifier.size(MilaTokens.Space.dp23)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                    .border(
                        MilaTokens.Space.dp1,
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                        CircleShape
                    )
            )
        }
    }
}

@Composable
private fun TabSelectionAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = milaCorner(MilaTokens.Space.dp12)
    Surface(
        modifier = modifier.fillMaxWidth().height(MilaTokens.Space.dp48).clip(shape)
            .milaButtonAction(label, enabled = enabled, onClick = onClick),
        shape = shape,
        color = tint.copy(alpha = if (enabled) 0.065f else 0.025f),
        border = androidx.compose.foundation.BorderStroke(
            MilaTokens.Space.dp0_8,
            if (enabled) tint.copy(alpha = 0.28f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        )
    ) {
        MilaCenteredIconLabelContent(
            label = label,
            icon = icon,
            tint = tint,
            orbSize = MilaTokens.Space.dp18,
            iconSize = MilaTokens.Space.dp10,
            labelFontSize = MilaTokens.Type.tinyStrong,
            labelLineHeight = MilaTokens.Type.label,
            maxLabelLines = 1,
            enabled = enabled
        )
    }
}

@Composable
private fun TabsManagerScreen(controller: BrowserController) {
    ProfilesSheet(controller, fullScreen = true)
}

@Composable
private fun ProfilesSheet(controller: BrowserController, fullScreen: Boolean = false) {
    var deleteConfirmation by remember { mutableStateOf<BrowserProfile?>(null) }
    var groupDialogVisible by rememberSaveable { mutableStateOf(false) }
    var groupNameDraft by rememberSaveable { mutableStateOf("") }
    var tabSearchQuery by rememberSaveable { mutableStateOf("") }
    var tabSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var tabSearchFocused by remember { mutableStateOf(false) }
    var selectedGroup by rememberSaveable { mutableStateOf("All") }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var showRecentlyClosed by rememberSaveable { mutableStateOf(false) }
    val recentListTransition = remember { Animatable(1f) }
    var recentListTransitionReady by remember { mutableStateOf(false) }
    LaunchedEffect(showRecentlyClosed) {
        if (!recentListTransitionReady) {
            recentListTransitionReady = true
            recentListTransition.snapTo(1f)
            return@LaunchedEffect
        }
        // Animate only after the user toggles the recent list. Running this on
        // first composition made the whole tab grid start faded and scaled.
        recentListTransition.snapTo(0f)
        recentListTransition.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = MilaTokens.Motion.transition,
                easing = FastOutSlowInEasing
            )
        )
    }
    var groupMenuName by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmGroupDelete by rememberSaveable { mutableStateOf(false) }
    val selectedTabIds = remember { mutableStateListOf<String>() }
    val tabSearchFocusRequester = remember { FocusRequester() }
    val tabSearchFocusManager = LocalFocusManager.current
    val tabSearchKeyboardController = LocalSoftwareKeyboardController.current
    val activeProfile = controller.activeProfile
    val profileAccent = LocalMilaProfileAccent.current
    val profileTabs by remember(controller.activeProfileId) {
        derivedStateOf { controller.tabsForCurrentProfile() }
    }
    val recentlyClosed by remember(controller.activeProfileId) {
        derivedStateOf { controller.recentlyClosedForCurrentProfile() }
    }
    val groupNames by remember(profileTabs) {
        derivedStateOf { profileTabs.mapNotNull { it.groupName }.distinct() }
    }
    val selectedTabItems by remember(profileTabs) {
        derivedStateOf { profileTabs.filter { it.id in selectedTabIds } }
    }
    val bookmarkableSelectedTabCount by remember(profileTabs) {
        derivedStateOf {
            selectedTabItems.count { tab ->
                tab.url != "about:blank" && controller.bookmarks.none {
                    it.profileId == tab.profileId && it.url == tab.url
                }
            }
        }
    }
    val hasGroupedSelectedTabs by remember(profileTabs) {
        derivedStateOf { selectedTabItems.any { it.groupName != null } }
    }
    val orderedProfileTabs by remember(profileTabs) {
        derivedStateOf { orderPinnedTabsFirst(profileTabs, controller.activeProfileId) }
    }
    val visibleTabs by remember(profileTabs, recentlyClosed) {
        derivedStateOf {
            if (showRecentlyClosed) {
                recentlyClosed.filter { tab ->
                    tabSearchQuery.isBlank() || tab.title.contains(tabSearchQuery, true) ||
                        tab.url.contains(tabSearchQuery, true)
                }
            } else {
                filterBrowserTabs(
                    orderedProfileTabs,
                    tabSearchQuery,
                    selectedGroup.takeIf { it != "All" }
                )
            }
        }
    }
    LaunchedEffect(controller.activeProfileId) {
        selectedTabIds.clear()
        selectionMode = false
        showRecentlyClosed = false
        selectedGroup = "All"
        tabSearchQuery = ""
        tabSearchExpanded = false
        groupMenuName = null
        confirmGroupDelete = false
        groupDialogVisible = false
        groupNameDraft = ""
        deleteConfirmation = null
    }
    LaunchedEffect(tabSearchExpanded) {
        if (tabSearchExpanded) {
            withFrameNanos { }
            if (tabSearchExpanded) tabSearchFocusRequester.requestFocus()
        } else {
            tabSearchFocused = false
        }
    }
    val profileBounds = remember { mutableMapOf<String, Rect>() }
    val groupBounds = remember { mutableMapOf<String, Rect>() }
    val tabBounds = remember { mutableMapOf<String, Rect>() }
    BackHandler(enabled = tabSearchExpanded && (fullScreen || controller.sheet != MilaSheet.NONE)) {
        tabSearchExpanded = false
        tabSearchQuery = ""
    }
    Column(
        if (fullScreen) Modifier.fillMaxSize().padding(horizontal = MilaTokens.Layout.Profile.fullScreenInset).padding(top = MilaTokens.Layout.Profile.fullScreenTopInset)
        else Modifier.fillMaxWidth().heightIn(max = MilaTokens.Layout.Profile.sheetMaxHeight)
            .padding(horizontal = MilaTokens.Layout.Profile.sheetInset).padding(bottom = MilaTokens.Layout.Profile.sheetBottomInset)
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(MilaTokens.Layout.Profile.toolbarHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.managerActionGap)
            ) {
                if (fullScreen) {
                    MilaOrbActionButton(
                        "Back to browser",
                        Icons.AutoMirrored.Filled.ArrowBack,
                        size = MilaTokens.Layout.Profile.headerActionSize,
                        tint = profileAccent
                    ) { controller.navigateToScreen(MilaScreen.BROWSER) }
                }
                Text(
                    when {
                        controller.privateMode -> "Private tabs"
                        fullScreen -> "Tabs"
                        else -> "Profiles"
                    },
                    modifier = Modifier.weight(1f),
                    fontSize = MilaTokens.Type.title,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!controller.privateMode && !fullScreen) {
                    MilaOrbActionButton(
                        "Edit profile",
                        Icons.Default.Edit,
                        size = MilaTokens.Layout.Profile.managerActionSize,
                        iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize,
                        enabled = activeProfile != null,
                        tint = profileAccent
                    ) { activeProfile?.let(controller::openProfileEditor) }
                    MilaOrbActionButton(
                        "Add profile",
                        Icons.Default.Add,
                        size = MilaTokens.Layout.Profile.managerActionSize,
                        iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize,
                        enabled = controller.profileIsolationAvailable,
                        tint = profileAccent
                    ) { controller.openProfileEditor() }
                    MilaOrbActionButton(
                        "Delete profile",
                        Icons.Default.Delete,
                        size = MilaTokens.Layout.Profile.managerActionSize,
                        iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize,
                        enabled = activeProfile?.let { canDeleteProfile(it, controller.profiles.size) } == true,
                        tint = MaterialTheme.colorScheme.error
                    ) { activeProfile?.let { deleteConfirmation = it } }
                }
                if (!controller.privateMode) {
                    MilaOrbActionButton(
                        if (selectionMode) "Stop selecting tabs" else "Select multiple tabs",
                        Icons.Default.Check,
                        size = MilaTokens.Layout.Profile.managerActionSize,
                        iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize,
                        enabled = !showRecentlyClosed,
                        tint = if (selectionMode) profileAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        selectionMode = !selectionMode
                        selectedTabIds.clear()
                        showRecentlyClosed = false
                    }
                    MilaOrbActionButton(
                        if (showRecentlyClosed) "Show open tabs" else "Show recently closed tabs",
                        if (showRecentlyClosed) Icons.Default.Tab else Icons.Default.History,
                        size = MilaTokens.Layout.Profile.managerActionSize,
                        iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize,
                        tint = if (showRecentlyClosed) profileAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        showRecentlyClosed = !showRecentlyClosed
                        selectedTabIds.clear()
                        selectionMode = false
                        selectedGroup = "All"
                    }
                }
                MilaOrbActionButton(
                    if (tabSearchExpanded) "Close tab search" else "Search tabs",
                    if (tabSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                    size = MilaTokens.Layout.Profile.managerActionSize,
                    iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize,
                    tint = if (tabSearchExpanded) profileAccent else MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    tabSearchExpanded = !tabSearchExpanded
                    if (!tabSearchExpanded) {
                        tabSearchQuery = ""
                        tabSearchFocusManager.clearFocus()
                        tabSearchKeyboardController?.hide()
                    }
                }
                MilaOrbActionButton(
                    "More tools",
                    Icons.Default.Tune,
                    size = MilaTokens.Layout.Profile.managerActionSize,
                    iconSize = MilaTokens.Layout.Profile.managerActionGlyphSize,
                    tint = profileAccent
                ) {
                    if (fullScreen) controller.sheet = MilaSheet.TABS_TOOLS
                    else controller.openProfileTools()
                }
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)) {
            if (!controller.privateMode) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(MilaTokens.Layout.Profile.selectorRowHeight),
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxHeight()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        controller.profiles.forEach { profile ->
                            val selected = profile.id == controller.activeProfileId
                            val accent = Color(milaSoftProfileAccent(profile.accent, controller.accentStrength))
                            val enabled = canOpenIsolatedProfile(profile, controller.profileIsolationAvailable)
                            MilaProfileChip(
                                name = profile.name,
                                icon = profileGlyph(profile.iconKey),
                                accent = accent,
                                selected = selected,
                                orbEnabled = profile.iconOrbEnabled,
                                enabled = enabled,
                                modifier = Modifier.longPressReorderTarget(
                                    profile.id,
                                    profileBounds,
                                    controller::moveProfile
                                )
                            ) { controller.switchProfile(profile.id) }
                        }
                    }
                    MilaOrbActionButton(
                        "New tab",
                        Icons.Default.Add,
                        size = MilaTokens.Layout.Profile.headerActionSize,
                        tint = profileAccent
                    ) {
                        controller.sheet = MilaSheet.NONE
                        controller.createTab(profileId = controller.activeProfileId)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    MilaOrbActionButton(
                        "New tab",
                        Icons.Default.Add,
                        size = MilaTokens.Layout.Profile.headerActionSize,
                        tint = profileAccent
                    ) {
                        controller.sheet = MilaSheet.NONE
                        controller.createTab(profileId = controller.activeProfileId)
                    }
                }
            }
        }

        MilaAnimatedVisibility(visible = tabSearchExpanded) {
            MilaInputSurface(
                style = MilaInputSurfaceStyle.TAB_SEARCH,
                modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp6),
                focused = tabSearchFocused
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(
                        start = MilaTokens.Space.dp12,
                        end = MilaTokens.Space.dp5
                    ),
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = profileAccent,
                        modifier = Modifier.size(MilaTokens.Space.dp18)
                    )
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = tabSearchQuery,
                            onValueChange = { tabSearchQuery = it },
                            modifier = Modifier.fillMaxWidth()
                                .focusRequester(tabSearchFocusRequester)
                                .onFocusChanged { tabSearchFocused = it.isFocused },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(profileAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    tabSearchFocusManager.clearFocus()
                                    tabSearchKeyboardController?.hide()
                                }
                            ),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (tabSearchQuery.isBlank()) {
                                        Text(
                                            "Search tabs and websites",
                                            fontSize = MilaTokens.Type.body,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                    if (tabSearchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { tabSearchQuery = "" },
                            modifier = Modifier.size(MilaTokens.Space.dp34)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Clear tab search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(MilaTokens.Space.dp17)
                            )
                        }
                    }
                }
            }
        }
        if (!showRecentlyClosed && groupNames.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = MilaTokens.Space.dp5),
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedGroup == "All",
                    onClick = { selectedGroup = "All" },
                    label = { Text("All", fontSize = MilaTokens.Type.caption) }
                )
                groupNames.forEach { group ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            modifier = Modifier.longPressReorderTarget(group, groupBounds) { from, to ->
                                controller.moveTabGroup(controller.activeProfileId, from, to)
                            },
                            selected = selectedGroup == group,
                            onClick = { selectedGroup = group },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
                                ) {
                                    ProfileIconMark(
                                        profileGlyph(controller.groupIconFor(controller.activeProfileId, group)),
                                        tint = profileAccent,
                                        orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true,
                                        size = MilaTokens.Space.dp16,
                                        iconSize = MilaTokens.Space.dp9
                                    )
                                    Text(group, fontSize = MilaTokens.Type.caption)
                                }
                            }
                        )
                        IconButton(
                            onClick = {
                                groupMenuName = group
                                confirmGroupDelete = false
                            },
                            modifier = Modifier.size(MilaTokens.Space.dp32)
                        ) {
                            MilaIconOrb(
                                Icons.Default.MoreVert,
                                tint = profileAccent,
                                size = MilaTokens.Space.dp25,
                                iconSize = MilaTokens.Space.dp13,
                                contentDescription = "Options for $group tab group"
                            )
                        }
                    }
                }
            }
        }
        groupMenuName?.let { groupToCustomize ->
            if (confirmGroupDelete) {
                MilaCompactDialog(
                    onDismissRequest = { confirmGroupDelete = false },
                    headerIcon = Icons.Default.Delete,
                    headerIconTint = MaterialTheme.colorScheme.error,
                    title = { Text("Delete tab group?", fontWeight = FontWeight.SemiBold) },
                    text = {
                        Text(
                            "$groupToCustomize will be removed. Its tabs will stay open and return to All.",
                            fontSize = MilaTokens.Type.label,
                            lineHeight = MilaTokens.Type.title,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                groupMenuName = null
                                confirmGroupDelete = false
                                controller.deleteTabGroup(groupToCustomize)
                                if (selectedGroup == groupToCustomize) selectedGroup = "All"
                            }
                        ) { Text("Delete group") }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmGroupDelete = false }) { Text("Cancel") }
                    }
                )
            } else {
                MilaCompactDialog(
                    onDismissRequest = { groupMenuName = null },
                    headerIcon = profileGlyph(controller.groupIconFor(controller.activeProfileId, groupToCustomize)),
                    headerIconTint = profileAccent,
                    title = {
                        Text(
                            "Customize $groupToCustomize",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)) {
                            Text(
                                "Choose an icon for this tab group.",
                                fontSize = MilaTokens.Type.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            profileIconKeys.chunked(5).forEach { rowKeys ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    rowKeys.forEach { key ->
                                        val selected = controller.groupIconFor(
                                            controller.activeProfileId,
                                            groupToCustomize
                                        ) == key
                                        Box(
                                            modifier = Modifier.size(MilaTokens.Space.dp42)
                                                .clip(milaCorner(MilaTokens.Space.dp12))
                                                .then(
                                                    if (selected) Modifier.border(
                                                        MilaTokens.Space.dp1_5,
                                                        profileAccent,
                                                        milaCorner(MilaTokens.Space.dp12)
                                                    ) else Modifier
                                                )
                                                .background(
                                                    if (selected) profileAccent.copy(alpha = 0.15f)
                                                    else Color.Transparent
                                                )
                                                .milaButtonAction(
                                                    "$key group icon",
                                                    selected = selected,
                                                    onClick = {
                                                        controller.updateTabGroupIcon(
                                                            groupToCustomize,
                                                            key,
                                                            controller.activeProfileId
                                                        )
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ProfileIconMark(
                                                profileGlyph(key),
                                                tint = profileAccent,
                                                orbEnabled = controller.activeProfile?.iconOrbEnabled ?: true,
                                                size = MilaTokens.Space.dp25,
                                                iconSize = MilaTokens.Space.dp15
                                            )
                                        }
                                    }
                                    repeat(5 - rowKeys.size) {
                                        Spacer(Modifier.size(MilaTokens.Space.dp42))
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                groupMenuName = null
                                confirmGroupDelete = false
                            }
                        ) { Text("Done") }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { confirmGroupDelete = true }
                        ) {
                            Text("Delete group", color = MaterialTheme.colorScheme.error)
                        }
                    }
                )
            }
        }

        if (showRecentlyClosed) {
            Row(
                Modifier.fillMaxWidth()
                    .padding(bottom = MilaTokens.Space.dp7)
                    .clip(milaCorner(MilaTokens.Space.dp15))
                    .background(profileAccent.copy(alpha = 0.075f))
                    .border(MilaTokens.Space.dp0_7, profileAccent.copy(alpha = 0.24f), milaCorner(MilaTokens.Space.dp15))
                    .padding(horizontal = MilaTokens.Space.dp10, vertical = MilaTokens.Space.dp8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)
            ) {
                MilaIconOrb(
                    Icons.Default.History,
                    tint = profileAccent,
                    size = MilaTokens.Space.dp34,
                    iconSize = MilaTokens.Space.dp18
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)) {
                    Text(
                        "Recently closed",
                        fontSize = MilaTokens.Type.label,
                        lineHeight = MilaTokens.Type.body,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${visibleTabs.size} ${if (visibleTabs.size == 1) "tab" else "tabs"} available to restore",
                        fontSize = MilaTokens.Type.tiny,
                        lineHeight = MilaTokens.Type.label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "RESTORE",
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(profileAccent.copy(alpha = 0.10f))
                        .milaButtonAction(
                            "Restore most recently closed tab",
                            enabled = visibleTabs.isNotEmpty(),
                            onClick = {
                                visibleTabs.firstOrNull()?.let { controller.reopenRecentlyClosedTab(it.id) }
                                showRecentlyClosed = false
                            }
                        )
                        .padding(horizontal = MilaTokens.Space.dp11, vertical = MilaTokens.Space.dp8),
                    fontSize = MilaTokens.Type.tiny,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = MilaTokens.Type.fractional045,
                    color = profileAccent,
                    maxLines = 1
                )
            }
        }

        if (selectionMode && !showRecentlyClosed) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = MilaTokens.Space.dp7),
                shape = milaCorner(MilaTokens.Space.dp15),
                color = profileAccent.copy(alpha = 0.055f),
                border = androidx.compose.foundation.BorderStroke(MilaTokens.Space.dp0_7, profileAccent.copy(alpha = 0.22f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp9, vertical = MilaTokens.Space.dp7),
                    verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = profileAccent,
                            modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17))
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp1)) {
                            Text(
                                "Select tabs",
                                fontSize = MilaTokens.Type.caption,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${selectedTabIds.size} selected · ${visibleTabs.size} shown",
                                fontSize = MilaTokens.Type.microPlus,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                val visibleIds = visibleTabs.map { it.id }
                                if (visibleIds.isNotEmpty() && visibleIds.all { it in selectedTabIds }) {
                                    selectedTabIds.removeAll(visibleIds.toSet())
                                } else {
                                    visibleIds.forEach { if (it !in selectedTabIds) selectedTabIds.add(it) }
                                }
                            },
                            enabled = visibleTabs.isNotEmpty(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = MilaTokens.Space.dp8,
                                vertical = MilaTokens.Space.dp3
                            )
                        ) {
                            Text(
                                if (visibleTabs.isNotEmpty() && visibleTabs.all { it.id in selectedTabIds }) {
                                    "Clear all"
                                } else {
                                    "Select all"
                                },
                                fontSize = MilaTokens.Type.tiny
                            )
                        }
                        TextButton(
                            onClick = {
                                selectedTabIds.clear()
                                selectionMode = false
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = MilaTokens.Space.dp7,
                                vertical = MilaTokens.Space.dp3
                            )
                        ) {
                            Text("Done", fontSize = MilaTokens.Type.tiny)
                        }
                    }

                    if (selectedTabIds.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!controller.privateMode) {
                                TabSelectionAction(
                                    "Group",
                                    Icons.Default.Folder,
                                    profileAccent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    groupNameDraft = selectedTabItems.mapNotNull { it.groupName }
                                        .distinct().singleOrNull().orEmpty()
                                    groupDialogVisible = true
                                }
                                TabSelectionAction(
                                    "Save",
                                    Icons.Default.BookmarkBorder,
                                    profileAccent,
                                    enabled = bookmarkableSelectedTabCount > 0,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    controller.bookmarkTabs(selectedTabIds.toList())
                                    selectedTabIds.clear()
                                }
                            }
                            TabSelectionAction(
                                "Close",
                                Icons.Default.Delete,
                                MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            ) {
                                controller.closeTabs(selectedTabIds.toList())
                                selectedTabIds.clear()
                                selectionMode = false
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
            val tabSections: List<Pair<String?, List<BrowserTab>>> = remember(showRecentlyClosed, visibleTabs) {
                if (showRecentlyClosed) {
                    listOf(null to visibleTabs)
                } else {
                    val groupedTabs: Map<String?, List<BrowserTab>> = visibleTabs.groupBy { tab ->
                        tab.groupName?.takeIf { it.isNotBlank() }
                    }
                    buildList {
                        groupedTabs[null]?.takeIf { it.isNotEmpty() }?.let { add(null to it) }
                        groupedTabs.forEach { (groupName, members) ->
                            if (groupName != null && members.isNotEmpty()) add(groupName to members)
                        }
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = MilaTokens.Space.dp160),
                modifier = Modifier.fillMaxWidth().weight(1f).graphicsLayer {
                    val progress = recentListTransition.value
                    alpha = 0.25f + 0.75f * progress
                    translationX = (1f - progress) * MilaTokens.Space.dp24.toPx() * if (showRecentlyClosed) 1f else -1f
                    scaleX = 0.98f + 0.02f * progress
                    scaleY = scaleX
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = MilaTokens.Space.dp12),
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp10),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp10)
            ) {
                tabSections.forEach { (_, sectionTabs) ->
                    gridItems(sectionTabs, key = { it.id }) { tab ->
                        val recentlyClosedItem = showRecentlyClosed
                        TabPreviewCard(
                            tab = tab,
                            controller = controller,
                            showPreview = !recentlyClosedItem && controller.showTabPreviews,
                            previewSize = controller.tabPreviewSize,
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

    if (groupDialogVisible) {
        MilaCompactDialog(
            onDismissRequest = { groupDialogVisible = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
                ) {
                    MilaIconOrb(
                        Icons.Default.Folder,
                        tint = profileAccent,
                        size = MilaTokens.Space.dp23,
                        iconSize = MilaTokens.Space.dp12
                    )
                    Text(
                        "Group selected tabs",
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = MilaTokens.Type.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f),
                        shape = CircleShape
                    ) {
                        Text(
                            "${selectedTabItems.size} selected",
                            modifier = Modifier.padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp4),
                            fontSize = MilaTokens.Type.tiny,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)) {
                    if (groupNames.isNotEmpty()) {
                        Text("Use an existing group", fontSize = MilaTokens.Type.caption, fontWeight = FontWeight.Medium)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            groupNames.forEach { group ->
                                FilterChip(
                                    selected = groupNameDraft.trim().equals(group, ignoreCase = true),
                                    onClick = { groupNameDraft = group },
                                    label = { Text(group, fontSize = MilaTokens.Type.caption, maxLines = 1) }
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .height(MilaTokens.Space.dp46)
                            .clip(milaCorner(MilaTokens.Space.dp12))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                            .border(
                                MilaTokens.Space.dp0_8,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f),
                                milaCorner(MilaTokens.Space.dp12)
                            )
                            .padding(horizontal = MilaTokens.Space.dp12),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)
                        ) {
                            MaterialIcon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = profileAccent,
                                modifier = Modifier.size(MilaTokens.Space.dp17)
                            )
                            BasicTextField(
                                value = groupNameDraft,
                                onValueChange = { groupNameDraft = it.take(32) },
                                modifier = Modifier.fillMaxWidth()
                                    .semantics { contentDescription = "Group name" },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = MilaTokens.Type.body,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (groupNameDraft.isBlank()) {
                                            Text(
                                                "Group name",
                                                fontSize = MilaTokens.Type.body,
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
                    horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Profile.headerActionGap)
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
                        ) { Text("Ungroup", fontSize = MilaTokens.Type.label) }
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
                    ) { Text("Save group", fontSize = MilaTokens.Type.label) }
                }
            },
            dismissButton = {
                TextButton(onClick = { groupDialogVisible = false }) {
                    Text("Cancel", fontSize = MilaTokens.Type.label)
                }
            }
        )
    }
    deleteConfirmation?.let { profile ->
        MilaCompactDialog(
            onDismissRequest = { deleteConfirmation = null },
            headerIcon = Icons.Default.Delete,
            headerIconTint = MaterialTheme.colorScheme.error,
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
    // Material's own sheet back handler drives predictive-back close animations;
    // onDismissRequest runs the controller cleanup for the dismissed sheet.
    val animationsEnabled = LocalMilaAnimationsEnabled.current
    // Keep the last visible sheet content mounted while the modal sheet plays
    // its own hide animation. Retargeting to NONE rendered an empty frame that
    // looked like a second, shrinking sheet after Tools navigation.
    var sheetContent by remember {
        mutableStateOf(
            controller.sheet.takeIf {
                it != MilaSheet.NONE && it != MilaSheet.PAGE_CONTEXT_MENU
            } ?: MilaSheet.PROFILES
        )
    }
    LaunchedEffect(controller.sheet) {
        val next = controller.sheet
        if (next != MilaSheet.NONE && next != MilaSheet.PAGE_CONTEXT_MENU) {
            sheetContent = next
        }
    }
    AnimatedContent(
        targetState = sheetContent,
        transitionSpec = {
            if (animationsEnabled) {
                val fadeMillis = MilaTokens.Motion.transition.coerceAtMost(120)
                (fadeIn(tween(durationMillis = fadeMillis, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(durationMillis = fadeMillis, easing = FastOutSlowInEasing)))
                    .using(sizeTransform = null)
            } else {
                (EnterTransition.None togetherWith ExitTransition.None).using(sizeTransform = null)
            }
        },
        label = "MilaSheetContentTransition"
    ) { sheet ->
        when (sheet) {
            MilaSheet.PROFILES -> ProfilesSheet(controller)
            MilaSheet.PROFILE_TOOLS, MilaSheet.TABS_TOOLS, MilaSheet.BROWSER_MENU ->
                BrowserMenuSheet(controller, sheet, onNavigateToScreen)
            MilaSheet.SITE_INFO -> SiteInfoSheet(controller)
            MilaSheet.SITE_PERMISSION -> SitePermissionSheet(controller)
            MilaSheet.CLOSE_TAB -> CloseTabSheet(controller)
            MilaSheet.FIND_IN_PAGE -> FindSheet(controller)
            // PageContextMenu is a separate anchored popup, not modal-sheet content.
            MilaSheet.PAGE_CONTEXT_MENU -> Unit
            MilaSheet.PROFILE_EDITOR -> ProfileEditorSheet(controller)
            MilaSheet.NONE -> Unit
        }
    }
}



@Composable
private fun PageContextMenuSheet(controller: BrowserController) {
    val context = controller.pageContextMenu
    val profileAccent = LocalMilaProfileAccent.current
    if (context == null) {
        LaunchedEffect(Unit) { controller.dismissPageContextMenu() }
        return
    }
    // One long-pressed object gets one menu. A link always wins, even when the
    // link wraps an image, so pressing a link never opens image actions.
    val targetKind = when {
        context.hasLink -> "Link"
        context.hasVideo -> "Video"
        context.hasImage -> "Image"
        else -> ""
    }
    var showMoreActions by rememberSaveable(context.contextId, targetKind) {
        mutableStateOf(false)
    }
    val previewTarget = when (targetKind) {
        "Video" -> context.videoUrl
        "Image" -> context.imageUrl
        "Link" -> context.linkUrl
        else -> null
    }
    val previewHost = previewTarget?.let { runCatching { it.toUri().host }.getOrNull() }
        ?.takeIf { it.isNotBlank() }
        ?: "Selected item"
    val previewLabel = context.linkLabel?.takeIf { it.isNotBlank() && it != previewTarget }
        ?: previewTarget?.let { target ->
            runCatching { target.toUri().lastPathSegment }.getOrNull()
                ?.takeIf { it.isNotBlank() && it != "/" }
        }
        ?: previewHost

    val copyAction = ContextMenuAction("Copy link", Icons.Default.ContentCopy) {
        controller.copyContextTextOrLink(kind = targetKind)
    }
    val downloadAction = ContextMenuAction("Download", Icons.Default.Download) {
        controller.downloadContextResource(targetKind)
    }
    val (primaryActions, additionalActions) = when (targetKind) {
        "Link" -> listOf(
            ContextMenuAction("Open", Icons.Default.OpenInBrowser) {
                controller.openContextInCurrentTab("Link")
            },
            ContextMenuAction("New tab", Icons.Default.Tab) {
                controller.openContextInNewTab(kind = "Link")
            },
            copyAction
        ) to buildList {
            add(downloadAction)
            add(ContextMenuAction("Background", Icons.Default.OpenInBrowser) {
                controller.openContextInNewTab(background = true, kind = "Link")
            })
            add(ContextMenuAction("Private", Icons.Default.VisibilityOff) {
                controller.openContextInPrivate("Link")
            })
            if (!context.linkLabel.isNullOrBlank()) {
                add(ContextMenuAction("Copy text", Icons.Default.ContentCopy) {
                    controller.copyContextTextOrLink(copyText = true, kind = "Link")
                })
            }
            add(ContextMenuAction("Share", Icons.Default.Share) {
                controller.shareContextLink("Link")
            })
        }
        "Video" -> listOf(
            ContextMenuAction("Play", Icons.Default.PlayArrow) { controller.playContextVideo() },
            ContextMenuAction("Open", Icons.Default.OpenInBrowser) {
                controller.openContextInCurrentTab("Video")
            },
            ContextMenuAction("New tab", Icons.Default.Tab) {
                controller.openContextInNewTab(kind = "Video")
            },
            copyAction
        ) to listOf(
            downloadAction,
            ContextMenuAction("Background", Icons.Default.OpenInBrowser) {
                controller.openContextInNewTab(kind = "Video")
            },
            ContextMenuAction("Background", Icons.Default.OpenInBrowser) {
                controller.openContextInNewTab(background = true, kind = "Video")
            },
            ContextMenuAction("Private", Icons.Default.VisibilityOff) {
                controller.openContextInPrivate("Video")
            },
            ContextMenuAction("Share", Icons.Default.Share) {
                controller.shareContextLink("Video")
            }
        )
        "Image" -> listOf(
            ContextMenuAction("Open", Icons.Default.OpenInBrowser) {
                controller.openContextInCurrentTab("Image")
            },
            ContextMenuAction("Share", Icons.Default.Share) {
                controller.shareContextLink("Image")
            },
            copyAction
        ) to listOf(
            downloadAction,
            ContextMenuAction("New tab", Icons.Default.Tab) {
                controller.openContextInNewTab(kind = "Image")
            },
            ContextMenuAction("Background", Icons.Default.OpenInBrowser) {
                controller.openContextInNewTab(background = true, kind = "Image")
            },
            ContextMenuAction("Private", Icons.Default.VisibilityOff) {
                controller.openContextInPrivate("Image")
            }
        )
        else -> emptyList<ContextMenuAction>() to emptyList()
    }
    val visibleActions = if (showMoreActions) primaryActions + additionalActions else primaryActions

    val targetIcon = when (targetKind) {
        "Link" -> Icons.Default.Link
        "Video" -> Icons.Default.PlayArrow
        else -> Icons.Default.Image
    }
    Column(
        Modifier.fillMaxWidth().padding(MilaTokens.Space.dp9),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp5)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MilaTokens.Space.dp2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp7)
        ) {
            MilaIconOrb(
                targetIcon,
                tint = profileAccent,
                size = MilaTokens.Space.dp26,
                iconSize = MilaTokens.Space.dp13
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp1)) {
                Text(
                    "$targetKind · $previewHost",
                    fontSize = MilaTokens.Type.bodySmall,
                    lineHeight = MilaTokens.Type.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (previewLabel.isNotBlank() && previewLabel != previewHost) {
                    Text(
                        previewLabel,
                        fontSize = MilaTokens.Type.microPlus,
                        lineHeight = MilaTokens.Type.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
        ContextMenuActionRow(visibleActions)
        if (primaryActions.isNotEmpty() && additionalActions.isNotEmpty()) {
            MilaPillAction(
                label = if (showMoreActions) "Less" else "More",
                accent = profileAccent,
                selected = showMoreActions,
                modifier = Modifier.fillMaxWidth(),
                height = MilaTokens.Space.dp36,
                maxWidth = null,
                labelFontSize = MilaTokens.Type.caption,
                labelLineHeight = MilaTokens.Type.bodySmall,
                horizontalPadding = MilaTokens.Space.dp10,
                contentGap = MilaTokens.Space.dp6,
                leadingContent = {
                    MilaIconOrb(
                        if (showMoreActions) Icons.Default.ExpandLess else Icons.Default.MoreVert,
                        tint = profileAccent,
                        size = MilaTokens.Space.dp20,
                        iconSize = MilaTokens.Space.dp11
                    )
                },
                onClick = { showMoreActions = !showMoreActions }
            )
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
    val accent = LocalMilaProfileAccent.current
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
    ) {
        actions.forEach { action ->
            val isMore = action.label == "More" || action.label == "Less"
            val rowShape = milaCorner(MilaTokens.Space.dp14)
            Row(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = MilaTokens.Space.dp44)
                    .clip(rowShape)
                    .background(
                        if (isMore) Color.Transparent
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f)
                    )
                    .border(
                        MilaTokens.Space.dp0_6,
                        MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = if (isMore) 0.16f else 0.32f
                        ),
                        rowShape
                    )
                    .milaButtonAction(action.label, onClick = action.onClick)
                    .padding(horizontal = MilaTokens.Space.dp10, vertical = MilaTokens.Space.dp6),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)
            ) {
                MilaIconOrb(
                    action.icon,
                    tint = if (isMore) MaterialTheme.colorScheme.onSurfaceVariant else accent,
                    size = MilaTokens.Space.dp28,
                    iconSize = MilaTokens.Space.dp14
                )
                Text(
                    action.label,
                    modifier = Modifier.weight(1f),
                    fontSize = MilaTokens.Type.bodySmall,
                    lineHeight = MilaTokens.Type.titleSmall,
                    fontWeight = if (isMore) FontWeight.Medium else FontWeight.SemiBold,
                    color = if (isMore) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SiteInfoSheet(controller: BrowserController) {
    val url = controller.activeTab?.url.orEmpty()
    val secure = url.startsWith("https://")
    var confirmClearSiteData by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = MilaTokens.Layout.Dialog.horizontalPadding)
            .padding(bottom = MilaTokens.Space.dp12),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.contentGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.headerGap)
        ) {
            MilaIconOrb(
                if (secure) Icons.Default.Lock else Icons.Default.Web,
                tint = if (secure) MilaTokens.Colors.success else MilaTokens.Colors.warning,
                size = MilaTokens.Layout.Dialog.headerIconSize,
                iconSize = MilaTokens.Layout.Dialog.headerIconGlyphSize
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)) {
                Text(
                    "Site information",
                    fontSize = MilaTokens.Type.title,
                    lineHeight = MilaTokens.Type.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    url.toUri().host ?: "New tab",
                    fontSize = MilaTokens.Type.captionStrong,
                    lineHeight = MilaTokens.Type.label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = milaCorner(MilaTokens.Space.dp16),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f),
            border = androidx.compose.foundation.BorderStroke(
                MilaTokens.Space.dp0_7,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
            )
        ) {
            Column(
                Modifier.fillMaxWidth().padding(MilaTokens.Space.dp12),
                verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
            ) {
                Text(
                    if (secure) "Connection uses HTTPS" else "Connection isn't using HTTPS",
                    fontSize = MilaTokens.Type.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (secure) MilaTokens.Colors.success else MilaTokens.Colors.warning
                )
                Text("Address", fontSize = MilaTokens.Type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(url, fontSize = MilaTokens.Type.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (secure) {
                    val certificate = controller.activeTlsCertificate
                    if (certificate != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f))
                        Text("Certificate", fontSize = MilaTokens.Type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Issued to · ${certificate.issuedTo?.dName.orEmpty()}", fontSize = MilaTokens.Type.bodySmall)
                        Text("Issued by · ${certificate.issuedBy?.dName.orEmpty()}", fontSize = MilaTokens.Type.bodySmall)
                        certificate.validNotAfterDate?.let {
                            Text("Valid until · ${java.text.DateFormat.getDateInstance().format(it)}", fontSize = MilaTokens.Type.bodySmall)
                        }
                    } else {
                        Text("TLS certificate details are unavailable from this WebView provider.", fontSize = MilaTokens.Type.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        SettingAction("Clear this site's data", "Cookies and local storage for this origin", Icons.Default.Delete) { confirmClearSiteData = true }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.buttonGap, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { controller.sheet = MilaSheet.NONE }) { Text("Done") }
        }
    }
    if (confirmClearSiteData) {
        MilaCompactDialog(
            onDismissRequest = { confirmClearSiteData = false },
            headerIcon = Icons.Default.Delete,
            title = { Text("Clear site data?") },
            text = {
                Text(
                    "Cookies, cache and website storage for this site in this profile will be cleared.",
                    fontSize = MilaTokens.Type.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearSiteData = false
                    controller.clearCurrentSiteData()
                }) { Text("Clear data") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearSiteData = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SitePermissionSheet(controller: BrowserController) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = MilaTokens.Layout.Dialog.horizontalPadding)
            .padding(bottom = MilaTokens.Space.dp20),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.contentGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.headerGap)
        ) {
            MilaIconOrb(
                Icons.Default.Security,
                size = MilaTokens.Layout.Dialog.headerIconSize,
                iconSize = MilaTokens.Layout.Dialog.headerIconGlyphSize
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)) {
                Text(
                    "Site permission",
                    fontSize = MilaTokens.Type.title,
                    lineHeight = MilaTokens.Type.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    controller.pendingPermissionOrigin,
                    fontSize = MilaTokens.Type.captionStrong,
                    lineHeight = MilaTokens.Type.label,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            "This site is requesting access to your " + controller.pendingPermissionDescription.lowercase() + ".",
            fontSize = MilaTokens.Type.bodySmall,
            lineHeight = MilaTokens.Type.titleSmall
        )
        Text(
            "Android will show its own permission request. Mila Browse only passes access to this requesting site after you approve it.",
            fontSize = MilaTokens.Type.caption,
            lineHeight = MilaTokens.Type.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.buttonGap, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { controller.denySitePermission() }) { Text("Deny") }
            TextButton(onClick = { controller.approveSitePermission() }) { Text("Allow") }
        }
    }
}

@Composable
private fun CloseTabSheet(controller: BrowserController) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = MilaTokens.Layout.Dialog.horizontalPadding)
            .padding(bottom = MilaTokens.Space.dp20),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.contentGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.headerGap)
        ) {
            MilaIconOrb(
                Icons.Default.Tab,
                size = MilaTokens.Layout.Dialog.headerIconSize,
                iconSize = MilaTokens.Layout.Dialog.headerIconGlyphSize
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)) {
                Text(
                    "Close tab?",
                    fontSize = MilaTokens.Type.title,
                    lineHeight = MilaTokens.Type.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "This closes the selected tab.",
                    fontSize = MilaTokens.Type.captionStrong,
                    lineHeight = MilaTokens.Type.label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.buttonGap, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { controller.cancelCloseTab() }) { Text("Cancel") }
            TextButton(onClick = { controller.confirmCloseTab() }) { Text("Close tab") }
        }
    }
}

@Composable
private fun FindSheet(controller: BrowserController) {
    var query by rememberSaveable { mutableStateOf(controller.findText) }
    val findFocusRequester = remember { FocusRequester() }
    val findKeyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        withFrameNanos { }
        findFocusRequester.requestFocus()
        findKeyboardController?.show()
    }
    Column(
        Modifier.fillMaxWidth().milaImePadding()
            .padding(horizontal = MilaTokens.Layout.Dialog.horizontalPadding)
            .padding(bottom = MilaTokens.Space.dp12),
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.contentGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Dialog.headerGap)
        ) {
            MilaIconOrb(
                Icons.Default.FindInPage,
                size = MilaTokens.Layout.Dialog.headerIconSize,
                iconSize = MilaTokens.Layout.Dialog.headerIconGlyphSize
            )
            Text(
                "Find in page",
                fontSize = MilaTokens.Type.title,
                lineHeight = MilaTokens.Type.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        OutlinedTextField(
            colors = milaSearchFieldColors(),
            value = query,
            onValueChange = {
                query = it
                if (it.isBlank()) controller.clearFind() else controller.findOnPage(it)
            },
            modifier = Modifier.fillMaxWidth().focusRequester(findFocusRequester),
            singleLine = true,
            label = { Text("Text to find") }
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
        ) {
            Text(
                if (controller.findMatchCount == 0) "0 matches"
                else "${controller.findActiveMatchIndex} of ${controller.findMatchCount}",
                modifier = Modifier.weight(1f),
                fontSize = MilaTokens.Type.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(onClick = controller::findPrevious, enabled = controller.findMatchCount > 0) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous match")
            }
            IconButton(onClick = controller::findNext, enabled = controller.findMatchCount > 0) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next match")
            }
            TextButton(onClick = {
                if (query.isNotBlank()) controller.findOnPage(query)
                controller.sheet = MilaSheet.NONE
            }) {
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
            .height(if (compact) MilaTokens.Space.dp60 else MilaTokens.Space.dp64),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp4)
    ) {
        MilaIconActionButton(
            "Back",
            Icons.AutoMirrored.Filled.ArrowBack,
            modifier = Modifier.size(MilaTokens.Space.dp48),
            tint = accent,
            iconSize = MilaTokens.Space.dp16,
            onClick = onBack
        )
        Text(
            title,
            modifier = Modifier.weight(1f),
            fontWeight = FontWeight.SemiBold,
            fontSize = if (compact) MilaTokens.Type.titleSmall else MilaTokens.Type.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (subtitle.isNotBlank()) SettingHelpIcon(title, subtitle)
        if (resolvedActionIcon != null && onAction != null) {
            MilaIconActionButton(
                resolvedActionDescription,
                resolvedActionIcon,
                modifier = Modifier.size(MilaTokens.Space.dp48),
                tint = accent,
                iconSize = MilaTokens.Space.dp16,
                onClick = onAction
            )
        }
    }
}

@Composable
private fun SettingHelpIcon(
    title: String,
    message: String?,
    size: androidx.compose.ui.unit.Dp = MilaTokens.Space.dp48
) {
    val help = message?.trim()?.takeIf { it.isNotEmpty() } ?: return
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.size(size).clip(CircleShape)
            .milaButtonAction("$title guide", onClick = { expanded = true }),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = androidx.compose.foundation.BorderStroke(
            MilaTokens.Space.dp0_8, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.70f)
        )
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MaterialIcon(Icons.Default.HelpOutline, contentDescription = "$title guide",
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17)))
        }
    }
    if (expanded) {
        MilaCompactDialog(
            onDismissRequest = { expanded = false },
            title = { Text(title, fontWeight = FontWeight.SemiBold, fontSize = MilaTokens.Type.bodyLarge) },
            text = {
                Text(help, fontSize = MilaTokens.Type.label, lineHeight = MilaTokens.Type.title,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Done") } }
        )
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

private fun paletteBrush(palette: MilaPalette): Brush = Brush.linearGradient(
    listOf(
        Color(palette.color.toInt()),
        Color((palette.endColor ?: palette.color).toInt())
    )
)

@Composable
private fun SectionTitle(title: String) {
    val compact = LocalMilaCompactUi.current
    Text(
        title.uppercase(Locale.ROOT),
        modifier = Modifier.padding(
            top = if (compact) MilaTokens.Layout.Settings.sectionTitleTopCompact else MilaTokens.Layout.Settings.sectionTitleTop,
            bottom = if (compact) MilaTokens.Layout.Settings.sectionTitleBottomCompact else MilaTokens.Layout.Settings.sectionTitleBottom,
            start = MilaTokens.Layout.Settings.sectionTitleStart
        ),
        fontSize = MilaTokens.Type.tiny,
        letterSpacing = MilaTokens.Type.fractional09,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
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
    val rowShape = milaCorner(MilaTokens.Layout.Settings.controlCornerRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) MilaTokens.Layout.Settings.controlMinHeight else MilaTokens.Layout.Settings.controlComfortableMinHeight)
            .clip(rowShape)
            .background(
                if (checked) {
                    Brush.linearGradient(listOf(
                        accent.copy(alpha = 0.18f), accent.copy(alpha = 0.075f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                    ))
                } else {
                    Brush.linearGradient(listOf(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f)
                    ))
                }
            )
            .border(
                if (checked) MilaTokens.Space.dp0_9 else MilaTokens.Space.dp0_6,
                if (checked) accent.copy(alpha = 0.38f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                rowShape
            )
            .padding(start = MilaTokens.Layout.Settings.controlStartInset, end = MilaTokens.Layout.Settings.controlEndInset, top = MilaTokens.Layout.Settings.controlVerticalInset, bottom = MilaTokens.Layout.Settings.controlVerticalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.controlGap)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .semantics(mergeDescendants = true) {
                    contentDescription = title
                    role = Role.Switch
                    stateDescription = if (checked) "On" else "Off"
                    if (!enabled) disabled()
                }
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = null,
                    indication = null,
                    onValueChange = onChange
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.controlIconGap)
        ) {
            MilaIconOrb(
                settingIconFor(title),
                tint = if (checked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                size = MilaTokens.Layout.Settings.controlIconSize,
                iconSize = MilaTokens.Layout.Settings.controlIconGlyphSize
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.controlTextGap)) {
                Text(
                    title,
                    fontSize = if (compact) MilaTokens.Type.caption else MilaTokens.Type.label,
                    lineHeight = MilaTokens.Type.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            MilaSwitchControl(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        if (!helpText.isNullOrBlank()) {
            SettingHelpIcon(title, helpText, size = MilaTokens.Layout.Settings.helpActionSize)
        }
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
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = MilaTokens.Layout.Settings.choiceMinHeight)
            .clip(milaCorner(MilaTokens.Layout.Settings.choiceCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f))
            .border(MilaTokens.Space.dp0_8, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f),
                milaCorner(MilaTokens.Layout.Settings.choiceCornerRadius))
            .padding(start = MilaTokens.Layout.Settings.choiceStartInset, end = MilaTokens.Layout.Settings.choiceEndInset, top = MilaTokens.Layout.Settings.choiceVerticalInset, bottom = MilaTokens.Layout.Settings.choiceVerticalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.choiceGap)
    ) {
        Row(
            modifier = Modifier.weight(1f).heightIn(min = MilaTokens.Layout.Settings.choiceActionMinHeight)
                .clip(milaCorner(MilaTokens.Layout.Settings.choiceActionCornerRadius))
                .milaButtonAction("$title, current value $current. Change $title.",
                    onClick = { expanded = true })
                .padding(horizontal = MilaTokens.Layout.Settings.choiceActionHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.choiceContentGap)
        ) {
            if (title == "Search engine") SearchEngineMark(current, size = MilaTokens.Space.dp19)
            else MilaIconOrb(settingIconFor(title), size = MilaTokens.Space.dp27, iconSize = MilaTokens.Space.dp15)
            Text(title, modifier = Modifier.weight(1f),
                fontSize = if (compact) MilaTokens.Type.label else MilaTokens.Type.bodySmall, lineHeight = MilaTokens.Type.bodyLarge,
                fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                shape = milaCorner(MilaTokens.Space.dp8),
                border = androidx.compose.foundation.BorderStroke(
                    MilaTokens.Space.dp0_7, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                )
            ) {
                Text(current, modifier = Modifier.padding(horizontal = MilaTokens.Space.dp8, vertical = MilaTokens.Space.dp6),
                    color = MaterialTheme.colorScheme.onSurface, fontSize = MilaTokens.Type.tiny,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MaterialIcon(Icons.Default.ExpandMore, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(MilaTokens.Space.dp18))
        }
        if (!helpText.isNullOrBlank()) SettingHelpIcon(title, helpText, size = MilaTokens.Space.dp34)
    }
    if (expanded) {
        MilaCompactDialog(
            onDismissRequest = { expanded = false },
            title = { Text(title, fontWeight = FontWeight.SemiBold, fontSize = MilaTokens.Type.titleSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MilaTokens.Layout.Settings.choiceGap)) {
                    options.forEach { option ->
                        val selected = option == current
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = MilaTokens.Space.dp44)
                                .clip(milaCorner(MilaTokens.Space.dp12))
                                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f))
                                .border(MilaTokens.Space.dp0_8,
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f),
                                    milaCorner(MilaTokens.Space.dp12))
                                .milaButtonAction("$title option $option", selected = selected, onClick = {
                                    expanded = false
                                    if (option != current) onSelect(option)
                                })
                                .padding(horizontal = MilaTokens.Space.dp11, vertical = MilaTokens.Space.dp6),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp9)
                        ) {
                            if (title == "Search engine") SearchEngineMark(option, size = MilaTokens.Space.dp20)
                            else Box(
                                Modifier.size(MilaTokens.Space.dp17).border(
                                    MilaTokens.Space.dp1,
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    CircleShape
                                )
                            )
                            Text(option, modifier = Modifier.weight(1f), fontSize = MilaTokens.Type.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface)
                            if (selected) MaterialIcon(Icons.Default.Check, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(MilaTokens.Space.dp18))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Done") } }
        )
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
            .heightIn(min = if (compact) MilaTokens.Space.dp48 else MilaTokens.Space.dp52)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .border(MilaTokens.Space.dp0_6, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f), CircleShape)
            .milaButtonAction(title, onClick = onClick)
            .padding(horizontal = MilaTokens.Space.dp10, vertical = MilaTokens.Space.dp5),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
    ) {
        MilaIconOrb(icon, tint = accent, size = MilaTokens.Space.dp29, iconSize = MilaTokens.Space.dp16)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp1)) {
            Text(
                title,
                fontSize = if (compact) MilaTokens.Type.label else MilaTokens.Type.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = MilaTokens.Type.microPlus, lineHeight = MilaTokens.Type.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null,
            tint = accent, modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17)))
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
            .heightIn(min = MilaTokens.Space.dp52)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .border(MilaTokens.Space.dp0_6, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f), CircleShape)
            .milaButtonAction(title, onClick = onClick)
            .padding(horizontal = MilaTokens.Space.dp10, vertical = MilaTokens.Space.dp5),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
    ) {
        MilaIconOrb(icon, tint = accent, size = MilaTokens.Space.dp27, iconSize = MilaTokens.Space.dp15)
        Text(title, modifier = Modifier.weight(1f), fontSize = MilaTokens.Type.label, fontWeight = FontWeight.Medium)
        SettingHelpIcon(title, helpText, size = MilaTokens.Space.dp34)
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null,
            tint = accent, modifier = Modifier.size(milaIconSize(MilaTokens.Space.dp17)))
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
    val rowShape = milaCorner(MilaTokens.Space.dp15)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) MilaTokens.Space.dp54 else MilaTokens.Space.dp60)
            .clip(rowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .border(
                MilaTokens.Space.dp0_7,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                rowShape
            )
            .then(
                onClick?.let { click ->
                    Modifier.milaButtonAction(title, onClick = click)
                } ?: Modifier
            )
            .padding(horizontal = MilaTokens.Space.dp9, vertical = MilaTokens.Space.dp5),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp8)
    ) {
        MilaIconOrb(
            icon,
            tint = accent,
            size = MilaTokens.Space.dp34,
            iconSize = MilaTokens.Space.dp17
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp2)) {
            Text(
                title,
                fontSize = if (compact) MilaTokens.Type.caption else MilaTokens.Type.label,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                url,
                fontSize = MilaTokens.Type.microPlus,
                lineHeight = MilaTokens.Type.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailingContent?.invoke()
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(MilaTokens.Space.dp48)) {
                MilaIconOrb(
                    Icons.Default.Delete,
                    tint = MaterialTheme.colorScheme.error,
                    size = MilaTokens.Space.dp29,
                    iconSize = MilaTokens.Space.dp15,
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
        Modifier.fillMaxWidth().padding(vertical = MilaTokens.Space.dp30, horizontal = MilaTokens.Space.dp20),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MilaTokens.Space.dp6)
    ) {
        MilaIconOrb(icon, size = MilaTokens.Space.dp48, iconSize = MilaTokens.Space.dp22)
        Text(
            title,
            fontWeight = FontWeight.SemiBold,
            fontSize = MilaTokens.Type.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = MilaTokens.Type.tiny,
            lineHeight = MilaTokens.Type.bodySmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (action != null) {
            TextButton(onClick = action, modifier = Modifier.heightIn(min = MilaTokens.Space.dp48)) {
                Text("Open", fontSize = MilaTokens.Type.caption)
            }
        }
    }
}
