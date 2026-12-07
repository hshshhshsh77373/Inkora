package com.example.ui

import kotlin.math.abs

internal data class ZoomTransform(
    val scale: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f
)

internal object ImageZoomMath {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 6f
    const val MIN_RUBBER_ZOOM = 0.78f
    const val MAX_RUBBER_ZOOM = 6.8f
    const val DOUBLE_TAP_ZOOM = 2.5f
    const val ZOOM_ACTIVE_THRESHOLD = 1.02f
    const val ZOOM_SNAP_RESET_THRESHOLD = 1.03f
    const val MIN_PINCH_SPAN_PX = 8f

    fun computeMaxPan(
        containerW: Float,
        containerH: Float,
        imageW: Int,
        imageH: Int,
        scale: Float
    ): Pair<Float, Float> {
        if (containerW <= 0f || containerH <= 0f || scale <= 1f) {
            return 0f to 0f
        }
        val fittedW: Float
        val fittedH: Float
        if (imageW > 0 && imageH > 0) {
            val fitScale = minOf(containerW / imageW.toFloat(), containerH / imageH.toFloat())
            fittedW = imageW * fitScale
            fittedH = imageH * fitScale
        } else {
            fittedW = containerW
            fittedH = containerH
        }
        val maxPanX = ((fittedW * scale - containerW) / 2f).coerceAtLeast(0f)
        val maxPanY = ((fittedH * scale - containerH) / 2f).coerceAtLeast(0f)
        return maxPanX to maxPanY
    }

    fun clampPan(
        panX: Float,
        panY: Float,
        containerW: Float,
        containerH: Float,
        imageW: Int,
        imageH: Int,
        scale: Float,
        allowRubberOverscroll: Boolean = false
    ): Pair<Float, Float> {
        if (containerW <= 0f || containerH <= 0f) return 0f to 0f
        if (scale < MIN_ZOOM && allowRubberOverscroll) {
            val leewayX = containerW * 0.12f
            val leewayY = containerH * 0.12f
            return panX.coerceIn(-leewayX, leewayX) to panY.coerceIn(-leewayY, leewayY)
        }
        val (maxPanX, maxPanY) = computeMaxPan(containerW, containerH, imageW, imageH, scale)
        return panX.coerceIn(-maxPanX, maxPanX) to panY.coerceIn(-maxPanY, maxPanY)
    }

    fun applyPinchStep(
        current: ZoomTransform,
        prevSpan: Float,
        currSpan: Float,
        prevMidX: Float,
        prevMidY: Float,
        currMidX: Float,
        currMidY: Float,
        containerW: Float,
        containerH: Float,
        imageW: Int,
        imageH: Int
    ): ZoomTransform {
        if (prevSpan < MIN_PINCH_SPAN_PX || currSpan < MIN_PINCH_SPAN_PX) {
            return current
        }
        val rawRatio = (currSpan / prevSpan).coerceIn(0.5f, 2.0f)
        val rawTarget = current.scale * rawRatio
        val nextScale = when {
            rawTarget < MIN_ZOOM && rawRatio < 1f -> {
                (current.scale + (rawTarget - current.scale) * 0.35f).coerceAtLeast(MIN_RUBBER_ZOOM)
            }
            rawTarget > MAX_ZOOM && rawRatio > 1f -> {
                (current.scale + (rawTarget - current.scale) * 0.30f).coerceAtMost(MAX_RUBBER_ZOOM)
            }
            else -> rawTarget.coerceIn(MIN_RUBBER_ZOOM, MAX_RUBBER_ZOOM)
        }

        val actualRatio = if (current.scale > 0f) nextScale / current.scale else 1f
        val cx = containerW / 2f
        val cy = containerH / 2f

        val rawPanX = (currMidX - prevMidX) + (prevMidX - cx) * (1f - actualRatio) + current.panX * actualRatio
        val rawPanY = (currMidY - prevMidY) + (prevMidY - cy) * (1f - actualRatio) + current.panY * actualRatio

        val (clampedX, clampedY) = clampPan(
            panX = rawPanX,
            panY = rawPanY,
            containerW = containerW,
            containerH = containerH,
            imageW = imageW,
            imageH = imageH,
            scale = nextScale,
            allowRubberOverscroll = true
        )
        return ZoomTransform(scale = nextScale, panX = clampedX, panY = clampedY)
    }

    fun computeDoubleTapTarget(
        current: ZoomTransform,
        tapX: Float,
        tapY: Float,
        containerW: Float,
        containerH: Float,
        imageW: Int,
        imageH: Int
    ): ZoomTransform {
        if (current.scale > 1.05f) {
            return ZoomTransform(scale = MIN_ZOOM, panX = 0f, panY = 0f)
        }
        val targetScale = DOUBLE_TAP_ZOOM
        val cx = containerW / 2f
        val cy = containerH / 2f
        val rawPanX = (tapX - cx) * (1f - targetScale)
        val rawPanY = (tapY - cy) * (1f - targetScale)
        val (clampedX, clampedY) = clampPan(
            panX = rawPanX,
            panY = rawPanY,
            containerW = containerW,
            containerH = containerH,
            imageW = imageW,
            imageH = imageH,
            scale = targetScale,
            allowRubberOverscroll = false
        )
        return ZoomTransform(scale = targetScale, panX = clampedX, panY = clampedY)
    }

    fun computeSettleTarget(
        current: ZoomTransform,
        containerW: Float,
        containerH: Float,
        imageW: Int,
        imageH: Int
    ): ZoomTransform {
        if (current.scale < ZOOM_SNAP_RESET_THRESHOLD) {
            return ZoomTransform(scale = MIN_ZOOM, panX = 0f, panY = 0f)
        }
        val settledScale = current.scale.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val (clampedX, clampedY) = clampPan(
            panX = current.panX,
            panY = current.panY,
            containerW = containerW,
            containerH = containerH,
            imageW = imageW,
            imageH = imageH,
            scale = settledScale,
            allowRubberOverscroll = false
        )
        return ZoomTransform(scale = settledScale, panX = clampedX, panY = clampedY)
    }

    fun needsSettle(current: ZoomTransform, target: ZoomTransform): Boolean {
        return abs(current.scale - target.scale) > 0.002f ||
            abs(current.panX - target.panX) > 0.5f ||
            abs(current.panY - target.panY) > 0.5f
    }
}
