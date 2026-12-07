package com.example

import com.example.ui.ImageZoomMath
import com.example.ui.ZoomTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageZoomMathTest {

    @Test
    fun pinchOutAtCenter_scalesWithoutPanDrift() {
        val result = ImageZoomMath.applyPinchStep(
            current = ZoomTransform(scale = 1f, panX = 0f, panY = 0f),
            prevSpan = 100f,
            currSpan = 200f,
            prevMidX = 200f,
            prevMidY = 300f,
            currMidX = 200f,
            currMidY = 300f,
            containerW = 400f,
            containerH = 600f,
            imageW = 400,
            imageH = 600
        )
        assertEquals(2f, result.scale, 0.001f)
        assertEquals(0f, result.panX, 0.001f)
        assertEquals(0f, result.panY, 0.001f)
    }

    @Test
    fun pinchOutAtFocalPoint_keepsFocalPointAnchored() {
        // Container 400x400, center=(200,200), pinch anchored at (300, 100) scaling 1x -> 2x
        val result = ImageZoomMath.applyPinchStep(
            current = ZoomTransform(scale = 1f, panX = 0f, panY = 0f),
            prevSpan = 100f,
            currSpan = 200f,
            prevMidX = 300f,
            prevMidY = 100f,
            currMidX = 300f,
            currMidY = 100f,
            containerW = 400f,
            containerH = 400f,
            imageW = 400,
            imageH = 400
        )
        assertEquals(2f, result.scale, 0.001f)
        // Screen pos of (300, 100) = 200 + (300-200)*2 + panX = 400 + panX -> want 300 => panX = -100
        assertEquals(-100f, result.panX, 0.001f)
        // Screen pos of y=100 = 200 + (100-200)*2 + panY = 0 + panY -> want 100 => panY = +100
        assertEquals(100f, result.panY, 0.001f)
    }

    @Test
    fun pinchInBelowMinZoom_appliesRubberBandAndSettlesTo1x() {
        val pinched = ImageZoomMath.applyPinchStep(
            current = ZoomTransform(scale = 1f, panX = 0f, panY = 0f),
            prevSpan = 200f,
            currSpan = 100f,
            prevMidX = 200f,
            prevMidY = 200f,
            currMidX = 200f,
            currMidY = 200f,
            containerW = 400f,
            containerH = 400f,
            imageW = 400,
            imageH = 400
        )
        assertTrue(pinched.scale < 1f)
        assertTrue(pinched.scale >= ImageZoomMath.MIN_RUBBER_ZOOM)

        val settled = ImageZoomMath.computeSettleTarget(
            current = pinched,
            containerW = 400f,
            containerH = 400f,
            imageW = 400,
            imageH = 400
        )
        assertEquals(1f, settled.scale, 0.001f)
        assertEquals(0f, settled.panX, 0.001f)
        assertEquals(0f, settled.panY, 0.001f)
    }

    @Test
    fun pinchOutBeyondMaxZoom_appliesRubberBandAndSettlesToMaxZoom() {
        val pinched = ImageZoomMath.applyPinchStep(
            current = ZoomTransform(scale = ImageZoomMath.MAX_ZOOM, panX = 0f, panY = 0f),
            prevSpan = 100f,
            currSpan = 180f,
            prevMidX = 200f,
            prevMidY = 200f,
            currMidX = 200f,
            currMidY = 200f,
            containerW = 400f,
            containerH = 400f,
            imageW = 400,
            imageH = 400
        )
        assertTrue(pinched.scale > ImageZoomMath.MAX_ZOOM)
        assertTrue(pinched.scale <= ImageZoomMath.MAX_RUBBER_ZOOM)

        val settled = ImageZoomMath.computeSettleTarget(
            current = pinched,
            containerW = 400f,
            containerH = 400f,
            imageW = 400,
            imageH = 400
        )
        assertEquals(ImageZoomMath.MAX_ZOOM, settled.scale, 0.001f)
    }

    @Test
    fun clampPan_respectsLetterboxedFittedImageDimensions() {
        // Container 400x400, image 200x400 (fitted size = 200x400)
        // At 1.5x zoom: fittedW * 1.5 = 300 <= 400 -> maxPanX = 0; fittedH * 1.5 = 600 -> maxPanY = 100
        val (clampedX, clampedY) = ImageZoomMath.clampPan(
            panX = 250f,
            panY = 250f,
            containerW = 400f,
            containerH = 400f,
            imageW = 200,
            imageH = 400,
            scale = 1.5f
        )
        assertEquals(0f, clampedX, 0.001f)
        assertEquals(100f, clampedY, 0.001f)
    }

    @Test
    fun doubleTap_togglesBetweenZoomedAnd1x() {
        val zoomed = ImageZoomMath.computeDoubleTapTarget(
            current = ZoomTransform(),
            tapX = 300f,
            tapY = 200f,
            containerW = 400f,
            containerH = 400f,
            imageW = 400,
            imageH = 400
        )
        assertEquals(ImageZoomMath.DOUBLE_TAP_ZOOM, zoomed.scale, 0.001f)
        assertEquals(-150f, zoomed.panX, 0.001f)
        assertEquals(0f, zoomed.panY, 0.001f)

        val reset = ImageZoomMath.computeDoubleTapTarget(
            current = zoomed,
            tapX = 300f,
            tapY = 200f,
            containerW = 400f,
            containerH = 400f,
            imageW = 400,
            imageH = 400
        )
        assertEquals(1f, reset.scale, 0.001f)
        assertEquals(0f, reset.panX, 0.001f)
        assertEquals(0f, reset.panY, 0.001f)
    }
}
