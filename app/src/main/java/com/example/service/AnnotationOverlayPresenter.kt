package com.example.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.annotation.AnnotationEngineController
import com.example.annotation.AnnotationInkCanvasView
import com.example.annotation.AnnotationToolDialogType
import com.example.annotation.ScreenColorSamplingCallbacks
import com.example.data.EdgeSide
import com.example.stylus.ActiveStylusController
import com.example.ui.AnnotationCanvasLayer
import com.example.ui.AnnotationToolDialogWindowContent
import com.example.ui.ActiveMoreToolShortcut
import com.example.ui.ClockWidgetConfig
import com.example.ui.ClockWidgetMode
import com.example.ui.ClockWidgetSession
import com.example.ui.FloatingClockWidget
import com.example.ui.FloatingAnnotationToolbarWindowContent
import com.example.ui.FloatingEyeHiddenIcon
import com.example.ui.NATURAL_HORIZONTAL_TOOLBAR_WIDTH_DP
import com.example.ui.NATURAL_VERTICAL_TOOLBAR_HEIGHT_DP
import com.example.ui.NATURAL_VERTICAL_TOOLBAR_WIDTH_DP
import com.example.ui.PixelSurfaceBox
import com.example.ui.SavedToolbarState
import com.example.ui.SelectionActionPillBar
import com.example.ui.ToolbarDockEdge
import com.example.ui.computeConnectedDialogPosition
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.SnapEdgeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private class ColorSamplingView(
    context: Context,
    private val source: Bitmap,
    private val initialColor: Int,
    private val callbacks: ScreenColorSamplingCallbacks
) : View(context) {
    private val density = resources.displayMetrics.density
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x30000000 }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 14f * density
        textAlign = Paint.Align.LEFT
        setShadowLayer(3f * density, 0f, 1f * density, android.graphics.Color.BLACK)
    }
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val panelBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF0C878.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val lensBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF120C05.toInt() }
    private val lensBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFD477.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    private val lensImagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val lensGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55000000
        strokeWidth = 1f * density
    }
    private val lensCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val buttonTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 12f * density
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
    }
    private var sampleX = 0f
    private var sampleY = 0f
    private var hasSamplePosition = false
    private var currentColor = initialColor or (0xFF shl 24)
    private var colorButtonBoundsOnScreen: RectF? = null
    private var panelBounds = RectF()
    private var setBounds = RectF()
    private var cancelBounds = RectF()
    private var pressedPanelAction = PanelAction.NONE

    private enum class PanelAction { NONE, SET, CANCEL }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()
    }

    fun setColorButtonBounds(bounds: RectF?) {
        colorButtonBoundsOnScreen = bounds
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) previewAt(w / 2f, h / 2f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(overlayPaint.color)
        if (width <= 0 || height <= 0) return
        if (!hasSamplePosition) {
            sampleX = width / 2f
            sampleY = height / 2f
        }
        drawMagnifier(canvas)
        fillPaint.color = currentColor
        canvas.drawCircle(sampleX, sampleY, 12f * density, fillPaint)
        canvas.drawCircle(sampleX, sampleY, 15f * density, markerPaint)
        canvas.drawLine(sampleX - 24f * density, sampleY, sampleX - 17f * density, sampleY, markerPaint)
        canvas.drawLine(sampleX + 17f * density, sampleY, sampleX + 24f * density, sampleY, markerPaint)
        canvas.drawLine(sampleX, sampleY - 24f * density, sampleX, sampleY - 17f * density, markerPaint)
        canvas.drawLine(sampleX, sampleY + 17f * density, sampleX, sampleY + 24f * density, markerPaint)
        canvas.drawText("Move stylus to preview  ·  Set to apply", 12f * density, 26f * density, textPaint)
        drawPreviewPanel(canvas)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedPanelAction = panelActionAt(event.x, event.y)
                if (pressedPanelAction == PanelAction.NONE) previewAt(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressedPanelAction == PanelAction.NONE) previewAt(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val releasedAction = panelActionAt(event.x, event.y)
                if (pressedPanelAction != PanelAction.NONE && releasedAction == pressedPanelAction) {
                    when (releasedAction) {
                        PanelAction.SET -> callbacks.onSet()
                        PanelAction.CANCEL -> callbacks.onCancel()
                        PanelAction.NONE -> Unit
                    }
                } else if (pressedPanelAction == PanelAction.NONE) {
                    previewAt(event.x, event.y)
                }
                pressedPanelAction = PanelAction.NONE
                return true
            }
            MotionEvent.ACTION_CANCEL -> pressedPanelAction = PanelAction.NONE
        }
        return true
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        // Hover must not move or change the color sampling position. Sampling changes
        // only after a real touch or stylus contact.
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            callbacks.onCancel()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun previewAt(x: Float, y: Float) {
        sampleX = x.coerceIn(0f, width.toFloat())
        sampleY = y.coerceIn(0f, height.toFloat())
        hasSamplePosition = true
        currentColor = sampleAt(sampleX, sampleY)
        callbacks.onPreview(currentColor)
        invalidate()
    }

    private fun drawPreviewPanel(canvas: Canvas) {
        val panelWidth = 252f * density
        val panelHeight = 112f * density
        val gap = 10f * density
        val anchor = colorButtonBoundsOnScreen ?: RectF(12f * density, 48f * density, 58f * density, 94f * density)
        val left = if (anchor.right + panelWidth + gap <= width) {
            anchor.right + gap
        } else {
            anchor.left - panelWidth - gap
        }.coerceIn(4f * density, (width - panelWidth - 4f * density).coerceAtLeast(4f * density))
        val top = (anchor.centerY() - panelHeight / 2f)
            .coerceIn(4f * density, (height - panelHeight - 4f * density).coerceAtLeast(4f * density))
        panelBounds.set(left, top, left + panelWidth, top + panelHeight)
        setBounds.set(
            left + 82f * density,
            top + 80f * density,
            left + 156f * density,
            top + 104f * density
        )
        cancelBounds.set(
            left + 164f * density,
            top + 80f * density,
            left + 240f * density,
            top + 104f * density
        )

        panelPaint.color = 0xF51B1309.toInt()
        canvas.drawRoundRect(panelBounds, 10f * density, 10f * density, panelPaint)
        canvas.drawRoundRect(panelBounds, 10f * density, 10f * density, panelBorderPaint)
        fillPaint.color = currentColor
        val swatch = RectF(
            left + 12f * density,
            top + 12f * density,
            left + 68f * density,
            top + 68f * density
        )
        canvas.drawRoundRect(swatch, 7f * density, 7f * density, fillPaint)
        canvas.drawRoundRect(swatch, 7f * density, 7f * density, panelBorderPaint)
        fillPaint.color = initialColor or (0xFF shl 24)
        canvas.drawCircle(
            left + 62f * density,
            top + 66f * density,
            9f * density,
            fillPaint
        )
        canvas.drawCircle(left + 62f * density, top + 66f * density, 9f * density, panelBorderPaint)
        textPaint.textSize = 9f * density
        textPaint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        canvas.drawText("LIVE PREVIEW", left + 82f * density, top + 20f * density, textPaint)
        textPaint.textSize = 18f * density
        canvas.drawText(
            "#%06X".format(currentColor and 0x00FFFFFF),
            left + 82f * density,
            top + 45f * density,
            textPaint
        )
        textPaint.textSize = 10f * density
        textPaint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        val red = android.graphics.Color.red(currentColor)
        val green = android.graphics.Color.green(currentColor)
        val blue = android.graphics.Color.blue(currentColor)
        canvas.drawText("R $red   G $green   B $blue", left + 82f * density, top + 63f * density, textPaint)
        drawPanelButton(canvas, setBounds, "SET")
        drawPanelButton(canvas, cancelBounds, "CANCEL")
    }

    private fun drawPanelButton(canvas: Canvas, bounds: RectF, label: String) {
        panelPaint.color = if (label == "SET") 0xFFE0A633.toInt() else 0xFF382817.toInt()
        canvas.drawRoundRect(bounds, 5f * density, 5f * density, panelPaint)
        canvas.drawRoundRect(bounds, 5f * density, 5f * density, panelBorderPaint)
        buttonTextPaint.color = if (label == "SET") 0xFF211505.toInt() else android.graphics.Color.WHITE
        canvas.drawText(label, bounds.centerX(), bounds.centerY() + 4f * density, buttonTextPaint)
        buttonTextPaint.color = android.graphics.Color.WHITE
    }

    private fun panelActionAt(x: Float, y: Float): PanelAction = when {
        setBounds.contains(x, y) -> PanelAction.SET
        cancelBounds.contains(x, y) -> PanelAction.CANCEL
        else -> PanelAction.NONE
    }

    private fun sampleAt(x: Float, y: Float): Int {
        if (source.width <= 0 || source.height <= 0 || width <= 0 || height <= 0) {
            return android.graphics.Color.BLACK
        }
        val px = (x / width * source.width).toInt().coerceIn(0, source.width - 1)
        val py = (y / height * source.height).toInt().coerceIn(0, source.height - 1)
        return source.getPixel(px, py) or (0xFF shl 24)
    }

    private fun drawMagnifier(canvas: Canvas) {
        if (source.width <= 0 || source.height <= 0 || width <= 0 || height <= 0) return
        val diameter = 126f * density
        val radius = diameter / 2f
        val gap = 20f * density
        val centerX = (sampleX + radius + gap).let {
            if (it + radius > width - 8f * density) sampleX - radius - gap else it
        }.coerceIn(radius + 8f * density, (width - radius - 8f * density).coerceAtLeast(radius + 8f * density))
        val centerY = if (sampleY - radius - gap >= 8f * density) {
            sampleY - radius - gap
        } else {
            sampleY + radius + gap
        }.coerceIn(radius + 8f * density, (height - radius - 8f * density).coerceAtLeast(radius + 8f * density))
        val bounds = RectF(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
        val zoom = 4f
        val imageLeft = centerX - sampleX * zoom
        val imageTop = centerY - sampleY * zoom
        val imageBounds = RectF(
            imageLeft,
            imageTop,
            imageLeft + width * zoom,
            imageTop + height * zoom
        )
        val clip = Path().apply { addCircle(centerX, centerY, radius - 3f * density, Path.Direction.CW) }
        canvas.drawCircle(centerX, centerY, radius, lensBackgroundPaint)
        val save = canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(source, null, imageBounds, lensImagePaint)
        val gridSize = diameter / 8f
        for (index in -3..3) {
            val offset = index * gridSize
            canvas.drawLine(centerX + offset, bounds.top, centerX + offset, bounds.bottom, lensGridPaint)
            canvas.drawLine(bounds.left, centerY + offset, bounds.right, centerY + offset, lensGridPaint)
        }
        canvas.restoreToCount(save)
        canvas.drawCircle(centerX, centerY, radius - 1.5f * density, lensBorderPaint)
        canvas.drawCircle(centerX, centerY, 5f * density, lensCenterPaint)
        canvas.drawLine(centerX - 10f * density, centerY, centerX + 10f * density, centerY, lensCenterPaint)
        canvas.drawLine(centerX, centerY - 10f * density, centerX, centerY + 10f * density, lensCenterPaint)
    }
}

enum class AnnotationSessionMode {
    INACTIVE,
    TOOLBAR_VISIBLE,
    TOOLBAR_HIDDEN_CANVAS_ACTIVE,
    ANNOTATIONS_HIDDEN_PAUSED
}

