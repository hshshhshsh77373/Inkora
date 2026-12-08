package com.example.ui

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.annotation.AnnotationEngineController
import com.example.annotation.AnnotationTool
import com.example.annotation.AnnotationToolDialogType
import com.example.annotation.AnnotationUiState
import com.example.annotation.LaserMode
import com.example.annotation.ScreenColorSamplingCallbacks
import com.example.stylus.ActiveStylusState
import com.example.stylus.StylusPhase
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroTextCream
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ToolbarDockEdge { NONE, LEFT, RIGHT }

enum class ActiveMoreToolShortcut { FILL, RULER, ZOOM, FOCUS, SPEED, TAPER, TAPE, CALCULATOR }

data class SavedToolbarState(
    val xPx: Float,
    val yPx: Float,
    val isVertical: Boolean,
    val dockEdge: ToolbarDockEdge,
    val showStylusPointerOverlay: Boolean = true
)

internal const val NATURAL_HORIZONTAL_TOOLBAR_WIDTH_DP = 800f
internal const val NATURAL_VERTICAL_TOOLBAR_WIDTH_DP = 68f
internal const val NATURAL_VERTICAL_TOOLBAR_HEIGHT_DP = 780f

/**
 * Reusable position-aware anchoring helper so ALL toolbar dialogs (More Tools and future dialogs)
 * automatically open according to the toolbar's current position and orientation without clipping.
 */
internal fun computeConnectedDialogPosition(
    barX: Float,
    barY: Float,
    barW: Float,
    barH: Float,
    isVertical: Boolean,
    dialogW: Float,
    dialogH: Float,
    screenW: Float,
    minY: Float,
    maxBottomY: Float,
    edgePadPx: Float,
    gapPx: Float
): Offset {
    val maxDialogX = (screenW - dialogW - edgePadPx).coerceAtLeast(edgePadPx)
    val maxDialogY = (maxBottomY - dialogH).coerceAtLeast(minY)

    return if (!isVertical) {
        val centeredX = (barX + (barW - dialogW) / 2f).coerceIn(edgePadPx, maxDialogX)
        val belowY = barY + barH + gapPx
        val aboveY = barY - dialogH - gapPx
        val spaceBelow = maxBottomY - belowY
        val spaceAbove = (barY - gapPx) - minY
        val targetY = when {
            // Prefer opening ABOVE when toolbar is in lower half or near bottom
            spaceAbove >= dialogH && (spaceBelow < dialogH || barY + barH / 2f > (minY + maxBottomY) / 2f) ->
                aboveY
            spaceBelow >= dialogH ->
                belowY
            spaceAbove >= spaceBelow ->
                aboveY.coerceIn(minY, maxDialogY)
            else ->
                belowY.coerceIn(minY, maxDialogY)
        }
        Offset(centeredX, targetY.coerceIn(minY, maxDialogY))
    } else {
        val isOnLeftHalf = (barX + barW / 2f) < screenW / 2f
        val rightX = barX + barW + gapPx
        val leftX = barX - dialogW - gapPx
        val targetX = if (isOnLeftHalf) {
            rightX.coerceIn(edgePadPx, maxDialogX)
        } else {
            leftX.coerceIn(edgePadPx, maxDialogX)
        }
        val centeredY = (barY + (barH - dialogH) / 2f).coerceIn(minY, maxDialogY)
        Offset(targetX, centeredY)
    }
}

/**
 * Full-screen non-touchable transparent annotation canvas window layer.
 * Fingers pass straight through to underlying apps; active stylus input renders the optional
 * near-pointer reticle/telemetry overlay (toggleable via the toolbar STYLUS pill) and future ink.
 */
@Composable
fun AnnotationCanvasLayer(
    stylusState: ActiveStylusState,
    showStylusPointerOverlay: Boolean,
    isStylusOverChrome: Boolean,
    edgeSnapPreviewLeft: Boolean,
    edgeSnapPreviewRight: Boolean
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .testTag("annotation_transparent_canvas")
    ) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()

        // Real-time Active Stylus Hover / Pressure / Eraser reticle + micro telemetry chip.
        // Hidden cleanly when user taps the STYLUS pill in the toolbar OR while stylus is over toolbar/dialog.
        if (stylusState.isPointerActive && showStylusPointerOverlay && !isStylusOverChrome) {
            StylusLiveReticleOverlay(
                stylusState = stylusState,
                screenW = screenW,
                screenH = screenH
            )
        }

        // Subtle golden edge-dock preview strip ONLY when 1/3 of horizontal toolbar is pushed into edge
        if (edgeSnapPreviewLeft || edgeSnapPreviewRight) {
            Canvas(
                modifier = Modifier
                    .align(if (edgeSnapPreviewLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .width(20.dp)
                    .fillMaxHeight(0.45f)
            ) {
                val railW = 4.dp.toPx()
                if (edgeSnapPreviewLeft) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(RetroAmberBright.copy(alpha = 0.45f), Color.Transparent)
                        ),
                        size = size
                    )
                    drawRect(
                        brush = Brush.verticalGradient(listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep)),
                        topLeft = Offset.Zero,
                        size = Size(railW, size.height)
                    )
                } else {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, RetroAmberBright.copy(alpha = 0.45f))
                        ),
                        size = size
                    )
                    drawRect(
                        brush = Brush.verticalGradient(listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep)),
                        topLeft = Offset(size.width - railW, 0f),
                        size = Size(railW, size.height)
                    )
                }
            }
        }
    }
}

/**
 * Separate touchable floating window content for the draggable, flippable retro pixel-art toolbar.
 * Only the toolbar rectangle receives finger touches so the rest of the phone remains 100% usable.
 */
