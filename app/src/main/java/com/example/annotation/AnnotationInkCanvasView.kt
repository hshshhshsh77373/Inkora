package com.example.annotation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Hardware-accelerated 120fps native Android View rendering Folio's Jetpack Ink & NaturalMedia
 * brush engine, shapes, sticky notes, texts, stickers, images, ruler, lasso selection, eraser,
 * and fading laser pointer with ZERO Compose recomposition per stylus sample.
 */
class AnnotationInkCanvasView(
    context: Context,
    private val controller: AnnotationEngineController
) : View(context) {

    private enum class ActiveGesture {
        NONE,
        PEN,
        TAPE,
        ERASER_SWEEP,
        ERASER_LASSO,
        LASER,
        SHAPE,
        FREE_POLYGON,
        LASSO_SELECT,
        SELECTION_DRAG,
        SELECTION_RESIZE,
        SELECTION_ROTATE,
        PAN,
        RULER_MOVE,
        RULER_ROTATE,
        RULER_TRANSFORM
    }

    private val inkEngine = JetpackInkEngine()
    private val penButtons = PenButtonTracker()
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val pxPerCm = context.resources.displayMetrics.xdpi / 2.54f
    private var pinchZoomActive = false
    private val scaleGestureDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                val canZoom = controller.state.value.activeTool == AnnotationTool.PAN &&
                    gesture != ActiveGesture.RULER_MOVE &&
                    gesture != ActiveGesture.RULER_ROTATE &&
                    gesture != ActiveGesture.RULER_TRANSFORM
                pinchZoomActive = canZoom
                return canZoom
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!pinchZoomActive) return false
                controller.zoomAround(detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                pinchZoomActive = false
            }
        }
    )

    private var gesture: ActiveGesture = ActiveGesture.NONE
    private var activeBrush: BrushStyle? = null
    private var activeStrokeStartMs: Long = 0L
    private var activeLivePoints = mutableListOf<InkPoint>()
    private var lastSampleX = 0f
    private var lastSampleY = 0f
    private var lastSampleMs = 0L
    private var rulerSnapSide: Int? = null
    private var snappedLineStart: InkPoint? = null
    private var snappedToLine: Boolean = false
    private val activeTapePoints = mutableListOf<InkPoint>()
    private var tapePreview: InkTape? = null

    // Erase state
    private var eraseBeforeSnapshot: AnnotationSnapshot? = null
    private var eraseLastNorm: Offset? = null
    private var eraseCursorX = -1f
    private var eraseCursorY = -1f
    private var eraseCursorVisible = false
    private val eraserLassoPoints = mutableListOf<Offset>()

    // Shape state
    private var shapeStartNorm: Offset? = null
    private var shapePreviewStroke: InkStroke? = null
    private val freePolygonPoints = mutableListOf<Offset>()
    private var freePolygonLastTapAt = Long.MIN_VALUE / 2

    // Lasso & selection drag state
    private val lassoPoints = mutableListOf<Offset>()
    private var dragBeforeSnapshot: AnnotationSnapshot? = null
    private var dragDownScreenX = 0f
    private var dragDownScreenY = 0f
    private var dragLastScreenX = 0f
    private var dragLastScreenY = 0f
    private var selectionTransformHandle = -1
    private var selectionTransformBounds = RectF()
    private var selectionTransformStart = Offset.Zero
    private var selectionTransformPivot = Offset.Zero
    private var selectionTransformStartAngle = 0f
    private var tapCandidateBlockId: String? = null
    private var tapCandidateTextId: String? = null

    // Ruler drag state
    private var rulerDragOffsetX = 0f
    private var rulerDragOffsetY = 0f
    private var rulerRotateHandleSide = 1f
    private var rulerStartAngle = 0f
    private var rulerStartFingerAngle = 0f
    private var rulerStartCenter = Offset.Zero
    private var rulerStartCentroid = Offset.Zero
    private var rulerFingerInteraction = false

    // Laser marks
    private val laserMarks = mutableListOf<LaserMark>()
    private var activeLaserMark: LaserMark? = null
    private var lastLaserActivityAt = 0L

    // Chrome hidden flag for clean screenshot capture (hides selection box, eraser cursor, ruler handles if needed)
    var isCaptureMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    // Hold-to-straighten runnable
    private val holdSnapRunnable = Runnable {
        val ui = controller.state.value
        if (gesture != ActiveGesture.PEN || !ui.holdToSnapShape || snappedToLine) return@Runnable
        val brush = activeBrush ?: return@Runnable
        if (activeLivePoints.size < 6 || width <= 0 || height <= 0) return@Runnable
        val first = activeLivePoints.first()
        val last = activeLivePoints.last()
        val distPx = hypot((last.x - first.x) * width, (last.y - first.y) * height)
        if (distPx < 28f * density) return@Runnable

        snappedToLine = true
        snappedLineStart = first
        rebuildStraightLiveLine(first, last, brush)
        postInvalidateOnAnimation()
    }

    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val overlayPath = Path()
    private val selectionRect = RectF()

    init {
        setWillNotDraw(false)
        controller.onCanvasInvalidated = { postInvalidateOnAnimation() }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(holdSnapRunnable)
        inkEngine.release()
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val ui = controller.state.value
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS ||
            event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        if (!isStylus && ui.fingerInputBlocked) return true
        if (!isStylus && !ui.fingerDraws && ui.activeTool != AnnotationTool.PAN) {
            if (isRulerFingerInteraction(event)) {
                return handleCanvasMotionEvent(event, fromGlobalStylus = false)
            }
            return false
        }
        return handleCanvasMotionEvent(event, fromGlobalStylus = isStylus)
    }

    private fun isRulerFingerInteraction(event: MotionEvent): Boolean {
        if (rulerFingerInteraction) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                rulerFingerInteraction = false
            }
            return true
        }
        if (!controller.ruler.visible || event.actionMasked != MotionEvent.ACTION_DOWN) return false
        if (!controller.ruler.initialized) {
            controller.ruler.placeDefault(width, height, density)
        }
        val x = event.x
        val y = event.y
        val tolerance = 22f * density
        val onRuler = controller.ruler.hitButton(x, y, tolerance) != null ||
            controller.ruler.hitHandle(x, y, controller.ruler.handleDistance(width, height), tolerance) != null ||
            controller.ruler.bodyContains(x, y)
        rulerFingerInteraction = onRuler
        return onRuler
    }

    private fun rulerSnapSideAt(x: Float, y: Float): Int? {
        if (!controller.ruler.visible) return null
        if (!controller.ruler.initialized) {
            controller.ruler.placeDefault(width, height, density)
        }
        return controller.ruler.snapSideAt(x, y, 24f * density)
    }

    private fun drawingNorm(x: Float, y: Float, ui: AnnotationUiState, w: Float, h: Float): Offset {
        val side = rulerSnapSide?.takeIf { controller.ruler.visible }
        val point = side?.let { controller.ruler.projectToEdge(x, y, it) }
        return screenToNorm(point?.x ?: x, point?.y ?: y, ui, w, h)
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS ||
            event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        if (isStylus) {
            handleCanvasHoverEvent(event)
            return true
        }
        return super.onHoverEvent(event)
    }

    fun handleCanvasHoverEvent(event: MotionEvent) {
        val ui = controller.state.value
        penButtons.update(event, ui.penButtonSettings)?.let { action ->
            controller.handlePenClickAction(action)
        }
        val isTailEraser = event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        val showEraser = (ui.activeTool == AnnotationTool.ERASER || isTailEraser) &&
            event.actionMasked != MotionEvent.ACTION_HOVER_EXIT
        eraseCursorVisible = showEraser
        if (showEraser) {
            eraseCursorX = event.x
            eraseCursorY = event.y
        }
        postInvalidateOnAnimation()
    }

    fun handleCanvasMotionEvent(event: MotionEvent, fromGlobalStylus: Boolean): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 1f || h <= 1f) return false

        val ui = controller.state.value
        val action = event.actionMasked

        if (fromGlobalStylus) {
            penButtons.update(event, ui.penButtonSettings)?.let { clickAction ->
                controller.handlePenClickAction(clickAction)
            }
        }

        if (!fromGlobalStylus && ui.activeTool == AnnotationTool.PAN &&
            gesture != ActiveGesture.RULER_MOVE &&
            gesture != ActiveGesture.RULER_ROTATE &&
            gesture != ActiveGesture.RULER_TRANSFORM
        ) {
            scaleGestureDetector.onTouchEvent(event)
        }
        if (pinchZoomActive) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                pinchZoomActive = false
                gesture = ActiveGesture.NONE
            }
            return true
        }

        val sx = event.x
        val sy = event.y
        val norm = screenToNorm(sx, sy, ui, w, h)

        when (action) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (gesture == ActiveGesture.RULER_MOVE && event.pointerCount == 2) {
                    rulerStartAngle = controller.ruler.angle
                    rulerStartCenter = Offset(controller.ruler.cx, controller.ruler.cy)
                    rulerStartFingerAngle = RulerRenderer.angleBetween(
                        event.getX(0), event.getY(0), event.getX(1), event.getY(1)
                    )
                    rulerStartCentroid = Offset(
                        (event.getX(0) + event.getX(1)) / 2f,
                        (event.getY(0) + event.getY(1)) / 2f
                    )
                    gesture = ActiveGesture.RULER_TRANSFORM
                }
                return true
            }
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(holdSnapRunnable)
                snappedToLine = false
                snappedLineStart = null
                rulerSnapSide = null
                tapCandidateBlockId = null
                tapCandidateTextId = null

                // 1. Check Ruler interaction first when ruler is visible
                if (controller.ruler.visible) {
                    if (!controller.ruler.initialized) {
                        controller.ruler.placeDefault(width, height, density)
                    }
                    if (!fromGlobalStylus) {
                        val tol = 22f * density
                        val hitBtn = controller.ruler.hitButton(sx, sy, tol)
                        if (hitBtn != null) {
                            when (hitBtn) {
                                RulerButton.LockPosition -> controller.ruler.lockPosition = !controller.ruler.lockPosition
                                RulerButton.LockAngle -> controller.ruler.lockAngle = !controller.ruler.lockAngle
                            }
                            gesture = ActiveGesture.NONE
                            postInvalidateOnAnimation()
                            return true
                        }
                        val handleIdx = controller.ruler.hitHandle(
                            sx,
                            sy,
                            controller.ruler.handleDistance(width, height),
                            tol
                        )
                        if (handleIdx != null) {
                            if (!controller.ruler.lockAngle) {
                                gesture = ActiveGesture.RULER_ROTATE
                                rulerRotateHandleSide = if (handleIdx == 0) 1f else -1f
                            }
                            return true
                        }
                        if (controller.ruler.bodyContains(sx, sy)) {
                            if (!controller.ruler.lockPosition) {
                                gesture = ActiveGesture.RULER_MOVE
                                rulerDragOffsetX = sx - controller.ruler.cx
                                rulerDragOffsetY = sy - controller.ruler.cy
                            }
                            return true
                        }
                    }
                }

                // 2. Determine effective tool (respecting hardware tail eraser & barrel hold action)
                val isTailEraser = event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
                val holdAction = if (fromGlobalStylus) penButtons.holdAt(event, ui.penButtonSettings) else PenHoldAction.None
                val effectiveTool = when {
                    isTailEraser -> AnnotationTool.ERASER
                    holdAction == PenHoldAction.Erase -> AnnotationTool.ERASER
                    holdAction == PenHoldAction.Lasso -> AnnotationTool.LASSO
                    else -> ui.activeTool
                }

                if (freePolygonPoints.isNotEmpty() &&
                    (effectiveTool != AnnotationTool.SHAPE || ui.shapeKind != ShapeKind.FreePolygon)
                ) {
                    finishFreePolygonDraft()
                }

                if (effectiveTool in setOf(
                        AnnotationTool.PEN,
                        AnnotationTool.SPEED,
                        AnnotationTool.TAPER,
                        AnnotationTool.TAPE,
                        AnnotationTool.SHAPE,
                        AnnotationTool.LASSO
                    ) &&
                    ui.hasSelection && beginSelectionTransform(sx, sy, ui, w, h)
                ) {
                    return true
                }

                // 3. Dispatch by effective tool
                when (effectiveTool) {
                    AnnotationTool.PAN -> {
                        gesture = ActiveGesture.PAN
                        dragLastScreenX = sx
                        dragLastScreenY = sy
                    }
                    AnnotationTool.LASER -> {
                        gesture = ActiveGesture.LASER
                        recordLaserActivity(event.eventTime)
                        val mark = LaserMark(ui.laserColor, ui.laserMode).apply {
                            points += Offset(sx, sy)
                        }
                        activeLaserMark = mark
                        laserMarks += mark
                        postInvalidateOnAnimation()
                    }
                    AnnotationTool.FILL -> {
                        gesture = ActiveGesture.NONE
                        controller.toggleFillAt(norm.x, norm.y)
                    }
                    AnnotationTool.TAPE -> {
                        if (controller.toggleTapeAt(norm.x, norm.y, w, h, density, ui.zoom)) {
                            gesture = ActiveGesture.NONE
                            postInvalidateOnAnimation()
                        } else {
                            activeTapePoints.clear()
                            activeTapePoints += InkPoint(norm.x, norm.y, elapsedMillis = 0L)
                            tapePreview = InkTape(points = activeTapePoints.toList(), style = ui.tapeStyle)
                            gesture = ActiveGesture.TAPE
                            postInvalidateOnAnimation()
                        }
                    }
                    AnnotationTool.ERASER -> {
                        eraseBeforeSnapshot = controller.currentSnapshot
                        eraseCursorVisible = true
                        eraseCursorX = sx
                        eraseCursorY = sy
                        if (ui.eraserMode == EraserMode.Lasso && !isTailEraser) {
                            gesture = ActiveGesture.ERASER_LASSO
                            eraserLassoPoints.clear()
                            eraserLassoPoints += norm
                        } else {
                            gesture = ActiveGesture.ERASER_SWEEP
                            eraseLastNorm = norm
                            performEraseStep(norm, norm, ui, w, h)
                        }
                        postInvalidateOnAnimation()
                    }
                    AnnotationTool.SHAPE -> {
                        rulerSnapSide = rulerSnapSideAt(sx, sy)
                        val start = drawingNorm(sx, sy, ui, w, h)
                        if (ui.shapeKind == ShapeKind.FreePolygon) {
                            gesture = ActiveGesture.FREE_POLYGON
                            shapePreviewStroke = buildFreePolygonPreview(start, ui)
                        } else {
                            gesture = ActiveGesture.SHAPE
                            shapeStartNorm = start
                            shapePreviewStroke = buildShapeStroke(start, start, ui, w, h)
                        }
                        postInvalidateOnAnimation()
                    }
                    AnnotationTool.LASSO -> {
                        dragDownScreenX = sx
                        dragDownScreenY = sy
                        dragLastScreenX = sx
                        dragLastScreenY = sy
                        // Hit existing selection bounding box first -> drag move
                        if (ui.hasSelection && isPointInSelectionBounds(norm, ui)) {
                            gesture = ActiveGesture.SELECTION_DRAG
                            dragBeforeSnapshot = controller.currentSnapshot
                            tapCandidateBlockId = ui.selectedBlockId
                            tapCandidateTextId = ui.selectedTextId
                            return true
                        }
                        // Hit a sticky note / text / image directly -> select & drag (or tap to edit)
                        val hitBlock = hitTestBlock(norm)
                        if (hitBlock != null) {
                            controller.setSelection(blockId = hitBlock.id)
                            gesture = ActiveGesture.SELECTION_DRAG
                            dragBeforeSnapshot = controller.currentSnapshot
                            tapCandidateBlockId = hitBlock.id
                            return true
                        }
                        val hitText = hitTestText(norm, w, h)
                        if (hitText != null) {
                            controller.setSelection(textId = hitText.id)
                            gesture = ActiveGesture.SELECTION_DRAG
                            dragBeforeSnapshot = controller.currentSnapshot
                            tapCandidateTextId = hitText.id
                            return true
                        }
                        val hitImage = hitTestImage(norm)
                        if (hitImage != null) {
                            controller.setSelection(imageId = hitImage.id)
                            gesture = ActiveGesture.SELECTION_DRAG
                            dragBeforeSnapshot = controller.currentSnapshot
                            return true
                        }
                        val hitTape = controller.currentSnapshot.tapes.lastOrNull { tape ->
                            InkTapeGeometry.contains(
                                tape, norm.x, norm.y, w, h, density, ui.zoom, reachDp = 4f
                            )
                        }
                        if (hitTape != null) {
                            controller.setSelection(tapeIds = setOf(hitTape.id))
                            gesture = ActiveGesture.SELECTION_DRAG
                            dragBeforeSnapshot = controller.currentSnapshot
                            return true
                        }
                        // Otherwise begin new lasso polygon/rect
                        controller.clearSelection()
                        gesture = ActiveGesture.LASSO_SELECT
                        lassoPoints.clear()
                        lassoPoints += norm
                        postInvalidateOnAnimation()
                    }
                    AnnotationTool.PEN,
                    AnnotationTool.SPEED,
                    AnnotationTool.TAPER -> {
                        // Quick check if tapping near ruler edge to snap stroke along straightedge
                        rulerSnapSide = rulerSnapSideAt(sx, sy)
                        val projected = rulerSnapSide?.let { controller.ruler.projectToEdge(sx, sy, it) }
                        val drawSx = projected?.x ?: sx
                        val drawSy = projected?.y ?: sy
                        val drawNorm = screenToNorm(drawSx, drawSy, ui, w, h)
                        val selectedBrush = ui.selectedBrush
                        val brush = selectedBrush.copy(
                            width = selectedBrush.widthAtZoom(ui.zoom),
                            speedStrength = if (effectiveTool == AnnotationTool.SPEED) {
                                if (selectedBrush.speedConfigured) selectedBrush.speedStrength
                                else BrushCatalog.DEFAULT_SPEED_STRENGTH
                            } else {
                                0f
                            },
                            effectSpeedEnabled = effectiveTool == AnnotationTool.SPEED,
                            effectPressureEnabled = if (effectiveTool == AnnotationTool.SPEED) {
                                selectedBrush.speedPressureEnabled
                            } else {
                                selectedBrush.taperPressureEnabled
                            },
                            effectPressureMinFactor = if (effectiveTool == AnnotationTool.SPEED) {
                                selectedBrush.speedPressureMinFactor
                            } else {
                                selectedBrush.taperPressureMinFactor
                            },
                            taperEnabled = effectiveTool == AnnotationTool.TAPER
                        )
                        activeBrush = brush
                        activeStrokeStartMs = event.eventTime
                        lastSampleX = drawSx
                        lastSampleY = drawSy
                        lastSampleMs = event.eventTime
                        activeLivePoints.clear()
                        inkEngine.clearLive()
                        val pressure = computeEffectivePressure(event, brush, ui, 0f)
                        val pt = InkPoint(drawNorm.x, drawNorm.y, pressure, 0L)
                        activeLivePoints += pt
                        if (!brush.taperEnabled && !brush.effectSpeedEnabled) {
                            inkEngine.append(pt, brush.forInkRendering(), w, h)
                        }
                        gesture = ActiveGesture.PEN
                        if (ui.holdToSnapShape && rulerSnapSide == null) {
                            handler.postDelayed(holdSnapRunnable, HOLD_SNAP_MS)
                        }
                        postInvalidateOnAnimation()
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                when (gesture) {
                    ActiveGesture.RULER_MOVE -> {
                        controller.ruler.cx = sx - rulerDragOffsetX
                        controller.ruler.cy = sy - rulerDragOffsetY
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.RULER_ROTATE -> {
                        val rawAngle = RulerRenderer.angleBetween(controller.ruler.cx, controller.ruler.cy, sx, sy) +
                            if (rulerRotateHandleSide < 0f) Math.PI.toFloat() else 0f
                        controller.ruler.angle = Ruler.snapToAxes(rawAngle)
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.RULER_TRANSFORM -> {
                        if (event.pointerCount >= 2) {
                            if (!controller.ruler.lockAngle) {
                                val fingerAngle = RulerRenderer.angleBetween(
                                    event.getX(0), event.getY(0), event.getX(1), event.getY(1)
                                )
                                controller.ruler.angle = Ruler.snapToAxes(
                                    rulerStartAngle + fingerAngle - rulerStartFingerAngle
                                )
                            }
                            if (!controller.ruler.lockPosition) {
                                val centroidX = (event.getX(0) + event.getX(1)) / 2f
                                val centroidY = (event.getY(0) + event.getY(1)) / 2f
                                controller.ruler.cx = rulerStartCenter.x + centroidX - rulerStartCentroid.x
                                controller.ruler.cy = rulerStartCenter.y + centroidY - rulerStartCentroid.y
                            }
                            postInvalidateOnAnimation()
                        }
                    }
                    ActiveGesture.PAN -> {
                        controller.panBy(sx - dragLastScreenX, sy - dragLastScreenY)
                        dragLastScreenX = sx
                        dragLastScreenY = sy
                    }
                    ActiveGesture.LASER -> {
                        recordLaserActivity(event.eventTime)
                        activeLaserMark?.let { mark ->
                            if (mark.mode == LaserMode.Dot) {
                                mark.points.clear()
                                mark.points += Offset(sx, sy)
                            } else {
                                mark.points += Offset(sx, sy)
                            }
                        }
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.ERASER_SWEEP -> {
                        eraseCursorVisible = true
                        eraseCursorX = sx
                        eraseCursorY = sy
                        val prev = eraseLastNorm ?: norm
                        performEraseStep(prev, norm, ui, w, h)
                        eraseLastNorm = norm
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.ERASER_LASSO -> {
                        eraseCursorVisible = true
                        eraseCursorX = sx
                        eraseCursorY = sy
                        eraserLassoPoints += norm
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.SHAPE -> {
                        val start = shapeStartNorm ?: norm
                        shapePreviewStroke = buildShapeStroke(start, drawingNorm(sx, sy, ui, w, h), ui, w, h)
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.FREE_POLYGON -> {
                        shapePreviewStroke = buildFreePolygonPreview(drawingNorm(sx, sy, ui, w, h), ui)
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.LASSO_SELECT -> {
                        if (ui.lassoKind == LassoKind.Rectangle) {
                            val start = lassoPoints.firstOrNull() ?: norm
                            lassoPoints.clear()
                            lassoPoints += start
                            lassoPoints += Offset(norm.x, start.y)
                            lassoPoints += norm
                            lassoPoints += Offset(start.x, norm.y)
                        } else {
                            lassoPoints += norm
                        }
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.SELECTION_DRAG -> {
                        val dxNorm = (sx - dragLastScreenX) / (w * ui.zoom)
                        val dyNorm = (sy - dragLastScreenY) / (h * ui.zoom)
                        dragLastScreenX = sx
                        dragLastScreenY = sy
                        controller.translateSelectionLive(dxNorm, dyNorm)
                    }
                    ActiveGesture.SELECTION_RESIZE -> {
                        val point = Offset(norm.x * w, norm.y * h)
                        val dx = selectionTransformStart.x - selectionTransformPivot.x
                        val dy = selectionTransformStart.y - selectionTransformPivot.y
                        val sx0 = point.x - selectionTransformPivot.x
                        val sy0 = point.y - selectionTransformPivot.y
                        val scaleX: Float
                        val scaleY: Float
                        when (selectionTransformHandle) {
                            in 0..3 -> {
                                val denominator = dx * dx + dy * dy
                                val factor = ((sx0 * dx + sy0 * dy) / denominator.coerceAtLeast(1f)).coerceIn(0.05f, 20f)
                                scaleX = factor
                                scaleY = factor
                            }
                            4, 5 -> {
                                scaleX = (sx0 / dx).coerceIn(0.05f, 20f)
                                scaleY = 1f
                            }
                            else -> {
                                scaleX = 1f
                                scaleY = (sy0 / dy).coerceIn(0.05f, 20f)
                            }
                        }
                        dragBeforeSnapshot?.let { before ->
                            controller.transformSelectionLive(
                                before,
                                selectionTransformPivot.x,
                                selectionTransformPivot.y,
                                w,
                                h,
                                scaleX,
                                scaleY,
                                0f
                            )
                        }
                    }
                    ActiveGesture.SELECTION_ROTATE -> {
                        val point = Offset(norm.x * w, norm.y * h)
                        val angle = Math.toDegrees(
                            kotlin.math.atan2(
                                (point.y - selectionTransformPivot.y).toDouble(),
                                (point.x - selectionTransformPivot.x).toDouble()
                            )
                        ).toFloat()
                        val rotation = angle - selectionTransformStartAngle
                        dragBeforeSnapshot?.let { before ->
                            controller.transformSelectionLive(
                                before,
                                selectionTransformPivot.x,
                                selectionTransformPivot.y,
                                w,
                                h,
                                1f,
                                1f,
                                rotation
                            )
                        }
                    }
                    ActiveGesture.PEN -> {
                        val brush = activeBrush ?: return true
                        // Process historical high-frequency stylus samples for ultra-smooth 120Hz+ curves!
                        val histCount = event.historySize
                        for (i in 0 until histCount) {
                            val hx = event.getHistoricalX(i)
                            val hy = event.getHistoricalY(i)
                            val hTime = event.getHistoricalEventTime(i)
                            val hPress = event.getHistoricalPressure(i)
                            val hTilt = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, 0, i)
                            appendPenSample(hx, hy, hTime, hPress, hTilt, event, brush, ui, w, h)
                        }
                        appendPenSample(
                            sx, sy, event.eventTime, event.pressure,
                            event.getAxisValue(MotionEvent.AXIS_TILT), event, brush, ui, w, h
                        )
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.TAPE -> {
                        val style = ui.tapeStyle
                        val point = InkPoint(norm.x, norm.y, elapsedMillis = event.eventTime)
                        if (style.mode == TapeMode.FREEHAND) {
                            val last = activeTapePoints.lastOrNull()
                            if (last == null || hypot(
                                    (point.x - last.x) * w,
                                    (point.y - last.y) * h
                                ) * ui.zoom >= 3f * density
                            ) {
                                activeTapePoints += point
                            }
                        } else if (activeTapePoints.size == 1) {
                            activeTapePoints += point
                        } else {
                            activeTapePoints[activeTapePoints.lastIndex] = point
                        }
                        tapePreview = InkTape(points = activeTapePoints.toList(), style = style)
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.NONE -> Unit
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (gesture == ActiveGesture.RULER_TRANSFORM && event.pointerCount == 2) {
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    rulerDragOffsetX = controller.ruler.cx - event.getX(remaining)
                    rulerDragOffsetY = controller.ruler.cy - event.getY(remaining)
                    gesture = ActiveGesture.RULER_MOVE
                } else if (gesture == ActiveGesture.PAN && event.pointerCount > 1) {
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    dragLastScreenX = event.getX(remaining)
                    dragLastScreenY = event.getY(remaining)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(holdSnapRunnable)
                val cancelled = action == MotionEvent.ACTION_CANCEL
                when (gesture) {
                    ActiveGesture.TAPE -> {
                        val preview = tapePreview
                        val distance = activeTapePoints.zipWithNext().sumOf { (a, b) ->
                            hypot(
                                (b.x - a.x) * w.toDouble(),
                                (b.y - a.y) * h.toDouble()
                            )
                        } * ui.zoom
                        if (!cancelled && preview != null && distance >= 6f * density) {
                            controller.addTape(preview)
                        }
                        activeTapePoints.clear()
                        tapePreview = null
                    }
                    ActiveGesture.PEN -> {
                        val brush = activeBrush
                        if (!cancelled && brush != null && activeLivePoints.isNotEmpty()) {
                            val stroke = InkStroke(
                                brush = brush.name,
                                width = brush.width,
                                color = brush.color,
                                points = activeLivePoints.toList(),
                                engine = JetpackInkEngine.FORMAT,
                                texture = brush.texture,
                                grain = brush.grain,
                                angle = brush.angle,
                                variant = brush.variant,
                                neon = brush.name == "Pen" && brush.neon,
                                neonStrength = brush.neonStrength.coerceIn(0f, 1f),
                                speedStrength = brush.speedStrength,
                                speedEnabled = brush.effectSpeedEnabled,
                                speedSmoothing = brush.speedSmoothing,
                                speedTop = brush.speedTop,
                                pressureEnabled = brush.effectPressureEnabled,
                                pressureMinFactor = brush.effectPressureMinFactor,
                                taperEnabled = brush.taperEnabled,
                                taperMinFactor = brush.taperMinFactor
                            )
                            if (!brush.taperEnabled && !brush.effectSpeedEnabled) {
                                inkEngine.finish(stroke)
                            } else {
                                inkEngine.clearLive()
                            }
                            controller.addStroke(stroke)
                        } else {
                            inkEngine.clearLive()
                        }
                        activeLivePoints.clear()
                        activeBrush = null
                        snappedToLine = false
                        snappedLineStart = null
                        rulerSnapSide = null
                    }
                    ActiveGesture.ERASER_SWEEP -> {
                        val before = eraseBeforeSnapshot
                        if (before != null) {
                            if (cancelled) {
                                controller.restoreLiveSnapshot(before)
                            } else {
                                controller.applyEraseSnapshot(before, controller.currentSnapshot)
                            }
                        }
                        eraseBeforeSnapshot = null
                        eraseLastNorm = null
                        eraseCursorVisible = false
                        if (!cancelled && ui.eraserAutoDeselect && ui.activeTool == AnnotationTool.ERASER) {
                            controller.switchToPreviousTool()
                        }
                    }
                    ActiveGesture.ERASER_LASSO -> {
                        val before = eraseBeforeSnapshot
                        if (!cancelled && before != null && eraserLassoPoints.size >= 3) {
                            val poly = eraserLassoPoints.toList()
                            val after = before.copy(
                                strokes = before.strokes.filterNot { InkGeometry.intersects(it, poly) },
                                blocks = before.blocks.filterNot { InkGeometry.contains(Offset(it.x + it.width / 2f, it.y + it.height / 2f), poly) },
                                texts = before.texts.filterNot { InkGeometry.contains(Offset(it.x, it.y), poly) },
                                images = before.images.filterNot { InkGeometry.contains(Offset(it.x + it.width / 2f, it.y + it.height / 2f), poly) }
                            )
                            controller.applyEraseSnapshot(before, after)
                        }
                        eraserLassoPoints.clear()
                        eraseBeforeSnapshot = null
                        eraseCursorVisible = false
                        if (!cancelled && ui.eraserAutoDeselect && ui.activeTool == AnnotationTool.ERASER) {
                            controller.switchToPreviousTool()
                        }
                    }
                    ActiveGesture.LASER -> {
                        recordLaserActivity(event.eventTime)
                        activeLaserMark = null
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.SHAPE -> {
                        val preview = shapePreviewStroke
                        if (!cancelled && preview != null && preview.points.size >= 2) {
                            controller.addStroke(preview)
                            controller.setSelection(strokeIds = setOf(preview.id))
                        }
                        shapeStartNorm = null
                        shapePreviewStroke = null
                        rulerSnapSide = null
                    }
                    ActiveGesture.FREE_POLYGON -> {
                        if (!cancelled) {
                            addFreePolygonCorner(drawingNorm(sx, sy, ui, w, h), event.eventTime, ui, w, h)
                        } else {
                            shapePreviewStroke = buildFreePolygonPreview(null, ui)
                        }
                        rulerSnapSide = null
                    }
                    ActiveGesture.LASSO_SELECT -> {
                        if (!cancelled && lassoPoints.size >= 3) {
                            val poly = lassoPoints.toList()
                            val snap = controller.currentSnapshot
                            val hitStrokes = snap.strokes.filter { InkGeometry.intersects(it, poly) }.map { it.id }.toSet()
                            val hitTapes = snap.tapes.filter {
                                InkTapeGeometry.intersectsPolygon(it, poly, w, h, density, ui.zoom)
                            }.map { it.id }.toSet()
                            val hitBlock = snap.blocks.lastOrNull {
                                InkGeometry.contains(Offset(it.x + it.width / 2f, it.y + it.height / 2f), poly)
                            }?.id
                            val hitText = snap.texts.lastOrNull {
                                InkGeometry.contains(Offset(it.x, it.y), poly)
                            }?.id
                            val hitImage = snap.images.lastOrNull {
                                InkGeometry.contains(Offset(it.x + it.width / 2f, it.y + it.height / 2f), poly)
                            }?.id
                            val selectedAnything = hitStrokes.isNotEmpty() ||
                                hitTapes.isNotEmpty() || hitBlock != null || hitText != null || hitImage != null
                            controller.setSelection(
                                strokeIds = hitStrokes,
                                tapeIds = hitTapes,
                                textId = if (hitStrokes.isEmpty() && hitBlock == null) hitText else null,
                                blockId = if (hitStrokes.isEmpty()) hitBlock else null,
                                imageId = if (hitStrokes.isEmpty() && hitBlock == null && hitText == null) hitImage else null
                            )
                            if (selectedAnything && ui.lassoAutoSwitch) {
                                controller.selectTool(AnnotationTool.PEN, preserveSelection = true)
                            }
                        }
                        lassoPoints.clear()
                    }
                    ActiveGesture.SELECTION_DRAG -> {
                        val movedPx = hypot(sx - dragDownScreenX, sy - dragDownScreenY)
                        val before = dragBeforeSnapshot
                        if (!cancelled && movedPx < 8f * density) {
                            before?.let(controller::restoreLiveSnapshot)
                            // Tapping a sticky note or text opens its editor immediately!
                            tapCandidateBlockId?.let { controller.openStickyEditor(it) }
                                ?: tapCandidateTextId?.let { controller.openTextDialog(it) }
                        } else if (!cancelled && before != null) {
                            controller.commitLiveTransform(before)
                        } else if (cancelled && before != null) {
                            controller.restoreLiveSnapshot(before)
                        }
                        dragBeforeSnapshot = null
                        tapCandidateBlockId = null
                        tapCandidateTextId = null
                    }
                    ActiveGesture.SELECTION_RESIZE,
                    ActiveGesture.SELECTION_ROTATE -> {
                        val before = dragBeforeSnapshot
                        if (!cancelled && before != null) {
                            controller.commitLiveTransform(before)
                        } else if (cancelled && before != null) {
                            controller.restoreLiveSnapshot(before)
                        }
                        dragBeforeSnapshot = null
                        selectionTransformHandle = -1
                    }
                    ActiveGesture.PAN,
                    ActiveGesture.RULER_MOVE,
                    ActiveGesture.RULER_ROTATE,
                    ActiveGesture.RULER_TRANSFORM,
                    ActiveGesture.NONE -> Unit
                }
                gesture = ActiveGesture.NONE
                postInvalidateOnAnimation()
                return true
            }
        }
        return true
    }

    private fun appendPenSample(
        rawSx: Float,
        rawSy: Float,
        sampleMs: Long,
        rawPressure: Float,
        rawTilt: Float,
        event: MotionEvent,
        brush: BrushStyle,
        ui: AnnotationUiState,
        w: Float,
        h: Float
    ) {
        var drawSx = rawSx
        var drawSy = rawSy
        rulerSnapSide?.let { side ->
            val proj = controller.ruler.projectToEdge(rawSx, rawSy, side)
            drawSx = proj.x
            drawSy = proj.y
        }
        val dist = hypot(drawSx - lastSampleX, drawSy - lastSampleY)

        val dtMs = (sampleMs - lastSampleMs).coerceAtLeast(1L)
        val drawNorm = screenToNorm(drawSx, drawSy, ui, w, h)
        val previousNorm = screenToNorm(lastSampleX, lastSampleY, ui, w, h)
        val documentDist = hypot(
            (drawNorm.x - previousNorm.x) * w,
            (drawNorm.y - previousNorm.y) * w
        )
        val velocityPxPerMs = documentDist / dtMs
        val pressure = computeEffectivePressure(event, brush, ui, velocityPxPerMs, rawPressure, rawTilt)
        val elapsed = (sampleMs - activeStrokeStartMs).coerceAtLeast(0L)
        val pt = InkPoint(drawNorm.x, drawNorm.y, pressure, elapsed)

        if (snappedToLine) {
            val start = snappedLineStart ?: activeLivePoints.first()
            rebuildStraightLiveLine(start, pt, brush)
        } else {
            activeLivePoints += pt
            if (!brush.taperEnabled && !brush.effectSpeedEnabled) {
                inkEngine.append(pt, brush.forInkRendering(), w, h)
            }
            if (ui.holdToSnapShape && rulerSnapSide == null && dist > 6f * density) {
                handler.removeCallbacks(holdSnapRunnable)
                handler.postDelayed(holdSnapRunnable, HOLD_SNAP_MS)
            }
        }
        lastSampleX = drawSx
        lastSampleY = drawSy
        lastSampleMs = sampleMs
    }

    private fun rebuildStraightLiveLine(start: InkPoint, end: InkPoint, brush: BrushStyle) {
        val steps = 16
        val line = (0..steps).map { i ->
            val t = i / steps.toFloat()
            InkPoint(
                x = start.x + (end.x - start.x) * t,
                y = start.y + (end.y - start.y) * t,
                pressure = (start.pressure + end.pressure) * 0.5f,
                elapsedMillis = start.elapsedMillis + ((end.elapsedMillis - start.elapsedMillis).coerceAtLeast(16L) * t).toLong()
            )
        }
        activeLivePoints.clear()
        activeLivePoints.addAll(line)
        inkEngine.clearLive()
        val w = width.toFloat()
        val h = height.toFloat()
        if (!brush.taperEnabled && !brush.effectSpeedEnabled) {
            line.forEach { inkEngine.append(it, brush.forInkRendering(), w, h) }
        }
    }

    private fun computeEffectivePressure(
        event: MotionEvent,
        brush: BrushStyle,
        ui: AnnotationUiState,
        velocityPxPerMs: Float,
        rawPressureOverride: Float = event.pressure,
        rawTiltOverride: Float = event.getAxisValue(MotionEvent.AXIS_TILT)
    ): Float {
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        val raw = if (isStylus) rawPressureOverride.coerceIn(0f, 1f) else 1f
        var p = penPressure(raw, ui.pressureThreshold, if (ui.pressureCurveEnabled) ui.pressureCurve else null)
        if (ui.velocityCurveEnabled) {
            val vNorm = (velocityPxPerMs / 1.5f).coerceIn(0f, 1f)
            p *= curveScale(vNorm, ui.velocityCurve)
        }
        if (ui.tiltCurveEnabled && isStylus) {
            val tiltNorm = (rawTiltOverride / (Math.PI.toFloat() / 2f)).coerceIn(0f, 1f)
            p *= curveScale(tiltNorm, ui.tiltCurve)
        }
        val effective = p.coerceIn(0f, 1f)
        return if (brush.taperEnabled || brush.effectSpeedEnabled) effective else brush.mapPressure(effective)
    }

    private fun recordLaserActivity(eventTime: Long) {
        lastLaserActivityAt = maxOf(lastLaserActivityAt, eventTime)
    }

    private fun performEraseStep(fromNorm: Offset, toNorm: Offset, ui: AnnotationUiState, w: Float, h: Float) {
        val snap = controller.currentSnapshot
        val radiusPx = ui.eraserWidth * w / 1200f
        val whole = ui.eraserMode == EraserMode.Stroke
        val nextStrokes = InkGeometry.erase(snap.strokes, fromNorm, toNorm, radiusPx, w, h, whole)
        if (nextStrokes !== snap.strokes) {
            controller.setLiveErasedSnapshot(snap.copy(strokes = nextStrokes))
        }
    }

    private fun buildShapeStroke(start: Offset, end: Offset, ui: AnnotationUiState, w: Float, h: Float): InkStroke {
        val coded = ShapeGeometry.coded(ui.shapeKind, start, end, w, h)
        val pts = coded.mapIndexed { idx, (pt, code) ->
            InkPoint(pt.x, pt.y, pressure = code, elapsedMillis = idx.toLong())
        }
        val shouldFill = ui.shapeFilled && ui.shapeKind.closed
        return InkStroke(
            brush = "Shape",
            width = ui.shapeWidth,
            color = ui.inkColor,
            points = pts,
            engine = "shape-v1",
            filled = shouldFill,
            fillColor = if (shouldFill) colorWithAlpha(ui.inkColor, ui.fillOpacity) else null,
            lineStyle = ui.shapeLineStyle.name.lowercase()
        )
    }

    private fun buildFreePolygonPreview(pointer: Offset?, ui: AnnotationUiState): InkStroke? {
        val points = if (pointer == null) freePolygonPoints.toList() else freePolygonPoints + pointer
        return points.takeIf { it.size >= 2 }?.let { buildFreePolygonStroke(it, closed = false, ui) }
    }

    private fun BrushStyle.forInkRendering(): BrushStyle =
        if (name == "Pen" && neon) copy(color = AnnotationRenderer.neonBodyColor(color)) else this

    private fun addFreePolygonCorner(point: Offset, eventTime: Long, ui: AnnotationUiState, w: Float, h: Float) {
        val reach = 20f * density
        val first = freePolygonPoints.firstOrNull()
        if (freePolygonPoints.size >= 3 && first != null && freePolygonDistance(point, first, ui, w, h) <= reach) {
            commitFreePolygon(closed = true, ui)
            return
        }

        val last = freePolygonPoints.lastOrNull()
        val isDoubleTap = last != null &&
            eventTime - freePolygonLastTapAt <= 320L &&
            freePolygonDistance(point, last, ui, w, h) <= reach
        if (isDoubleTap) {
            if (freePolygonPoints.size >= 2) commitFreePolygon(closed = false, ui)
            else shapePreviewStroke = buildFreePolygonPreview(null, ui)
            return
        }

        freePolygonPoints += point
        freePolygonLastTapAt = eventTime
        shapePreviewStroke = buildFreePolygonPreview(null, ui)
    }

    private fun freePolygonDistance(a: Offset, b: Offset, ui: AnnotationUiState, w: Float, h: Float) =
        hypot((a.x - b.x) * w * ui.zoom, (a.y - b.y) * h * ui.zoom)

    private fun finishFreePolygonDraft() {
        val ui = controller.state.value
        if (freePolygonPoints.size >= 2) commitFreePolygon(closed = false, ui)
        else {
            freePolygonPoints.clear()
            freePolygonLastTapAt = Long.MIN_VALUE / 2
            shapePreviewStroke = null
        }
    }

    private fun commitFreePolygon(closed: Boolean, ui: AnnotationUiState) {
        if (freePolygonPoints.size >= (if (closed) 3 else 2)) {
            val stroke = buildFreePolygonStroke(freePolygonPoints.toList(), closed, ui)
            controller.addStroke(stroke)
            controller.setSelection(strokeIds = setOf(stroke.id))
        }
        freePolygonPoints.clear()
        freePolygonLastTapAt = Long.MIN_VALUE / 2
        shapePreviewStroke = null
    }

    private fun buildFreePolygonStroke(points: List<Offset>, closed: Boolean, ui: AnnotationUiState): InkStroke {
        val shouldFill = closed && ui.shapeFilled
        val path = if (closed && points.first() != points.last()) points + points.first() else points
        val coded = buildList {
            path.forEachIndexed { index, point ->
                add(point to if (index == 0) SolidPen.LIFT else SolidPen.EDGE)
            }
            if (shouldFill) {
                add(path.first() to SolidPen.LIFT)
                path.forEach { add(it to SolidPen.SILHOUETTE) }
            }
        }
        val inkPoints = coded.mapIndexed { index, (point, code) ->
            InkPoint(point.x, point.y, pressure = code, elapsedMillis = index.toLong())
        }
        return InkStroke(
            brush = "Shape",
            width = ui.shapeWidth,
            color = ui.inkColor,
            points = inkPoints,
            engine = "shape-v1",
            filled = shouldFill,
            fillColor = if (shouldFill) colorWithAlpha(ui.inkColor, ui.fillOpacity) else null,
            lineStyle = ui.shapeLineStyle.name.lowercase()
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 1f || h <= 1f) return

        val ui = controller.state.value
        val snap = controller.currentSnapshot

        // 1. Document space (zoom + pan)
        canvas.save()
        canvas.translate(ui.panX, ui.panY)
        canvas.scale(ui.zoom, ui.zoom)

        // Sticky notes (bottom layer)
        snap.blocks.forEach { block ->
            AnnotationRenderer.drawSticky(canvas, block, w, h)
        }

        // Images & Stickers
        snap.images.forEach { image ->
            AnnotationRenderer.drawImage(canvas, context, image, w, h)
        }

        // Strokes and tape share a creation order so later ink sits above an earlier tape.
        val orderedLayers: List<Pair<Long, Any>> =
            snap.strokes.map { it.creationOrder to (it as Any) } +
                snap.tapes.map { it.creationOrder to (it as Any) }
        orderedLayers.sortedBy { it.first }.forEach { (_, layer) ->
            when (layer) {
                is InkStroke -> AnnotationRenderer.drawStroke(canvas, layer, w, h, inkEngine, ui.zoom, density)
                is InkTape -> InkTapeGeometry.draw(canvas, layer, w, h, density, ui.zoom)
            }
        }

        // Live in-progress stroke
        if (gesture == ActiveGesture.PEN) {
            val liveBrush = activeBrush
            if (liveBrush?.let { it.taperEnabled || it.effectSpeedEnabled } == true) {
                AnnotationRenderer.drawStroke(
                    canvas,
                    InkStroke(
                        brush = liveBrush.name,
                        width = liveBrush.width,
                        color = liveBrush.color,
                        points = activeLivePoints,
                        speedStrength = liveBrush.speedStrength,
                        speedEnabled = liveBrush.effectSpeedEnabled,
                        speedSmoothing = liveBrush.speedSmoothing,
                        speedTop = liveBrush.speedTop,
                        pressureEnabled = liveBrush.effectPressureEnabled,
                        pressureMinFactor = liveBrush.effectPressureMinFactor,
                        taperEnabled = liveBrush.taperEnabled,
                        taperMinFactor = liveBrush.taperMinFactor
                    ),
                    w,
                    h,
                    viewportZoom = ui.zoom,
                    density = density
                )
            } else {
                inkEngine.drawLive(canvas, width, height, ui.zoom)
            }
            activeBrush?.takeIf { it.name == "Pen" && it.neon }?.let { brush ->
                AnnotationRenderer.drawNeonGlow(
                    canvas, activeLivePoints, brush.width, AnnotationRenderer.neonBodyColor(brush.color),
                    brush.neonStrength, w, h, ui.zoom
                )
            }
            activeBrush?.takeIf { it.name == "Pen" && it.neon }?.let { brush ->
                AnnotationRenderer.drawNeonCore(canvas, activeLivePoints, brush.width, w, h)
            }
        }

        tapePreview?.let { InkTapeGeometry.draw(canvas, it, w, h, density, ui.zoom) }

        // Live shape preview
        shapePreviewStroke?.let { preview ->
            AnnotationRenderer.drawStroke(canvas, preview, w, h, inkEngine, ui.zoom, density)
        }

        // Text & Timestamp cards
        snap.texts.forEach { text ->
            AnnotationRenderer.drawText(canvas, text, w, h)
        }

        // Non-capture editing overlays (lasso marquee & selection bounding box)
        if (!isCaptureMode) {
            if (lassoPoints.size >= 2) {
                drawMarqueePolygon(canvas, lassoPoints, w, h, 0xFFF8B830.toInt())
            }
            if (eraserLassoPoints.size >= 2) {
                drawMarqueePolygon(canvas, eraserLassoPoints, w, h, 0xFFFF5E6C.toInt())
            }
            if (ui.hasSelection) {
                computeSelectionBoundsPx(ui, w, h)?.let { rect ->
                    drawSelectionBox(canvas, rect)
                }
            }
        }
        canvas.restore()

        // 2. Screen-space Ruler (hidden during clean screenshot capture)
        if (!isCaptureMode && controller.ruler.visible) {
            if (!controller.ruler.initialized) {
                controller.ruler.placeDefault(width, height, density)
            }
            RulerRenderer.draw(canvas, controller.ruler, width, height, density, pxPerCm)
        }

        // 3. Screen-space Eraser ring cursor
        if (!isCaptureMode && eraseCursorVisible) {
            val r = ui.eraserWidth * w / 1200f * ui.zoom
            overlayPaint.reset()
            overlayPaint.isAntiAlias = true
            overlayPaint.style = Paint.Style.STROKE
            overlayPaint.strokeWidth = 2.4f * density
            overlayPaint.color = 0xAA140E05.toInt()
            canvas.drawCircle(eraseCursorX, eraseCursorY, r + 1.5f, overlayPaint)
            overlayPaint.strokeWidth = 1.6f * density
            overlayPaint.color = 0xFFF8B830.toInt()
            canvas.drawCircle(eraseCursorX, eraseCursorY, r, overlayPaint)
        }

        // 4. Screen-space Laser marks with smooth time-based fade
        if (laserMarks.isNotEmpty()) {
            val now = SystemClock.uptimeMillis()
            val idleDelayMs = (ui.laserFadeSeconds * 1000f).toLong()
            val idleMs = (now - lastLaserActivityAt).coerceAtLeast(0L)
            val laserIsActive = activeLaserMark != null
            var anyAlive = false
            val iter = laserMarks.iterator()
            while (iter.hasNext()) {
                val mark = iter.next()
                val alpha = laserAlphaForIdleTime(
                    idleMillis = idleMs,
                    idleDelayMillis = idleDelayMs,
                    fadeDurationMillis = LASER_FADE_OUT_MS.toLong(),
                    active = laserIsActive
                )
                if (alpha > 0f) {
                    anyAlive = true
                } else {
                    iter.remove()
                }
                if (alpha > 0f) {
                    AnnotationRenderer.drawLaserMark(canvas, mark, alpha, density)
                }
            }
            if (anyAlive) {
                postInvalidateOnAnimation()
            }
        }
    }

    private fun drawMarqueePolygon(canvas: Canvas, pts: List<Offset>, w: Float, h: Float, strokeColor: Int) {
        overlayPath.rewind()
        overlayPath.moveTo(pts.first().x * w, pts.first().y * h)
        for (i in 1 until pts.size) overlayPath.lineTo(pts[i].x * w, pts[i].y * h)
        overlayPaint.reset()
        overlayPaint.isAntiAlias = true
        overlayPaint.style = Paint.Style.FILL
        overlayPaint.color = (strokeColor and 0x00FFFFFF) or 0x24000000
        canvas.drawPath(overlayPath, overlayPaint)

        overlayPaint.style = Paint.Style.STROKE
        overlayPaint.strokeWidth = 2f * density
        overlayPaint.color = strokeColor
        overlayPaint.pathEffect = DashPathEffect(floatArrayOf(8f * density, 5f * density), 0f)
        canvas.drawPath(overlayPath, overlayPaint)
        overlayPaint.pathEffect = null
    }

    private fun drawSelectionBox(canvas: Canvas, rect: RectF) {
        val ui = controller.state.value
        selectionRect.set(selectionFrameRect(rect, ui.zoom))
        overlayPaint.reset()
        overlayPaint.isAntiAlias = true
        overlayPaint.style = Paint.Style.STROKE
        overlayPaint.strokeWidth = 1.6f * density / ui.zoom
        overlayPaint.color = 0xFFF8B830.toInt()
        canvas.drawRect(selectionRect, overlayPaint)

        val handleScale = density / ui.zoom
        val cornerSize = 6f * handleScale
        val corners = listOf(
            Offset(selectionRect.left, selectionRect.top),
            Offset(selectionRect.right, selectionRect.top),
            Offset(selectionRect.right, selectionRect.bottom),
            Offset(selectionRect.left, selectionRect.bottom)
        )
        corners.forEach { point ->
            overlayPaint.style = Paint.Style.FILL
            overlayPaint.color = 0xFF1A1206.toInt()
            canvas.drawRect(
                point.x - cornerSize,
                point.y - cornerSize,
                point.x + cornerSize,
                point.y + cornerSize,
                overlayPaint
            )
            overlayPaint.style = Paint.Style.STROKE
            overlayPaint.strokeWidth = 1.6f * density
            overlayPaint.color = 0xFFF7E4A6.toInt()
            canvas.drawRect(
                point.x - cornerSize,
                point.y - cornerSize,
                point.x + cornerSize,
                point.y + cornerSize,
                overlayPaint
            )
        }
        val sideBarLong = 18f * handleScale
        val sideBarShort = 6f * handleScale
        listOf(Offset(selectionRect.centerX(), selectionRect.top), Offset(selectionRect.centerX(), selectionRect.bottom)).forEach { point ->
            val handle = RectF(
                point.x - sideBarLong / 2f,
                point.y - sideBarShort / 2f,
                point.x + sideBarLong / 2f,
                point.y + sideBarShort / 2f
            )
            drawSelectionHandle(canvas, handle, sideBarShort / 2f, handleScale)
        }
        listOf(Offset(selectionRect.left, selectionRect.centerY()), Offset(selectionRect.right, selectionRect.centerY())).forEach { point ->
            val handle = RectF(
                point.x - sideBarShort / 2f,
                point.y - sideBarLong / 2f,
                point.x + sideBarShort / 2f,
                point.y + sideBarLong / 2f
            )
            drawSelectionHandle(canvas, handle, sideBarShort / 2f, handleScale)
        }

        if (controller.state.value.selectedBlockId == null) {
            val knobRadius = 11f * handleScale
            val knobY = selectionRect.top - 40f * handleScale
            overlayPaint.style = Paint.Style.STROKE
            overlayPaint.strokeWidth = 1.6f * handleScale
            overlayPaint.color = 0xFFF8B830.toInt()
            canvas.drawLine(selectionRect.centerX(), selectionRect.top, selectionRect.centerX(), knobY + knobRadius, overlayPaint)
            overlayPaint.style = Paint.Style.FILL
            overlayPaint.color = 0xFF1A1206.toInt()
            canvas.drawCircle(selectionRect.centerX(), knobY, knobRadius, overlayPaint)
            overlayPaint.style = Paint.Style.STROKE
            overlayPaint.color = 0xFFF7E4A6.toInt()
            canvas.drawCircle(selectionRect.centerX(), knobY, knobRadius, overlayPaint)
            drawRotateGlyph(canvas, selectionRect.centerX(), knobY, handleScale)
        }
    }

    private fun drawSelectionHandle(canvas: Canvas, bounds: RectF, radius: Float, scale: Float) {
        overlayPaint.style = Paint.Style.FILL
        overlayPaint.color = 0xFF1A1206.toInt()
        canvas.drawRoundRect(bounds, radius, radius, overlayPaint)
        overlayPaint.style = Paint.Style.STROKE
        overlayPaint.strokeWidth = 1.6f * scale
        overlayPaint.color = 0xFFF7E4A6.toInt()
        canvas.drawRoundRect(bounds, radius, radius, overlayPaint)
    }

    private fun drawRotateGlyph(canvas: Canvas, cx: Float, cy: Float, scale: Float) {
        overlayPath.rewind()
        overlayPath.moveTo(cx - 4f * scale, cy + 2f * scale)
        overlayPath.cubicTo(cx - 5f * scale, cy - 4f * scale, cx + 3f * scale, cy - 6f * scale, cx + 4f * scale, cy - scale)
        overlayPath.moveTo(cx + 4f * scale, cy - scale)
        overlayPath.lineTo(cx + 1f * scale, cy - 2f * scale)
        overlayPath.moveTo(cx + 4f * scale, cy - scale)
        overlayPath.lineTo(cx + 5f * scale, cy - 4f * scale)
        overlayPath.moveTo(cx + 4f * scale, cy + 2f * scale)
        overlayPath.cubicTo(cx + 3f * scale, cy + 6f * scale, cx - 3f * scale, cy + 5f * scale, cx - 4f * scale, cy + 2f * scale)
        overlayPaint.style = Paint.Style.STROKE
        overlayPaint.strokeWidth = 1.5f * scale
        overlayPaint.strokeCap = Paint.Cap.ROUND
        overlayPaint.strokeJoin = Paint.Join.ROUND
        overlayPaint.color = 0xFFF7E4A6.toInt()
        canvas.drawPath(overlayPath, overlayPaint)
        overlayPaint.strokeCap = Paint.Cap.BUTT
        overlayPaint.strokeJoin = Paint.Join.MITER
    }

    private fun selectionFrameRect(rect: RectF, zoom: Float): RectF {
        val pad = 8f * density / zoom
        return RectF(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad)
    }

    private fun beginSelectionTransform(sx: Float, sy: Float, ui: AnnotationUiState, w: Float, h: Float): Boolean {
        val bounds = computeSelectionBoundsPx(ui, w, h) ?: return false
        val frame = selectionFrameRect(bounds, ui.zoom)
        val point = Offset((sx - ui.panX) / ui.zoom, (sy - ui.panY) / ui.zoom)
        val handleReach = 18f * density / ui.zoom
        val handles = listOf(
            Offset(frame.left, frame.top),
            Offset(frame.right, frame.top),
            Offset(frame.right, frame.bottom),
            Offset(frame.left, frame.bottom),
            Offset(frame.left, frame.centerY()),
            Offset(frame.right, frame.centerY()),
            Offset(frame.centerX(), frame.top),
            Offset(frame.centerX(), frame.bottom)
        )
        val pivots = listOf(
            handles[2], handles[3], handles[0], handles[1],
            handles[5], handles[4], handles[7], handles[6]
        )
        val rotatePoint = Offset(frame.centerX(), frame.top - 40f * density / ui.zoom)
        if (ui.selectedBlockId == null &&
            hypot(point.x - rotatePoint.x, point.y - rotatePoint.y) <= handleReach
        ) {
            selectionTransformPivot = Offset(bounds.centerX(), bounds.centerY())
            selectionTransformStart = point
            selectionTransformStartAngle = Math.toDegrees(
                kotlin.math.atan2(
                    (point.y - selectionTransformPivot.y).toDouble(),
                    (point.x - selectionTransformPivot.x).toDouble()
                )
            ).toFloat()
            dragBeforeSnapshot = controller.currentSnapshot
            gesture = ActiveGesture.SELECTION_ROTATE
            return true
        }

        val selectedHandle = handles.indices
            .filter { hypot(point.x - handles[it].x, point.y - handles[it].y) <= handleReach }
            .minByOrNull { hypot(point.x - handles[it].x, point.y - handles[it].y) }
        if (selectedHandle != null) {
            selectionTransformHandle = selectedHandle
            selectionTransformBounds.set(bounds)
            selectionTransformPivot = pivots[selectedHandle]
            selectionTransformStart = point
            dragBeforeSnapshot = controller.currentSnapshot
            gesture = ActiveGesture.SELECTION_RESIZE
            return true
        }

        val moveBounds = RectF(frame).apply { inset(-8f * density / ui.zoom, -8f * density / ui.zoom) }
        if (!moveBounds.contains(point.x, point.y)) return false
        dragDownScreenX = sx
        dragDownScreenY = sy
        dragLastScreenX = sx
        dragLastScreenY = sy
        dragBeforeSnapshot = controller.currentSnapshot
        tapCandidateBlockId = ui.selectedBlockId
        tapCandidateTextId = ui.selectedTextId
        gesture = ActiveGesture.SELECTION_DRAG
        return true
    }

    private fun screenToNorm(sx: Float, sy: Float, ui: AnnotationUiState, w: Float, h: Float): Offset {
        val docX = (sx - ui.panX) / ui.zoom
        val docY = (sy - ui.panY) / ui.zoom
        return Offset(docX / w, docY / h)
    }

    private fun computeSelectionBoundsPx(ui: AnnotationUiState, w: Float, h: Float): RectF? {
        val snap = controller.currentSnapshot
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        snap.strokes.filter { it.id in ui.selectedStrokeIds }.forEach { s ->
            s.points.forEach { p ->
                minX = min(minX, p.x * w); maxX = max(maxX, p.x * w)
                minY = min(minY, p.y * h); maxY = max(maxY, p.y * h)
            }
            snap.tapes.filter { it.id in ui.selectedTapeIds }.forEach { tape ->
                InkTapeGeometry.selectionBounds(tape, w, h, density, ui.zoom)?.let { bounds ->
                    minX = min(minX, bounds.left); maxX = max(maxX, bounds.right)
                    minY = min(minY, bounds.top); maxY = max(maxY, bounds.bottom)
                }
            }
        }
        ui.selectedBlockId?.let { id ->
            snap.blocks.firstOrNull { it.id == id }?.let { b ->
                minX = min(minX, b.x * w); maxX = max(maxX, (b.x + b.width) * w)
                minY = min(minY, b.y * h); maxY = max(maxY, (b.y + b.height) * h)
            }
        }
        ui.selectedImageId?.let { id ->
            snap.images.firstOrNull { it.id == id }?.let { img ->
                minX = min(minX, img.x * w); maxX = max(maxX, (img.x + img.width) * w)
                minY = min(minY, img.y * h); maxY = max(maxY, (img.y + img.height) * h)
            }
        }
        ui.selectedTextId?.let { id ->
            snap.texts.firstOrNull { it.id == id }?.let { t ->
                val estW = if (t.kind == "timestamp") t.boxWidth * w else (t.text.length * t.size * w / 1100f).coerceIn(60f, w * 0.7f)
                val estH = if (t.kind == "timestamp") h * 0.055f else (t.size * w / 520f * (t.text.count { it == '\n' } + 1)).coerceAtLeast(32f)
                val top = if (t.kind == "timestamp") t.y * h else t.y * h - estH * 0.8f
                minX = min(minX, t.x * w); maxX = max(maxX, t.x * w + estW)
                minY = min(minY, top); maxY = max(maxY, top + estH)
            }
        }
        if (minX > maxX || minY > maxY) return null
        return RectF(minX, minY, maxX, maxY)
    }

    private fun isPointInSelectionBounds(norm: Offset, ui: AnnotationUiState): Boolean {
        val rect = computeSelectionBoundsPx(ui, width.toFloat(), height.toFloat()) ?: return false
        val px = norm.x * width
        val py = norm.y * height
        val pad = 16f * density
        return px >= rect.left - pad && px <= rect.right + pad && py >= rect.top - pad && py <= rect.bottom + pad
    }

    private fun hitTestBlock(norm: Offset): InkBlock? =
        controller.currentSnapshot.blocks.lastOrNull { b ->
            norm.x in b.x..(b.x + b.width) && norm.y in b.y..(b.y + b.height)
        }

    private fun hitTestImage(norm: Offset): InkImage? =
        controller.currentSnapshot.images.lastOrNull { img ->
            norm.x in img.x..(img.x + img.width) && norm.y in img.y..(img.y + img.height)
        }

    private fun hitTestText(norm: Offset, w: Float, h: Float): InkText? =
        controller.currentSnapshot.texts.lastOrNull { t ->
            val estW = if (t.kind == "timestamp") t.boxWidth else 0.35f
            val estH = if (t.kind == "timestamp") 0.06f else 0.06f * (t.text.count { it == '\n' } + 1)
            val top = if (t.kind == "timestamp") t.y else t.y - 0.045f
            norm.x in (t.x - 0.02f)..(t.x + estW) && norm.y in (top - 0.015f)..(top + estH)
        }

    private companion object {
        const val HOLD_SNAP_MS = 460L
    }
}
