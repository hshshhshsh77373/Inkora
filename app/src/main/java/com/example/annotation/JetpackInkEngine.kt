package com.example.annotation

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.Region
import android.graphics.RenderNode
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.InProgressStroke
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke

/**
 * 100% exact port of Folio's JetpackInkEngine using Google Jetpack Ink + NaturalMediaRenderer
 * + InkPassSplitter multi-pass translucent compositing.
 */
class JetpackInkEngine {
    @SuppressLint("RestrictedApi")
    private val renderer = CanvasStrokeRenderer.create(forcePathRendering = true)
    private val transform = Matrix()
    private data class BrushKey(val style: BrushStyle, val format: String)
    private val brushes = object : LruCache<BrushKey, Brush>(32) {}
    private data class Cached(val source: InkStroke, val ink: Stroke, val units: Float)
    private val completed = object : LruCache<String, Cached>(40_000) {
        override fun sizeOf(key: String, value: Cached) = value.source.points.size.coerceAtLeast(256)
    }
    private val batch = MutableStrokeInputBatch()
    private val empty = MutableStrokeInputBatch()
    private var live = InProgressStroke()
    private var liveStyle: BrushStyle? = null
    private var elapsed = -1L
    private val natural = NaturalMediaRenderer()
    private var heightUnits = DOCUMENT_HEIGHT

    fun useSize(width: Float, height: Float) {
        val units = heightUnits(width, height)
        if (units != heightUnits) {
            heightUnits = units
            natural.heightUnits = units
        }
    }

    private val livePoints = mutableListOf<InkPoint>()
    private val livePasses = mutableListOf<Pass>()
    private val passPoints = mutableListOf<InkPoint>()
    private val passTimes = mutableListOf<Long>()
    private var splitter: InkPassSplitter? = null
    private var passOffset = 0

