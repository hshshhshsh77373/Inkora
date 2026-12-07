package com.example.annotation

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

object VariableWidthInk {
    private data class Profile(
        val x: DoubleArray,
        val y: DoubleArray,
        val halfWidths: FloatArray
    )

    private val paint = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val path = ThreadLocal.withInitial { Path() }

    fun draw(
        canvas: Canvas,
        stroke: InkStroke,
        width: Float,
        height: Float,
        density: Float,
        viewportZoom: Float = 1f
    ) {
        val points = stroke.points
        if (points.isEmpty()) return
        val profile = profile(stroke, width, height, density, viewportZoom)
        val drawPaint = paint.get() ?: Paint(Paint.ANTI_ALIAS_FLAG).also(paint::set)
        val segment = path.get() ?: Path().also(path::set)
        drawPaint.reset()
        drawPaint.isAntiAlias = true
        drawPaint.style = Paint.Style.FILL
        drawPaint.color = stroke.color

        for (i in 0 until points.lastIndex) {
            val dx = profile.x[i + 1] - profile.x[i]
            val dy = profile.y[i + 1] - profile.y[i]
            val length = hypot(dx, dy)
            if (length <= MIN_TANGENT_LENGTH) continue
            val nx = -dy / length
            val ny = dx / length
            val startRadius = profile.halfWidths[i].coerceAtLeast(MIN_RADIUS).toDouble()
            val endRadius = profile.halfWidths[i + 1].coerceAtLeast(MIN_RADIUS).toDouble()
            segment.rewind()
            segment.moveTo(
                (profile.x[i] + nx * startRadius).toFloat(),
                (profile.y[i] + ny * startRadius).toFloat()
            )
            segment.lineTo(
                (profile.x[i + 1] + nx * endRadius).toFloat(),
                (profile.y[i + 1] + ny * endRadius).toFloat()
            )
            segment.lineTo(
                (profile.x[i + 1] - nx * endRadius).toFloat(),
                (profile.y[i + 1] - ny * endRadius).toFloat()
            )
            segment.lineTo(
                (profile.x[i] - nx * startRadius).toFloat(),
                (profile.y[i] - ny * startRadius).toFloat()
            )
            segment.close()
            canvas.drawPath(segment, drawPaint)
        }
        for (i in points.indices) {
            canvas.drawCircle(
                profile.x[i].toFloat(),
                profile.y[i].toFloat(),
                profile.halfWidths[i].coerceAtLeast(MIN_RADIUS),
                drawPaint
            )
        }
    }

    fun widthFactors(
        stroke: InkStroke,
        width: Float,
        height: Float,
        density: Float,
        viewportZoom: Float = 1f
    ): FloatArray = profile(stroke, width, height, density, viewportZoom).halfWidths

    private fun profile(
        stroke: InkStroke,
        width: Float,
        height: Float,
        density: Float,
        viewportZoom: Float
    ): Profile {
        val points = stroke.points
        if (points.isEmpty()) return Profile(DoubleArray(0), DoubleArray(0), FloatArray(0))

        val rawX = DoubleArray(points.size) { (points[it].x * width).toDouble() }
        val rawY = DoubleArray(points.size) { (points[it].y * height).toDouble() }
        val rawSteps = DoubleArray(points.size)
        for (i in 1 until points.size) {
            rawSteps[i] = hypot(rawX[i] - rawX[i - 1], rawY[i] - rawY[i - 1])
        }

        val zoom = viewportZoom.coerceAtLeast(MIN_ZOOM).toDouble()
        val pxPerDp = density.coerceAtLeast(MIN_DENSITY).toDouble()
        val smoothScale = (1.0 / zoom).coerceAtMost(1.0)
        val smoothLength = REFERENCE_SPACING * smoothScale
        val x = emaByArc(rawX, rawSteps, smoothLength)
        val y = emaByArc(rawY, rawSteps, smoothLength)
        val pressure = emaByArc(
            DoubleArray(points.size) { points[it].pressure.coerceIn(0f, 1f).toDouble() },
            rawSteps,
            smoothLength
        )
        val arc = DoubleArray(points.size)
        for (i in 1 until points.size) {
            arc[i] = arc[i - 1] + hypot(x[i] - x[i - 1], y[i] - y[i - 1])
        }
        val rawArc = DoubleArray(points.size)
        for (i in 1 until points.size) rawArc[i] = rawArc[i - 1] + rawSteps[i]

        val baseWidth = (stroke.width * width / DOCUMENT_WIDTH).toDouble()
        val speed = speedFactors(stroke, rawSteps, rawArc, arc, baseWidth, zoom / pxPerDp)
        val taperSteepness = 2.0 * ln((1.0 - TAPER_TAIL) / TAPER_TAIL)
        val taperEnabled = stroke.taperEnabled && arc.last() >= TAPER_MIN_LENGTH_PX * smoothScale
        val halfWidths = FloatArray(points.size) { i ->
            val pressureFactor = if (!stroke.pressureEnabled) {
                1.0
            } else {
                val easedPressure = logistic(pressure[i], PRESSURE_STEEPNESS)
                val minimum = stroke.pressureMinFactor.coerceIn(0f, 1f).toDouble()
                minimum + (1.0 - minimum) * easedPressure
            }
            val taperFactor = if (!taperEnabled) {
                1.0
            } else {
                val edge = ((arc.last() - arc[i]) / arc.last()).coerceIn(0.0, 1.0)
                val minimum = stroke.taperMinFactor.coerceIn(0f, 1f).toDouble()
                minimum + (1.0 - minimum) * logistic(edge, taperSteepness)
            }
            (baseWidth * pressureFactor * speed[i] * taperFactor * 0.5).toFloat()
        }
        return Profile(x, y, halfWidths)
    }