/**
 * Container for the floating toolbar window:
 * 1. Tracks exact screen rawX/rawY on every touch frame so dragging updates via VSYNC-coalesced
 *    Choreographer callbacks at full refresh rate with zero jitter.
 * 2. Captures direct stylus hover/touch events on devices where Accessibility global interception
 *    isn't active (e.g. Android 13 or MediaProjection fallback).
 */
private class ToolbarWindowContainer(
    context: Context,
    private val onRawTouchSample: (MotionEvent, Float, Float) -> Boolean,
    private val onDirectStylusEvent: (MotionEvent) -> Unit
) : FrameLayout(context) {

    var isDispatchingForwardedStylus: Boolean = false
    var forwardedScreenRawX: Float = 0f
    var forwardedScreenRawY: Float = 0f

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!isDispatchingForwardedStylus) {
            onDirectStylusEvent(event)
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val screenRawX = if (isDispatchingForwardedStylus) forwardedScreenRawX else ev.rawX
        val screenRawY = if (isDispatchingForwardedStylus) forwardedScreenRawY else ev.rawY
        val consumedByGripDrag = onRawTouchSample(ev, screenRawX, screenRawY)
        if (!isDispatchingForwardedStylus) {
            onDirectStylusEvent(ev)
        }
        if (consumedByGripDrag) {
            return true
        }
        return super.dispatchTouchEvent(ev)
    }
}

/**
 * Container for all connected tool popup dialogs (Pen/Brush, Eraser, Laser, Shapes, Lasso,
 * More Tools, Text, Sticky Edit, Insert, Stickers, Fill, Zoom, Pressure Curves, Gestures, Clear All).
 * Uses FLAG_WATCH_OUTSIDE_TOUCH when non-focusable so tapping outside dismisses cleanly without
 * blocking finger taps on the underlying screen, and handles Back key when focusable (Text/Sticky).
 */
private class ToolDialogWindowContainer(
    context: Context,
    private val onOutsideTouch: (MotionEvent) -> Unit,
    private val onDirectStylusEvent: (MotionEvent) -> Unit,
    private val onBackPressed: () -> Unit
) : FrameLayout(context) {

    var isDispatchingForwardedStylus: Boolean = false

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!isDispatchingForwardedStylus) {
            onDirectStylusEvent(event)
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch(ev)
            return false
        }
        if (!isDispatchingForwardedStylus) {
            onDirectStylusEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onBackPressed()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

/**
 * Container for Window 5 (floating Selection Action Pill Bar or Focus Mode Exit Pill).
 */
private class AuxFloatingBarContainer(
    context: Context,
    private val onDirectStylusEvent: (MotionEvent) -> Unit
) : FrameLayout(context) {

    var isDispatchingForwardedStylus: Boolean = false

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!isDispatchingForwardedStylus) {
            onDirectStylusEvent(event)
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!isDispatchingForwardedStylus) {
            onDirectStylusEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }
}

/**
 * Multi-window annotation overlay presenter supporting 3 exact modes + full Folio annotation engine:
 * 1. TOOLBAR_VISIBLE: Transparent 120fps native Ink canvas + explicit full-width draggable toolbar
 *    + position-aware connected retro dialogs + Android 14+ active-stylus-only interception ON
 *    (fingers pass straight through to the phone unless "Write with Finger" or Pan mode is enabled).
 * 2. TOOLBAR_HIDDEN_CANVAS_ACTIVE (Hide >> tapped): Toolbar collapses to main floating Inkora orb,
 *    while the canvas + annotations stay VISIBLE and active stylus keeps annotating!
 * 3. ANNOTATIONS_HIDDEN_PAUSED (Eye tapped): Toolbar + canvas + annotations are HIDDEN (not cleared!),
 *    stylus interception turns OFF (stylus works normally on phone), and the transparent draggable
 *    Eye-hidden floating icon appears. Tapping it restores previous toolbar position + annotations.
 */
