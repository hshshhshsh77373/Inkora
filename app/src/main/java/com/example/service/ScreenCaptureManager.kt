package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import java.util.concurrent.atomic.AtomicBoolean

class ScreenCaptureManager(
    private val context: Context,
    private val onProjectionStopped: () -> Unit
) {
    private val projectionManager =
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private val isCaptureInFlight = AtomicBoolean(false)

    private var activeWidth = 0
    private var activeHeight = 0

    fun initialize(resultCode: Int, data: Intent): Boolean {
        releaseProjectionOnly()
        ensureCaptureThread()

        val projection = runCatching {
            projectionManager.getMediaProjection(resultCode, data)
        }.getOrNull() ?: return false

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                mainHandler.post {
                    releaseProjectionOnly()
                    onProjectionStopped()
                }
            }

            override fun onCapturedContentResize(width: Int, height: Int) {
                if (width > 0 && height > 0) {
                    activeWidth = width
                    activeHeight = height
                }
            }
        }

        projection.registerCallback(callback, mainHandler)
        mediaProjection = projection
        projectionCallback = callback
        return true
    }

    fun hasActiveProjection(): Boolean = mediaProjection != null

    fun captureOnce(
        onBeforeCapture: () -> Unit,
        onAfterCapture: () -> Unit,
        onBitmapCaptured: (Bitmap) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val projection = mediaProjection
        if (projection == null) {
            onError(IllegalStateException("MediaProjection session is inactive"))
            return
        }
        if (!isCaptureInFlight.compareAndSet(false, true)) {
            return
        }

        ensureCaptureThread()
        val bgHandler = captureHandler ?: mainHandler

        mainHandler.post {
            onBeforeCapture()

            // Give SurfaceFlinger ~95ms to composite without the floating shutter overlay
            mainHandler.postDelayed({
                startSingleFrameCapture(
                    projection = projection,
                    bgHandler = bgHandler,
                    onAfterCapture = onAfterCapture,
                    onBitmapCaptured = onBitmapCaptured,
                    onError = onError
                )
            }, 95L)
        }
    }

    private fun startSingleFrameCapture(
        projection: MediaProjection,
        bgHandler: Handler,
        onAfterCapture: () -> Unit,
        onBitmapCaptured: (Bitmap) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val (width, height, densityDpi) = resolveCaptureMetrics()
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val completed = AtomicBoolean(false)
        var virtualDisplay: VirtualDisplay? = null

        val timeoutRunnable = Runnable {
            if (completed.compareAndSet(false, true)) {
                runCatching { virtualDisplay?.release() }
                runCatching { imageReader.close() }
                isCaptureInFlight.set(false)
                mainHandler.post {
                    onAfterCapture()
                    onError(IllegalStateException("Timed out waiting for display frame"))
                }
            }
        }
        mainHandler.postDelayed(timeoutRunnable, 1600L)

        imageReader.setOnImageAvailableListener({ reader ->
            if (!completed.compareAndSet(false, true)) return@setOnImageAvailableListener
            mainHandler.removeCallbacks(timeoutRunnable)

            var bitmapResult: Bitmap? = null
            var failure: Throwable? = null

            try {
                val image = reader.acquireLatestImage()
                if (image != null) {
                    try {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * image.width

                        val paddedBitmap = Bitmap.createBitmap(
                            image.width + rowPadding / pixelStride,
                            image.height,
                            Bitmap.Config.ARGB_8888
                        )
                        paddedBitmap.copyPixelsFromBuffer(buffer)

                        bitmapResult = if (rowPadding == 0) {
                            paddedBitmap
                        } else {
                            Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height).also {
                                paddedBitmap.recycle()
                            }
                        }
                    } finally {
                        image.close()
                    }
                } else {
                    failure = IllegalStateException("No frame available from ImageReader")
                }
            } catch (t: Throwable) {
                failure = t
            } finally {
                runCatching { virtualDisplay?.release() }
                runCatching { reader.close() }
                isCaptureInFlight.set(false)
            }

            mainHandler.post {
                onAfterCapture()
                val bmp = bitmapResult
                if (bmp != null) {
                    onBitmapCaptured(bmp)
                } else {
                    onError(failure ?: IllegalStateException("Screenshot capture failed"))
                }
            }
        }, bgHandler)

        try {
            virtualDisplay = projection.createVirtualDisplay(
                "SnapEdgeCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                bgHandler
            )
        } catch (t: Throwable) {
            if (completed.compareAndSet(false, true)) {
                mainHandler.removeCallbacks(timeoutRunnable)
                runCatching { imageReader.close() }
                isCaptureInFlight.set(false)
                mainHandler.post {
                    onAfterCapture()
                    onError(t)
                }
            }
        }
    }

    private fun resolveCaptureMetrics(): Triple<Int, Int, Int> {
        val densityDpi = context.resources.displayMetrics.densityDpi
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            val w = if (activeWidth > 0) activeWidth else bounds.width()
            val h = if (activeHeight > 0) activeHeight else bounds.height()
            return Triple(w.coerceAtLeast(1), h.coerceAtLeast(1), densityDpi)
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return Triple(metrics.widthPixels.coerceAtLeast(1), metrics.heightPixels.coerceAtLeast(1), metrics.densityDpi)
    }

    private fun ensureCaptureThread() {
        if (captureThread == null || captureThread?.isAlive != true) {
            captureThread = HandlerThread("SnapEdgeCaptureThread").apply { start() }
            captureHandler = Handler(captureThread!!.looper)
        }
    }

    private fun releaseProjectionOnly() {
        projectionCallback?.let { cb ->
            runCatching { mediaProjection?.unregisterCallback(cb) }
        }
        projectionCallback = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        activeWidth = 0
        activeHeight = 0
    }

    fun release() {
        releaseProjectionOnly()
        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null
    }
}