    private fun speedFactors(
        stroke: InkStroke,
        steps: DoubleArray,
        rawArc: DoubleArray,
        path: DoubleArray,
        baseWidth: Double,
        dpPerPx: Double
    ): DoubleArray {
        val points = stroke.points
        val out = DoubleArray(points.size) { 1.0 }
        val strength = stroke.speedStrength.coerceIn(0f, MAX_SPEED_STRENGTH).toDouble()
        if (strength <= 0.0 || points.size < 2) return out

        val top = stroke.speedTop.coerceIn(MIN_TOP_SPEED, MAX_TOP_SPEED).toDouble()
        val floor = SPEED_FLOOR * top / dpPerPx
        val movingTime = DoubleArray(points.size)
        for (i in 1 until points.size) {
            val elapsed = (points[i].elapsedMillis - points[i - 1].elapsedMillis).coerceAtLeast(0L).toDouble()
            val maxMovingTime = if (floor > 0.0) steps[i] / floor else elapsed
            movingTime[i] = movingTime[i - 1] + min(elapsed, maxMovingTime)
        }

        val rawFactors = DoubleArray(points.size) { i ->
            val velocity = windowSpeed(movingTime, rawArc, i) * dpPerPx
            1.0 - strength * smoothstep(0.0, top, velocity)
        }
        val sigma = baseWidth * stroke.speedSmoothing.coerceIn(0f, 100f) / 100.0
        if (sigma <= 0.0) return rawFactors

        val reach = SPEED_BLUR_REACH * sigma
        for (i in points.indices) {
            var weighted = 0.0
            var weights = 0.0
            for (j in points.indices) {
                val distance = abs(path[j] - path[i])
                if (distance > reach) continue
                val ratio = distance / reach
                val q = 1.0 - ratio * ratio
                val ownArc = (if (j > 0) path[j] - path[j - 1] else 0.0) +
                    (if (j < points.lastIndex) path[j + 1] - path[j] else 0.0)
                val weight = q * q * q * ownArc
                weighted += weight * rawFactors[j]
                weights += weight
            }
            out[i] = if (weights > 0.0) weighted / weights else rawFactors[i]
        }
        return out
    }

    private fun windowSpeed(movingTime: DoubleArray, arc: DoubleArray, index: Int): Double {
        val total = movingTime.last()
        if (total <= 0.0) return 0.0
        var start = movingTime[index] - SPEED_WINDOW_MS
        var end = movingTime[index] + SPEED_WINDOW_MS
        if (start < 0.0) {
            end -= start
            start = 0.0
        }
        if (end > total) {
            start = max(start - (end - total), 0.0)
            end = total
        }
        if (end <= start) return 0.0
        return (arcAt(movingTime, arc, end) - arcAt(movingTime, arc, start)) / (end - start)
    }

    private fun arcAt(time: DoubleArray, arc: DoubleArray, target: Double): Double {
        var low = 0
        var high = time.lastIndex
        while (low < high) {
            val middle = (low + high) / 2
            if (time[middle] < target) low = middle + 1 else high = middle
        }
        if (low == 0) return arc[0]
        val span = time[low] - time[low - 1]
        if (span <= 0.0) return arc[low]
        val fraction = ((target - time[low - 1]) / span).coerceIn(0.0, 1.0)
        return arc[low - 1] + (arc[low] - arc[low - 1]) * fraction
    }

    private fun emaByArc(values: DoubleArray, steps: DoubleArray, length: Double): DoubleArray {
        if (values.isEmpty() || length <= 0.0) return values.copyOf()
        val out = DoubleArray(values.size)
        out[0] = values[0]
        for (i in 1 until values.size) {
            val distance = steps[i]
            if (distance <= MIN_STEP) {
                out[i] = out[i - 1]
                continue
            }
            val decay = exp(-distance / length)
            val slope = (values[i] - values[i - 1]) * length * (1.0 - decay) / distance
            out[i] = decay * out[i - 1] + values[i] - decay * values[i - 1] - slope
        }
        return out
    }

    private fun logistic(value: Double, steepness: Double): Double {
        val lower = 1.0 / (1.0 + exp(steepness * 0.5))
        val upper = 1.0 / (1.0 + exp(-steepness * 0.5))
        val sigmoid = 1.0 / (1.0 + exp(-steepness * (value.coerceIn(0.0, 1.0) - 0.5)))
        return ((sigmoid - lower) / (upper - lower)).coerceIn(0.0, 1.0)
    }

    private fun smoothstep(low: Double, high: Double, value: Double): Double {
        if (high <= low) return if (value >= high) 1.0 else 0.0
        val t = ((value - low) / (high - low)).coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    private const val DOCUMENT_WIDTH = 600f
    private const val REFERENCE_SPACING = 1.5
    private const val SPEED_WINDOW_MS = 25.0
    private const val SPEED_FLOOR = 0.1
    private const val SPEED_BLUR_REACH = 3.0
    private const val TAPER_MIN_LENGTH_PX = 8.0
    private const val TAPER_TAIL = 0.01
    private const val PRESSURE_STEEPNESS = 8.0
    private const val MAX_SPEED_STRENGTH = 0.92f
    private const val MIN_TOP_SPEED = 0.2f
    private const val MAX_TOP_SPEED = 1.8f
    private const val MIN_DENSITY = 0.1f
    private const val MIN_ZOOM = 0.1f
    private const val MIN_TANGENT_LENGTH = 1e-6
    private const val MIN_STEP = 1e-9
    private const val MIN_RADIUS = 0.5f
}