class AnnotationOverlayPresenter(
    private val context: Context,
    private val windowManager: WindowManager,
    private val overlayWindowType: Int,
    private val mainOrbViewProvider: () -> View? = { null },
    private val onMainOrbVisibilityChanged: (Boolean) -> Unit = {},
    private val onStylusInterceptionRequested: (Boolean) -> Unit = {},
    private val onSaveCaptureRequested: () -> Unit = {},
    private val onSaveCaptureWithoutStatusBarRequested: () -> Unit = {},
    private val onPickImageRequested: () -> Unit = {},
    private val onPickScreenColorRequested: (Int, ScreenColorSamplingCallbacks) -> Boolean = { _, _ -> false }
) {
    private enum class StylusTarget { NONE, CANVAS, TOOLBAR, TOOL_DIALOG, AUX_BAR, MAIN_ORB }

    private data class ScreenBounds(
        val width: Int,
        val height: Int,
        val topInset: Int,
        val bottomInset: Int
    )

    private data class WindowSyncKey(
        val openDialog: AnnotationToolDialogType?,
        val hasSelection: Boolean,
        val isFocusMode: Boolean,
        val needsTouchWindow: Boolean
    )

    val engineController = AnnotationEngineController(context)

    private var sessionMode: AnnotationSessionMode = AnnotationSessionMode.INACTIVE
    private var stylusTemporarilyPaused: Boolean = false
    private var presenterScope: CoroutineScope? = null
    private var stateObserverJob: Job? = null

    // Window 1: Full-screen transparent annotation canvas (native 120fps Ink View + Compose reticle layer)
    private var canvasContainer: FrameLayout? = null
    private var annotationInkCanvasView: AnnotationInkCanvasView? = null
    private var canvasComposeView: ComposeView? = null
    private var canvasParams: WindowManager.LayoutParams? = null
    private var canvasOwner: OverlayLifecycleOwner? = null

    // Window 2: Floating draggable retro toolbar (explicit full width so Android never contracts it)
    private var toolbarContainer: ToolbarWindowContainer? = null
    private var toolbarComposeView: ComposeView? = null
    private var toolbarParams: WindowManager.LayoutParams? = null
    private var toolbarOwner: OverlayLifecycleOwner? = null

    // Window 3: Connected Tool Popup Dialog (all 15 retro pixel-art dialogs)
    private var toolDialogContainer: ToolDialogWindowContainer? = null
    private var toolDialogParams: WindowManager.LayoutParams? = null
    private var toolDialogOwner: OverlayLifecycleOwner? = null
    private var currentDialogType: AnnotationToolDialogType? = null
    private var toolDialogImeBottomPx = 0
    private var toolDialogBaseMaxHeightDp = 580f
    private val toolDialogMaxHeightDpFlow = MutableStateFlow(580f)
    private var pendingToolDialogImeUpdate: Runnable? = null
    private var colorSamplingView: ColorSamplingView? = null
    private var colorSamplingBitmap: Bitmap? = null
    private var colorButtonBoundsOnScreen: RectF? = null

    // Window 4: Draggable edge-snapping Eye-hidden floating icon
    private var eyeBubbleView: ComposeView? = null
    private var eyeBubbleParams: WindowManager.LayoutParams? = null
    private var eyeBubbleOwner: OverlayLifecycleOwner? = null
    private var eyeBubbleSnapAnimator: ValueAnimator? = null
    private var savedEyeBubbleX: Int? = null
    private var savedEyeBubbleY: Int? = null
    private val eyeBubbleEdgeSideFlow = MutableStateFlow(EdgeSide.RIGHT)

    // Window 5: Floating Selection Action Pill Bar or Focus Mode Exit Pill
    private var auxFloatingContainer: AuxFloatingBarContainer? = null
    private var auxFloatingParams: WindowManager.LayoutParams? = null
    private var auxFloatingOwner: OverlayLifecycleOwner? = null

    // Window 6: Floating stopwatch/countdown widget.
    private var clockWidgetView: ComposeView? = null
    private var clockWidgetParams: WindowManager.LayoutParams? = null
    private var clockWidgetOwner: OverlayLifecycleOwner? = null
    private val clockWidgetSessionFlow = MutableStateFlow<ClockWidgetSession?>(null)
    private var clockWidgetDragStartedFromDialog = false

    private var stylusController: ActiveStylusController? = null
    private var savedToolbarState: SavedToolbarState? = null

    // Reactive UI state flows
    private val isVerticalFlow = MutableStateFlow(false)
    private val dockEdgeFlow = MutableStateFlow(ToolbarDockEdge.NONE)
    private val showStylusPointerOverlayFlow = MutableStateFlow(true)
    private val isStylusOverChromeFlow = MutableStateFlow(false)
    private val isChromeHiddenForCaptureFlow = MutableStateFlow(false)
    private val flipTriggerCountFlow = MutableStateFlow(0)
    private val edgeSnapPreviewLeftFlow = MutableStateFlow(false)
    private val edgeSnapPreviewRightFlow = MutableStateFlow(false)
    private val maxBarWidthDpFlow = MutableStateFlow(NATURAL_HORIZONTAL_TOOLBAR_WIDTH_DP)
    private val maxBarHeightDpFlow = MutableStateFlow(NATURAL_VERTICAL_TOOLBAR_HEIGHT_DP)

    // Measurement & VSYNC-coalesced drag state
    private var toolbarSize: IntSize = IntSize.Zero
    private var toolDialogSize: IntSize = IntSize.Zero
    private var hasPositionedToolbar: Boolean = false
    private var pendingPostFlipReposition: Boolean = false

    private var isDraggingFromGrip: Boolean = false
    private var isDraggingFromFrame: Boolean = false
    private val isDraggingToolbar: Boolean
        get() = isDraggingFromGrip || isDraggingFromFrame
    private var latestRawX: Float = 0f
    private var latestRawY: Float = 0f
    private var dragStartRawX: Float = 0f
    private var dragStartRawY: Float = 0f
    private var dragStartWinX: Int = 0
    private var dragStartWinY: Int = 0
    private var dragAccumX: Float = 0f
    private var dragAccumY: Float = 0f

    private var pendingToolbarX: Int = 0
    private var pendingToolbarY: Int = 0
    private var toolbarFrameScheduled: Boolean = false

    private var pendingEyeX: Int = 0
    private var pendingEyeY: Int = 0
    private var eyeFrameScheduled: Boolean = false

    private var snapAnimatorX: ValueAnimator? = null
    private var snapAnimatorY: ValueAnimator? = null
    private var activeStylusTouchTarget: StylusTarget = StylusTarget.NONE

    private val choreographer: Choreographer = Choreographer.getInstance()

    private val toolbarVsyncCallback = Choreographer.FrameCallback {
        toolbarFrameScheduled = false
        val view = toolbarContainer ?: return@FrameCallback
        val params = toolbarParams ?: return@FrameCallback
        if (params.x != pendingToolbarX || params.y != pendingToolbarY) {
            params.x = pendingToolbarX
            params.y = pendingToolbarY
            runCatching { windowManager.updateViewLayout(view, params) }
            if (toolDialogContainer != null) {
                updateToolDialogWindowPosition()
            }
        }
    }

    private val eyeBubbleVsyncCallback = Choreographer.FrameCallback {
        eyeFrameScheduled = false
        val view = eyeBubbleView ?: return@FrameCallback
        val params = eyeBubbleParams ?: return@FrameCallback
        if (params.x != pendingEyeX || params.y != pendingEyeY) {
            params.x = pendingEyeX
            params.y = pendingEyeY
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private val density: Float
        get() = context.resources.displayMetrics.density

    val isCanvasStylusActive: Boolean
        get() = !stylusTemporarilyPaused &&
            (sessionMode == AnnotationSessionMode.TOOLBAR_VISIBLE ||
                sessionMode == AnnotationSessionMode.TOOLBAR_HIDDEN_CANVAS_ACTIVE)

    val isSessionActive: Boolean
        get() = sessionMode != AnnotationSessionMode.INACTIVE

    init {
        engineController.onCanvasTouchabilityChanged = {
            syncCanvasWindowTouchability()
        }
    }

    /**
     * Inserts an image picked from the zero-permission Android Photo Picker onto the canvas.
     */
    fun insertPickedImage(uri: Uri) {
        engineController.addImageFromUri(uri)
        if (sessionMode == AnnotationSessionMode.INACTIVE ||
            sessionMode == AnnotationSessionMode.ANNOTATIONS_HIDDEN_PAUSED
        ) {
            openToolbar()
        }
    }

    private fun requestScreenColorSampling(
        initialColor: Int,
        callbacks: ScreenColorSamplingCallbacks
    ): Boolean {
        setStylusTemporarilyPaused(true)
        val managedCallbacks = callbacks.copy(
            onSet = {
                removeColorSamplingWindow()
                callbacks.onSet()
            },
            onCancel = {
                removeColorSamplingWindow()
                callbacks.onCancel()
            },
            onError = {
                removeColorSamplingWindow()
                callbacks.onError()
            }
        )
        val started = onPickScreenColorRequested(initialColor, managedCallbacks)
        if (!started) {
            removeColorSamplingWindow()
            callbacks.onError()
        }
        return started
    }

    fun beginScreenColorSampling(
        bitmap: Bitmap,
        initialColor: Int,
        callbacks: ScreenColorSamplingCallbacks
    ) {
        removeColorSamplingWindow()
        setStylusTemporarilyPaused(true)
        val view = ColorSamplingView(
            context = context,
            source = bitmap,
            initialColor = initialColor,
            callbacks = callbacks
        ).also { it.setColorButtonBounds(colorButtonBoundsOnScreen) }
        val bounds = resolveScreenBounds()
        val params = WindowManager.LayoutParams(
            bounds.width,
            bounds.height,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        colorSamplingBitmap = bitmap
        colorSamplingView = view
        try {
            windowManager.addView(view, params)
            view.requestFocus()
        } catch (error: Exception) {
            removeColorSamplingWindow()
            throw error
        }
    }

    private fun removeColorSamplingWindow() {
        colorSamplingView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        colorSamplingView = null
        colorSamplingBitmap?.let { bitmap ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        colorSamplingBitmap = null
        setStylusTemporarilyPaused(false)
    }

    /**
     * Opens (or reopens) the floating annotation toolbar at its remembered position & orientation,
     * ensuring the transparent canvas is visible and active-stylus-only interception is enabled.
     */
    fun openToolbar() {
        if (sessionMode == AnnotationSessionMode.TOOLBAR_VISIBLE && toolbarContainer != null) {
            return
        }

        // Remove Eye-hidden icon if returning from Eye-hidden mode
        removeEyeHiddenBubbleWindow()

        // Ensure controller + canvas exist and are visible (preserving any existing annotations!)
        val controller = stylusController ?: ActiveStylusController(context).also {
            it.start()
            stylusController = it
        }
        if (canvasContainer == null) {
            addCanvasWindow(controller)
        } else {
            canvasContainer?.visibility = View.VISIBLE
            annotationInkCanvasView?.invalidate()
        }

        // Hide main Inkora floating orb while toolbar is visible
        onMainOrbVisibilityChanged(false)

        val saved = savedToolbarState
        isVerticalFlow.value = saved?.isVertical ?: false
        dockEdgeFlow.value = saved?.dockEdge ?: ToolbarDockEdge.NONE
        showStylusPointerOverlayFlow.value = saved?.showStylusPointerOverlay ?: true
        isStylusOverChromeFlow.value = false
        edgeSnapPreviewLeftFlow.value = false
        edgeSnapPreviewRightFlow.value = false

        // Exit focus mode if reopening explicitly via orb/eye icon so toolbar appears cleanly
        if (engineController.state.value.isFocusMode) {
            engineController.exitFocusMode()
        }
        engineController.closeDialog()

        sessionMode = AnnotationSessionMode.TOOLBAR_VISIBLE
        ensureStateObserverRunning()
        addToolbarWindow(controller)
        syncAuxFloatingWindow()
        syncCanvasWindowTouchability()
        syncStylusInterception()
    }

    /**
     * HIDE (>>) tapped:
     * Collapses the toolbar back to the main Inkora floating orb while keeping the transparent
     * annotation canvas VISIBLE and active-stylus-only annotating ACTIVE.
     */
    fun hideToolbarKeepAnnotating() {
        if (sessionMode != AnnotationSessionMode.TOOLBAR_VISIBLE) return
        persistCurrentToolbarState()
        engineController.closeDialog()
        removeToolDialogWindow()
        removeToolbarWindow()
        isStylusOverChromeFlow.value = false
        edgeSnapPreviewLeftFlow.value = false
        edgeSnapPreviewRightFlow.value = false

        // Keep canvas visible & active stylus annotating ON!
        canvasContainer?.visibility = View.VISIBLE
        sessionMode = AnnotationSessionMode.TOOLBAR_HIDDEN_CANVAS_ACTIVE
        onMainOrbVisibilityChanged(true)
        syncAuxFloatingWindow()
        syncCanvasWindowTouchability()
        syncStylusInterception()
    }

    /**
     * EYE button tapped:
     * Hides the toolbar AND hides the canvas/annotations (WITHOUT clearing them!), turns OFF
     * active stylus interception so the stylus operates the phone normally, and displays the
     * draggable transparent Eye-hidden floating icon.
     */
    fun hideAnnotationsWithEyeIcon() {
        if (sessionMode != AnnotationSessionMode.TOOLBAR_VISIBLE) return
        persistCurrentToolbarState()
        engineController.closeDialog()
        removeToolDialogWindow()
        removeToolbarWindow()
        removeAuxFloatingWindow()
        isStylusOverChromeFlow.value = false
        edgeSnapPreviewLeftFlow.value = false
        edgeSnapPreviewRightFlow.value = false

        // Hide canvas without destroying or clearing annotation state
        canvasContainer?.visibility = View.GONE
        onMainOrbVisibilityChanged(false)

        sessionMode = AnnotationSessionMode.ANNOTATIONS_HIDDEN_PAUSED
        syncStylusInterception()
        showEyeHiddenBubbleWindow()
    }

    /**
     * Temporarily pauses stylus interception while an external modal (like the Long-Press Control Card)
     * is open, then restores it cleanly when closed.
     */
    fun setStylusTemporarilyPaused(paused: Boolean) {
        if (stylusTemporarilyPaused == paused) return
        stylusTemporarilyPaused = paused
        syncStylusInterception()
    }

    /**
     * Temporarily hides toolbar chrome (toolbar window, tool popup dialog, aux bar, selection box,
     * and near-pointer stylus reticle) during toolbar SAVE screenshot capture while keeping the
     * transparent annotation canvas and all user annotations visible in the saved screenshot.
     */
    fun setChromeHiddenForCapture(hidden: Boolean) {
        isChromeHiddenForCaptureFlow.value = hidden
        annotationInkCanvasView?.isCaptureMode = hidden
        val isFocus = engineController.state.value.isFocusMode
        toolbarContainer?.visibility = when {
            hidden -> View.INVISIBLE
            isFocus -> View.GONE
            else -> View.VISIBLE
        }
        toolDialogContainer?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        auxFloatingContainer?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    /**
     * Fully tears down all annotation overlay windows (called on screen lock, service disable, or destroy).
     */
    fun dismissAll() {
        sessionMode = AnnotationSessionMode.INACTIVE
        stylusTemporarilyPaused = false
        isChromeHiddenForCaptureFlow.value = false
        removeColorSamplingWindow()
        engineController.cancelScreenColorPicking()
        engineController.closeDialog()
        syncStylusInterception()

        stopStateObserver()
        cancelSnapAnimators()
        removeEyeHiddenBubbleWindow()
        removeAuxFloatingWindow()
        removeClockWidgetWindow()
        removeToolDialogWindow()
        removeToolbarWindow()

        stylusController?.stop()
        stylusController = null

        canvasContainer?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        canvasOwner?.onDestroy()
        canvasContainer = null
        annotationInkCanvasView = null
        canvasComposeView = null
        canvasParams = null
        canvasOwner = null

        activeStylusTouchTarget = StylusTarget.NONE
    }

    /**
     * Receives global Android 14+ active stylus MotionEvents from [SnapEdgeAccessibilityService].
     * Active ONLY in TOOLBAR_VISIBLE and TOOLBAR_HIDDEN_CANVAS_ACTIVE modes.
     */
    fun onGlobalStylusMotionEvent(rawEvent: MotionEvent) {
        if (!isCanvasStylusActive) return
        val controller = stylusController ?: return
        if (!ActiveStylusController.isActiveStylusEvent(rawEvent)) return

        val action = rawEvent.actionMasked
        val screenX = rawEvent.x
        val screenY = rawEvent.y

        val canvasLoc = IntArray(2)
        canvasContainer?.getLocationOnScreen(canvasLoc)
        val canvasOffsetX = canvasLoc[0].toFloat()
        val canvasOffsetY = canvasLoc[1].toFloat()

        // Hover routing
        if (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE) {
            val hitTarget = hitTestChromeTarget(screenX, screenY)
            when (hitTarget) {
                StylusTarget.TOOL_DIALOG -> {
                    isStylusOverChromeFlow.value = true
                    toolDialogContainer?.let { dispatchForwardedStylusHover(it, rawEvent) }
                }
                StylusTarget.AUX_BAR -> {
                    isStylusOverChromeFlow.value = true
                    auxFloatingContainer?.let { dispatchForwardedStylusHover(it, rawEvent) }
                }
                StylusTarget.TOOLBAR -> {
                    isStylusOverChromeFlow.value = true
                    toolbarContainer?.let { dispatchForwardedStylusHover(it, rawEvent) }
                }
                StylusTarget.MAIN_ORB -> {
                    isStylusOverChromeFlow.value = true
                    mainOrbViewProvider()?.let { dispatchForwardedStylusHover(it, rawEvent) }
                }
                else -> {
                    isStylusOverChromeFlow.value = false
                    forwardHoverToCanvas(rawEvent, canvasOffsetX, canvasOffsetY)
                }
            }
            controller.onMotionEvent(rawEvent, canvasOffsetX, canvasOffsetY)
            return
        }

        if (action == MotionEvent.ACTION_HOVER_EXIT) {
            isStylusOverChromeFlow.value = false
            forwardHoverToCanvas(rawEvent, canvasOffsetX, canvasOffsetY)
            controller.onMotionEvent(rawEvent, canvasOffsetX, canvasOffsetY)
            return
        }

        // Touch / barrel button sequence routing
        if (action == MotionEvent.ACTION_DOWN) {
            val hit = hitTestChromeTarget(screenX, screenY)
            activeStylusTouchTarget = hit
            if (hit == StylusTarget.CANVAS && engineController.state.value.openDialog != null) {
                engineController.closeDialog()
            }
        }

        val currentTarget = if (activeStylusTouchTarget != StylusTarget.NONE) {
            activeStylusTouchTarget
        } else {
            hitTestChromeTarget(screenX, screenY)
        }

        when (currentTarget) {
            StylusTarget.TOOL_DIALOG -> {
                isStylusOverChromeFlow.value = true
                toolDialogContainer?.let { dispatchForwardedStylusTouch(it, rawEvent) }
                controller.onMotionEvent(rawEvent, canvasOffsetX, canvasOffsetY)
            }
            StylusTarget.AUX_BAR -> {
                isStylusOverChromeFlow.value = true
                auxFloatingContainer?.let { dispatchForwardedStylusTouch(it, rawEvent) }
                controller.onMotionEvent(rawEvent, canvasOffsetX, canvasOffsetY)
            }
            StylusTarget.TOOLBAR -> {
                isStylusOverChromeFlow.value = true
                toolbarContainer?.let { dispatchForwardedStylusTouch(it, rawEvent) }
                controller.onMotionEvent(rawEvent, canvasOffsetX, canvasOffsetY)
            }
            StylusTarget.MAIN_ORB -> {
                isStylusOverChromeFlow.value = true
                mainOrbViewProvider()?.let { dispatchForwardedStylusTouch(it, rawEvent) }
                controller.onMotionEvent(rawEvent, canvasOffsetX, canvasOffsetY)
            }
            else -> {
                // Active-stylus-only canvas input (underlying apps never see this stylus touch!)
                isStylusOverChromeFlow.value = false
                forwardTouchToCanvas(rawEvent, canvasOffsetX, canvasOffsetY)
                controller.onMotionEvent(rawEvent, canvasOffsetX, canvasOffsetY)
            }
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            activeStylusTouchTarget = StylusTarget.NONE
            if (isDraggingToolbar) {
                handleToolbarDragEnd()
            }
        }
    }

    private fun forwardHoverToCanvas(rawEvent: MotionEvent, offsetX: Float, offsetY: Float) {
        val inkView = annotationInkCanvasView ?: return
        val copy = MotionEvent.obtain(rawEvent)
        copy.offsetLocation(-offsetX, -offsetY)
        try {
            inkView.handleCanvasHoverEvent(copy)
        } finally {
            copy.recycle()
        }
    }

    private fun forwardTouchToCanvas(rawEvent: MotionEvent, offsetX: Float, offsetY: Float) {
        val inkView = annotationInkCanvasView ?: return
        val copy = MotionEvent.obtain(rawEvent)
        copy.offsetLocation(-offsetX, -offsetY)
        try {
            inkView.handleCanvasMotionEvent(copy, fromGlobalStylus = true)
        } finally {
            copy.recycle()
        }
    }

    private fun syncStylusInterception() {
        onStylusInterceptionRequested(isCanvasStylusActive)
    }

    // -------------------------------------------------------------------------
    // Engine State Observer (Dialogs, Focus Mode, Selection Bar, Touchability)
    // -------------------------------------------------------------------------

    private fun ensureStateObserverRunning() {
        if (stateObserverJob != null) return
        val scope = presenterScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also {
            presenterScope = it
        }
        stateObserverJob = scope.launch {
            engineController.state
                .map { st ->
                    WindowSyncKey(
                        openDialog = st.openDialog,
                        hasSelection = st.hasSelection,
                        isFocusMode = st.isFocusMode,
                        needsTouchWindow = engineController.needsCanvasTouchWindow
                    )
                }
                .distinctUntilChanged()
                .collect { key ->
                    if (sessionMode == AnnotationSessionMode.INACTIVE ||
                        sessionMode == AnnotationSessionMode.ANNOTATIONS_HIDDEN_PAUSED
                    ) {
                        return@collect
                    }
                    syncFocusModeToolbarVisibility(key.isFocusMode)
                    syncToolDialogWindow(if (key.isFocusMode) null else key.openDialog)
                    syncAuxFloatingWindow()
                    syncCanvasWindowTouchability()
                }
        }
    }

    private fun stopStateObserver() {
        stateObserverJob?.cancel()
        stateObserverJob = null
        presenterScope?.cancel()
        presenterScope = null
    }

    private fun syncFocusModeToolbarVisibility(isFocusMode: Boolean) {
        val view = toolbarContainer ?: return
        if (isChromeHiddenForCaptureFlow.value) {
            view.visibility = View.INVISIBLE
            return
        }
        view.visibility = if (isFocusMode) View.GONE else if (hasPositionedToolbar) View.VISIBLE else View.INVISIBLE
    }

    private fun syncCanvasWindowTouchability() {
        val view = canvasContainer ?: return
        val params = canvasParams ?: return
        val needTouch = engineController.needsCanvasTouchWindow
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val targetFlags = if (needTouch) {
            baseFlags
        } else {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (params.flags != targetFlags) {
            params.flags = targetFlags
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    // -------------------------------------------------------------------------
    // Window 1: Full-Screen Transparent Annotation Canvas
    // -------------------------------------------------------------------------

    private fun addCanvasWindow(controller: ActiveStylusController) {
        val needTouch = engineController.needsCanvasTouchWindow
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val flags = if (needTouch) baseFlags else baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        // Edge-to-edge transparent canvas (100% finger passthrough by default; active stylus annotates directly).
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val owner = OverlayLifecycleOwner()
        val inkView = AnnotationInkCanvasView(context, engineController)
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    val stylusState by controller.state.collectAsState()
                    val showPointerOverlay by showStylusPointerOverlayFlow.collectAsState()
                    val isStylusOverChrome by isStylusOverChromeFlow.collectAsState()
                    val isChromeHiddenForCapture by isChromeHiddenForCaptureFlow.collectAsState()
                    val edgeLeft by edgeSnapPreviewLeftFlow.collectAsState()
                    val edgeRight by edgeSnapPreviewRightFlow.collectAsState()

                    AnnotationCanvasLayer(
                        stylusState = stylusState,
                        showStylusPointerOverlay = showPointerOverlay && !isChromeHiddenForCapture,
                        isStylusOverChrome = isStylusOverChrome,
                        edgeSnapPreviewLeft = edgeLeft && !isChromeHiddenForCapture,
                        edgeSnapPreviewRight = edgeRight && !isChromeHiddenForCapture
                    )
                }
            }
        }

        val container = FrameLayout(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                inkView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        owner.onCreate()
        canvasOwner = owner
        canvasParams = params
        annotationInkCanvasView = inkView
        canvasComposeView = composeView
        canvasContainer = container
        runCatching { windowManager.addView(container, params) }
    }

    // -------------------------------------------------------------------------
    // Window 2: Floating Draggable Retro Toolbar
    // -------------------------------------------------------------------------

    private fun computeToolbarWindowDimensions(isVertical: Boolean, bounds: ScreenBounds): Pair<Int, Int> {
        val maxAvailW = ((bounds.width / density) - 16f).coerceAtLeast(240f)
        val maxAvailH = ((bounds.height / density) - 8f).coerceAtLeast(260f)
        maxBarWidthDpFlow.value = maxAvailW
        maxBarHeightDpFlow.value = maxAvailH

        return if (!isVertical) {
            val targetW = minOf(NATURAL_HORIZONTAL_TOOLBAR_WIDTH_DP, maxAvailW)
            (targetW * density).roundToInt() to WindowManager.LayoutParams.WRAP_CONTENT
        } else {
            val targetH = minOf(NATURAL_VERTICAL_TOOLBAR_HEIGHT_DP, maxAvailH)
            (NATURAL_VERTICAL_TOOLBAR_WIDTH_DP * density).roundToInt() to (targetH * density).roundToInt()
        }
    }

    private fun addToolbarWindow(controller: ActiveStylusController) {
        if (toolbarContainer != null) return

        toolbarSize = IntSize.Zero
        hasPositionedToolbar = false
        pendingPostFlipReposition = false
        isDraggingFromGrip = false
        isDraggingFromFrame = false
        flipTriggerCountFlow.value = 0

        val bounds = resolveScreenBounds()
        val isVert = isVerticalFlow.value
        val (winW, winH) = computeToolbarWindowDimensions(isVert, bounds)

        val params = WindowManager.LayoutParams(
            winW,
            winH,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            x = savedToolbarState?.xPx?.roundToInt() ?: 0
            y = savedToolbarState?.yPx?.roundToInt() ?: toolbarMinYPx().roundToInt()
        }

        val owner = OverlayLifecycleOwner()
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    val stylusState by controller.state.collectAsState()
                    val uiState by engineController.state.collectAsState()
                    val isVertical by isVerticalFlow.collectAsState()
                    val flipCount by flipTriggerCountFlow.collectAsState()
                    val maxW by maxBarWidthDpFlow.collectAsState()
                    val maxH by maxBarHeightDpFlow.collectAsState()

                    FloatingAnnotationToolbarWindowContent(
                        stylusState = stylusState,
                        uiState = uiState,
                        isVertical = isVertical,
                        flipTriggerCount = flipCount,
                        maxWidth = maxW.dp,
                        maxHeight = maxH.dp,
                        onToolTap = { tool, dialog ->
                            engineController.onToolbarToolTapped(tool, dialog)
                        },
                        onClearAllAnnotations = { engineController.clearAllAnnotations() },
                        onAddSticky = {
                            engineController.addStickyNote()
                        },
                        onSaveCapture = { onSaveCaptureRequested() },
                        onSaveCaptureWithoutStatusBar = {
                            onSaveCaptureWithoutStatusBarRequested()
                        },
                        onToggleMore = {
                            engineController.toggleDialog(AnnotationToolDialogType.MORE_TOOLS)
                        },
                        onDeactivateMoreTool = { tool ->
                            when (tool) {
                                ActiveMoreToolShortcut.FILL -> engineController.switchToPreviousTool()
                                ActiveMoreToolShortcut.RULER -> engineController.toggleRuler()
                                ActiveMoreToolShortcut.ZOOM -> engineController.resetZoom()
                                ActiveMoreToolShortcut.FOCUS -> engineController.exitFocusMode()
                                ActiveMoreToolShortcut.CALCULATOR -> toggleFloatCalc()
                                ActiveMoreToolShortcut.SPEED,
                                ActiveMoreToolShortcut.TAPER,
                                ActiveMoreToolShortcut.TAPE ->
                                    engineController.switchToPreviousTool(preserveSelection = true)
                            }
                        },
                        onUndo = { engineController.undo() },
                        onRedo = { engineController.redo() },
                        onToggleFingerInputBlocked = { engineController.toggleFingerInputBlocked() },
                        onToggleStylusPointerOverlay = { toggleStylusPointerOverlay() },
                        onEyeHideAnnotations = { hideAnnotationsWithEyeIcon() },
                        onCollapseHide = { hideToolbarKeepAnnotating() },
                        onLongPressFlip = { handleLongPressFlip() },
                        onGripDragStart = { _, _ -> handleGripDragStart() },
                        onGripDragEnd = { handleGripDragEnd() },
                        onFrameDragStart = { handleFrameDragStart() },
                        onFrameDragEnd = { handleFrameDragEnd() },
                        onSizeChanged = { newSize -> handleToolbarSizeChanged(newSize) },
                        onColorButtonPositioned = ::updateColorButtonBounds
                    )
                }
            }
        }

        val container = ToolbarWindowContainer(
            context = context,
            onRawTouchSample = { ev, rawX, rawY -> handleToolbarRawTouchSample(ev, rawX, rawY) },
            onDirectStylusEvent = { ev -> stylusController?.onMotionEvent(ev) }
        ).apply {
            visibility = View.INVISIBLE
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }

        owner.onCreate()
        toolbarOwner = owner
        toolbarComposeView = composeView
        toolbarParams = params
        toolbarContainer = container
        runCatching { windowManager.addView(container, params) }
    }

    private fun removeToolbarWindow() {
        cancelSnapAnimators()
        if (toolbarFrameScheduled) {
            choreographer.removeFrameCallback(toolbarVsyncCallback)
            toolbarFrameScheduled = false
        }
        toolbarContainer?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        toolbarOwner?.onDestroy()
        toolbarContainer = null
        toolbarComposeView = null
        toolbarParams = null
        toolbarOwner = null
        toolbarSize = IntSize.Zero
        isDraggingFromGrip = false
        isDraggingFromFrame = false
    }

    private fun updateColorButtonBounds(bounds: androidx.compose.ui.geometry.Rect) {
        val view = toolbarComposeView ?: return
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val screenBounds = RectF(
            bounds.left + location[0],
            bounds.top + location[1],
            bounds.right + location[0],
            bounds.bottom + location[1]
        )
        colorButtonBoundsOnScreen = screenBounds
        colorSamplingView?.setColorButtonBounds(screenBounds)
    }

    private fun toggleStylusPointerOverlay() {
        showStylusPointerOverlayFlow.value = !showStylusPointerOverlayFlow.value
        persistCurrentToolbarState()
    }

    private fun handleToolbarSizeChanged(newSize: IntSize) {
        if (newSize.width <= 0 || newSize.height <= 0) return
        val changed = newSize != toolbarSize
        toolbarSize = newSize
        val params = toolbarParams ?: return
        val view = toolbarContainer ?: return
        val bounds = resolveScreenBounds()
        val pad = edgePadPx()
        val minY = toolbarMinYPx()
        val maxBottomY = toolbarMaxBottomYPx(bounds)

        val measuredW = newSize.width
        val measuredH = newSize.height
        if (params.width != measuredW || params.height != measuredH) {
            params.width = measuredW
            params.height = measuredH
        }

        val maxAllowedX = (bounds.width - measuredW - pad).coerceAtLeast(pad)
        val maxAllowedY = (maxBottomY - measuredH).coerceAtLeast(minY)

        if (!hasPositionedToolbar) {
            hasPositionedToolbar = true
            val saved = savedToolbarState
            val isVert = isVerticalFlow.value
            val dock = dockEdgeFlow.value
            val startX: Float
            val startY: Float
            if (saved != null) {
                startX = when {
                    isVert && dock == ToolbarDockEdge.LEFT -> pad
                    isVert && dock == ToolbarDockEdge.RIGHT -> maxAllowedX
                    else -> saved.xPx.coerceIn(pad, maxAllowedX)
                }
                startY = saved.yPx.coerceIn(minY, maxAllowedY)
            } else {
                val bottomLiftPx = 24f * density
                startX = ((bounds.width - measuredW) / 2f).coerceIn(pad, maxAllowedX)
                startY = (bounds.height - bounds.bottomInset - measuredH - bottomLiftPx)
                    .coerceIn(minY, maxAllowedY)
            }
            params.x = startX.roundToInt()
            params.y = startY.roundToInt()
            pendingToolbarX = params.x
            pendingToolbarY = params.y
            if (!isChromeHiddenForCaptureFlow.value && !engineController.state.value.isFocusMode) {
                view.visibility = View.VISIBLE
            }
            runCatching { windowManager.updateViewLayout(view, params) }
            persistCurrentToolbarState()
            updateToolDialogWindowPosition()
        } else if (pendingPostFlipReposition || (changed && !isDraggingToolbar)) {
            pendingPostFlipReposition = false
            val isVert = isVerticalFlow.value
            val dock = dockEdgeFlow.value
            val targetX = when {
                isVert && dock == ToolbarDockEdge.LEFT -> pad
                isVert && dock == ToolbarDockEdge.RIGHT -> maxAllowedX
                else -> params.x.toFloat().coerceIn(pad, maxAllowedX)
            }
            val targetY = params.y.toFloat().coerceIn(minY, maxAllowedY)
            runCatching { windowManager.updateViewLayout(view, params) }
            animateToolbarTo(targetX.roundToInt(), targetY.roundToInt())
        }
    }

    private fun handleToolbarRawTouchSample(ev: MotionEvent, rawX: Float, rawY: Float): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDraggingFromGrip = false
                isDraggingFromFrame = false
                latestRawX = rawX
                latestRawY = rawY
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                latestRawX = rawX
                latestRawY = rawY
                if (isDraggingFromGrip) {
                    applyToolbarDragPosition(rawX, rawY)
                    return true
                }
                if (isDraggingFromFrame) {
                    applyToolbarDragPosition(rawX, rawY)
                }
                return false
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                latestRawX = rawX
                latestRawY = rawY
                if (isDraggingToolbar) {
                    handleToolbarDragEnd()
                }
                return false
            }
            else -> return false
        }
    }

    private fun handleGripDragStart() {
        val params = toolbarParams ?: return
        cancelSnapAnimators()
        isDraggingFromGrip = true
        isDraggingFromFrame = false
        beginToolbarDragAnchor(params)
    }

    private fun handleGripDragEnd() {
        if (!isDraggingFromGrip) return
        handleToolbarDragEnd()
    }

    private fun handleFrameDragStart() {
        if (isDraggingFromGrip) return
        val params = toolbarParams ?: return
        cancelSnapAnimators()
        isDraggingFromFrame = true
        beginToolbarDragAnchor(params)
    }

    private fun handleFrameDragEnd() {
        if (!isDraggingFromFrame) return
        handleToolbarDragEnd()
    }

    private fun beginToolbarDragAnchor(params: WindowManager.LayoutParams) {
        dragStartRawX = latestRawX
        dragStartRawY = latestRawY
        dragStartWinX = params.x
        dragStartWinY = params.y
        pendingToolbarX = params.x
        pendingToolbarY = params.y
        dragAccumX = 0f
        dragAccumY = 0f
    }

    private fun applyToolbarDragPosition(rawX: Float, rawY: Float) {
        val view = toolbarContainer ?: return
        val bounds = resolveScreenBounds()
        val barW = toolbarSize.width.takeIf { it > 0 } ?: view.width.coerceAtLeast(1)
        val barH = toolbarSize.height.takeIf { it > 0 } ?: view.height.coerceAtLeast(1)
        val pad = edgePadPx()
        val minY = toolbarMinYPx()
        val maxBottomY = toolbarMaxBottomYPx(bounds)
        val maxAllowedY = (maxBottomY - barH).coerceAtLeast(minY)

        val dx = rawX - dragStartRawX
        val dy = rawY - dragStartRawY
        dragAccumX = dx
        dragAccumY = dy

        val nextY = (dragStartWinY + dy).coerceIn(minY, maxAllowedY)
        val isVert = isVerticalFlow.value
        val nextX = if (!isVert) {
            val maxPushPastEdge = barW * 0.48f
            val minDragX = -maxPushPastEdge
            val maxDragX = (bounds.width - barW) + maxPushPastEdge
            (dragStartWinX + dx).coerceIn(minDragX, maxDragX)
        } else {
            val maxAllowedX = (bounds.width - barW - pad).coerceAtLeast(pad)
            (dragStartWinX + dx).coerceIn(pad, maxAllowedX)
        }

        pendingToolbarX = nextX.roundToInt()
        pendingToolbarY = nextY.roundToInt()
        if (!toolbarFrameScheduled) {
            toolbarFrameScheduled = true
            choreographer.postFrameCallback(toolbarVsyncCallback)
        }

        if (!isVert) {
            val oneThirdW = barW / 3f
            val leftOverhang = (-nextX).coerceAtLeast(0f)
            val rightOverhang = ((nextX + barW) - bounds.width).coerceAtLeast(0f)
            edgeSnapPreviewLeftFlow.value = leftOverhang >= oneThirdW
            edgeSnapPreviewRightFlow.value = rightOverhang >= oneThirdW
        } else {
            edgeSnapPreviewLeftFlow.value = false
            edgeSnapPreviewRightFlow.value = false
        }
    }

    private fun handleToolbarDragEnd() {
        if (!isDraggingToolbar) return
        isDraggingFromGrip = false
        isDraggingFromFrame = false
        edgeSnapPreviewLeftFlow.value = false
        edgeSnapPreviewRightFlow.value = false

        val params = toolbarParams ?: return
        val view = toolbarContainer ?: return

        if (toolbarFrameScheduled) {
            choreographer.removeFrameCallback(toolbarVsyncCallback)
            toolbarFrameScheduled = false
            if (params.x != pendingToolbarX || params.y != pendingToolbarY) {
                params.x = pendingToolbarX
                params.y = pendingToolbarY
                runCatching { windowManager.updateViewLayout(view, params) }
            }
        }

        val bounds = resolveScreenBounds()
        val barW = toolbarSize.width.takeIf { it > 0 } ?: view.width.coerceAtLeast(1)
        val barH = toolbarSize.height.takeIf { it > 0 } ?: view.height.coerceAtLeast(1)
        val pad = edgePadPx()
        val minY = toolbarMinYPx()
        val maxBottomY = toolbarMaxBottomYPx(bounds)
        val maxAllowedX = (bounds.width - barW - pad).coerceAtLeast(pad)
        val maxAllowedY = (maxBottomY - barH).coerceAtLeast(minY)
        val clampedY = params.y.toFloat().coerceIn(minY, maxAllowedY)

        if (!isVerticalFlow.value) {
            val curLeftOverhang = (-params.x).coerceAtLeast(0).toFloat()
            val curRightOverhang = ((params.x + barW) - bounds.width).coerceAtLeast(0).toFloat()
            val flipThreshold = barW / 3f

            when {
                curLeftOverhang >= flipThreshold -> {
                    triggerOrientationFlip(nextVertical = true, nextDock = ToolbarDockEdge.LEFT)
                }
                curRightOverhang >= flipThreshold -> {
                    triggerOrientationFlip(nextVertical = true, nextDock = ToolbarDockEdge.RIGHT)
                }
                else -> {
                    dockEdgeFlow.value = ToolbarDockEdge.NONE
                    val clampedX = params.x.toFloat().coerceIn(pad, maxAllowedX)
                    animateToolbarTo(clampedX.roundToInt(), clampedY.roundToInt())
                }
            }
        } else {
            val edgeStickThreshold = 36f * density
            val minHorizSwipeToUnflip = 52f * density
            val distFromLeft = params.x - pad
            val distFromRight = (bounds.width - pad) - (params.x + barW)
            val inCenterBand = params.x > bounds.width * 0.24f && (params.x + barW) < bounds.width * 0.76f
            val deliberateHorizontalPull = abs(dragAccumX) > minHorizSwipeToUnflip && abs(dragAccumX) > abs(dragAccumY)

            when {
                inCenterBand && deliberateHorizontalPull -> {
                    triggerOrientationFlip(nextVertical = false, nextDock = ToolbarDockEdge.NONE)
                }
                distFromLeft <= edgeStickThreshold -> {
                    dockEdgeFlow.value = ToolbarDockEdge.LEFT
                    animateToolbarTo(pad.roundToInt(), clampedY.roundToInt())
                }
                distFromRight <= edgeStickThreshold -> {
                    dockEdgeFlow.value = ToolbarDockEdge.RIGHT
                    animateToolbarTo(maxAllowedX.roundToInt(), clampedY.roundToInt())
                }
                else -> {
                    dockEdgeFlow.value = ToolbarDockEdge.NONE
                    val clampedX = params.x.toFloat().coerceIn(pad, maxAllowedX)
                    animateToolbarTo(clampedX.roundToInt(), clampedY.roundToInt())
                }
            }
        }
    }

    private fun handleLongPressFlip() {
        val params = toolbarParams ?: return
        val bounds = resolveScreenBounds()
        val nextVertical = !isVerticalFlow.value
        val nextDock = if (!nextVertical) {
            ToolbarDockEdge.NONE
        } else {
            val centerX = params.x + toolbarSize.width / 2f
            if (centerX < bounds.width / 2f) ToolbarDockEdge.LEFT else ToolbarDockEdge.RIGHT
        }
        triggerOrientationFlip(nextVertical = nextVertical, nextDock = nextDock)
    }

    private fun triggerOrientationFlip(nextVertical: Boolean, nextDock: ToolbarDockEdge) {
        val params = toolbarParams
        val view = toolbarContainer
        val bounds = resolveScreenBounds()
        val (winW, winH) = computeToolbarWindowDimensions(nextVertical, bounds)
        if (params != null && view != null) {
            params.width = winW
            params.height = winH
            runCatching { windowManager.updateViewLayout(view, params) }
        }
        dockEdgeFlow.value = nextDock
        isVerticalFlow.value = nextVertical
        pendingPostFlipReposition = true
        flipTriggerCountFlow.value += 1
    }

    private fun animateToolbarTo(targetX: Int, targetY: Int) {
        val params = toolbarParams ?: return
        cancelSnapAnimators()

        val startX = params.x
        val startY = params.y
        if (startX == targetX && startY == targetY) {
            persistCurrentToolbarState()
            updateToolDialogWindowPosition()
            return
        }

        val interp = DecelerateInterpolator(1.8f)
        snapAnimatorX = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 175L
            interpolator = interp
            addUpdateListener { anim ->
                val curView = toolbarContainer ?: return@addUpdateListener
                val curParams = toolbarParams ?: return@addUpdateListener
                val v = anim.animatedValue as Int
                if (curParams.x != v) {
                    curParams.x = v
                    pendingToolbarX = v
                    runCatching { windowManager.updateViewLayout(curView, curParams) }
                    if (toolDialogContainer != null) updateToolDialogWindowPosition()
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    persistCurrentToolbarState()
                    if (toolDialogContainer != null) updateToolDialogWindowPosition()
                }
            })
            start()
        }

        if (startY != targetY) {
            snapAnimatorY = ValueAnimator.ofInt(startY, targetY).apply {
                duration = 175L
                interpolator = interp
                addUpdateListener { anim ->
                    val curView = toolbarContainer ?: return@addUpdateListener
                    val curParams = toolbarParams ?: return@addUpdateListener
                    val v = anim.animatedValue as Int
                    if (curParams.y != v) {
                        curParams.y = v
                        pendingToolbarY = v
                        runCatching { windowManager.updateViewLayout(curView, curParams) }
                        if (toolDialogContainer != null) updateToolDialogWindowPosition()
                    }
                }
                start()
            }
        }
    }

    private fun cancelSnapAnimators() {
        snapAnimatorX?.cancel()
        snapAnimatorX = null
        snapAnimatorY?.cancel()
        snapAnimatorY = null
    }

    // -------------------------------------------------------------------------
    // Window 3: Unified Position-Aware Connected Tool Dialog Window
    // -------------------------------------------------------------------------

    private fun dialogNeedsKeyboardFocus(dialog: AnnotationToolDialogType?): Boolean =
        dialog == AnnotationToolDialogType.TEXT ||
            dialog == AnnotationToolDialogType.STICKY_EDIT ||
            dialog == AnnotationToolDialogType.COLOR_PICKER ||
            dialog == AnnotationToolDialogType.STICKERS

    private fun dialogUsesImeLayout(dialog: AnnotationToolDialogType?): Boolean =
        dialog == AnnotationToolDialogType.TEXT ||
            dialog == AnnotationToolDialogType.STICKY_EDIT ||
            dialog == AnnotationToolDialogType.STICKERS

    private fun dialogSoftInputMode(dialog: AnnotationToolDialogType?): Int =
        when {
            !dialogNeedsKeyboardFocus(dialog) || dialogUsesImeLayout(dialog) ->
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            else -> WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

    private fun syncToolDialogWindow(dialog: AnnotationToolDialogType?) {
        if (dialog == null) {
            removeToolDialogWindow()
            return
        }
        val previous = currentDialogType
        currentDialogType = dialog
        if (toolDialogContainer == null) {
            addToolDialogWindow(dialog)
        } else {
            if (previous != dialog) {
                updateToolDialogFocusability(dialog)
                updateToolDialogImeLayout(toolDialogImeBottomPx)
            }
            updateToolDialogWindowPosition()
        }
    }

    private fun toggleFloatCalc() {
        val intent = Intent("com.floatcalc.app.action.TOGGLE_DIRECT_CALCULATOR").apply {
            setPackage("com.floatcalc.app")
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
            engineController.toggleCalculatorActive()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "FloatCalc is not installed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildToolDialogFlags(focusable: Boolean): Int {
        return if (focusable) {
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
    }

    private fun addToolDialogWindow(initialDialog: AnnotationToolDialogType) {
        if (toolDialogContainer != null) {
            updateToolDialogFocusability(initialDialog)
            updateToolDialogWindowPosition()
            return
        }
        val bounds = resolveScreenBounds()
        val pad = edgePadPx()
        val gapPx = 8f * density
        val isVert = isVerticalFlow.value
        val barW = toolbarSize.width.toFloat().coerceAtLeast(1f)
        val adaptiveMaxWidthDp = if (isVert) {
            (((bounds.width - barW - pad * 2f - gapPx) / density).coerceIn(272f, 360f)).dp
        } else {
            (((bounds.width / density) - 16f).coerceIn(280f, 360f)).dp
        }
        val adaptiveMaxHeightDp = ((bounds.height / density) * 0.72f).coerceIn(320f, 580f).dp
        toolDialogBaseMaxHeightDp = adaptiveMaxHeightDp.value
        toolDialogMaxHeightDpFlow.value = toolDialogBaseMaxHeightDp
        toolDialogImeBottomPx = 0
        val needsKeyboard = dialogNeedsKeyboardFocus(initialDialog)
        val initialOffset = computeToolDialogOffset(adaptiveMaxWidthDp.value * density, 380f * density)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            buildToolDialogFlags(needsKeyboard),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            @Suppress("DEPRECATION")
            softInputMode = dialogSoftInputMode(initialDialog)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            x = initialOffset.x.roundToInt()
            y = initialOffset.y.roundToInt()
        }

        val owner = OverlayLifecycleOwner()
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            isFocusableInTouchMode = true
            setContent {
                SnapEdgeTheme {
                    val uiState by engineController.state.collectAsState()
                    val dialogMaxHeightDp by toolDialogMaxHeightDpFlow.collectAsState()
                    AnnotationToolDialogWindowContent(
                        uiState = uiState,
                        controller = engineController,
                        maxWidth = adaptiveMaxWidthDp,
                        maxHeight = dialogMaxHeightDp.dp,
                        onPickImageRequested = {
                            engineController.closeDialog()
                            onPickImageRequested()
                        },
                        onPickScreenColorRequested = { initialColor, callbacks ->
                            requestScreenColorSampling(initialColor, callbacks)
                        },
                        onPlaceClockWidget = ::placeClockWidget,
                        onBeginClockWidgetDrag = ::beginClockWidgetDrag,
                        onMoveClockWidgetDrag = ::moveClockWidgetDrag,
                        onFinishClockWidgetDrag = ::finishClockWidgetDrag,
                        onToggleCalculator = ::toggleFloatCalc,
                        onDismiss = { engineController.closeDialog() },
                        onSizeChanged = { measured ->
                            if (measured.width > 0 && measured.height > 0 && measured != toolDialogSize) {
                                toolDialogSize = measured
                                updateToolDialogWindowPosition()
                            }
                        }
                    )
                }
            }
        }

        val container = ToolDialogWindowContainer(
            context = context,
            onOutsideTouch = { ev ->
                if (!dialogNeedsKeyboardFocus(currentDialogType) &&
                    !isPointInsideView(toolbarContainer, ev.rawX, ev.rawY)
                ) {
                    engineController.closeDialog()
                }
            },
            onDirectStylusEvent = { ev -> stylusController?.onMotionEvent(ev) },
            onBackPressed = { engineController.closeDialog() }
        ).apply {
            isFocusableInTouchMode = true
            setOnApplyWindowInsetsListener { windowView, insets ->
                val imeBottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    insets.getInsets(WindowInsets.Type.ime()).bottom
                } else {
                    (insets.systemWindowInsetBottom - resolveScreenBounds().bottomInset).coerceAtLeast(0)
                }
                val imeVisible = imeBottom > 0 ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        insets.isVisible(WindowInsets.Type.ime()))
                pendingToolDialogImeUpdate?.let(windowView::removeCallbacks)
                Runnable {
                    pendingToolDialogImeUpdate = null
                    when {
                        imeVisible && imeBottom > 0 && toolDialogImeBottomPx == 0 ->
                            updateToolDialogImeLayout(imeBottom)
                        !imeVisible && toolDialogImeBottomPx > 0 ->
                            updateToolDialogImeLayout(0)
                    }
                }.also { update ->
                    pendingToolDialogImeUpdate = update
                    windowView.postDelayed(update, TOOL_DIALOG_IME_UPDATE_DEBOUNCE_MS)
                }
                insets
            }
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        owner.onCreate()
        toolDialogOwner = owner
        toolDialogParams = params
        toolDialogContainer = container
        runCatching {
            windowManager.addView(container, params)
            container.requestApplyInsets()
            if (needsKeyboard) {
                container.requestFocus()
            }
        }
    }

    private fun updateToolDialogFocusability(dialog: AnnotationToolDialogType) {
        val view = toolDialogContainer ?: return
        val params = toolDialogParams ?: return
        val focusable = dialogNeedsKeyboardFocus(dialog)
        val nextFlags = buildToolDialogFlags(focusable)
        @Suppress("DEPRECATION")
        val nextSoftInputMode = dialogSoftInputMode(dialog)
        val windowParamsChanged = params.flags != nextFlags || params.softInputMode != nextSoftInputMode
        if (windowParamsChanged) {
            params.flags = nextFlags
            params.softInputMode = nextSoftInputMode
            runCatching {
                windowManager.updateViewLayout(view, params)
                if (focusable) {
                    view.requestFocus()
                }
            }
        }
    }

    private fun updateToolDialogWindowPosition() {
        val view = toolDialogContainer ?: return
        val params = toolDialogParams ?: return
        val estW = if (toolDialogSize.width > 0) toolDialogSize.width.toFloat() else 340f * density
        val estH = if (toolDialogSize.height > 0) toolDialogSize.height.toFloat() else 380f * density
        val pos = computeToolDialogOffset(estW, estH)
        val nx = pos.x.roundToInt()
        val ny = pos.y.roundToInt()
        if (params.x != nx || params.y != ny) {
            params.x = nx
            params.y = ny
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun updateToolDialogImeLayout(imeBottomPx: Int) {
        val nextImeBottom = imeBottomPx.coerceAtLeast(0)
        val imeChanged = toolDialogImeBottomPx != nextImeBottom
        toolDialogImeBottomPx = nextImeBottom

        val dialogUsesImeLayout = dialogUsesImeLayout(currentDialogType)
        val nextMaxHeightDp = if (nextImeBottom > 0 && dialogUsesImeLayout) {
            val bounds = resolveScreenBounds()
            minOf(toolDialogBaseMaxHeightDp, (
                (bounds.height - maxOf(bounds.bottomInset, nextImeBottom) -
                    bounds.topInset - 2f * edgePadPx()) / density - 18f
                ).coerceAtLeast(1f))
        } else {
            toolDialogBaseMaxHeightDp
        }
        val heightChanged = toolDialogMaxHeightDpFlow.value != nextMaxHeightDp
        if (heightChanged) {
            toolDialogMaxHeightDpFlow.value = nextMaxHeightDp
        }
        if (heightChanged || (imeChanged && dialogUsesImeLayout)) {
            updateToolDialogWindowPosition()
        }
    }

    private fun computeToolDialogOffset(dialogW: Float, dialogH: Float): Offset {
        val bounds = resolveScreenBounds()
        val pad = edgePadPx()
        val gapPx = 8f * density
        val minY = maxOf(bounds.topInset.toFloat(), toolbarMinYPx())
        val maxBottomY = (bounds.height - bounds.bottomInset - 4f * density)
            .coerceAtLeast(minY + 60f * density)
        val dialogUsesImeLayout = dialogUsesImeLayout(currentDialogType)
        if (toolDialogImeBottomPx > 0 && dialogUsesImeLayout) {
            val visibleBottom = (bounds.height - maxOf(bounds.bottomInset, toolDialogImeBottomPx) -
                4f * density).coerceAtLeast(minY)
            val maxDialogX = (bounds.width - dialogW - pad).coerceAtLeast(pad)
            val centeredX = ((bounds.width - dialogW) / 2f).coerceIn(pad, maxDialogX)
            val centeredY = (minY + (visibleBottom - minY - dialogH) / 2f)
                .coerceIn(minY, (visibleBottom - dialogH).coerceAtLeast(minY))
            return Offset(centeredX, centeredY)
        }
        val tParams = toolbarParams
        val barX = tParams?.x?.toFloat() ?: pad
        val barY = tParams?.y?.toFloat() ?: minY
        val barW = toolbarSize.width.toFloat().coerceAtLeast(1f)
        val barH = toolbarSize.height.toFloat().coerceAtLeast(1f)

        return computeConnectedDialogPosition(
            barX = barX,
            barY = barY,
            barW = barW,
            barH = barH,
            isVertical = isVerticalFlow.value,
            dialogW = dialogW,
            dialogH = dialogH,
            screenW = bounds.width.toFloat(),
            minY = minY,
            maxBottomY = maxBottomY,
            edgePadPx = pad,
            gapPx = gapPx
        )
    }

    private fun removeToolDialogWindow() {
        toolDialogContainer?.let { view ->
            pendingToolDialogImeUpdate?.let(view::removeCallbacks)
            pendingToolDialogImeUpdate = null
            runCatching { windowManager.removeViewImmediate(view) }
        }
        toolDialogOwner?.onDestroy()
        toolDialogContainer = null
        toolDialogParams = null
        toolDialogOwner = null
        toolDialogSize = IntSize.Zero
        toolDialogImeBottomPx = 0
        toolDialogMaxHeightDpFlow.value = toolDialogBaseMaxHeightDp
        currentDialogType = null
    }

    // -------------------------------------------------------------------------
    // Window 4: Draggable Edge-Snapping Eye-Hidden Floating Icon
    // -------------------------------------------------------------------------

    private fun showEyeHiddenBubbleWindow() {
        if (eyeBubbleView != null) return

        val bounds = resolveScreenBounds()
        val iconW = (92f * density).roundToInt()
        val iconH = (50f * density).roundToInt()
        val maxX = (bounds.width - iconW).coerceAtLeast(0)
        val minY = bounds.topInset
        val maxY = (bounds.height - bounds.bottomInset - iconH).coerceAtLeast(minY)

        val startX = (savedEyeBubbleX ?: maxX).coerceIn(0, maxX)
        val startY = (savedEyeBubbleY ?: (bounds.topInset + ((bounds.height - bounds.topInset - bounds.bottomInset) * 0.42f).roundToInt()))
            .coerceIn(minY, maxY)

        if (savedEyeBubbleX == null) {
            eyeBubbleEdgeSideFlow.value = EdgeSide.RIGHT
        }

        val params = WindowManager.LayoutParams(
            iconW,
            iconH,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        pendingEyeX = startX
        pendingEyeY = startY

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    val edgeSide by eyeBubbleEdgeSideFlow.collectAsState()
                    FloatingEyeHiddenIcon(
                        edgeSide = edgeSide,
                        onTapRestore = { openToolbar() },
                        onDragStart = {
                            eyeBubbleSnapAnimator?.cancel()
                            eyeBubbleEdgeSideFlow.value = EdgeSide.NONE
                        },
                        onDragBy = { dx, dy -> updateEyeBubbleDrag(dx, dy) },
                        onDragEnd = { snapEyeBubblePosition() }
                    )
                }
            }
        }

        owner.onCreate()
        eyeBubbleOwner = owner
        eyeBubbleParams = params
        eyeBubbleView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun updateEyeBubbleDrag(dx: Float, dy: Float) {
        val view = eyeBubbleView ?: return
        val bounds = resolveScreenBounds()
        val viewW = view.width.takeIf { it > 0 } ?: (92f * density).roundToInt()
        val viewH = view.height.takeIf { it > 0 } ?: (50f * density).roundToInt()
        val maxX = (bounds.width - viewW).coerceAtLeast(0)
        val minY = bounds.topInset
        val maxY = (bounds.height - bounds.bottomInset - viewH).coerceAtLeast(minY)

        pendingEyeX = (pendingEyeX + dx.roundToInt()).coerceIn(0, maxX)
        pendingEyeY = (pendingEyeY + dy.roundToInt()).coerceIn(minY, maxY)
        if (!eyeFrameScheduled) {
            eyeFrameScheduled = true
            choreographer.postFrameCallback(eyeBubbleVsyncCallback)
        }
    }

    private fun snapEyeBubblePosition() {
        val params = eyeBubbleParams ?: return
        val view = eyeBubbleView ?: return

        if (eyeFrameScheduled) {
            choreographer.removeFrameCallback(eyeBubbleVsyncCallback)
            eyeFrameScheduled = false
            params.x = pendingEyeX
            params.y = pendingEyeY
            runCatching { windowManager.updateViewLayout(view, params) }
        }

        val bounds = resolveScreenBounds()
        val viewW = view.width.takeIf { it > 0 } ?: (92f * density).roundToInt()
        val maxX = (bounds.width - viewW).coerceAtLeast(0)
        val snapGapPx = (16f * density).roundToInt()

        val distLeft = params.x
        val distRight = (maxX - params.x).coerceAtLeast(0)

        val targetEdge: EdgeSide
        val targetX: Int
        when {
            distLeft <= snapGapPx -> {
                targetEdge = EdgeSide.LEFT
                targetX = 0
            }
            distRight <= snapGapPx -> {
                targetEdge = EdgeSide.RIGHT
                targetX = maxX
            }
            else -> {
                targetEdge = EdgeSide.NONE
                targetX = params.x
            }
        }

        savedEyeBubbleY = params.y
        if (targetEdge == EdgeSide.NONE) {
            savedEyeBubbleX = targetX
            eyeBubbleEdgeSideFlow.value = EdgeSide.NONE
            return
        }

        eyeBubbleSnapAnimator?.cancel()
        eyeBubbleSnapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 185L
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { anim ->
                val curView = eyeBubbleView ?: return@addUpdateListener
                val curParams = eyeBubbleParams ?: return@addUpdateListener
                val v = anim.animatedValue as Int
                if (curParams.x != v) {
                    curParams.x = v
                    pendingEyeX = v
                    runCatching { windowManager.updateViewLayout(curView, curParams) }
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    savedEyeBubbleX = targetX
                    eyeBubbleEdgeSideFlow.value = targetEdge
                }
            })
            start()
        }
    }

    private fun removeEyeHiddenBubbleWindow() {
        eyeBubbleSnapAnimator?.cancel()
        eyeBubbleSnapAnimator = null
        if (eyeFrameScheduled) {
            choreographer.removeFrameCallback(eyeBubbleVsyncCallback)
            eyeFrameScheduled = false
        }
        eyeBubbleView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        eyeBubbleOwner?.onDestroy()
        eyeBubbleView = null
        eyeBubbleParams = null
        eyeBubbleOwner = null
    }

    // -------------------------------------------------------------------------
    // Window 5: Selection Action Pill Bar & Focus Mode Exit Pill
    // -------------------------------------------------------------------------

    private fun syncAuxFloatingWindow() {
        val activeSession = sessionMode == AnnotationSessionMode.TOOLBAR_VISIBLE ||
            sessionMode == AnnotationSessionMode.TOOLBAR_HIDDEN_CANVAS_ACTIVE
        val st = engineController.state.value
        val shouldShow = activeSession && (st.isFocusMode || st.hasSelection)

        if (!shouldShow) {
            removeAuxFloatingWindow()
            return
        }
        if (auxFloatingContainer != null) {
            auxFloatingContainer?.visibility = if (isChromeHiddenForCaptureFlow.value) View.INVISIBLE else View.VISIBLE
            return
        }

        val bounds = resolveScreenBounds()
        val topOffset = (bounds.topInset + (10f * density).roundToInt()).coerceAtLeast((14f * density).roundToInt())

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = topOffset
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val owner = OverlayLifecycleOwner()
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    val uiState by engineController.state.collectAsState()
                    if (uiState.isFocusMode) {
                        PixelSurfaceBox(
                            modifier = Modifier
                                .height(36.dp)
                                .clickable(role = Role.Button) { engineController.exitFocusMode() }
                                .testTag("focus_mode_exit_pill"),
                            fillTop = Color(0xEE2B1E0B),
                            fillBottom = Color(0xEE150D04),
                            borderTopColor = RetroGoldCream,
                            borderBottomColor = RetroGoldInner,
                            borderWidth = 1.6.dp,
                            stepSize = 2.dp,
                            cornerSteps = 2,
                            bottomLipColor = RetroGoldLip
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "FOCUS MODE",
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = RetroAmberBright
                                    )
                                )
                                Text(
                                    text = "• Exit",
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = RetroTextCream
                                    )
                                )
                            }
                        }
                    } else if (uiState.hasSelection) {
                        SelectionActionPillBar(
                            canEdit = uiState.selectedBlockId != null || uiState.selectedTextId != null,
                            canColor = uiState.selectedStrokeIds.isNotEmpty() ||
                                uiState.selectedTapeIds.isNotEmpty() ||
                                uiState.selectedTextId != null ||
                                uiState.selectedBlockId != null,
                            onEdit = { engineController.editSelectedItem() },
                            onColor = {
                                engineController.openDialog(AnnotationToolDialogType.COLOR_PICKER)
                            },
                            onCopy = { engineController.copySelection() },
                            onDuplicate = { engineController.duplicateSelection() },
                            onFlipH = { engineController.transformSelection(flipX = true) },
                            onFlipV = { engineController.transformSelection(flipY = true) },
                            onRotate = { engineController.transformSelection(rotation = 15f) },
                            onScaleUp = { engineController.transformSelection(scale = 1.15f) },
                            onScaleDown = { engineController.transformSelection(scale = 1f / 1.15f) },
                            onDelete = { engineController.deleteSelection() },
                            onDone = { engineController.clearSelection() },
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }

        val container = AuxFloatingBarContainer(
            context = context,
            onDirectStylusEvent = { ev -> stylusController?.onMotionEvent(ev) }
        ).apply {
            visibility = if (isChromeHiddenForCaptureFlow.value) View.INVISIBLE else View.VISIBLE
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        owner.onCreate()
        auxFloatingOwner = owner
        auxFloatingParams = params
        auxFloatingContainer = container
        runCatching { windowManager.addView(container, params) }
    }

    private fun removeAuxFloatingWindow() {
        auxFloatingContainer?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        auxFloatingOwner?.onDestroy()
        auxFloatingContainer = null
        auxFloatingParams = null
        auxFloatingOwner = null
    }

    private fun placeClockWidget(config: ClockWidgetConfig) {
        if (config.mode == ClockWidgetMode.COUNTDOWN && config.durationMillis <= 0L) return
        val bounds = resolveScreenBounds()
        val width = (230f * density).roundToInt()
        val height = (112f * density).roundToInt()
        createClockWidget(
            config = config,
            x = ((bounds.width - width) / 2).coerceAtLeast(0),
            y = ((bounds.height - height) / 2).coerceAtLeast(0)
        )
        startClockWidget()
        engineController.closeDialog()
    }

    private fun beginClockWidgetDrag(config: ClockWidgetConfig, pointer: Offset) {
        if (config.mode == ClockWidgetMode.COUNTDOWN && config.durationMillis <= 0L) return
        val dialogParams = toolDialogParams ?: return
        val dialog = toolDialogContainer ?: return
        val width = (230f * density).roundToInt()
        val height = (112f * density).roundToInt()
        createClockWidget(
            config = config,
            x = dialogParams.x + pointer.x.roundToInt() - width / 2,
            y = dialogParams.y + pointer.y.roundToInt() - height / 2
        )
        dialog.alpha = 0f
        clockWidgetDragStartedFromDialog = true
    }

    private fun moveClockWidgetDrag(delta: Offset) {
        val params = clockWidgetParams ?: return
        val view = clockWidgetView ?: return
        val bounds = resolveScreenBounds()
        val width = view.width.takeIf { it > 0 } ?: (230f * density).roundToInt()
        val height = view.height.takeIf { it > 0 } ?: (112f * density).roundToInt()
        params.x = (params.x + delta.x.roundToInt()).coerceIn(0, (bounds.width - width).coerceAtLeast(0))
        params.y = (params.y + delta.y.roundToInt()).coerceIn(0, (bounds.height - height).coerceAtLeast(0))
        windowManager.updateViewLayout(view, params)
    }

    private fun finishClockWidgetDrag() {
        if (!clockWidgetDragStartedFromDialog) return
        clockWidgetDragStartedFromDialog = false
        startClockWidget()
        engineController.closeDialog()
    }

    private fun createClockWidget(config: ClockWidgetConfig, x: Int, y: Int) {
        removeClockWidgetWindow()
        clockWidgetSessionFlow.value = ClockWidgetSession(config)
        val owner = OverlayLifecycleOwner()
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val session by clockWidgetSessionFlow.collectAsState()
                session?.let { current ->
                    FloatingClockWidget(
                        session = current,
                        onToggle = { toggleClockWidget() },
                        onReset = { resetClockWidget() },
                        onClose = { removeClockWidgetWindow() },
                        onCountdownFinished = { finishCountdownClockWidget() },
                        onDragBy = ::moveClockWidgetDrag
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val bounds = resolveScreenBounds()
            val width = (230f * density).roundToInt()
            val height = (112f * density).roundToInt()
            this.x = x.coerceIn(0, (bounds.width - width).coerceAtLeast(0))
            this.y = y.coerceIn(0, (bounds.height - height).coerceAtLeast(0))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        owner.onCreate()
        clockWidgetOwner = owner
        clockWidgetView = composeView
        clockWidgetParams = params
        windowManager.addView(composeView, params)
    }

    private fun startClockWidget() {
        updateClockWidgetSession { session ->
            if (session.isRunning) session
            else session.copy(runStartedAtElapsedRealtime = SystemClock.elapsedRealtime())
        }
    }

    private fun toggleClockWidget() {
        updateClockWidgetSession { session ->
            if (session.isRunning) {
                val elapsed = session.elapsedBeforeCurrentRun +
                    (SystemClock.elapsedRealtime() - session.runStartedAtElapsedRealtime!!).coerceAtLeast(0L)
                session.copy(elapsedBeforeCurrentRun = elapsed, runStartedAtElapsedRealtime = null)
            } else if (
                session.config.mode == ClockWidgetMode.COUNTDOWN &&
                session.elapsedBeforeCurrentRun >= session.config.durationMillis
            ) {
                session
            } else {
                session.copy(runStartedAtElapsedRealtime = SystemClock.elapsedRealtime())
            }
        }
    }

    private fun resetClockWidget() {
        updateClockWidgetSession { session ->
            session.copy(
                elapsedBeforeCurrentRun = 0L,
                runStartedAtElapsedRealtime = if (session.isRunning) {
                    SystemClock.elapsedRealtime()
                } else {
                    null
                }
            )
        }
    }

    private fun finishCountdownClockWidget() {
        updateClockWidgetSession { session ->
            session.copy(
                elapsedBeforeCurrentRun = session.config.durationMillis,
                runStartedAtElapsedRealtime = null
            )
        }
    }

    private inline fun updateClockWidgetSession(update: (ClockWidgetSession) -> ClockWidgetSession) {
        clockWidgetSessionFlow.value?.let { clockWidgetSessionFlow.value = update(it) }
    }

    private fun removeClockWidgetWindow() {
        clockWidgetView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        clockWidgetOwner?.onDestroy()
        clockWidgetSessionFlow.value = null
        clockWidgetView = null
        clockWidgetParams = null
        clockWidgetOwner = null
        if (clockWidgetDragStartedFromDialog) {
            clockWidgetDragStartedFromDialog = false
            toolDialogContainer?.alpha = 1f
        }
    }

    // -------------------------------------------------------------------------
    // Stylus Hit-Testing & Event Forwarding Helpers
    // -------------------------------------------------------------------------

    private fun hitTestChromeTarget(screenX: Float, screenY: Float): StylusTarget {
        if (toolDialogContainer != null && isPointInsideView(toolDialogContainer, screenX, screenY)) {
            return StylusTarget.TOOL_DIALOG
        }
        if (auxFloatingContainer != null && isPointInsideView(auxFloatingContainer, screenX, screenY)) {
            return StylusTarget.AUX_BAR
        }
        if (toolbarContainer != null && isPointInsideView(toolbarContainer, screenX, screenY)) {
            return StylusTarget.TOOLBAR
        }
        if (sessionMode == AnnotationSessionMode.TOOLBAR_HIDDEN_CANVAS_ACTIVE) {
            val orb = mainOrbViewProvider()
            if (isPointInsideView(orb, screenX, screenY)) {
                return StylusTarget.MAIN_ORB
            }
        }
        return StylusTarget.CANVAS
    }

    private fun isPointInsideView(view: View?, screenX: Float, screenY: Float): Boolean {
        if (view == null || view.visibility != View.VISIBLE || view.width <= 0 || view.height <= 0) {
            return false
        }
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        val left = loc[0].toFloat()
        val top = loc[1].toFloat()
        return screenX >= left && screenX <= left + view.width &&
            screenY >= top && screenY <= top + view.height
    }

    private fun dispatchForwardedStylusTouch(target: View, rawEvent: MotionEvent) {
        val loc = IntArray(2)
        target.getLocationOnScreen(loc)
        val copy = MotionEvent.obtain(rawEvent)
        copy.offsetLocation(-loc[0].toFloat(), -loc[1].toFloat())
        try {
            when (target) {
                is ToolbarWindowContainer -> {
                    target.forwardedScreenRawX = rawEvent.x
                    target.forwardedScreenRawY = rawEvent.y
                    target.isDispatchingForwardedStylus = true
                    target.dispatchTouchEvent(copy)
                    target.isDispatchingForwardedStylus = false
                }
                is ToolDialogWindowContainer -> {
                    target.isDispatchingForwardedStylus = true
                    target.dispatchTouchEvent(copy)
                    target.isDispatchingForwardedStylus = false
                }
                is AuxFloatingBarContainer -> {
                    target.isDispatchingForwardedStylus = true
                    target.dispatchTouchEvent(copy)
                    target.isDispatchingForwardedStylus = false
                }
                else -> target.dispatchTouchEvent(copy)
            }
        } finally {
            copy.recycle()
        }
    }

    private fun dispatchForwardedStylusHover(target: View, rawEvent: MotionEvent) {
        val loc = IntArray(2)
        target.getLocationOnScreen(loc)
        val copy = MotionEvent.obtain(rawEvent)
        copy.offsetLocation(-loc[0].toFloat(), -loc[1].toFloat())
        try {
            when (target) {
                is ToolbarWindowContainer -> {
                    target.isDispatchingForwardedStylus = true
                    target.dispatchGenericMotionEvent(copy)
                    target.isDispatchingForwardedStylus = false
                }
                is ToolDialogWindowContainer -> {
                    target.isDispatchingForwardedStylus = true
                    target.dispatchGenericMotionEvent(copy)
                    target.isDispatchingForwardedStylus = false
                }
                is AuxFloatingBarContainer -> {
                    target.isDispatchingForwardedStylus = true
                    target.dispatchGenericMotionEvent(copy)
                    target.isDispatchingForwardedStylus = false
                }
                else -> target.dispatchGenericMotionEvent(copy)
            }
        } finally {
            copy.recycle()
        }
    }

    private fun persistCurrentToolbarState() {
        val params = toolbarParams ?: return
        savedToolbarState = SavedToolbarState(
            xPx = params.x.toFloat(),
            yPx = params.y.toFloat(),
            isVertical = isVerticalFlow.value,
            dockEdge = dockEdgeFlow.value,
            showStylusPointerOverlay = showStylusPointerOverlayFlow.value
        )
    }

    private fun edgePadPx(): Float = 8f * density

    private fun toolbarMinYPx(): Float = 4f * density

    private fun toolbarMaxBottomYPx(bounds: ScreenBounds): Float =
        (bounds.height - 4f * density).coerceAtLeast(toolbarMinYPx() + 60f)

    private fun resolveScreenBounds(): ScreenBounds {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return ScreenBounds(
                width = bounds.width(),
                height = bounds.height(),
                topInset = insets.top,
                bottomInset = insets.bottom
            )
        }
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(dm)
        val statusBarEstimate = (28f * density).roundToInt()
        val navBarEstimate = (48f * density).roundToInt()
        return ScreenBounds(dm.widthPixels, dm.heightPixels, statusBarEstimate, navBarEstimate)
    }

    private companion object {
        const val TOOL_DIALOG_IME_UPDATE_DEBOUNCE_MS = 140L
    }
}
