package com.example.annotation

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin

enum class RulerButton { LockPosition, LockAngle }

/**
 * Exact Folio Ruler geometry & renderer with Inkora warm gold/espresso accent styling on buttons/frame
 * while preserving 100% of Folio's straightedge snapping, cm/mm ticks, lock buttons, rotation handles, and 4° snap.
 */
class Ruler {
    var visible = false
    var cx = 0f
    var cy = 0f
    var angle = 0f
    var thickness = 0f
    var lockPosition = false
    var lockAngle = false
    var initialized = false

    val dx get() = cos(angle)
    val dy get() = sin(angle)

    fun across(x: Float, y: Float) = (x - cx) * -dy + (y - cy) * dx
    fun bodyContains(x: Float, y: Float) = abs(across(x, y)) <= thickness / 2f
    fun snapSideAt(x: Float, y: Float, edgeTolerance: Float): Int? {
        val offset = across(x, y)
        if (abs(offset) > thickness / 2f + edgeTolerance.coerceAtLeast(0f)) return null
        return if (offset >= 0f) 1 else -1
    }

    fun projectToEdge(x: Float, y: Float, side: Int): PointF {
        val offset = across(x, y) - side * thickness / 2f
        return PointF(x + dy * offset, y - dx * offset)
    }

    fun placeDefault(width: Int, height: Int, density: Float) {
        cx = width / 2f
        cy = height * 0.45f
        thickness = 96f * density
        angle = 0f
        initialized = true
    }

    private fun span(width: Int, height: Int) = minOf(width, height).toFloat()
    fun buttonRadius() = thickness * 0.17f
    fun handleRadius() = thickness * 0.2f
    fun handleDistance(width: Int, height: Int) = span(width, height) * 0.26f
    fun labelDistance(width: Int, height: Int) = span(width, height) * 0.42f

    fun buttonCenters(): List<Pair<RulerButton, PointF>> {
        val step = buttonRadius() * 2.6f
        return listOf(
            RulerButton.LockPosition to PointF(cx - dx * step / 2f, cy - dy * step / 2f),
            RulerButton.LockAngle to PointF(cx + dx * step / 2f, cy + dy * step / 2f)
        )
    }

    fun hitButton(x: Float, y: Float, tolerance: Float): RulerButton? =
        buttonCenters().firstOrNull { hypot(it.second.x - x, it.second.y - y) <= maxOf(tolerance, buttonRadius()) }?.first

    fun handleCenters(distance: Float) = listOf(
        PointF(cx + dx * distance, cy + dy * distance),
        PointF(cx - dx * distance, cy - dy * distance)
    )

    fun hitHandle(x: Float, y: Float, distance: Float, tolerance: Float): Int? =
        handleCenters(distance).indexOfFirst { hypot(it.x - x, it.y - y) <= maxOf(tolerance, handleRadius()) }
            .takeIf { it >= 0 }

    companion object {
        const val AXIS_SNAP_DEGREES = 4.0
        fun snapToAxes(raw: Float): Float {
            val quarter = (PI / 2).toFloat()
            val nearest = round(raw / quarter) * quarter
            return if (abs(raw - nearest) <= Math.toRadians(AXIS_SNAP_DEGREES)) nearest else raw
        }
    }
}

object RulerRenderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE622180A.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3BA45.toInt(); style = Paint.Style.STROKE; strokeWidth = 2.4f }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF7E4A6.toInt(); strokeWidth = 1.6f }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8EBCB.toInt(); textAlign = Paint.Align.CENTER }
    private val button = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A1206.toInt() }
    private val boxEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3BA45.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f }
    private val ticks = FloatArray(4 * 2400)

    fun draw(canvas: Canvas, ruler: Ruler, width: Int, height: Int, density: Float, pxPerCm: Float) {
        val reach = hypot(width.toFloat(), height.toFloat())
        val half = ruler.thickness / 2f
        canvas.save()
        canvas.translate(ruler.cx, ruler.cy)
        canvas.rotate(Math.toDegrees(ruler.angle.toDouble()).toFloat())
        canvas.drawRect(-reach, -half, reach, half, fill)
        canvas.drawLine(-reach, -half, reach, -half, edge)
        canvas.drawLine(-reach, half, reach, half, edge)

        val mm = pxPerCm / 10f
        val showMm = mm >= 3.2f
        var cmStep = 1
        while (pxPerCm * cmStep < 44f * density / 2f && cmStep < 100) {
            cmStep = when (cmStep) { 1 -> 2; 2 -> 5; else -> cmStep * 2 }
        }
        val unit = if (showMm) mm else pxPerCm * cmStep
        val first = (-reach / unit).toInt() - 1
        val last = (reach / unit).toInt() + 1
        var n = 0
        text.textSize = ruler.thickness * 0.2f
        for (i in first..last) {
            if (n + 8 > ticks.size) break
            val s = i * unit
            val isCm = if (showMm) i % 10 == 0 else true
            val isHalf = showMm && i % 5 == 0
            val length = ruler.thickness * if (isCm) 0.3f else if (isHalf) 0.2f else 0.12f
            ticks[n++] = s; ticks[n++] = -half; ticks[n++] = s; ticks[n++] = -half + length
            ticks[n++] = s; ticks[n++] = half; ticks[n++] = s; ticks[n++] = half - length
            if (isCm && keepLabel(s, ruler, width, height)) {
                val cm = if (showMm) i / 10 else i * cmStep
                canvas.drawText(abs(cm).toString(), s, text.textSize * 0.35f, text)
            }
        }
        canvas.drawLines(ticks, 0, n, tick)
        canvas.restore()

        val radius = ruler.buttonRadius()
        ruler.buttonCenters().forEach { (kind, p) ->
            val on = if (kind == RulerButton.LockPosition) ruler.lockPosition else ruler.lockAngle
            button.color = if (on) 0xFFF3BA45.toInt() else 0xFF2D200C.toInt()
            canvas.drawCircle(p.x, p.y, radius, button)
            boxEdge.strokeWidth = 1.6f * density
            canvas.drawCircle(p.x, p.y, radius, boxEdge)
            glyph.strokeWidth = 2.1f * density
            glyph.color = if (on) 0xFF140E05.toInt() else 0xFFF8EBCB.toInt()
            val g = radius * 0.48f
            if (kind == RulerButton.LockPosition) {
                canvas.drawCircle(p.x, p.y, g * 0.6f, glyph)
                canvas.drawLine(p.x - g * 1.2f, p.y, p.x + g * 1.2f, p.y, glyph)
                canvas.drawLine(p.x, p.y - g * 1.2f, p.x, p.y + g * 1.2f, glyph)
            } else {
                canvas.drawLine(p.x - g, p.y + g * 0.7f, p.x + g, p.y + g * 0.7f, glyph)
                canvas.drawLine(p.x - g, p.y + g * 0.7f, p.x + g * 0.6f, p.y - g * 0.8f, glyph)
            }
        }

        val handleR = ruler.handleRadius()
        ruler.handleCenters(ruler.handleDistance(width, height)).forEach { p ->
            button.color = 0xFF2D200C.toInt()
            canvas.drawCircle(p.x, p.y, handleR, button)
            boxEdge.strokeWidth = 2.2f * density
            canvas.drawCircle(p.x, p.y, handleR, boxEdge)
            glyph.strokeWidth = 2.1f * density
            glyph.color = 0xFFF7E4A6.toInt()
            val arc = RectF(p.x - handleR * 0.5f, p.y - handleR * 0.5f, p.x + handleR * 0.5f, p.y + handleR * 0.5f)
            canvas.drawArc(arc, 200f, 120f, false, glyph)
            canvas.drawArc(arc, 20f, 120f, false, glyph)
        }

        val degrees = ((Math.toDegrees(ruler.angle.toDouble()) % 360 + 360) % 360).let { round(it).toInt() % 360 }
        text.textSize = ruler.thickness * 0.28f
        text.typeface = Typeface.DEFAULT_BOLD
        for (side in listOf(-1, 1)) {
            val d = ruler.labelDistance(width, height) * side
            val x = ruler.cx + ruler.dx * d
            val y = ruler.cy + ruler.dy * d
            val w = text.measureText("359°") * 0.65f + 16f * density
            val h = text.textSize * 1.4f
            canvas.drawRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, box)
            canvas.drawRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, boxEdge)
            canvas.drawText("$degrees°", x, y + text.textSize * 0.35f, text)
        }
        text.typeface = Typeface.DEFAULT
    }

    private fun keepLabel(s: Float, ruler: Ruler, width: Int, height: Int): Boolean {
        val clear = ruler.handleRadius() * 1.5f
        if (abs(s) < ruler.buttonRadius() * 3.4f) return false
        val handle = ruler.handleDistance(width, height)
        val label = ruler.labelDistance(width, height)
        if (abs(abs(s) - handle) < clear) return false
        return abs(abs(s) - label) >= ruler.thickness * 0.9f
    }

    fun angleBetween(ax: Float, ay: Float, bx: Float, by: Float) = atan2(by - ay, bx - ax)
}
