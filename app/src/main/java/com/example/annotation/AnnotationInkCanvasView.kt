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
        ERASER_SWEEP,
        ERASER_LASSO,
        LASER,
        SHAPE,
        LASSO_SELECT,
        SELECTION_DRAG,
        PAN,
        RULER_MOVE,
        RULER_ROTATE
    }

    private val inkEngine = JetpackInkEngine()
    private val penButtons = PenButtonTracker()
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val pxPerCm = context.resources.displayMetrics.xdpi / 2.54f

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

    // Lasso & selection drag state
    private val lassoPoints = mutableListOf<Offset>()
    private var dragBeforeSnapshot: AnnotationSnapshot? = null
    private var dragDownScreenX = 0f
    private var dragDownScreenY = 0f
    private var dragLastScreenX = 0f
    private var dragLastScreenY = 0f
    private var tapCandidateBlockId: String? = null
    private var tapCandidateTextId: String? = null

    // Ruler drag state
    private var rulerDragOffsetX = 0f
    private var rulerDragOffsetY = 0f
    private var rulerRotateHandleSide = 1f

    // Laser marks
    private val laserMarks = mutableListOf<LaserMark>()
    private var activeLaserMark: LaserMark? = null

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
        if (!isStylus && !ui.fingerDraws && ui.activeTool != AnnotationTool.PAN) {
            return false
        }
        return handleCanvasMotionEvent(event, fromGlobalStylus = isStylus)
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

        val sx = event.x
        val sy = event.y
        val norm = screenToNorm(sx, sy, ui, w, h)

        when (action) {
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
                    val tol = 24f * density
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
                    if (handleIdx != null && !controller.ruler.lockAngle) {
                        gesture = ActiveGesture.RULER_ROTATE
                        rulerRotateHandleSide = if (handleIdx == 0) 1f else -1f
                        return true
                    }
                    if (controller.ruler.bodyContains(sx, sy) && !controller.ruler.lockPosition) {
                        gesture = ActiveGesture.RULER_MOVE
                        rulerDragOffsetX = sx - controller.ruler.cx
                        rulerDragOffsetY = sy - controller.ruler.cy
                        return true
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

                // 3. Dispatch by effective tool
                when (effectiveTool) {
                    AnnotationTool.PAN -> {
                        gesture = ActiveGesture.PAN
                        dragLastScreenX = sx
                        dragLastScreenY = sy
                    }
                    AnnotationTool.LASER -> {
                        gesture = ActiveGesture.LASER
                        val mark = LaserMark(ui.laserColor, ui.laserDot).apply {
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
                        gesture = ActiveGesture.SHAPE
                        shapeStartNorm = norm
                        shapePreviewStroke = buildShapeStroke(norm, norm, ui, w, h)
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
                        // Otherwise begin new lasso polygon/rect
                        controller.clearSelection()
                        gesture = ActiveGesture.LASSO_SELECT
                        lassoPoints.clear()
                        lassoPoints += norm
                        postInvalidateOnAnimation()
                    }
                    AnnotationTool.PEN -> {
                        // Quick check if tapping near ruler edge to snap stroke along straightedge
                        var drawSx = sx
                        var drawSy = sy
                        if (controller.ruler.visible) {
                            val across = controller.ruler.across(sx, sy)
                            val half = controller.ruler.thickness / 2f
                            val snapMargin = 28f * density
                            if (abs(abs(across) - half) <= snapMargin) {
                                val side = if (across >= 0f) 1 else -1
                                rulerSnapSide = side
                                val proj = controller.ruler.projectToEdge(sx, sy, side)
                                drawSx = proj.x
                                drawSy = proj.y
                            }
                        }
                        val drawNorm = screenToNorm(drawSx, drawSy, ui, w, h)
                        val brush = ui.selectedBrush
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
                        inkEngine.append(pt, brush, w, h)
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
                        controller.ruler.cx = (sx - rulerDragOffsetX).coerceIn(0f, w)
                        controller.ruler.cy = (sy - rulerDragOffsetY).coerceIn(0f, h)
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.RULER_ROTATE -> {
                        val rawAngle = RulerRenderer.angleBetween(controller.ruler.cx, controller.ruler.cy, sx, sy) +
                            if (rulerRotateHandleSide < 0f) Math.PI.toFloat() else 0f
                        controller.ruler.angle = Ruler.snapToAxes(rawAngle)
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.PAN -> {
                        controller.panBy(sx - dragLastScreenX, sy - dragLastScreenY)
                        dragLastScreenX = sx
                        dragLastScreenY = sy
                    }
                    ActiveGesture.LASER -> {
                        activeLaserMark?.let { mark ->
                            if (mark.dot) {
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
                        shapePreviewStroke = buildShapeStroke(start, norm, ui, w, h)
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
                    ActiveGesture.PEN -> {
                        val brush = activeBrush ?: return true
                        // Process historical high-frequency stylus samples for ultra-smooth 120Hz+ curves!
                        val histCount = event.historySize
                        for (i in 0 until histCount) {
                            val hx = event.getHistoricalX(i)
                            val hy = event.getHistoricalY(i)
                            val hTime = event.getHistoricalEventTime(i)
                            val hPress = event.getHistoricalPressure(i)
                            appendPenSample(hx, hy, hTime, hPress, event, brush, ui, w, h)
                        }
                        appendPenSample(sx, sy, event.eventTime, event.pressure, event, brush, ui, w, h)
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.NONE -> Unit
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(holdSnapRunnable)
                val cancelled = action == MotionEvent.ACTION_CANCEL
                when (gesture) {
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
                                variant = brush.variant
                            )
                            inkEngine.finish(stroke)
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
                        if (!cancelled && before != null) {
                            controller.applyEraseSnapshot(before, controller.currentSnapshot)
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
                        activeLaserMark?.liftedAt = SystemClock.uptimeMillis()
                        activeLaserMark = null
                        postInvalidateOnAnimation()
                    }
                    ActiveGesture.SHAPE -> {
                        val preview = shapePreviewStroke
                        if (!cancelled && preview != null && preview.points.size >= 2) {
                            controller.addStroke(preview)
                        }
                        shapeStartNorm = null
                        shapePreviewStroke = null
                    }
                    ActiveGesture.LASSO_SELECT -> {
                        if (!cancelled && lassoPoints.size >= 3) {
                            val poly = lassoPoints.toList()
                            val snap = controller.currentSnapshot
                            val hitStrokes = snap.strokes.filter { InkGeometry.intersects(it, poly) }.map { it.id }.toSet()
                            val hitBlock = snap.blocks.lastOrNull {
                                InkGeometry.contains(Offset(it.x + it.width / 2f, it.y + it.height / 2f), poly)
                            }?.id
                            val hitText = snap.texts.lastOrNull {
                                InkGeometry.contains(Offset(it.x, it.y), poly)
                            }?.id
                            val hitImage = snap.images.lastOrNull {
                                InkGeometry.contains(Offset(it.x + it.width / 2f, it.y + it.height / 2f), poly)
                            }?.id
                            controller.setSelection(
                                strokeIds = hitStrokes,
                                textId = if (hitStrokes.isEmpty() && hitBlock == null) hitText else null,
                                blockId = if (hitStrokes.isEmpty()) hitBlock else null,
                                imageId = if (hitStrokes.isEmpty() && hitBlock == null && hitText == null) hitImage else null
                            )
                            if (hitStrokes.isEmpty() && hitBlock == null && hitText == null && hitImage == null && ui.lassoAutoSwitch) {
                                controller.selectTool(AnnotationTool.PEN)
                            }
                        } else if (!cancelled && ui.lassoAutoSwitch) {
                            controller.selectTool(AnnotationTool.PEN)
                        }
                        lassoPoints.clear()
                    }
                    ActiveGesture.SELECTION_DRAG -> {
                        val movedPx = hypot(sx - dragDownScreenX, sy - dragDownScreenY)
                        val before = dragBeforeSnapshot
                        if (!cancelled && movedPx < 8f * density) {
                            // Tapping a sticky note or text opens its editor immediately!
                            tapCandidateBlockId?.let { controller.openStickyEditor(it) }
                                ?: tapCandidateTextId?.let { controller.openTextDialog(it) }
                        } else if (!cancelled && before != null) {
                            controller.commitLiveTransform(before)
                        }
                        dragBeforeSnapshot = null
                        tapCandidateBlockId = null
                        tapCandidateTextId = null
                    }
                    ActiveGesture.PAN,
                    ActiveGesture.RULER_MOVE,
                    ActiveGesture.RULER_ROTATE,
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
        if (dist < 1.2f && !snappedToLine) return

        val dtMs = (sampleMs - lastSampleMs).coerceAtLeast(1L)
        val velocityPxPerMs = dist / dtMs
        val drawNorm = screenToNorm(drawSx, drawSy, ui, w, h)
        val pressure = computeEffectivePressure(event, brush, ui, velocityPxPerMs, rawPressure)
        val elapsed = (sampleMs - activeStrokeStartMs).coerceAtLeast(0L)
        val pt = InkPoint(drawNorm.x, drawNorm.y, pressure, elapsed)

        if (snappedToLine) {
            val start = snappedLineStart ?: activeLivePoints.first()
            rebuildStraightLiveLine(start, pt, brush)
        } else {
            activeLivePoints += pt
            inkEngine.append(pt, brush, w, h)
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
        line.forEach { inkEngine.append(it, brush, w, h) }
    }

    private fun computeEffectivePressure(
        event: MotionEvent,
        brush: BrushStyle,
        ui: AnnotationUiState,
        velocityPxPerMs: Float,
        rawPressureOverride: Float = event.pressure
    ): Float {
        if (!BrushCatalog.pressureResponsive(brush.name)) return 0.75f
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        val raw = if (isStylus) rawPressureOverride.coerceIn(0f, 1f) else 0.58f
        var p = penPressure(raw, ui.pressureThreshold, if (ui.pressureCurveEnabled) ui.pressureCurve else null)
        if (ui.velocityCurveEnabled) {
            val vNorm = (velocityPxPerMs / 2.2f).coerceIn(0f, 1f)
            p *= curveScale(vNorm, ui.velocityCurve)
        }
        if (ui.tiltCurveEnabled && isStylus) {
            val tiltRad = event.getAxisValue(MotionEvent.AXIS_TILT)
            val tiltNorm = (tiltRad / (Math.PI.toFloat() / 2f)).coerceIn(0f, 1f)
            p *= curveScale(tiltNorm, ui.tiltCurve)
        }
        return brush.mapPressure(p.coerceIn(0.02f, 1f))
    }

    private fun performEraseStep(fromNorm: Offset, toNorm: Offset, ui: AnnotationUiState, w: Float, h: Float) {
        val snap = controller.currentSnapshot
        val radiusPx = (ui.eraserWidth * w / 600f).coerceAtLeast(8f)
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
            color = HARDCODED_INK_COLOR,
            points = pts,
            engine = "shape-v1",
            filled = shouldFill,
            fillColor = if (shouldFill) colorWithAlpha(HARDCODED_INK_COLOR, ui.fillOpacity) else null,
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

        // Committed strokes & shapes
        snap.strokes.forEach { stroke ->
            AnnotationRenderer.drawStroke(canvas, stroke, w, h, inkEngine, ui.zoom)
        }

        // Live in-progress stroke
        if (gesture == ActiveGesture.PEN) {
            inkEngine.drawLive(canvas, width, height, ui.zoom)
        }

        // Live shape preview
        shapePreviewStroke?.let { preview ->
            AnnotationRenderer.drawStroke(canvas, preview, w, h, inkEngine, ui.zoom)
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
            val r = ((ui.eraserWidth * w / 600f) * ui.zoom).coerceAtLeast(8f)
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
            val holdMs = (ui.laserFadeSeconds * 1000f).toLong()
            var anyAlive = false
            val iter = laserMarks.iterator()
            while (iter.hasNext()) {
                val mark = iter.next()
                val lifted = mark.liftedAt
                val alpha = if (lifted == null) {
                    anyAlive = true
                    1f
                } else {
                    val elapsed = now - lifted
                    when {
                        elapsed < holdMs -> {
                            anyAlive = true
                            1f
                        }
                        elapsed < holdMs + LASER_FADE_OUT_MS.toLong() -> {
                            anyAlive = true
                            1f - (elapsed - holdMs) / LASER_FADE_OUT_MS
                        }
                        else -> {
                            iter.remove()
                            0f
                        }
                    }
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
        val pad = 8f * density
        selectionRect.set(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad)
        overlayPaint.reset()
        overlayPaint.isAntiAlias = true
        overlayPaint.style = Paint.Style.STROKE
        overlayPaint.strokeWidth = 2.2f * density
        overlayPaint.color = 0xFFF8B830.toInt()
        overlayPaint.pathEffect = DashPathEffect(floatArrayOf(7f * density, 4f * density), 0f)
        canvas.drawRect(selectionRect, overlayPaint)
        overlayPaint.pathEffect = null

        val cornerR = 4.5f * density
        val corners = listOf(
            selectionRect.left to selectionRect.top,
            selectionRect.right to selectionRect.top,
            selectionRect.left to selectionRect.bottom,
            selectionRect.right to selectionRect.bottom
        )
        corners.forEach { (cx, cy) ->
            overlayPaint.style = Paint.Style.FILL
            overlayPaint.color = 0xFF1A1206.toInt()
            canvas.drawCircle(cx, cy, cornerR, overlayPaint)
            overlayPaint.style = Paint.Style.STROKE
            overlayPaint.strokeWidth = 1.6f * density
            overlayPaint.color = 0xFFF7E4A6.toInt()
            canvas.drawCircle(cx, cy, cornerR, overlayPaint)
        }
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