    fun brushFor(style: BrushStyle, format: String = FORMAT): Brush {
        val key = BrushKey(style, format)
        return brushes[key] ?: Brush.createWithColorIntArgb(
            family = if (current(format) && style.name in listOf("Calligraphy", "Fountain pen")) {
                BrushFamily(
                    tip = BrushTip(
                        scaleX = if (style.name == "Calligraphy") 0.2f else 0.5f,
                        scaleY = 1f,
                        rotationDegrees = if (style.variant.isBlank()) -35f else style.angle,
                        behaviors = listOf(pressureBehavior(TargetNode.Target.SIZE_MULTIPLIER, 0.8f, 1.1f))
                    ),
                    inputModel = StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1).inputModel
                )
            } else if ((current(format) || format == V3_FORMAT) && style.name in naturalFamilies) {
                naturalFamilies.getValue(style.name)
            } else if (format == V2_FORMAT && style.name in expressiveFamilies) {
                expressiveFamilies.getValue(style.name)
            } else when (style.name) {
                "Fineliner", "Marker" -> StockBrushes.marker(StockBrushes.MarkerVersion.V1)
                "Gel pen" -> if (current(format)) {
                    StockBrushes.marker(StockBrushes.MarkerVersion.V1)
                } else {
                    StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1)
                }
                "Highlighter" -> StockBrushes.highlighter(version = StockBrushes.HighlighterVersion.V1)
                else -> StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1)
            },
            colorIntArgb = style.color,
            size = style.width.coerceAtLeast(0.1f),
            epsilon = 0.1f
        ).also { brushes.put(key, it) }
    }

    fun inputPressure(point: InkPoint, style: BrushStyle, format: String = FORMAT): Float =
        (if (format == LEGACY_FORMAT && style.name == "Brush pen") point.pressure * point.pressure
        else point.pressure).coerceIn(0f, 1f)

    private fun MutableStrokeInputBatch.append(point: InkPoint, time: Long, style: BrushStyle, format: String = FORMAT) {
        add(
            InputToolType.STYLUS,
            point.x * DOCUMENT_WIDTH,
            point.y * heightUnits,
            time,
            pressure = inputPressure(point, style, format)
        )
    }

    fun append(point: InkPoint, style: BrushStyle, width: Float = 0f, height: Float = 0f) {
        if (width > 0f && height > 0f && liveStyle == null && livePoints.isEmpty()) useSize(width, height)
        if (NaturalMediaRenderer.supports(style.name)) {
            liveStyle = style
            livePoints += point
            return
        }
        if (liveStyle == null) {
            val passes = drawsInPasses(style, FORMAT)
            live.start(brushFor(if (passes) opaque(style) else style))
            liveStyle = style
            elapsed = -1L
            splitter = if (passes) InkPassSplitter(passStep(style.width)) else null
        }
        elapsed = maxOf(elapsed + 1, point.elapsedMillis)
        val passSplitter = splitter
        if (passSplitter == null) {
            batch.append(point, elapsed, style)
            return
        }
        passPoints += point
        passTimes += elapsed
        val start = passSplitter.add(point.x * DOCUMENT_WIDTH, point.y * heightUnits)
        val local = start - passOffset
        if (start < 0 || local <= 0) {
            batch.append(point, elapsed, style)
            return
        }
        livePasses += Pass(
            passStroke(passPoints.subList(0, local + 1), passTimes.subList(0, local + 1), style, FORMAT),
            if (passOffset > 0) passPoints[0] else null
        )
        val keptPoints = passPoints.subList(local, passPoints.size).toList()
        val keptTimes = passTimes.subList(local, passTimes.size).toList()
        passPoints.clear()
        passPoints += keptPoints
        passTimes.clear()
        passTimes += keptTimes
        passOffset = start
        batch.clear()
        live.start(brushFor(opaque(style)))
        for (index in keptPoints.indices) batch.append(keptPoints[index], keptTimes[index], style)
    }

    private data class Pass(val stroke: Stroke, val joint: InkPoint?)
    private val jointPath = Path()

    private fun clipJoint(canvas: Canvas, joint: InkPoint?, width: Float) {
        if (joint == null) return
        jointPath.rewind()
        jointPath.addCircle(joint.x * DOCUMENT_WIDTH, joint.y * heightUnits, width * 0.55f, Path.Direction.CW)
        if (Build.VERSION.SDK_INT >= 26) canvas.clipOutPath(jointPath)
        else @Suppress("DEPRECATION") canvas.clipPath(jointPath, Region.Op.DIFFERENCE)
    }

    private fun drawPass(canvas: Canvas, pass: Pass, width: Float) {
        if (pass.joint == null) {
            renderer.draw(canvas, pass.stroke, transform)
            return
        }
        canvas.save()
        clipJoint(canvas, pass.joint, width)
        renderer.draw(canvas, pass.stroke, transform)
        canvas.restore()
    }

    private var passNode: Any? = null
    private var passNodeKey: List<Any> = emptyList()

    @RequiresApi(29)
    private fun livePassNode(width: Int, height: Int, zoom: Float, inkWidth: Float): RenderNode {
        val node = passNode as? RenderNode ?: RenderNode("Inkora live passes").also { passNode = it }
        val key = listOf(livePasses.size, width, height, zoom)
        if (key != passNodeKey || !node.hasDisplayList()) {
            node.setPosition(-width * 8, -height * 8, width * 9, height * 9)
            val recording = node.beginRecording()
            try {
                recording.translate(width * 8f, height * 8f)
                recording.scale(width / DOCUMENT_WIDTH, height / heightUnits)
                transform.setScale(width / DOCUMENT_WIDTH * zoom, height / heightUnits * zoom)
                for (pass in livePasses) drawPass(recording, pass, inkWidth)
            } finally {
                node.endRecording()
            }
            passNodeKey = key
        }
        return node
    }

    private fun opaque(style: BrushStyle) = style.copy(color = style.color or (0xFF shl 24))
    private fun passStep(width: Float) = (width * 0.6f).coerceAtLeast(1f)

    private fun drawsInPasses(style: BrushStyle, format: String) =
        format == FORMAT && !NaturalMediaRenderer.supports(style.name) &&
            Color.alpha(style.color) < 255 && brushFor(style, format).family.coats.size == 1

    private fun passStroke(points: List<InkPoint>, times: List<Long>, style: BrushStyle, format: String): Stroke {
        val inputs = MutableStrokeInputBatch()
        for (index in points.indices) inputs.append(points[index], times[index], style, format)
        return Stroke(brushFor(style, format), inputs)
    }

    private fun updateLive() {
        if (!batch.isEmpty()) {
            live.enqueueInputs(batch, empty)
            batch.clear()
        }
        if (live.isUpdateNeeded()) live.updateShape()
    }

    fun drawLive(canvas: Canvas, width: Int, height: Int, zoom: Float) {
        val style = liveStyle ?: return
        useSize(width.toFloat(), height.toFloat())
        if (NaturalMediaRenderer.supports(style.name)) {
            canvas.save()
            canvas.scale(width / DOCUMENT_WIDTH, height / heightUnits)
            natural.draw(canvas, livePoints, style)
            canvas.restore()
            return
        }
        updateLive()
        canvas.save()
        canvas.scale(width / DOCUMENT_WIDTH, height / heightUnits)
        transform.setScale(width / DOCUMENT_WIDTH * zoom, height / heightUnits * zoom)
        if (splitter == null) {
            renderer.draw(canvas, live, transform)
        } else {
            if (Build.VERSION.SDK_INT >= 29 && canvas.isHardwareAccelerated) {
                val node = livePassNode(width, height, zoom, style.width)
                canvas.restore()
                canvas.drawRenderNode(node)
                canvas.save()
                canvas.scale(width / DOCUMENT_WIDTH, height / heightUnits)
            } else {
                for (pass in livePasses) drawPass(canvas, pass, style.width)
            }
            canvas.save()
            if (passOffset > 0) clipJoint(canvas, passPoints.firstOrNull(), style.width)
            canvas.saveLayerAlpha(null, Color.alpha(style.color))
            renderer.draw(canvas, live, transform)
            canvas.restore()
            canvas.restore()
        }
        canvas.restore()
    }

    fun finish(source: InkStroke) {
        if (liveStyle == null) return
        if (NaturalMediaRenderer.supports(liveStyle!!.name)) {
            clearLive()
            return
        }
        updateLive()
        live.finishInput()
        live.updateShape()
        if (splitter == null) {
            completed.put(source.id, Cached(source, live.toImmutable(), heightUnits))
        } else if (passPoints.isNotEmpty()) {
            val last = Pass(
                passStroke(passPoints, passTimes, liveStyle!!, FORMAT),
                if (passOffset > 0) passPoints[0] else null
            )
            passCache.put(source.id, Passes(source, livePasses + last, heightUnits))
        }
        clearLive()
    }

    fun clearLive() {
        batch.clear()
        livePoints.clear()
        liveStyle = null
        elapsed = -1L
        livePasses.clear()
        passPoints.clear()
        passTimes.clear()
        splitter = null
        passOffset = 0
        passNodeKey = emptyList()
    }

    fun draw(canvas: Canvas, source: InkStroke, width: Float, height: Float, zoom: Float = 1f) {
        if (source.points.isEmpty()) return
        useSize(width, height)
        if (current(source.engine) && NaturalMediaRenderer.supports(source.brush)) {
            canvas.save()
            canvas.scale(width / DOCUMENT_WIDTH, height / heightUnits)
            natural.draw(
                canvas,
                source.points,
                BrushStyle(
                    name = source.brush,
                    width = source.width,
                    color = source.color,
                    texture = source.texture,
                    grain = source.grain,
                    angle = source.angle,
                    variant = source.variant
                )
            )
            canvas.restore()
            return
        }
        val style = BrushStyle(
            name = source.brush,
            width = source.width,
            color = source.color,
            angle = source.angle,
            variant = source.variant
        )
        if (drawsInPasses(style, source.engine)) {
            canvas.save()
            canvas.scale(width / DOCUMENT_WIDTH, height / heightUnits)
            transform.setScale(width / DOCUMENT_WIDTH * zoom, height / heightUnits * zoom)
            for (pass in passes(source, style)) drawPass(canvas, pass, source.width)
            canvas.restore()
            return
        }
        val cached = completed[source.id]
        val ink = if (cached != null && cached.units == heightUnits && (cached.source === source || cached.source == source)) {
            cached.ink
        } else {
            val inputs = MutableStrokeInputBatch()
            var time = -1L
            for (point in source.points) {
                time = maxOf(time + 1, point.elapsedMillis)
                inputs.append(point, time, style, source.engine)
            }
            Stroke(brushFor(style, source.engine), inputs).also {
                completed.put(source.id, Cached(source, it, heightUnits))
            }
        }
        canvas.save()
        canvas.scale(width / DOCUMENT_WIDTH, height / heightUnits)
        transform.setScale(width / DOCUMENT_WIDTH * zoom, height / heightUnits * zoom)
        renderer.draw(canvas, ink, transform)
        canvas.restore()
    }

    private data class Passes(val source: InkStroke, val strokes: List<Pass>, val units: Float)
    private val passCache = object : LruCache<String, Passes>(40_000) {
        override fun sizeOf(key: String, value: Passes) = value.source.points.size.coerceAtLeast(256)
    }

    private fun passes(source: InkStroke, style: BrushStyle): List<Pass> {
        passCache[source.id]?.let {
            if (it.units == heightUnits && (it.source === source || it.source == source)) return it.strokes
        }
        val points = source.points
        val times = ArrayList<Long>(points.size)
        var time = -1L
        for (point in points) {
            time = maxOf(time + 1, point.elapsedMillis)
            times += time
        }
        val starts = inkPassStarts(
            FloatArray(points.size) { points[it].x * DOCUMENT_WIDTH },
            FloatArray(points.size) { points[it].y * heightUnits },
            passStep(source.width)
        )
        val strokes = starts.indices.map { index ->
            val end = if (index + 1 < starts.size) starts[index + 1] + 1 else points.size
            Pass(
                passStroke(points.subList(starts[index], end), times.subList(starts[index], end), style, source.engine),
                if (index > 0) points[starts[index]] else null
            )
        }
        return strokes.also { passCache.put(source.id, Passes(source, it, heightUnits)) }
    }

    fun release() {
        clearLive()
        live = InProgressStroke()
        completed.evictAll()
        passCache.evictAll()
        brushes.evictAll()
    }

    companion object {
        const val LEGACY_FORMAT = "jetpack-ink-v1"
        const val V2_FORMAT = "jetpack-ink-v2"
        const val V3_FORMAT = "jetpack-ink-v3"
        const val V4_FORMAT = "jetpack-ink-v4"
        const val FORMAT = "jetpack-ink-v5"

        fun supports(format: String) = format in listOf(FORMAT, V4_FORMAT, V3_FORMAT, V2_FORMAT, LEGACY_FORMAT)
        fun current(format: String) = format == FORMAT || format == V4_FORMAT

        private fun pressureBehavior(target: TargetNode.Target, low: Float, high: Float) = BrushBehavior(
            listOf(
                TargetNode(
                    target = target,
                    targetModifierRangeStart = low,
                    targetModifierRangeEnd = high,
                    input = SourceNode(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f)
                )
            )
        )

        private val naturalFamilies: Map<String, BrushFamily> by lazy {
            val model = StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1).inputModel
            mapOf(
                "Pen" to BrushFamily(
                    tip = BrushTip(behaviors = listOf(pressureBehavior(TargetNode.Target.SIZE_MULTIPLIER, 0.28f, 1.45f))),
                    inputModel = model,
                    developerComment = "Inkora v3 smooth pressure pen"
                ),
                "Pencil" to BrushFamily(
                    coats = listOf(
                        BrushCoat(
                            tip = BrushTip(
                                scaleX = 1.1f,
                                scaleY = 0.72f,
                                rotationDegrees = -22f,
                                behaviors = listOf(
                                    pressureBehavior(TargetNode.Target.SIZE_MULTIPLIER, 0.24f, 1.25f),
                                    pressureBehavior(TargetNode.Target.OPACITY_MULTIPLIER, 0.35f, 0.9f)
                                )
                            ),
                            paint = BrushPaint(colorFunctions = listOf(BrushPaint.ColorFunction.OpacityMultiplier(0.55f)))
                        ),
                        BrushCoat(
                            tip = BrushTip(
                                scaleX = 0.53f,
                                scaleY = 0.42f,
                                rotationDegrees = -22f,
                                particleGapDistanceScale = 0.42f,
                                behaviors = listOf(
                                    pressureBehavior(TargetNode.Target.SIZE_MULTIPLIER, 0.32f, 1.45f),
                                    pressureBehavior(TargetNode.Target.OPACITY_MULTIPLIER, 0.3f, 1f)
                                )
                            ),
                            paint = BrushPaint(colorFunctions = listOf(BrushPaint.ColorFunction.OpacityMultiplier(0.42f)))
                        )
                    ),
                    inputModel = model,
                    developerComment = "Inkora v3 layered graphite pencil"
                ),
                "Fountain pen" to BrushFamily(
                    tip = BrushTip(
                        scaleX = 0.55f,
                        scaleY = 1.35f,
                        rotationDegrees = -35f,
                        behaviors = listOf(pressureBehavior(TargetNode.Target.SIZE_MULTIPLIER, 0.3f, 1.65f))
                    ),
                    inputModel = model,
                    developerComment = "Inkora v3 angled fountain nib"
                ),
                "Brush pen" to BrushFamily(
                    coats = listOf(
                        BrushCoat(
                            tip = BrushTip(
                                scaleX = 1.12f,
                                scaleY = 0.86f,
                                cornerRounding = 1f,
                                behaviors = listOf(
                                    pressureBehavior(TargetNode.Target.SIZE_MULTIPLIER, 0.12f, 2.2f),
                                    pressureBehavior(TargetNode.Target.OPACITY_MULTIPLIER, 0.58f, 1f)
                                )
                            ),
                            paint = BrushPaint()
                        ),
                        BrushCoat(
                            tip = BrushTip(
                                scaleX = 0.28f,
                                scaleY = 1.05f,
                                rotationDegrees = -12f,
                                particleGapDistanceScale = 0.18f,
                                behaviors = listOf(pressureBehavior(TargetNode.Target.SIZE_MULTIPLIER, 0.15f, 2.1f))
                            ),
                            paint = BrushPaint(colorFunctions = listOf(BrushPaint.ColorFunction.OpacityMultiplier(0.24f)))
                        )
                    ),
                    inputModel = model,
                    developerComment = "Inkora v3 flexible brush with subtle fiber dabs"
                )
            )
        }

        private val expressiveFamilies: Map<String, BrushFamily> by lazy {
            mapOf(
                "Pen" to pressureFamily(0.20f, 1.80f),
                "Pencil" to pressureFamily(0.15f, 1.45f, pencil = true),
                "Fountain pen" to pressureFamily(0.15f, 2.10f),
                "Brush pen" to pressureFamily(0.08f, 2.60f)
            )
        }

        private fun pressureFamily(minWidth: Float, maxWidth: Float, pencil: Boolean = false): BrushFamily {
            fun behavior(target: TargetNode.Target, low: Float, high: Float) = BrushBehavior(
                listOf(
                    TargetNode(
                        target = target,
                        targetModifierRangeStart = low,
                        targetModifierRangeEnd = high,
                        input = SourceNode(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f)
                    )
                )
            )
            return BrushFamily(
                tip = BrushTip(behaviors = buildList {
                    add(behavior(TargetNode.Target.SIZE_MULTIPLIER, minWidth, maxWidth))
                    if (pencil) add(behavior(TargetNode.Target.OPACITY_MULTIPLIER, 0.35f, 1f))
                }),
                inputModel = StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1).inputModel,
                developerComment = "Folio v2: full-range filtered pressure to width; no extra activation threshold"
            )
        }

        const val DOCUMENT_WIDTH = 600f
        const val DOCUMENT_HEIGHT = 960f

        fun heightUnits(width: Float, height: Float): Float =
            if (width > 0f && height > 0f && height < width) DOCUMENT_WIDTH * height / width else DOCUMENT_HEIGHT
    }
}