@Composable
fun FloatingAnnotationToolbarWindowContent(
    stylusState: ActiveStylusState,
    uiState: AnnotationUiState,
    isVertical: Boolean,
    flipTriggerCount: Int,
    maxWidth: Dp,
    maxHeight: Dp,
    onToolTap: (AnnotationTool, AnnotationToolDialogType?) -> Unit,
    onClearAllAnnotations: () -> Unit,
    onAddSticky: () -> Unit,
    onSaveCapture: () -> Unit,
    onSaveCaptureWithoutStatusBar: () -> Unit = onSaveCapture,
    onToggleMore: () -> Unit,
    onDeactivateMoreTool: (ActiveMoreToolShortcut) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFingerInputBlocked: () -> Unit,
    onToggleStylusPointerOverlay: () -> Unit,
    onEyeHideAnnotations: () -> Unit,
    onCollapseHide: () -> Unit,
    onLongPressFlip: () -> Unit,
    onGripDragStart: (rawX: Float, rawY: Float) -> Unit,
    onGripDragEnd: () -> Unit,
    onFrameDragStart: () -> Unit,
    onFrameDragEnd: () -> Unit,
    onSizeChanged: (IntSize) -> Unit,
    onColorButtonPositioned: (Rect) -> Unit = {}
) {
    val openScale = remember { Animatable(0.88f) }
    val openAlpha = remember { Animatable(0f) }
    val flipScale = remember { Animatable(1f) }
    val flipRotationZ = remember { Animatable(0f) }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isVertical) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "hide_chevron_rotation"
    )

    // Smooth entry animation when opening the floating toolbar from the orb
    LaunchedEffect(Unit) {
        launch {
            openAlpha.animateTo(1f, animationSpec = tween(150))
        }
        launch {
            openScale.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    // Smooth tactile flip animation whenever orientation toggles between horizontal and vertical
    LaunchedEffect(flipTriggerCount) {
        if (flipTriggerCount > 0) {
            launch {
                flipScale.snapTo(0.86f)
                flipScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.58f,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            launch {
                flipRotationZ.snapTo(if (isVertical) -6f else 6f)
                flipRotationZ.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }
    }

    FloatingAnnotationToolbar(
        stylusState = stylusState,
        uiState = uiState,
        isVertical = isVertical,
        chevronRotation = chevronRotation,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        onToolTap = onToolTap,
        onClearAllAnnotations = onClearAllAnnotations,
        onAddSticky = onAddSticky,
        onSaveCapture = onSaveCapture,
        onSaveCaptureWithoutStatusBar = onSaveCaptureWithoutStatusBar,
        onToggleMore = onToggleMore,
        onDeactivateMoreTool = onDeactivateMoreTool,
        onUndo = onUndo,
        onRedo = onRedo,
        onToggleFingerInputBlocked = onToggleFingerInputBlocked,
        onToggleStylusPointerOverlay = onToggleStylusPointerOverlay,
        onEyeHideAnnotations = onEyeHideAnnotations,
        onCollapseHide = onCollapseHide,
        onLongPressFlip = onLongPressFlip,
        onGripDragStart = onGripDragStart,
        onGripDragEnd = onGripDragEnd,
        onFrameDragStart = onFrameDragStart,
        onFrameDragEnd = onFrameDragEnd,
        onColorButtonPositioned = onColorButtonPositioned,
        modifier = Modifier
            .graphicsLayer {
                val combinedScale = openScale.value * flipScale.value
                scaleX = combinedScale
                scaleY = combinedScale
                alpha = openAlpha.value
                rotationZ = flipRotationZ.value
            }
            .onSizeChanged(onSizeChanged)
    )
}

/**
 * Separate touchable floating window content hosting whichever retro pixel-art tool dialog is active.
 */
@Composable
fun AnnotationToolDialogWindowContent(
    uiState: AnnotationUiState,
    controller: AnnotationEngineController,
    maxWidth: Dp,
    maxHeight: Dp,
    onPickImageRequested: () -> Unit,
    onPickScreenColorRequested: (Int, ScreenColorSamplingCallbacks) -> Boolean,
    onPlaceClockWidget: (ClockWidgetConfig) -> Unit,
    onBeginClockWidgetDrag: (ClockWidgetConfig, Offset) -> Unit,
    onMoveClockWidgetDrag: (Offset) -> Unit,
    onFinishClockWidgetDrag: () -> Unit,
    onToggleCalculator: () -> Unit,
    onDismiss: () -> Unit,
    onSizeChanged: (IntSize) -> Unit
) {
    val dialog = uiState.openDialog ?: return
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)) + scaleIn(
            initialScale = 0.92f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        ),
        exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.92f, animationSpec = tween(110)),
        modifier = Modifier.onSizeChanged(onSizeChanged)
    ) {
        when (dialog) {
            AnnotationToolDialogType.COLOR_PICKER -> InkColorDialogCard(
                initialColor = uiState.inkColor,
                recentColors = uiState.recentInkColors,
                onApply = { controller.setInkColor(it) },
                onDismiss = onDismiss,
                onPickScreenColor = { initialColor ->
                    controller.beginScreenColorPicking(initialColor)
                    val callbacks = ScreenColorSamplingCallbacks(
                        onPreview = controller::previewScreenColor,
                        onSet = {
                            controller.setInkColor(
                                controller.state.value.screenColorPreview ?: initialColor
                            )
                        },
                        onCancel = { controller.cancelScreenColorPicking(reopenPicker = true) },
                        onError = {
                            controller.cancelScreenColorPicking(reopenPicker = true)
                        }
                    )
                    if (!onPickScreenColorRequested(initialColor, callbacks)) {
                        controller.cancelScreenColorPicking(reopenPicker = true)
                    }
                },
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.MORE_TOOLS -> MoreToolsDialogCard(
                onDismiss = onDismiss,
                isFillActive = uiState.activeTool == AnnotationTool.FILL,
                isRulerActive = uiState.isRulerVisible,
                isZoomModified = kotlin.math.abs(uiState.zoom - 1f) > 0.03f,
                isFocusActive = uiState.isFocusMode,
                isSpeedActive = uiState.activeTool == AnnotationTool.SPEED,
                isTaperActive = uiState.activeTool == AnnotationTool.TAPER,
                isTapeActive = uiState.activeTool == AnnotationTool.TAPE,
                hasClipboard = uiState.hasClipboard,
                onOpenText = { controller.openTextDialog(null) },
                onOpenCalculator = {
                    onDismiss()
                    onToggleCalculator()
                },
                onOpenInsert = { controller.openDialog(AnnotationToolDialogType.INSERT) },
                onOpenStickers = { controller.openDialog(AnnotationToolDialogType.STICKERS) },
                onOpenTimer = { controller.openDialog(AnnotationToolDialogType.TIMER) },
                onOpenCountdown = { controller.openDialog(AnnotationToolDialogType.COUNTDOWN) },
                onOpenSpeed = { controller.openDialog(AnnotationToolDialogType.SPEED) },
                onOpenTaper = { controller.openDialog(AnnotationToolDialogType.TAPER) },
                onOpenTape = { controller.openDialog(AnnotationToolDialogType.TAPE) },
                onOpenFill = { controller.openDialog(AnnotationToolDialogType.FILL) },
                onToggleRuler = { controller.toggleRuler() },
                onOpenZoom = { controller.openDialog(AnnotationToolDialogType.ZOOM) },
                onOpenPressure = { controller.openDialog(AnnotationToolDialogType.PRESSURE) },
                onOpenGestures = { controller.openDialog(AnnotationToolDialogType.GESTURES) },
                onToggleFocus = { controller.toggleFocusMode() },
                onPaste = { controller.pasteClipboard() },
                onOpenClearAll = { controller.openDialog(AnnotationToolDialogType.CLEAR_ALL) },
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.TIMER,
            AnnotationToolDialogType.COUNTDOWN -> TimeToolDialogCard(
                dialogType = dialog,
                onDismiss = onDismiss,
                onPlaceNow = onPlaceClockWidget,
                onBeginDrag = onBeginClockWidgetDrag,
                onDragBy = onMoveClockWidgetDrag,
                onFinishDrag = onFinishClockWidgetDrag,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.SPEED,
            AnnotationToolDialogType.TAPER -> InkEffectDialogCard(
                dialogType = dialog,
                brush = uiState.selectedBrush,
                onApply = { effect -> controller.applyBrushEffect(
                    if (dialog == AnnotationToolDialogType.SPEED) AnnotationTool.SPEED else AnnotationTool.TAPER,
                    effect
                ) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.TAPE -> TapeConfigDialogCard(
                style = uiState.tapeStyle,
                onApply = { style ->
                    controller.updateTapeStyle(style)
                    controller.selectTool(AnnotationTool.TAPE, preserveSelection = true)
                },
                onRevealAll = { controller.setAllTapesPeeled(true) },
                onCoverAll = { controller.setAllTapesPeeled(false) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.PEN_BRUSH -> BrushDialogCard(
                selectedBrush = uiState.selectedBrush,
                savedPresets = uiState.brushPresets,
                onSelectBrushType = { controller.selectBrushType(it) },
                onSelectVariant = { controller.selectBrushVariant(it) },
                onSelectPreset = { controller.selectBrushPreset(it) },
                onUpdateBrush = { controller.updateSelectedBrush(it) },
                onAddPreset = { controller.addBrushPreset() },
                onDeletePreset = { controller.deleteSelectedBrushPreset() },
                onResetPreset = { controller.resetSelectedBrushPreset() },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.ERASER -> EraserDialogCard(
                mode = uiState.eraserMode,
                width = uiState.eraserWidth,
                autoDeselect = uiState.eraserAutoDeselect,
                onModeChange = { controller.setEraserMode(it) },
                onWidthChange = { controller.setEraserWidth(it) },
                onAutoDeselectChange = { controller.setEraserAutoDeselect(it) },
                onClearAllClick = { controller.openDialog(AnnotationToolDialogType.CLEAR_ALL) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.LASER -> LaserDialogCard(
                color = uiState.laserColor,
                activeColor = uiState.inkColor,
                mode = uiState.laserMode,
                fadeSeconds = uiState.laserFadeSeconds,
                onColorChange = { controller.setLaserColor(it) },
                onModeChange = { controller.setLaserMode(it) },
                onFadeChange = { controller.setLaserFadeSeconds(it) },
                onTurnOffLaser = { controller.selectTool(AnnotationTool.PEN) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.SHAPES -> ShapesDialogCard(
                selectedKind = uiState.shapeKind,
                lineStyle = uiState.shapeLineStyle,
                strokeWidth = uiState.shapeWidth,
                filled = uiState.shapeFilled,
                onSelectKind = { controller.setShapeKind(it) },
                onLineStyleChange = { controller.setShapeLineStyle(it) },
                onWidthChange = { controller.setShapeWidth(it) },
                onFilledChange = { controller.setShapeFilled(it) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.LASSO -> LassoDialogCard(
                kind = uiState.lassoKind,
                autoSwitch = uiState.lassoAutoSwitch,
                hasClipboard = uiState.hasClipboard,
                onKindChange = { controller.setLassoKind(it) },
                onAutoSwitchChange = { controller.setLassoAutoSwitch(it) },
                onSelectAll = { controller.selectAll() },
                onPaste = { controller.pasteClipboard() },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.TEXT -> {
                val existing = uiState.editingTextId?.let { id ->
                    controller.currentSnapshot.texts.firstOrNull { it.id == id }
                }
                TextToolDialogCard(
                    existingText = existing,
                    onSave = { txt, font, size, bold, italic, underline, align ->
                        controller.addOrUpdateText(existing?.id, txt, font, size, bold, italic, underline, align)
                    },
                    onDelete = existing?.let { t -> { controller.deleteText(t.id) } },
                    onDismiss = onDismiss,
                    maxWidth = maxWidth,
                    maxHeight = maxHeight
                )
            }
            AnnotationToolDialogType.STICKY_EDIT -> {
                val block = uiState.editingBlockId?.let { id ->
                    controller.stickyNoteForEditing(id)
                }
                if (block != null) {
                    StickyEditDialogCard(
                        block = block,
                        onSave = { txt, fill, sz -> controller.updateStickyNote(block.id, txt, fill, sz) },
                        onDelete = { controller.deleteStickyNote(block.id) },
                        onDismiss = onDismiss,
                        maxWidth = maxWidth,
                        maxHeight = maxHeight
                    )
                }
            }
            AnnotationToolDialogType.INSERT -> InsertDialogCard(
                onPickImage = {
                    controller.closeDialog()
                    onPickImageRequested()
                },
                onInsertTimestamp = { pattern -> controller.insertTimestamp(pattern) },
                onAddSticky = { controller.addStickyNote() },
                onOpenStickers = { controller.openDialog(AnnotationToolDialogType.STICKERS) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.STICKERS -> StickersDialogCard(
                onPickSticker = { emoji -> controller.addSticker(emoji) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.FILL -> FillDialogCard(
                fillOpacity = uiState.fillOpacity,
                onOpacityChange = { controller.setFillOpacity(it) },
                onUseFill = { controller.selectTool(AnnotationTool.FILL) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.ZOOM -> ZoomDialogCard(
                zoom = uiState.zoom,
                isPanActive = uiState.activeTool == AnnotationTool.PAN,
                onZoomChange = { controller.setZoom(it) },
                onResetZoom = { controller.resetZoom() },
                onTogglePanMode = {
                    if (uiState.activeTool == AnnotationTool.PAN) controller.selectTool(AnnotationTool.PEN, closeDialog = false)
                    else controller.selectTool(AnnotationTool.PAN, closeDialog = false)
                },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.PRESSURE -> PressureCurvesDialogCard(
                threshold = uiState.pressureThreshold,
                pressureCurve = uiState.pressureCurve,
                pressureEnabled = uiState.pressureCurveEnabled,
                velocityCurve = uiState.velocityCurve,
                velocityEnabled = uiState.velocityCurveEnabled,
                tiltCurve = uiState.tiltCurve,
                tiltEnabled = uiState.tiltCurveEnabled,
                onThresholdChange = { controller.setPressureThreshold(it) },
                onCurveChange = { ch, curve -> controller.setCurve(ch, curve) },
                onCurveEnabledChange = { ch, en -> controller.setCurveEnabled(ch, en) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.GESTURES -> GesturesDialogCard(
                fingerDraws = uiState.fingerDraws,
                holdToSnapShape = uiState.holdToSnapShape,
                penButtons = uiState.penButtonSettings,
                onFingerDrawsChange = { controller.setFingerDraws(it) },
                onHoldToSnapChange = { controller.setHoldToSnapShape(it) },
                onUpdatePenButtons = { controller.updatePenButtonSettings(it) },
                onDismiss = onDismiss,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            )
            AnnotationToolDialogType.CLEAR_ALL -> ClearAllDialogCard(
                onConfirmClear = { controller.clearAllAnnotations() },
                onDismiss = onDismiss,
                maxWidth = maxWidth
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FloatingAnnotationToolbar(
    stylusState: ActiveStylusState,
    uiState: AnnotationUiState,
    isVertical: Boolean,
    chevronRotation: Float,
    maxWidth: Dp,
    maxHeight: Dp,
    onToolTap: (AnnotationTool, AnnotationToolDialogType?) -> Unit,
    onClearAllAnnotations: () -> Unit,
    onAddSticky: () -> Unit,
    onSaveCapture: () -> Unit,
    onSaveCaptureWithoutStatusBar: () -> Unit,
    onToggleMore: () -> Unit,
    onDeactivateMoreTool: (ActiveMoreToolShortcut) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFingerInputBlocked: () -> Unit,
    onToggleStylusPointerOverlay: () -> Unit,
    onEyeHideAnnotations: () -> Unit,
    onCollapseHide: () -> Unit,
    onLongPressFlip: () -> Unit,
    onGripDragStart: (rawX: Float, rawY: Float) -> Unit,
    onGripDragEnd: () -> Unit,
    onFrameDragStart: () -> Unit,
    onFrameDragEnd: () -> Unit,
    onColorButtonPositioned: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val dragHandleCd = stringResource(R.string.cd_toolbar_drag_handle)
    val needsHorizontalScroll = maxWidth < NATURAL_HORIZONTAL_TOOLBAR_WIDTH_DP.dp
    val needsVerticalScroll = maxHeight < NATURAL_VERTICAL_TOOLBAR_HEIGHT_DP.dp

    // Stepped pixel-art outer golden toolbar frame matching the reference image pixel-for-pixel
    Box(
        modifier = modifier
            .then(
                if (!isVertical) {
                    if (needsHorizontalScroll) Modifier.width(maxWidth)
                    else Modifier.widthIn(max = maxWidth)
                } else {
                    if (needsVerticalScroll) Modifier.height(maxHeight)
                    else Modifier.heightIn(max = maxHeight)
                }
            )
            .drawBehind {
                val step = 3.dp.toPx()
                val outerStroke = 2.6.dp.toPx()
                val lipPx = 2.4.dp.toPx()
                val innerInset = 4.6.dp.toPx()

                // Soft dark drop shadow
                val shadowPath = buildSteppedPixelPath(
                    left = 1.dp.toPx(),
                    top = 2.5.dp.toPx(),
                    right = size.width - 1.dp.toPx(),
                    bottom = size.height + 1.dp.toPx(),
                    stepPx = step,
                    steps = 3
                )
                drawPath(path = shadowPath, color = Color.Black.copy(alpha = 0.58f))

                // 3D warm bronze-gold bottom lip
                val lipPath = buildSteppedPixelPath(
                    left = 0f,
                    top = lipPx,
                    right = size.width,
                    bottom = size.height,
                    stepPx = step,
                    steps = 3
                )
                drawPath(path = lipPath, color = Color(0xFF8C5D1C))

                // Main toolbar espresso body
                val bodyPath = buildSteppedPixelPath(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height - lipPx,
                    stepPx = step,
                    steps = 3
                )
                drawPath(
                    path = bodyPath,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF2B1F0F), Color(0xFF1A1107), Color(0xFF120B04))
                    )
                )

                // Subtle inner warm trench bevel
                val innerPath = buildSteppedPixelPath(
                    left = innerInset,
                    top = innerInset,
                    right = size.width - innerInset,
                    bottom = size.height - lipPx - innerInset,
                    stepPx = step * 0.7f,
                    steps = 2
                )
                drawPath(
                    path = innerPath,
                    color = Color(0xFF473318),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Outer cream-gold stepped pixel frame border (#FEE2AD -> #E8C27A)
                val borderPath = buildSteppedPixelPath(
                    left = outerStroke / 2f,
                    top = outerStroke / 2f,
                    right = size.width - outerStroke / 2f,
                    bottom = size.height - lipPx - outerStroke / 2f,
                    stepPx = step,
                    steps = 3
                )
                drawPath(
                    path = borderPath,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFEE2AD), Color(0xFFEBC67C), Color(0xFFC59344))
                    ),
                    style = Stroke(width = outerStroke)
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onFrameDragStart() },
                    onDragEnd = { onFrameDragEnd() },
                    onDragCancel = { onFrameDragEnd() },
                    onDrag = { change, _ ->
                        change.consume()
                    }
                )
            }
            .padding(
                start = 9.dp,
                end = 9.dp,
                top = 8.dp,
                bottom = 10.dp
            )
            .testTag("floating_annotation_toolbar")
    ) {
        if (!isVertical) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Left 3x3 Pixel Drag Grip Handle (zero-lag raw drag handle)
                Box(
                    modifier = Modifier
                        .size(width = 26.dp, height = 46.dp)
                        .pointerInteropFilter { ev ->
                            when (ev.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    onGripDragStart(ev.rawX, ev.rawY)
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> true
                                MotionEvent.ACTION_UP,
                                MotionEvent.ACTION_CANCEL -> {
                                    onGripDragEnd()
                                    true
                                }
                                else -> false
                            }
                        }
                        .testTag("toolbar_drag_grip")
                        .semantics { contentDescription = dragHandleCd },
                    contentAlignment = Alignment.Center
                ) {
                    PixelDragGripIcon(modifier = Modifier.size(16.dp))
                }

                // Middle tools row: ZERO scrolling when full width fits; full-width scroll only on narrow screens
                Row(
                    modifier = if (needsHorizontalScroll) {
                        Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    } else {
                        Modifier
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ToolbarToolsItems(
                        stylusState = stylusState,
                        uiState = uiState,
                        isVertical = false,
                        onToolTap = onToolTap,
                        onClearAllAnnotations = onClearAllAnnotations,
                        onAddSticky = onAddSticky,
                        onSaveCapture = onSaveCapture,
                        onSaveCaptureWithoutStatusBar = onSaveCaptureWithoutStatusBar,
                        onToggleMore = onToggleMore,
                        onDeactivateMoreTool = onDeactivateMoreTool,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onToggleFingerInputBlocked = onToggleFingerInputBlocked,
                        onEyeHideAnnotations = onEyeHideAnnotations,
                        onToggleStylusPointerOverlay = onToggleStylusPointerOverlay,
                        onColorButtonPositioned = onColorButtonPositioned
                    )
                }

                // Right Hide (>>) button (always pinned: Tap = Hide Toolbar / Keep Stylus Annotating, Long Press = Flip)
                ToolbarHideButton(
                    chevronRotation = chevronRotation,
                    onTapCollapse = onCollapseHide,
                    onLongPressFlip = onLongPressFlip
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Top 3x3 Pixel Drag Grip Handle (zero-lag raw drag handle)
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 26.dp)
                        .pointerInteropFilter { ev ->
                            when (ev.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    onGripDragStart(ev.rawX, ev.rawY)
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> true
                                MotionEvent.ACTION_UP,
                                MotionEvent.ACTION_CANCEL -> {
                                    onGripDragEnd()
                                    true
                                }
                                else -> false
                            }
                        }
                        .testTag("toolbar_drag_grip")
                        .semantics { contentDescription = dragHandleCd },
                    contentAlignment = Alignment.Center
                ) {
                    PixelDragGripIcon(modifier = Modifier.size(16.dp))
                }

                // Middle tools column: ZERO scrolling when full height fits
                Column(
                    modifier = if (needsVerticalScroll) {
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    } else {
                        Modifier
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ToolbarToolsItems(
                        stylusState = stylusState,
                        uiState = uiState,
                        isVertical = true,
                        onToolTap = onToolTap,
                        onClearAllAnnotations = onClearAllAnnotations,
                        onAddSticky = onAddSticky,
                        onSaveCapture = onSaveCapture,
                        onSaveCaptureWithoutStatusBar = onSaveCaptureWithoutStatusBar,
                        onToggleMore = onToggleMore,
                        onDeactivateMoreTool = onDeactivateMoreTool,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onToggleFingerInputBlocked = onToggleFingerInputBlocked,
                        onEyeHideAnnotations = onEyeHideAnnotations,
                        onToggleStylusPointerOverlay = onToggleStylusPointerOverlay,
                        onColorButtonPositioned = onColorButtonPositioned
                    )
                }

                // Bottom Hide (>>) button (always pinned: Tap = Hide Toolbar / Keep Stylus Annotating, Long Press = Flip)
                ToolbarHideButton(
                    chevronRotation = chevronRotation,
                    onTapCollapse = onCollapseHide,
                    onLongPressFlip = onLongPressFlip
                )
            }
        }
    }
}

@Composable
private fun ToolbarToolsItems(
    stylusState: ActiveStylusState,
    uiState: AnnotationUiState,
    isVertical: Boolean,
    onToolTap: (AnnotationTool, AnnotationToolDialogType?) -> Unit,
    onClearAllAnnotations: () -> Unit,
    onAddSticky: () -> Unit,
    onSaveCapture: () -> Unit,
    onSaveCaptureWithoutStatusBar: () -> Unit,
    onToggleMore: () -> Unit,
    onDeactivateMoreTool: (ActiveMoreToolShortcut) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFingerInputBlocked: () -> Unit,
    onEyeHideAnnotations: () -> Unit,
    onToggleStylusPointerOverlay: () -> Unit,
    onColorButtonPositioned: (Rect) -> Unit
) {
    // 1..5: Primary drawing tools with REAL active-tool indication + dropdown dialog when tapped again
    ToolbarSelectableToolTile(
        label = "BRUSH",
        testTag = "toolbar_btn_brush",
        isActive = uiState.activeTool == AnnotationTool.PEN,
        isDialogOpen = uiState.openDialog == AnnotationToolDialogType.PEN_BRUSH,
        onClick = { onToolTap(AnnotationTool.PEN, AnnotationToolDialogType.PEN_BRUSH) },
        icon = { PixelPenIcon(modifier = Modifier.size(21.dp)) }
    )
    ToolbarSelectableToolTile(
        label = "ERASE",
        testTag = "toolbar_btn_erase",
        isActive = uiState.activeTool == AnnotationTool.ERASER,
        isDialogOpen = uiState.openDialog == AnnotationToolDialogType.ERASER,
        onClick = { onToolTap(AnnotationTool.ERASER, AnnotationToolDialogType.ERASER) },
        onDoubleClick = onClearAllAnnotations,
        icon = { PixelEraseIcon(modifier = Modifier.size(21.dp)) }
    )
    ToolbarSelectableToolTile(
        label = "LASER",
        testTag = "toolbar_btn_laser",
        isActive = uiState.activeTool == AnnotationTool.LASER,
        isDialogOpen = uiState.openDialog == AnnotationToolDialogType.LASER,
        onClick = { onToolTap(AnnotationTool.LASER, AnnotationToolDialogType.LASER) },
        icon = { PixelLaserIcon(modifier = Modifier.size(21.dp)) }
    )
    ToolbarSelectableToolTile(
        label = "SHAPES",
        testTag = "toolbar_btn_shapes",
        isActive = uiState.activeTool == AnnotationTool.SHAPE,
        isDialogOpen = uiState.openDialog == AnnotationToolDialogType.SHAPES,
        onClick = { onToolTap(AnnotationTool.SHAPE, AnnotationToolDialogType.SHAPES) },
        icon = { PixelShapesIcon(modifier = Modifier.size(21.dp)) }
    )
    ToolbarSelectableToolTile(
        label = "LASSO",
        testTag = "toolbar_btn_lasso",
        isActive = uiState.activeTool == AnnotationTool.LASSO,
        isDialogOpen = uiState.openDialog == AnnotationToolDialogType.LASSO,
        onClick = { onToolTap(AnnotationTool.LASSO, AnnotationToolDialogType.LASSO) },
        icon = { PixelLassoIcon(modifier = Modifier.size(21.dp)) }
    )

    // 6. STICKY (creates sticky note and opens retro note editor)
    ToolbarStandardTile(
        label = "STICKY",
        testTag = "toolbar_btn_sticky",
        isHighlighted = uiState.openDialog == AnnotationToolDialogType.STICKY_EDIT,
        onClick = onAddSticky,
        icon = { PixelStickyIcon(modifier = Modifier.size(21.dp)) }
    )

    // 7. COLOR (opens the shared ink color picker)
    ToolbarStandardTile(
        label = "COLOR",
        testTag = "toolbar_btn_color",
        isHighlighted = uiState.openDialog == AnnotationToolDialogType.COLOR_PICKER,
        onClick = { onToolTap(uiState.activeTool, AnnotationToolDialogType.COLOR_PICKER) },
        modifier = Modifier.onGloballyPositioned {
            onColorButtonPositioned(it.boundsInRoot())
        },
        icon = {
            Box(contentAlignment = Alignment.BottomEnd) {
                PixelColorIcon(modifier = Modifier.size(21.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(Color(uiState.inkColor), CircleShape)
                        .drawBehind {
                            drawCircle(
                                color = RetroGoldCream,
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                )
            }
        }
    )

    // 8. SAVE (clean screenshot with all annotations, without toolbar chrome)
    ToolbarStandardTile(
        label = "SAVE",
        testTag = "toolbar_btn_save",
        onClick = onSaveCapture,
        onDoubleClick = onSaveCaptureWithoutStatusBar,
        icon = { PixelSaveIcon(modifier = Modifier.size(21.dp)) }
    )

    val activeMoreTools = listOfNotNull(
        ActiveMoreToolShortcut.FILL.takeIf { uiState.activeTool == AnnotationTool.FILL },
        ActiveMoreToolShortcut.RULER.takeIf { uiState.isRulerVisible },
        ActiveMoreToolShortcut.ZOOM.takeIf {
            uiState.activeTool == AnnotationTool.PAN || kotlin.math.abs(uiState.zoom - 1f) > 0.03f
        },
        ActiveMoreToolShortcut.FOCUS.takeIf { uiState.isFocusMode },
        ActiveMoreToolShortcut.CALCULATOR.takeIf { uiState.isCalculatorActive },
        ActiveMoreToolShortcut.SPEED.takeIf { uiState.activeTool == AnnotationTool.SPEED },
        ActiveMoreToolShortcut.TAPER.takeIf { uiState.activeTool == AnnotationTool.TAPER },
        ActiveMoreToolShortcut.TAPE.takeIf { uiState.activeTool == AnnotationTool.TAPE }
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (activeMoreTools.isNotEmpty()) {
            if (isVertical) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    activeMoreTools.forEach { tool ->
                        ActiveMoreToolShortcutButton(
                            tool = tool,
                            onClick = { onDeactivateMoreTool(tool) }
                        )
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    activeMoreTools.forEach { tool ->
                        ActiveMoreToolShortcutButton(
                            tool = tool,
                            onClick = { onDeactivateMoreTool(tool) }
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(3.dp)
                    .background(RetroGoldCream)
            )
        }
        // 9. MORE (toggles connected More Tools dialog; glows when a More tool or dialog is active)
        ToolbarStandardTile(
            label = "MORE",
            testTag = "toolbar_btn_more",
            isHighlighted = uiState.isMoreToolsHighlight,
            onClick = onToggleMore,
            icon = { PixelMoreIcon(modifier = Modifier.size(21.dp)) }
        )
    }

    // Thin crisp cream-gold divider
    if (!isVertical) {
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .width(1.5.dp)
                .height(34.dp)
                .background(Color(0xFFEAD29A))
        )
    } else {
        Box(
            modifier = Modifier
                .padding(vertical = 3.dp)
                .width(34.dp)
                .height(1.5.dp)
                .background(Color(0xFFEAD29A))
        )
    }

    // 10..12: UNDO, REDO (real history state), EYE (hide annotations without clearing)
    ToolbarStandardTile(
        label = "UNDO",
        testTag = "toolbar_btn_undo",
        enabled = uiState.canUndo,
        onClick = onUndo,
        icon = { PixelUndoIcon(modifier = Modifier.size(21.dp)) }
    )
    ToolbarStandardTile(
        label = "REDO",
        testTag = "toolbar_btn_redo",
        enabled = uiState.canRedo,
        onClick = onRedo,
        icon = { PixelRedoIcon(modifier = Modifier.size(21.dp)) }
    )
    ToolbarStandardTile(
        label = "EYE",
        testTag = "toolbar_btn_eye",
        onClick = onEyeHideAnnotations,
        onDoubleClick = onToggleFingerInputBlocked,
        icon = {
            Box(contentAlignment = Alignment.Center) {
                PixelEyeIcon(modifier = Modifier.size(21.dp))
                if (uiState.fingerInputBlocked) {
                    FingerInputBlockedBadge(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-10).dp),
                        onClick = onToggleFingerInputBlocked
                    )
                }
            }
        }
    )

    // 13. Live Active Stylus status pill (tap toggles near-pointer stylus overlay; toolbar stays unchanged)
    ToolbarStylusReadyPill(
        stylusState = stylusState,
        isVertical = isVertical,
        onTogglePointerOverlay = onToggleStylusPointerOverlay
    )
}

@Composable
private fun ActiveMoreToolShortcutButton(
    tool: ActiveMoreToolShortcut,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val label = when (tool) {
        ActiveMoreToolShortcut.FILL -> "Fill"
        ActiveMoreToolShortcut.RULER -> "Ruler"
        ActiveMoreToolShortcut.ZOOM -> "Zoom / Pan"
        ActiveMoreToolShortcut.FOCUS -> "Focus"
        ActiveMoreToolShortcut.SPEED -> "Speed"
        ActiveMoreToolShortcut.TAPER -> "Taper"
        ActiveMoreToolShortcut.TAPE -> "Tape"
        ActiveMoreToolShortcut.CALCULATOR -> "Calculator"
    }

    PixelSurfaceBox(
        modifier = Modifier
            .size(24.dp)
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("toolbar_active_more_${tool.name.lowercase()}_off")
            .semantics { contentDescription = "Turn off $label" },
        fillTop = Color(0xFF68450F),
        fillBottom = Color(0xFF342207),
        borderTopColor = RetroGoldCream,
        borderBottomColor = Color(0xFF8C5D1C),
        borderWidth = 1.dp,
        stepSize = 1.dp,
        cornerSteps = 1,
        bottomLipColor = Color(0xFF8C5D1C)
    ) {
        when (tool) {
            ActiveMoreToolShortcut.FILL -> PixelMtFillIcon(Modifier.size(16.dp))
            ActiveMoreToolShortcut.RULER -> PixelMtRulerIcon(Modifier.size(16.dp))
            ActiveMoreToolShortcut.ZOOM -> PixelMtZoomIcon(Modifier.size(16.dp))
            ActiveMoreToolShortcut.FOCUS -> PixelMtFocusIcon(Modifier.size(16.dp))
            ActiveMoreToolShortcut.SPEED -> PixelMtSpeedIcon(Modifier.size(16.dp))
            ActiveMoreToolShortcut.TAPER -> PixelMtTaperIcon(Modifier.size(16.dp))
            ActiveMoreToolShortcut.TAPE -> PixelMtTapeIcon(Modifier.size(16.dp))
            ActiveMoreToolShortcut.CALCULATOR -> PixelMtCalculatorIcon(Modifier.size(16.dp))
        }
    }
}

@Composable
private fun FingerInputBlockedBadge(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Canvas(
        modifier = modifier
            .size(20.dp)
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .testTag("finger_input_blocked_badge")
            .semantics { contentDescription = "Restore finger input passthrough" }
    ) {
        val cream = Color(0xFFFFF0B8)
        val red = Color(0xFFFF5B55)
        val iconSize = size.minDimension * 0.6f
        val offset = (size.minDimension - iconSize) / 2f
        val stroke = iconSize * 0.11f
        drawRoundRect(
            color = cream,
            topLeft = Offset(offset + iconSize * 0.36f, offset + iconSize * 0.06f),
            size = Size(iconSize * 0.24f, iconSize * 0.54f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(stroke, stroke)
        )
        drawRoundRect(
            color = cream,
            topLeft = Offset(offset + iconSize * 0.20f, offset + iconSize * 0.42f),
            size = Size(iconSize * 0.62f, iconSize * 0.46f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(stroke, stroke)
        )
        drawLine(
            color = red,
            start = Offset(offset + iconSize * 0.08f, offset + iconSize * 0.90f),
            end = Offset(offset + iconSize * 0.92f, offset + iconSize * 0.08f),
            strokeWidth = stroke * 1.5f
        )
    }
}

/**
 * Real active-state toolbar tile for primary drawing tools (PEN, ERASE, LASER, SHAPES, LASSO).
 * Only the currently selected tool shows the glowing golden-amber active fill, recessed bottom
 * label bar, and dropdown caret indicating tapping again opens its settings dialog.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ToolbarSelectableToolTile(
    label: String,
    testTag: String,
    isActive: Boolean,
    isDialogOpen: Boolean,
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    icon: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var tapAnimKey by remember { mutableIntStateOf(0) }
    var tapFlash by remember { mutableStateOf(false) }
    val tapBounce = remember { Animatable(1f) }

    LaunchedEffect(tapAnimKey) {
        if (tapAnimKey > 0) {
            tapFlash = true
            tapBounce.snapTo(0.82f)
            kotlinx.coroutines.delay(75L)
            tapBounce.animateTo(
                1.05f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessHigh)
            )
            tapFlash = false
            tapBounce.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val activePress = isPressed || tapFlash
    val holdScale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "selectable_tool_scale"
    )
    val pressOffsetY by animateFloatAsState(
        targetValue = if (activePress) 2f else 0f,
        animationSpec = tween(70),
        label = "selectable_tool_push"
    )
    val fillTop by animateColorAsState(
        targetValue = when {
            activePress && isActive -> Color(0xFFE6A42C)
            isActive -> Color(0xFFB57214)
            activePress -> Color(0xFF6B4610)
            else -> Color(0xFF261C0D)
        },
        animationSpec = tween(100),
        label = "selectable_tool_fill_top"
    )
    val fillBottom by animateColorAsState(
        targetValue = when {
            activePress && isActive -> Color(0xFFB56E10)
            isActive -> Color(0xFF8C5308)
            activePress -> Color(0xFF332007)
            else -> Color(0xFF171006)
        },
        animationSpec = tween(100),
        label = "selectable_tool_fill_bottom"
    )
    val borderTop by animateColorAsState(
        targetValue = when {
            activePress || isDialogOpen -> Color(0xFFFFF0B8)
            isActive -> Color(0xFFFFD062)
            else -> Color(0xFF534022)
        },
        animationSpec = tween(100),
        label = "selectable_tool_border_top"
    )

    PixelSurfaceBox(
        modifier = Modifier
            .size(width = if (isActive) 50.dp else 45.dp, height = 46.dp)
            .graphicsLayer {
                val s = holdScale * tapBounce.value
                scaleX = s
                scaleY = s
                translationY = pressOffsetY * density
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    tapAnimKey += 1
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onDoubleClick = onDoubleClick
            )
            .testTag(testTag)
            .semantics { contentDescription = label },
        fillTop = fillTop,
        fillBottom = fillBottom,
        borderTopColor = borderTop,
        borderBottomColor = if (isActive || activePress) Color(0xFFCA7D10) else Color(0xFF332510),
        borderWidth = if (isActive || activePress) 1.8.dp else 1.4.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = if (isActive) Color(0xFF8F5408) else if (activePress) RetroGoldLip else Color(0xFF100A03)
    ) {
        if (isActive) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 3.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(top = 1.dp)
                ) {
                    icon()
                    Spacer(modifier = Modifier.width(2.dp))
                    PixelDropdownCaretIcon(modifier = Modifier.size(7.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF4B2E02))
                        .padding(vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            lineHeight = 9.5.sp,
                            letterSpacing = 0.2.sp,
                            color = RetroTextCream
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    icon()
                }
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.8.sp,
                        lineHeight = 9.5.sp,
                        letterSpacing = 0.1.sp,
                        color = RetroTextCream
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ToolbarStandardTile(
    label: String,
    testTag: String,
    isHighlighted: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var tapAnimKey by remember { mutableIntStateOf(0) }
    var tapFlash by remember { mutableStateOf(false) }
    val tapBounce = remember { Animatable(1f) }

    LaunchedEffect(tapAnimKey) {
        if (tapAnimKey > 0) {
            tapFlash = true
            tapBounce.snapTo(0.81f)
            kotlinx.coroutines.delay(80L)
            tapBounce.animateTo(
                1.05f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessHigh)
            )
            tapFlash = false
            tapBounce.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val activePress = isPressed || tapFlash
    val active = activePress || isHighlighted
    val holdScale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "tool_tile_scale"
    )
    val pressOffsetY by animateFloatAsState(
        targetValue = if (activePress) 2f else 0f,
        animationSpec = tween(70),
        label = "tool_tile_push"
    )
    val fillTop by animateColorAsState(
        targetValue = when {
            activePress -> Color(0xFF6B4610)
            isHighlighted -> Color(0xFF4A310B)
            else -> Color(0xFF261C0D)
        },
        animationSpec = tween(90),
        label = "tool_tile_fill"
    )
    val borderTop by animateColorAsState(
        targetValue = when {
            activePress -> RetroGoldCream
            isHighlighted -> RetroAmberBright
            else -> Color(0xFF534022)
        },
        animationSpec = tween(90),
        label = "tool_tile_border"
    )

    PixelSurfaceBox(
        modifier = Modifier
            .size(width = 45.dp, height = 46.dp)
            .then(modifier)
            .graphicsLayer {
                val s = holdScale * tapBounce.value
                scaleX = s
                scaleY = s
                translationY = pressOffsetY * density
                alpha = if (enabled) 1f else 0.42f
            }
            .then(
                if (onDoubleClick != null) {
                    Modifier.combinedClickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            tapAnimKey += 1
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick?.invoke()
                        },
                        onDoubleClick = onDoubleClick
                    )
                } else {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button
                    ) {
                        tapAnimKey += 1
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick?.invoke()
                    }
                }
            )
            .testTag(testTag)
            .semantics { contentDescription = label },
        fillTop = fillTop,
        fillBottom = if (active) Color(0xFF332007) else Color(0xFF171006),
        borderTopColor = borderTop,
        borderBottomColor = if (active) RetroAmberBright else Color(0xFF332510),
        borderWidth = if (active) 1.7.dp else 1.4.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = if (active) RetroGoldLip else Color(0xFF100A03)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 2.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.8.sp,
                    lineHeight = 9.5.sp,
                    letterSpacing = 0.1.sp,
                    color = RetroTextCream
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun ToolbarStylusReadyPill(
    stylusState: ActiveStylusState,
    isVertical: Boolean,
    onTogglePointerOverlay: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var tapAnimKey by remember { mutableIntStateOf(0) }
    var tapFlash by remember { mutableStateOf(false) }
    val tapBounce = remember { Animatable(1f) }

    LaunchedEffect(tapAnimKey) {
        if (tapAnimKey > 0) {
            tapFlash = true
            tapBounce.snapTo(0.84f)
            kotlinx.coroutines.delay(80L)
            tapBounce.animateTo(
                1.04f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessHigh)
            )
            tapFlash = false
            tapBounce.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val activePress = isPressed || tapFlash
    val holdScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "stylus_pill_scale"
    )
    val pressOffsetY by animateFloatAsState(
        targetValue = if (activePress) 2f else 0f,
        animationSpec = tween(70),
        label = "stylus_pill_push"
    )

    val ledColor by animateColorAsState(
        targetValue = when (stylusState.phase) {
            StylusPhase.HOVERING -> Color(0xFF4BE8FF)
            StylusPhase.TOUCHING -> Color(0xFFFFC133)
            StylusPhase.ERASER -> Color(0xFFFF6A7D)
            StylusPhase.BUTTON_PRESSED -> Color(0xFFFFF066)
            StylusPhase.READY -> Color(0xFF7BE84A)
            StylusPhase.UNAVAILABLE -> Color(0xFF9C8B5C)
        },
        animationSpec = tween(110),
        label = "stylus_led_color"
    )

    val pillBorderTop by animateColorAsState(
        targetValue = when {
            activePress -> Color(0xFFC5E665)
            stylusState.phase == StylusPhase.HOVERING -> Color(0xFF6FE4FF)
            stylusState.phase == StylusPhase.TOUCHING -> RetroAmberBright
            stylusState.phase == StylusPhase.ERASER -> Color(0xFFFF7A8C)
            stylusState.phase == StylusPhase.BUTTON_PRESSED -> RetroGoldCream
            stylusState.phase == StylusPhase.UNAVAILABLE -> Color(0xFF6C7644)
            else -> Color(0xFF93AD46)
        },
        animationSpec = tween(110),
        label = "stylus_pill_border"
    )

    val statusText = stylusState.statusShortLabel

    PixelSurfaceBox(
        modifier = Modifier
            .then(
                if (!isVertical) Modifier.height(40.dp).widthIn(min = 90.dp)
                else Modifier.width(50.dp)
            )
            .graphicsLayer {
                val s = holdScale * tapBounce.value
                scaleX = s
                scaleY = s
                translationY = pressOffsetY * density
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button
            ) {
                tapAnimKey += 1
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onTogglePointerOverlay()
            }
            .testTag("toolbar_btn_stylus_ready")
            .semantics { contentDescription = "Stylus $statusText" },
        fillTop = if (activePress) Color(0xFF5D742A) else Color(0xFF3E4E1B),
        fillBottom = if (activePress) Color(0xFF42541B) else Color(0xFF2D3812),
        borderTopColor = pillBorderTop,
        borderBottomColor = Color(0xFF667C2C),
        borderWidth = 1.6.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = Color(0xFF2A360F)
    ) {
        if (!isVertical) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                PixelStylusIcon(modifier = Modifier.size(18.dp))
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "STYLUS",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                            lineHeight = 10.sp,
                            letterSpacing = 0.4.sp,
                            color = RetroTextCream
                        ),
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.2.sp,
                                lineHeight = 10.sp,
                                letterSpacing = 0.3.sp,
                                color = if (stylusState.phase == StylusPhase.UNAVAILABLE) {
                                    Color(0xFFC4B68C)
                                } else {
                                    RetroTextCream
                                }
                            ),
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(ledColor)
                        )
                    }
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 3.dp, vertical = 5.dp)
            ) {
                PixelStylusIcon(modifier = Modifier.size(16.dp))
                Text(
                    text = "STYLUS",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.sp,
                        lineHeight = 8.5.sp,
                        color = RetroTextCream
                    ),
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = statusText,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 6.8.sp,
                            lineHeight = 8.5.sp,
                            color = RetroTextCream
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                    Box(
                        modifier = Modifier
                            .size(3.8.dp)
                            .clip(CircleShape)
                            .background(ledColor)
                    )
                }
            }
        }
    }
}

/**
 * Renders a crisp pixel-styled hover/contact reticle and compact live telemetry chip
 * on the transparent canvas whenever an active stylus is hovering or touching the screen.
 */
@Composable
private fun StylusLiveReticleOverlay(
    stylusState: ActiveStylusState,
    screenW: Float,
    screenH: Float
) {
    val density = LocalDensity.current
    val reticleColor = when (stylusState.phase) {
        StylusPhase.HOVERING -> Color(0xFF4BE8FF)
        StylusPhase.TOUCHING -> RetroAmberBright
        StylusPhase.ERASER -> Color(0xFFFF6A7D)
        StylusPhase.BUTTON_PRESSED -> Color(0xFFFFF066)
        else -> RetroGoldCream
    }

    val telemetryLine = buildString {
        when (stylusState.phase) {
            StylusPhase.HOVERING -> append("HOVER")
            StylusPhase.TOUCHING -> append("ACTIVE")
            StylusPhase.ERASER -> append("ERASER")
            StylusPhase.BUTTON_PRESSED -> append(if (stylusState.secondaryButtonDown) "BTN 2" else "BTN 1")
            else -> append("STYLUS")
        }
        if (stylusState.phase == StylusPhase.TOUCHING || (stylusState.phase == StylusPhase.ERASER && stylusState.pressure > 0f)) {
            val pct = (stylusState.pressure * 100f).roundToInt().coerceIn(0, 100)
            append(" • P $pct%")
        }
        if (stylusState.tiltDegrees > 0) {
            append(" • ${stylusState.tiltDegrees}°")
        }
        if (stylusState.phase == StylusPhase.HOVERING && stylusState.hoverDistance > 0f) {
            val distRounded = (stylusState.hoverDistance * 10f).roundToInt() / 10f
            append(" • D $distRounded")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Non-interactive hover / pressure ring right at exact stylus tip coordinate
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = stylusState.pointerX
            val cy = stylusState.pointerY
            val baseR = when (stylusState.phase) {
                StylusPhase.TOUCHING -> (9f + stylusState.pressure * 11f).dp.toPx()
                StylusPhase.ERASER -> 14.dp.toPx()
                StylusPhase.BUTTON_PRESSED -> 13.dp.toPx()
                else -> (11f + (stylusState.hoverDistance.coerceIn(0f, 15f) * 0.35f)).dp.toPx()
            }

            // Outer dark halo for contrast over any app background
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = baseR + 1.4.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 3.dp.toPx())
            )
            // Crisp colored reticle ring
            drawCircle(
                color = reticleColor.copy(alpha = 0.92f),
                radius = baseR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Secondary ring when barrel button is pressed
            if (stylusState.phase == StylusPhase.BUTTON_PRESSED) {
                drawCircle(
                    color = RetroGoldCream.copy(alpha = 0.75f),
                    radius = baseR + 5.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
            // Tilt direction indicator tick if stylus reports real tilt
            if (stylusState.tiltDegrees > 3) {
                val rad = stylusState.orientationDegrees * Math.PI / 180.0
                val tickStart = Offset(
                    cx + (baseR * sin(rad)).toFloat(),
                    cy - (baseR * cos(rad)).toFloat()
                )
                val tickEnd = Offset(
                    cx + ((baseR + 5.dp.toPx()) * sin(rad)).toFloat(),
                    cy - ((baseR + 5.dp.toPx()) * cos(rad)).toFloat()
                )
                drawLine(
                    color = reticleColor,
                    start = tickStart,
                    end = tickEnd,
                    strokeWidth = 2.dp.toPx()
                )
            }
            // Pinpoint center dot
            drawCircle(
                color = Color.Black.copy(alpha = 0.7f),
                radius = 3.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = reticleColor,
                radius = 2.dp.toPx(),
                center = Offset(cx, cy)
            )
        }

        // Compact floating retro telemetry micro-chip offset cleanly from stylus tip
        val chipOffsetX = with(density) {
            val preferred = stylusState.pointerX + 20.dp.toPx()
            val maxChipX = (screenW - 148.dp.toPx()).coerceAtLeast(8.dp.toPx())
            if (preferred > maxChipX) {
                (stylusState.pointerX - 146.dp.toPx()).coerceAtLeast(8.dp.toPx())
            } else {
                preferred.coerceAtLeast(8.dp.toPx())
            }
        }
        val chipOffsetY = with(density) {
            val preferred = stylusState.pointerY - 34.dp.toPx()
            if (preferred < 10.dp.toPx()) {
                (stylusState.pointerY + 22.dp.toPx()).coerceAtMost((screenH - 36.dp.toPx()).coerceAtLeast(10.dp.toPx()))
            } else {
                preferred
            }
        }

        PixelSurfaceBox(
            modifier = Modifier
                .offset { IntOffset(chipOffsetX.roundToInt(), chipOffsetY.roundToInt()) },
            fillTop = Color(0xE81C1408),
            fillBottom = Color(0xE8100B04),
            borderTopColor = reticleColor,
            borderBottomColor = reticleColor.copy(alpha = 0.65f),
            borderWidth = 1.2.dp,
            stepSize = 1.5.dp,
            cornerSteps = 1
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(reticleColor)
                )
                Text(
                    text = telemetryLine,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.5.sp,
                        letterSpacing = 0.3.sp,
                        color = RetroTextCream
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Hide (>>) button on the end of the floating toolbar:
 * - Single tap: collapses toolbar + transparent canvas back to the floating Inkora icon.
 * - Long press: flips toolbar vertically/horizontally with smooth animation.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ToolbarHideButton(
    chevronRotation: Float,
    onTapCollapse: () -> Unit,
    onLongPressFlip: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val touchSlop = remember(context) { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val hideCd = stringResource(R.string.cd_toolbar_hide)

    var isPressed by remember { mutableStateOf(false) }
    var longPressFired by remember { mutableStateOf(false) }
    var downX by remember { mutableStateOf(0f) }
    var downY by remember { mutableStateOf(0f) }

    val longPressRunnable = remember {
        Runnable {
            if (isPressed) {
                longPressFired = true
                isPressed = false
                onLongPressFlip()
            }
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "hide_btn_scale"
    )
    val pressOffsetY by animateFloatAsState(
        targetValue = if (isPressed) 2f else 0f,
        animationSpec = tween(70),
        label = "hide_btn_push"
    )

    PixelSurfaceBox(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = pressOffsetY * density
            }
            .pointerInteropFilter { event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        downY = event.rawY
                        isPressed = true
                        longPressFired = false
                        handler.removeCallbacks(longPressRunnable)
                        handler.postDelayed(longPressRunnable, 420L)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (hypot(event.rawX - downX, event.rawY - downY) > touchSlop) {
                            handler.removeCallbacks(longPressRunnable)
                            isPressed = false
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        handler.removeCallbacks(longPressRunnable)
                        val wasPressed = isPressed
                        isPressed = false
                        if (wasPressed && !longPressFired) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTapCollapse()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(longPressRunnable)
                        isPressed = false
                        true
                    }
                    else -> false
                }
            }
            .testTag("toolbar_btn_hide")
            .semantics { contentDescription = hideCd },
        fillTop = if (isPressed) Color(0xFF5A360A) else Color(0xFF281402),
        fillBottom = if (isPressed) Color(0xFF361D05) else Color(0xFF170B01),
        borderTopColor = if (isPressed) RetroGoldCream else Color(0xFFF3B534),
        borderBottomColor = Color(0xFFB67C17),
        borderWidth = 1.8.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = Color(0xFF8C560A)
    ) {
        PixelHideChevronsIcon(
            rotationDegrees = chevronRotation,
            modifier = Modifier.size(19.dp)
        )
    }
}
