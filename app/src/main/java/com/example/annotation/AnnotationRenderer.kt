package com.example.annotation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderEffect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import java.io.File
import kotlin.math.roundToInt

/**
 * Unified high-performance Canvas renderer for all Folio annotation primitives:
 * Jetpack Ink & NaturalMedia strokes, 2D & 3D shapes, Sticky notes, Text & Timestamp cards,
 * Stickers & Inserted Images, and 3-layer glowing Laser marks.
 */
object AnnotationRenderer {
    private class Scratch {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val neonPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val path = Path()
        val bounds = RectF()
        val ink = JetpackInkEngine()
    }

    private val local = ThreadLocal.withInitial { Scratch() }

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {}

    fun loadOrCacheBitmap(context: Context, path: String): Bitmap? {
        bitmapCache[path]?.let { if (!it.isRecycled) return it }
        val bmp = runCatching {
            if (path.startsWith("content://") || path.startsWith("file://")) {
                context.contentResolver.openInputStream(Uri.parse(path))?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    val bytes = stream.readBytes()
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    val maxDim = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
                    val sample = (maxDim / 1024).coerceAtLeast(1)
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                }
            } else {
                val file = File(path)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            }
        }.getOrNull()
        if (bmp != null) bitmapCache.put(path, bmp)
        return bmp
    }

    fun getOrRenderStickerBitmap(emoji: String): Bitmap {
        val key = "sticker:$emoji"
        bitmapCache[key]?.let { if (!it.isRecycled) return it }
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size * 0.76f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(emoji, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
        bitmapCache.put(key, bitmap)
        return bitmap
    }

    fun typefaceFor(text: InkText): Typeface {
        val base = when (text.font) {
            "Serif" -> Typeface.SERIF
            "Mono" -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
        val style = when {
            text.bold && text.italic -> Typeface.BOLD_ITALIC
            text.bold -> Typeface.BOLD
            text.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(base, style)
    }

    fun drawStroke(
        canvas: Canvas,
        stroke: InkStroke,
        width: Float,
        height: Float,
        ink: JetpackInkEngine? = null,
        viewportZoom: Float = 1f
    ) {
        if (stroke.points.isEmpty()) return
        if (SolidPen.isCoded(stroke)) {
            drawSolid(canvas, stroke, width, height)
            return
        }
        if (stroke.engine == "shape-v1") {
            val scratch = local.get()!!
            val path = scratch.path.apply {
                rewind()
                moveTo(stroke.points.first().x * width, stroke.points.first().y * height)
                for (i in 1 until stroke.points.size) lineTo(stroke.points[i].x * width, stroke.points[i].y * height)
                if (stroke.filled) close()
            }
            val paint = scratch.paint.apply {
                reset()
                isAntiAlias = true
                color = stroke.color
                strokeWidth = (stroke.width * width / 600f).coerceAtLeast(0.5f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                style = if (stroke.filled) Paint.Style.FILL else Paint.Style.STROKE
            }
            if (stroke.filled) {
                paint.color = stroke.fillColor ?: stroke.color
                canvas.drawPath(path, paint)
            }
            paint.color = stroke.color
            paint.style = Paint.Style.STROKE
            val unit = paint.strokeWidth.coerceAtLeast(1f)
            paint.pathEffect = when (stroke.lineStyle) {
                "dotted" -> DashPathEffect(floatArrayOf(unit, unit * 2.4f), 0f)
                "dashed" -> DashPathEffect(floatArrayOf(unit * 6f, unit * 4f), 0f)
                "dashdot" -> DashPathEffect(floatArrayOf(unit * 6f, unit * 3f, unit, unit * 3f), 0f)
                else -> null
            }
            canvas.drawPath(path, paint)
            paint.pathEffect = null
            return
        }
        if (JetpackInkEngine.supports(stroke.engine) && !stroke.filled) {
            val neon = stroke.brush == "Pen" && stroke.neon
            if (neon) drawNeonGlow(canvas, stroke.points, stroke.width, stroke.color, stroke.neonStrength, width, height, viewportZoom)
            val renderedStroke = if (neon) stroke.copy(color = neonBodyColor(stroke.color)) else stroke
            (ink ?: local.get()!!.ink).draw(canvas, renderedStroke, width, height, viewportZoom)
            if (neon) drawNeonCore(canvas, stroke.points, stroke.width, width, height)
            return
        }
        val scratch = local.get()!!
        val paint = scratch.paint.apply {
            reset()
            isAntiAlias = true
            color = stroke.color
            style = Paint.Style.STROKE
            strokeCap = if (stroke.brush == "Highlighter") Paint.Cap.SQUARE else Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        if (stroke.filled && stroke.points.size >= 3) {
            val path = scratch.path.apply {
                rewind()
                moveTo(stroke.points.first().x * width, stroke.points.first().y * height)
                for (i in 1 until stroke.points.size) {
                    val p = stroke.points[i]
                    lineTo(p.x * width, p.y * height)
                }
                close()
            }
            paint.style = Paint.Style.FILL
            paint.color = stroke.fillColor ?: stroke.color
            canvas.drawPath(path, paint)
            if (stroke.engine == FilledInkEraser.FORMAT) return
            paint.style = Paint.Style.STROKE
            paint.color = stroke.color
        }
        (ink ?: local.get()!!.ink).draw(canvas, stroke.copy(filled = false), width, height, viewportZoom)
    }

    fun drawNeonGlow(
        canvas: Canvas,
        points: List<InkPoint>,
        strokeWidth: Float,
        color: Int,
        strength: Float,
        width: Float,
        height: Float,
        zoom: Float
    ) {
        if (points.isEmpty() || strength <= 0f) return
        val path = neonPath(points, width, height) ?: return
        val level = strength.coerceIn(0f, 1f)
        val baseWidth = (strokeWidth * width / 600f).coerceAtLeast(0.5f)
        val floorRadius = 6f / zoom.coerceAtLeast(0.1f)
        val outerRadius = maxOf(baseWidth * (1.8f + 5f * level), floorRadius)
        val tightRadius = maxOf(baseWidth * (0.7f + 1.8f * level), 2.5f / zoom.coerceAtLeast(0.1f))
        val paint = local.get()!!.neonPaint.apply {
            reset()
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canvas.isHardwareAccelerated) {
            fun blur(radius: Float, alpha: Float) {
                paint.color = ((alpha * level * 255f).roundToInt().coerceIn(0, 255) shl 24) or
                    (color and 0x00FFFFFF)
                paint.strokeWidth = baseWidth
                paint.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
                canvas.drawPath(path, paint)
                paint.setRenderEffect(null)
            }
            blur(outerRadius, 0.42f)
            blur(tightRadius, 0.85f)
            return
        }
        fun bloom(radius: Float, maxAlpha: Float, rings: Int) {
            for (index in rings downTo 1) {
                val spread = index / rings.toFloat()
                val alpha = (maxAlpha * level * (0.25f + 0.75f * (1f - spread)) / rings * 255f)
                    .roundToInt().coerceIn(0, 255)
                paint.color = (alpha shl 24) or (color and 0x00FFFFFF)
                paint.strokeWidth = baseWidth + 2f * radius * spread
                canvas.drawPath(path, paint)
            }
        }
        bloom(outerRadius, 0.42f, 6)
        bloom(tightRadius, 0.85f, 4)
    }

    fun drawNeonCore(canvas: Canvas, points: List<InkPoint>, strokeWidth: Float, width: Float, height: Float) {
        if (points.isEmpty()) return
        val path = neonPath(points, width, height) ?: return
        val paint = local.get()!!.neonPaint.apply {
            reset()
            isAntiAlias = true
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = (strokeWidth * width / 600f * 0.3f).coerceAtLeast(0.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path, paint)
    }

    fun neonBodyColor(color: Int): Int {
        fun lift(channel: Int) = (channel + (255 - channel) * 0.1f).roundToInt().coerceIn(0, 255)
        return Color.rgb(lift(Color.red(color)), lift(Color.green(color)), lift(Color.blue(color)))
    }

    private fun neonPath(points: List<InkPoint>, width: Float, height: Float): Path? {
        if (points.isEmpty()) return null
        return local.get()!!.path.apply {
            rewind()
            moveTo(points.first().x * width, points.first().y * height)
            points.drop(1).forEach { lineTo(it.x * width, it.y * height) }
        }
    }

    private fun drawSolid(canvas: Canvas, stroke: InkStroke, width: Float, height: Float) {
        val paint = local.get()!!.paint.apply {
            reset()
            isAntiAlias = true
            strokeWidth = (stroke.width * width / 600f).coerceAtLeast(0.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        fun fillContours(code: Float, color: Int, fillType: Path.FillType) {
            val contours = SolidPen.silhouetteContours(stroke.points, code)
            if (contours.none { it.size >= 3 }) return
            val fill = Path().apply {
                this.fillType = fillType
                contours.filter { it.size >= 3 }.forEach { contour ->
                    moveTo(contour[0].x * width, contour[0].y * height)
                    contour.drop(1).forEach { lineTo(it.x * width, it.y * height) }
                    close()
                }
            }
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawPath(fill, paint)
        }
        if (stroke.filled) fillContours(SolidPen.SILHOUETTE, stroke.fillColor ?: stroke.color, Path.FillType.EVEN_ODD)
        fillContours(SolidPen.FILLED, stroke.color, Path.FillType.WINDING)
        val edges = Path()
        val hidden = Path()
        var previous: InkPoint? = null
        var run = -1f
        for (point in stroke.points) {
            if (point.pressure == SolidPen.SILHOUETTE || point.pressure == SolidPen.FILLED) {
                previous = null
                continue
            }
            val from = previous
            if (from != null && point.pressure != SolidPen.LIFT) {
                val path = if (point.pressure == SolidPen.HIDDEN) hidden else edges
                if (run != point.pressure) path.moveTo(from.x * width, from.y * height)
                path.lineTo(point.x * width, point.y * height)
            }
            run = point.pressure
            previous = point
        }
        paint.style = Paint.Style.STROKE
        paint.color = stroke.color
        val unit = paint.strokeWidth.coerceAtLeast(1f)
        paint.pathEffect = when (stroke.lineStyle) {
            "dotted" -> DashPathEffect(floatArrayOf(unit, unit * 2.4f), 0f)
            "dashed" -> DashPathEffect(floatArrayOf(unit * 6f, unit * 4f), 0f)
            "dashdot" -> DashPathEffect(floatArrayOf(unit * 6f, unit * 3f, unit, unit * 3f), 0f)
            else -> null
        }
        canvas.drawPath(edges, paint)
        paint.pathEffect = DashPathEffect(floatArrayOf(unit * 3f, unit * 3f), 0f)
        canvas.drawPath(hidden, paint)
        paint.pathEffect = null
    }

    fun drawSticky(canvas: Canvas, block: InkBlock, w: Float, h: Float) {
        val left = block.x * w
        val top = block.y * h
        val right = (block.x + block.width) * w
        val bottom = (block.y + block.height) * h
        val scratch = local.get()!!
        val paint = scratch.paint.apply { reset(); isAntiAlias = true }
        val fold = minOf(right - left, bottom - top) * 0.16f
        val path = scratch.path.apply {
            rewind()
            moveTo(left, top)
            lineTo(right, top)
            lineTo(right, bottom - fold)
            lineTo(right - fold, bottom)
            lineTo(left, bottom)
            close()
        }
        paint.style = Paint.Style.FILL
        paint.setShadowLayer(w * 0.008f, 0f, w * 0.004f, 0x44000000)
        paint.color = if (block.fill == 0) StickyColors.first() else block.fill
        canvas.drawPath(path, paint)
        paint.clearShadowLayer()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (w * 0.003f).coerceAtLeast(1.5f)
        paint.color = 0x553A3326
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.argb(60, 0, 0, 0)
        val flap = scratch.path.apply {
            rewind()
            moveTo(right, bottom - fold)
            lineTo(right - fold, bottom)
            lineTo(right - fold, bottom - fold * 0.35f)
            close()
        }
        canvas.drawPath(flap, paint)

        val displayText = block.text.ifBlank { "Tap to edit note..." }
        val pad = w * 0.024f
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (block.text.isBlank()) (StickyInk and 0x00FFFFFF) or 0x66000000 else if (block.textColor == 0) StickyInk else block.textColor
            textSize = block.textSize * w / 600f
        }
        val layoutWidth = (right - left - pad * 2).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, textPaint, layoutWidth).build()
        canvas.save()
        canvas.clipRect(left, top, right, bottom)
        canvas.translate(left + pad, top + pad)
        layout.draw(canvas)
        canvas.restore()
    }

    fun drawText(canvas: Canvas, text: InkText, w: Float, h: Float) {
        val scratch = local.get()!!
        if (text.kind == "timestamp") {
            drawTimestampCard(canvas, text, w, h, scratch)
            return
        }
        val paint = scratch.paint
        paint.reset()
        paint.isAntiAlias = true
        paint.color = text.color
        paint.textSize = text.size * w / 600f
        paint.typeface = typefaceFor(text)
        paint.isUnderlineText = text.underline
        paint.textAlign = when (text.alignment) {
            "Center" -> Paint.Align.CENTER
            "End" -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        val transformed = text.rotation != 0f || text.flipX || text.flipY
        if (transformed) {
            canvas.save()
            canvas.rotate(text.rotation, text.x * w, text.y * h)
            canvas.scale(if (text.flipX) -1f else 1f, if (text.flipY) -1f else 1f, text.x * w, text.y * h)
        }
        var start = 0
        var line = 0
        while (start <= text.text.length) {
            val end = text.text.indexOf('\n', start).let { if (it < 0) text.text.length else it }
            canvas.drawText(
                text.text,
                start,
                end,
                text.x * w,
                text.y * h + line * paint.fontSpacing * text.lineSpacing.coerceIn(0.6f, 2.5f),
                paint
            )
            if (end == text.text.length) break
            start = end + 1
            line++
        }
        if (transformed) canvas.restore()
    }

    private fun drawTimestampCard(canvas: Canvas, text: InkText, w: Float, h: Float, scratch: Scratch) {
        val left = text.x * w
        val top = text.y * h
        val cardWidth = text.boxWidth.coerceIn(0.18f, 0.9f) * w
        val cardHeight = h * (0.048f * (text.size / 22f)).coerceIn(0.035f, 0.12f)
        val right = left + cardWidth
        val bottom = top + cardHeight
        val radius = cardHeight * 0.2f
        val paint = scratch.paint.apply { reset(); isAntiAlias = true }
        paint.color = 0xEB1A1206.toInt()
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
        paint.color = 0xFFF3BA45.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (w * 0.0025f).coerceAtLeast(1.5f)
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)

        val iconX = left + cardHeight * 0.45f
        val iconY = top + cardHeight * 0.5f
        val iconR = cardHeight * 0.2f
        canvas.drawRoundRect(iconX - iconR, iconY - iconR, iconX + iconR, iconY + iconR, iconR * 0.16f, iconR * 0.16f, paint)
        canvas.drawLine(iconX - iconR, iconY - iconR * 0.35f, iconX + iconR, iconY - iconR * 0.35f, paint)

        paint.style = Paint.Style.FILL
        paint.color = 0xFFF8EBCB.toInt()
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = (cardHeight * 0.38f).coerceAtLeast(10f)
        val labelLeft = left + cardHeight * 0.82f
        val available = (right - cardHeight * 0.18f - labelLeft).coerceAtLeast(1f)
        val label = text.text.replace('\n', ' ')
        val count = paint.breakText(label, true, available, null)
        val visible = if (count < label.length) label.take((count - 1).coerceAtLeast(1)) + "…" else label
        canvas.drawText(visible, labelLeft, iconY - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    fun drawImage(canvas: Canvas, context: Context, image: InkImage, w: Float, h: Float) {
        val bitmap = if (image.isSticker && image.stickerEmoji.isNotEmpty()) {
            getOrRenderStickerBitmap(image.stickerEmoji)
        } else {
            loadOrCacheBitmap(context, image.path)
        } ?: return
        val scratch = local.get()!!
        scratch.bounds.set(image.x * w, image.y * h, (image.x + image.width) * w, (image.y + image.height) * h)
        val transformed = image.rotation != 0f || image.flipX || image.flipY
        if (transformed) {
            canvas.save()
            canvas.rotate(image.rotation, scratch.bounds.centerX(), scratch.bounds.centerY())
            canvas.scale(
                if (image.flipX) -1f else 1f,
                if (image.flipY) -1f else 1f,
                scratch.bounds.centerX(),
                scratch.bounds.centerY()
            )
        }
        canvas.drawBitmap(bitmap, null, scratch.bounds, scratch.imagePaint)
        if (transformed) canvas.restore()
    }

    fun drawLaserMark(canvas: Canvas, mark: LaserMark, alpha: Float, density: Float) {
        if (mark.points.isEmpty() || alpha <= 0f) return
        val scratch = local.get()!!
        val paint = scratch.paint.apply {
            reset()
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val layers = listOf(
            Triple(14f * density, mark.colorInt, 0.22f),
            Triple(7f * density, mark.colorInt, 0.90f),
            Triple(2.5f * density, Color.WHITE, 0.95f)
        )
        if (mark.mode == LaserMode.Dot || mark.points.size == 1) {
            val pt = mark.points.last()
            paint.style = Paint.Style.FILL
            layers.forEach { (widthPx, colorInt, strength) ->
                paint.color = colorInt
                paint.alpha = (255f * strength * alpha).toInt().coerceIn(0, 255)
                canvas.drawCircle(pt.x, pt.y, widthPx * 0.8f, paint)
            }
            return
        }
        val path = scratch.path.apply {
            rewind()
            moveTo(mark.points.first().x, mark.points.first().y)
            for (i in 1 until mark.points.size) lineTo(mark.points[i].x, mark.points[i].y)
        }
        paint.style = Paint.Style.STROKE
        if (mark.mode == LaserMode.Dashed) {
            paint.pathEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
        }
        layers.forEach { (widthPx, colorInt, strength) ->
            paint.color = colorInt
            paint.alpha = (255f * strength * alpha).toInt().coerceIn(0, 255)
            paint.strokeWidth = widthPx
            canvas.drawPath(path, paint)
        }
    }
}
