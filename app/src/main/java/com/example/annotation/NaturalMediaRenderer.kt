package com.example.annotation

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 100% exact port of Folio's NaturalMediaRenderer:
 * Procedural 128x128 paper tooth BitmapShader + ColorMatrixColorFilter for Pencil & Chalk,
 * distance-resampled deterministic Spray dots, and parallel bristle-trace Paint brush with dryness runout.
 */
class NaturalMediaRenderer {
    var heightUnits = JetpackInkEngine.DOCUMENT_HEIGHT
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val tile = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
        val random = java.util.Random(57421)
        val pixels = IntArray(128 * 128) {
            val tooth = random.nextInt(256)
            Color.argb(tooth, 255, 255, 255)
        }
        setPixels(pixels, 0, 128, 0, 0, 128, 128)
    }
    private val shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    private val filters = arrayOfNulls<ColorMatrixColorFilter>(33)
    private var filterKey = Long.MIN_VALUE

    private fun grainFilter(color: Int, strength: Float, pressure: Float): ColorMatrixColorFilter {
        val key = color.toLong() shl 8 or (strength * 100).roundToInt().toLong()
        if (key != filterKey) {
            filters.fill(null)
            filterKey = key
        }
        val level = (pressure.coerceIn(0f, 1f) * 32f).roundToInt()
        filters[level]?.let { return it }
        val p = level / 32f
        val heavy = 170f * strength / (1f + 2f * strength)
        val cutoff = heavy + (1f - p) * (180f * strength - heavy).coerceAtLeast(0f)
        val peak = Color.alpha(color) * (0.45f + 0.55f * p)
        val slope = peak / (255f - cutoff)
        val cm = floatArrayOf(
            0f, 0f, 0f, 0f, Color.red(color).toFloat(),
            0f, 0f, 0f, 0f, Color.green(color).toFloat(),
            0f, 0f, 0f, 0f, Color.blue(color).toFloat(),
            0f, 0f, 0f, slope, -slope * cutoff
        )
        return ColorMatrixColorFilter(cm).also { filters[level] = it }
    }

    private val matrix = Matrix()

    fun draw(canvas: Canvas, points: List<InkPoint>, style: BrushStyle) {
        if (points.isEmpty()) return
        val pencil = style.name == "Pencil"
        paint.color = style.color
        paint.shader = shader
        val grain = style.grain.coerceIn(0.4f, 4f)
        val scale = if (grain.isFinite()) grain * 0.65f else 0.65f
        matrix.setScale(scale, scale)
        matrix.postRotate(if (style.angle.isFinite()) style.angle else 0f)
        try {
            shader.setLocalMatrix(matrix)
        } catch (_: Exception) {
            matrix.reset()
        }
        val baseAlpha = Color.alpha(style.color)
        val strength = if (style.texture.isFinite()) style.texture.coerceIn(0f, 1f) else 0f

        fun segment(a: InkPoint, b: InkPoint) {
            val p = ((a.pressure + b.pressure) * 0.5f).coerceIn(0f, 1f)
            paint.strokeWidth = style.width * if (pencil) (0.68f + 0.32f * p) else (0.5f + 0.5f * p)
            paint.alpha = 255
            paint.colorFilter = grainFilter(style.color, strength, p)
            canvas.drawLine(a.x * 600f, a.y * heightUnits, b.x * 600f, b.y * heightUnits, paint)
        }

        if (style.name == "Paint brush") {
            drawBristles(canvas, points, style)
            return
        }

        if (style.name == "Spray") {
            paint.shader = null
            paint.colorFilter = null
            paint.style = Paint.Style.FILL
            var distance = 0f
            var next = 0f
            var dab = 0
            val spacing = max(0.7f, style.width * 0.08f)

            fun spray(x: Float, y: Float, pressure: Float) {
                val random = java.util.Random(81281L + dab++ * 8191L)
                val dot = max(0.7f, style.width * 0.03f) * style.grain.coerceIn(0.4f, 4f)
                repeat(12) {
                    val angle = random.nextFloat() * PI * 2
                    val radius = sqrt(random.nextFloat()) * style.width * 0.5f
                    paint.alpha = (baseAlpha * (0.5f + pressure * 0.5f) * (1f - radius / style.width))
                        .toInt().coerceIn(0, 255)
                    canvas.drawCircle(
                        x + cos(angle).toFloat() * radius,
                        y + sin(angle).toFloat() * radius,
                        dot * (0.6f + random.nextFloat() * 0.8f),
                        paint
                    )
                }
            }

            if (points.size == 1) {
                spray(points[0].x * 600f, points[0].y * heightUnits, points[0].pressure)
            }
            points.zipWithNext().forEach { (a, b) ->
                val ax = a.x * 600f
                val ay = a.y * heightUnits
                val dx = (b.x - a.x) * 600f
                val dy = (b.y - a.y) * heightUnits
                val length = hypot(dx, dy).coerceIn(0.0001f, 10000f)
                while (next <= distance + length && length > 0.0001f && distance < 10000f) {
                    val t = ((next - distance) / length).coerceIn(0f, 1f)
                    spray(ax + dx * t, ay + dy * t, a.pressure + (b.pressure - a.pressure) * t)
                    next += spacing
                }
                distance = (distance + length).coerceIn(0f, 10000f)
                next = next.coerceIn(0f, 10000f)
            }
            paint.style = Paint.Style.STROKE
        } else {
            if (points.size == 1) segment(points.first(), points.first())
            else for (i in 1 until points.size) segment(points[i - 1], points[i])
        }
        paint.shader = null
        paint.colorFilter = null
    }

    private fun drawBristles(canvas: Canvas, points: List<InkPoint>, style: BrushStyle) {
        paint.shader = null
        paint.colorFilter = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        val width = style.width.coerceIn(0.5f, 200f)
        val count = (width * 1.4f / style.grain.coerceIn(0.4f, 4f)).roundToInt().coerceIn(5, 40)
        val random = java.util.Random(4271L + count)
        val offsets = FloatArray(count) { (it + 0.5f) / count - 0.5f + (random.nextFloat() - 0.5f) * 0.6f / count }
        val thickness = FloatArray(count) { width / count * (1.2f + random.nextFloat() * 1.2f) }
        val load = FloatArray(count) { 0.55f + random.nextFloat() * 0.45f }
        val dryness = (if (style.texture.isFinite()) style.texture else 0f).coerceIn(0f, 1f)
        val baseAlpha = Color.alpha(style.color)
        paint.color = style.color
        if (points.size == 1) {
            val p = points[0]
            paint.style = Paint.Style.FILL
            paint.alpha = (baseAlpha * (0.5f + 0.5f * p.pressure)).toInt().coerceIn(0, 255)
            canvas.drawCircle(p.x * 600f, p.y * heightUnits, width * (0.25f + 0.25f * p.pressure), paint)
            paint.style = Paint.Style.STROKE
            return
        }

        val n = points.size
        val xs = FloatArray(n) { points[it].x * 600f }
        val ys = FloatArray(n) { points[it].y * heightUnits }
        val nxs = FloatArray(n)
        val nys = FloatArray(n)
        val dist = FloatArray(n)
        for (i in 0 until n) {
            val dx = xs[minOf(i + 1, n - 1)] - xs[maxOf(i - 1, 0)]
            val dy = ys[minOf(i + 1, n - 1)] - ys[maxOf(i - 1, 0)]
            val len = hypot(dx, dy)
            if (len > 0.001f && len.isFinite()) {
                nxs[i] = -dy / len
                nys[i] = dx / len
            } else if (i > 0) {
                nxs[i] = nxs[i - 1]
                nys[i] = nys[i - 1]
            } else {
                nys[i] = 1f
            }
            if (i > 0) {
                dist[i] = dist[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]).let { if (it.isFinite()) it else 0f }
            }
        }
        paint.strokeCap = Paint.Cap.BUTT
        paint.strokeJoin = Paint.Join.ROUND
        val chunk = max(4f, width * 1.5f)
        val path = Path()
        for (k in 0 until count) {
            var start = 0
            while (start < n - 1) {
                var end = start + 1
                while (end < n - 1 && dist[end] - dist[start] < chunk) end++
                var pressure = 0f
                path.rewind()
                for (i in start..end) {
                    val p = points[i].pressure.coerceIn(0f, 1f)
                    pressure += p
                    val spread = width * (0.35f + 0.65f * p) * offsets[k]
                    if (i == start) path.moveTo(xs[i] + nxs[i] * spread, ys[i] + nys[i] * spread)
                    else path.lineTo(xs[i] + nxs[i] * spread, ys[i] + nys[i] * spread)
                }
                pressure /= (end - start + 1)
                val remaining = (1f - dryness * dist[end] / (width * 45f)).coerceIn(0.2f, 1f)
                val deposit = load[k] * remaining - dryness * 0.35f * (1f - load[k])
                if (deposit > 0.05f) {
                    paint.strokeWidth = thickness[k] * (0.6f + 0.4f * pressure)
                    paint.alpha = (baseAlpha * deposit * (0.45f + 0.55f * pressure)).toInt().coerceIn(0, 255)
                    canvas.drawPath(path, paint)
                }
                start = end
            }
        }
        paint.strokeCap = Paint.Cap.ROUND
    }

    companion object {
        fun supports(name: String) = name in setOf("Pencil", "Chalk", "Spray", "Paint brush")
    }
}
