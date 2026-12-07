package com.example.annotation

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object InkTapeGeometry {
    fun selectionBounds(
        tape: InkTape,
        width: Float,
        height: Float,
        density: Float,
        zoom: Float
    ): RectF? {
        if (tape.points.isEmpty()) return null
        if (tape.style.mode == TapeMode.RECTANGLE && tape.points.size >= 2) {
            return rectBounds(tape, width, height, density, zoom)
        }
        val padding = tape.style.widthDp * density / zoom.coerceAtLeast(0.1f) / 2f
        return RectF(
            tape.points.minOf { it.x * width } - padding,
            tape.points.minOf { it.y * height } - padding,
            tape.points.maxOf { it.x * width } + padding,
            tape.points.maxOf { it.y * height } + padding
        )
    }

    fun intersectsPolygon(
        tape: InkTape,
        polygon: List<Offset>,
        width: Float,
        height: Float,
        density: Float,
        zoom: Float
    ): Boolean {
        if (tape.points.isEmpty() || polygon.size < 3) return false
        fun inTape(point: Offset) = contains(
            tape, point.x, point.y, width, height, density, zoom, reachDp = 0f
        )
        if (polygon.any(::inTape)) return true
        if (tape.points.any { InkGeometry.contains(Offset(it.x, it.y), polygon) }) return true

        fun segmentHits(ax: Float, ay: Float, bx: Float, by: Float): Boolean {
            val pixelLength = hypot((bx - ax) * width, (by - ay) * height)
            val steps = kotlin.math.ceil(pixelLength / (4f * density.coerceAtLeast(0.5f))).toInt().coerceAtLeast(1)
            return (0..steps).any { step ->
                val fraction = step.toFloat() / steps
                inTape(Offset(ax + (bx - ax) * fraction, ay + (by - ay) * fraction))
            }
        }
        val polygonEdgesHitTape = polygon.indices.any { index ->
            val start = polygon[index]
            val end = polygon[(index + 1) % polygon.size]
            segmentHits(start.x, start.y, end.x, end.y)
        }
        if (polygonEdgesHitTape) return true

        return tape.points.indices.drop(1).any { index ->
            val start = tape.points[index - 1]
            val end = tape.points[index]
            val pixelLength = hypot((end.x - start.x) * width, (end.y - start.y) * height)
            val steps = kotlin.math.ceil(pixelLength / (4f * density.coerceAtLeast(0.5f))).toInt().coerceAtLeast(1)
            (0..steps).any { step ->
                val fraction = step.toFloat() / steps
                InkGeometry.contains(
                    Offset(start.x + (end.x - start.x) * fraction, start.y + (end.y - start.y) * fraction),
                    polygon
                )
            }
        }
    }

    fun contains(
        tape: InkTape,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        density: Float,
        zoom: Float,
        reachDp: Float
    ): Boolean {
        val points = tape.points
        if (points.isEmpty()) return false
        val px = x * width
        val py = y * height
        val reach = reachDp * density / zoom.coerceAtLeast(0.1f)
        if (tape.style.mode == TapeMode.RECTANGLE && points.size >= 2) {
            val rect = rectBounds(tape, width, height, density, zoom)
            val left = rect.left
            val right = rect.right
            val top = rect.top
            val bottom = rect.bottom
            if (!tape.peeled) {
                return px in (left - reach)..(right + reach) && py in (top - reach)..(bottom + reach)
            }
            return listOf(
                distanceToSegment(px, py, left, top, right, top),
                distanceToSegment(px, py, right, top, right, bottom),
                distanceToSegment(px, py, right, bottom, left, bottom),
                distanceToSegment(px, py, left, bottom, left, top)
            ).minOrNull()!! <= reach
        }

        val halfWidth = tape.style.widthDp * density / zoom.coerceAtLeast(0.1f) / 2f
        val pathDistance = points.indices.drop(1).minOfOrNull { index ->
            distanceToSegment(
                px,
                py,
                points[index - 1].x * width,
                points[index - 1].y * height,
                points[index].x * width,
                points[index].y * height
            )
        } ?: hypot(px - points[0].x * width, py - points[0].y * height)
        return if (tape.peeled) abs(pathDistance - halfWidth) <= reach + halfWidth * 0.15f
        else pathDistance <= halfWidth + reach
    }

    fun draw(
        canvas: Canvas,
        tape: InkTape,
        width: Float,
        height: Float,
        density: Float,
        zoom: Float
    ) {
        if (tape.points.isEmpty()) return
        val outline = outlinePath(tape, width, height, density, zoom)
        val body = bodyPath(tape, outline, width, height, density, zoom)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (tape.peeled) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * density / zoom.coerceAtLeast(0.1f)
            paint.color = tape.style.color
            paint.pathEffect = DashPathEffect(floatArrayOf(8f * density, 5f * density), 0f)
            canvas.drawPath(body, paint)
            return
        }
        paint.style = Paint.Style.FILL
        paint.color = tape.style.color or (0xFF shl 24)
        canvas.drawPath(body, paint)
        if (tape.style.pattern == TapePattern.SOLID) return

        val bounds = RectF()
        body.computeBounds(bounds, true)
        val spacing = (9f * density / zoom.coerceAtLeast(0.1f)).coerceAtLeast(2f)
        val detailColor = if (luminance(tape.style.color) > 0.45f) 0x883E2B0D.toInt() else 0x88FFF0C0.toInt()
        canvas.save()
        canvas.clipPath(body)
        paint.reset()
        paint.isAntiAlias = true
        paint.color = detailColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (1.4f * density / zoom.coerceAtLeast(0.1f)).coerceAtLeast(0.6f)
        when (tape.style.pattern) {
            TapePattern.SOLID -> Unit
            TapePattern.STRIPES -> {
                val diagonalReach = hypot(bounds.width(), bounds.height()) + spacing
                var offset = -diagonalReach
                while (offset <= diagonalReach) {
                    canvas.drawLine(
                        bounds.left + offset,
                        bounds.bottom,
                        bounds.left + offset + diagonalReach,
                        bounds.top,
                        paint
                    )
                    offset += spacing * 1.5f
                }
            }
            TapePattern.DOTS -> {
                paint.style = Paint.Style.FILL
                var y = bounds.top + spacing / 2f
                var row = 0
                while (y < bounds.bottom) {
                    var x = bounds.left + spacing / 2f + if (row % 2 == 0) 0f else spacing / 2f
                    while (x < bounds.right) {
                        canvas.drawCircle(x, y, (1.2f * density / zoom).coerceAtLeast(0.6f), paint)
                        x += spacing
                    }
                    y += spacing
                    row++
                }
            }
            TapePattern.GRID -> {
                var x = bounds.left
                while (x <= bounds.right) {
                    canvas.drawLine(x, bounds.top, x, bounds.bottom, paint)
                    x += spacing
                }
                var y = bounds.top
                while (y <= bounds.bottom) {
                    canvas.drawLine(bounds.left, y, bounds.right, y, paint)
                    y += spacing
                }
            }
        }
        canvas.restore()
    }

    private fun outlinePath(tape: InkTape, width: Float, height: Float, density: Float, zoom: Float): Path =
        Path().apply {
            val points = tape.points
            if (tape.style.mode == TapeMode.RECTANGLE && points.size >= 2) {
                val rect = rectBounds(tape, width, height, density, zoom)
                moveTo(rect.left, rect.top)
                lineTo(rect.right, rect.top)
                lineTo(rect.right, rect.bottom)
                lineTo(rect.left, rect.bottom)
                close()
            } else {
                val first = points.first()
                moveTo(first.x * width, first.y * height)
                points.drop(1).forEach { lineTo(it.x * width, it.y * height) }
            }
        }

    private fun bodyPath(
        tape: InkTape,
        outline: Path,
        width: Float,
        height: Float,
        density: Float,
        zoom: Float
    ): Path {
        if (tape.style.mode == TapeMode.RECTANGLE) {
            val rect = rectBounds(tape, width, height, density, zoom)
            return Path().apply { addRect(rect, Path.Direction.CW) }
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = tape.style.widthDp * density / zoom.coerceAtLeast(0.1f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        return Path().also { strokePaint.getFillPath(outline, it) }
    }

    private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val lengthSq = dx * dx + dy * dy
        if (lengthSq <= 0.0001f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lengthSq).coerceIn(0f, 1f)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    private fun rectBounds(
        tape: InkTape,
        width: Float,
        height: Float,
        density: Float,
        zoom: Float
    ): RectF {
        val first = tape.points.first()
        val last = tape.points.last()
        var left = min(first.x, last.x) * width
        var right = max(first.x, last.x) * width
        var top = min(first.y, last.y) * height
        var bottom = max(first.y, last.y) * height
        val minimum = 8f * density / zoom.coerceAtLeast(0.1f)
        if (right - left < minimum) {
            val center = (left + right) / 2f
            left = center - minimum / 2f
            right = center + minimum / 2f
        }
        if (bottom - top < minimum) {
            val center = (top + bottom) / 2f
            top = center - minimum / 2f
            bottom = center + minimum / 2f
        }
        return RectF(left, top, right, bottom)
    }

    private fun luminance(color: Int): Float =
        (0.2126f * ((color shr 16) and 0xFF) + 0.7152f * ((color shr 8) and 0xFF) + 0.0722f * (color and 0xFF)) / 255f
}
