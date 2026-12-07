package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.GalleryImageItem
import com.example.data.GalleryRepository
import com.example.data.SafStorageHelper
import com.example.data.SavedCaptureResult
import com.example.data.SnapEdgePreferences
import com.example.ui.FloatingGalleryGridCard
import com.example.ui.FloatingImageViewerCard
import com.example.ui.QuickPreviewPill
import com.example.ui.ShutterFlashOverlay
import com.example.ui.TrampolineActivity
import com.example.ui.theme.SnapEdgeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal fun cropTopInset(bitmap: Bitmap, topInsetPx: Int): Bitmap {
    require(topInsetPx > 0) { "Top system-bar inset must be greater than zero" }
    require(topInsetPx < bitmap.height) { "Top system-bar inset exceeds capture height" }
    return Bitmap.createBitmap(
        bitmap,
        0,
        topInsetPx,
        bitmap.width,
        bitmap.height - topInsetPx
    )
}

class CaptureEffectsPresenter(
    private val context: Context,
    private val windowManager: WindowManager,
    private val overlayWindowType: Int,
    private val preferences: SnapEdgePreferences,
    private val scope: CoroutineScope
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private var flashView: ComposeView? = null
    private var flashOwner: OverlayLifecycleOwner? = null

    private var previewView: ComposeView? = null
    private var previewOwner: OverlayLifecycleOwner? = null
    private var previewAutoHideJob: Job? = null
    private var currentPreviewThumbnail: Bitmap? = null

    private enum class FloatingGalleryMode { GRID, IMAGE }

    private var floatingGalleryView: ComposeView? = null
    private var floatingGalleryOwner: OverlayLifecycleOwner? = null
    private var floatingGalleryParams: WindowManager.LayoutParams? = null
    private val floatingGalleryModeFlow = MutableStateFlow(FloatingGalleryMode.GRID)
    private val galleryTitleFlow = MutableStateFlow("Loading...")
    private val galleryLoadingFlow = MutableStateFlow(true)
    private val viewerImagesFlow = MutableStateFlow<List<GalleryImageItem>>(emptyList())
    private val viewerIndexFlow = MutableStateFlow(0)

    private var gridWidthPx: Int = 0
    private var gridHeightPx: Int = 0
    private var gridWindowX: Int? = null
    private var gridWindowY: Int? = null
    private var viewerExtentPx: Float = 0f

    fun saveAndPresentCapture(
        bitmap: Bitmap,
        recycleSource: Boolean = true,
        removeStatusBar: Boolean = false
    ) {
        scope.launch {
            val snapshot = preferences.getSnapshot()
            val bitmapToSave = try {
                if (removeStatusBar) {
                    val topInset = withContext(Dispatchers.Default) { resolveTopSystemInsetPx() }
                    withContext(Dispatchers.Default) { cropTopInset(bitmap, topInset) }
                } else {
                    bitmap
                }
            } catch (error: Exception) {
                if (recycleSource && !bitmap.isRecycled) bitmap.recycle()
                Toast.makeText(
                    context,
                    "Could not remove status bar: ${error.localizedMessage ?: "Unknown error"}",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            try {
                val shotNumber = preferences.incrementSessionShotCount(snapshot.sessionName)
                ScreenshotTileService.requestSync(context)

                val saveResult = withContext(Dispatchers.IO) {
                    SafStorageHelper.saveScreenshotBitmap(
                        context = context,
                        bitmap = bitmapToSave,
                        treeUriString = snapshot.folderTreeUriString,
                        rawSessionName = snapshot.sessionName,
                        shotNumber = shotNumber,
                        format = snapshot.captureFormat
                    )
                }

                saveResult.onSuccess { saved ->
                    showShutterFlash()
                    showQuickPreviewPill(saved, snapshot.sessionName)
                }.onFailure { err ->
                    preferences.decrementSessionShotCount(snapshot.sessionName)
                    ScreenshotTileService.requestSync(context)
                    Toast.makeText(
                        context,
                        "Save failed: ${err.localizedMessage ?: "Unknown error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                if (bitmapToSave !== bitmap && !bitmapToSave.isRecycled) bitmapToSave.recycle()
                if (recycleSource && !bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    private fun resolveTopSystemInsetPx(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
            ).top
        } else {
            val statusBarHeightId = context.resources.getIdentifier(
                "status_bar_height",
                "dimen",
                "android"
            )
            check(statusBarHeightId != 0) { "System status bar height is unavailable" }
            context.resources.getDimensionPixelSize(statusBarHeightId)
        }
    }

    fun showShutterFlash() {
        dismissShutterFlash()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    ShutterFlashOverlay(onFinished = {
                        mainHandler.post { dismissShutterFlash() }
                    })
                }
            }
        }

        owner.onCreate()
        flashOwner = owner
        flashView = view
        runCatching { windowManager.addView(view, params) }
    }

    fun showQuickPreviewPill(capture: SavedCaptureResult, sessionName: String) {
        dismissQuickPreviewPill()
        currentPreviewThumbnail = capture.thumbnail

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
        }

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    QuickPreviewPill(
                        capture = capture,
                        onShare = {
                            dismissQuickPreviewPill()
                            val shared = SafStorageHelper.shareCapturedUri(context, capture)
                            if (!shared) {
                                Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDelete = {
                            dismissQuickPreviewPill()
                            scope.launch {
                                val deleted = withContext(Dispatchers.IO) {
                                    SafStorageHelper.deleteCapturedUri(context, capture.uri)
                                }
                                if (deleted) {
                                    preferences.decrementSessionShotCount(sessionName)
                                    ScreenshotTileService.requestSync(context)
                                    Toast.makeText(context, "Deleted ${capture.fileName}", Toast.LENGTH_SHORT).show()
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                                    !Environment.isExternalStorageManager()
                                ) {
                                    Toast.makeText(
                                        context,
                                        "Grant All Files Access to delete screenshots",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    val permIntent = Intent(context, TrampolineActivity::class.java).apply {
                                        action = TrampolineActivity.ACTION_REQUEST_ALL_FILES
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                    }
                                    runCatching { context.startActivity(permIntent) }
                                } else {
                                    Toast.makeText(context, "Could not delete file", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onOpen = {
                            dismissQuickPreviewPill()
                            SafStorageHelper.openCapturedUri(context, capture)
                        },
                        onDismiss = { dismissQuickPreviewPill() }
                    )
                }
            }
        }

        owner.onCreate()
        previewOwner = owner
        previewView = view
        runCatching { windowManager.addView(view, params) }

        previewAutoHideJob = scope.launch {
            delay(5500L)
            dismissQuickPreviewPill()
        }
    }

    fun showGalleryGrid(onChangeFolder: () -> Unit) {
        dismissQuickPreviewPill()
        dismissFloatingGallery()

        val density = context.resources.displayMetrics.density
        val bounds = resolveScreenBounds()
        val maxGridW = (bounds.width - (16f * density).roundToInt()).coerceAtLeast((220f * density).roundToInt())
        val maxGridH = (bounds.usableHeight - (24f * density).roundToInt()).coerceAtLeast((240f * density).roundToInt())

        if (gridWidthPx <= 0 || gridHeightPx <= 0) {
            gridWidthPx = (312f * density).roundToInt().coerceIn((220f * density).roundToInt(), maxGridW)
            gridHeightPx = (380f * density).roundToInt().coerceIn((240f * density).roundToInt(), maxGridH)
        } else {
            gridWidthPx = gridWidthPx.coerceIn((220f * density).roundToInt(), maxGridW)
            gridHeightPx = gridHeightPx.coerceIn((240f * density).roundToInt(), maxGridH)
        }

        val startX = (gridWindowX ?: ((bounds.width - gridWidthPx) / 2))
            .coerceIn(0, (bounds.width - gridWidthPx).coerceAtLeast(0))
        val minY = bounds.topInset
        val maxY = (bounds.height - bounds.bottomInset - gridHeightPx).coerceAtLeast(minY)
        val startY = (gridWindowY ?: (bounds.topInset + ((bounds.usableHeight - gridHeightPx) / 2)))
            .coerceIn(minY, maxY)

        floatingGalleryModeFlow.value = FloatingGalleryMode.GRID
        galleryTitleFlow.value = "Loading..."
        galleryLoadingFlow.value = true
        viewerImagesFlow.value = emptyList()
        viewerIndexFlow.value = 0

        val params = WindowManager.LayoutParams(
            gridWidthPx,
            gridHeightPx,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        fun reloadListing() {
            scope.launch {
                galleryLoadingFlow.value = true
                val settings = preferences.getSnapshot()
                val listing = withContext(Dispatchers.IO) {
                    GalleryRepository.loadFolderImages(context, settings)
                }
                galleryTitleFlow.value = listing.displayTitle
                viewerImagesFlow.value = listing.images
                galleryLoadingFlow.value = false
            }
        }

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    val mode by floatingGalleryModeFlow.collectAsState()
                    val title by galleryTitleFlow.collectAsState()
                    val loading by galleryLoadingFlow.collectAsState()
                    val curImages by viewerImagesFlow.collectAsState()
                    val curIndex by viewerIndexFlow.collectAsState()

                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        reloadListing()
                    }

                    when (mode) {
                        FloatingGalleryMode.GRID -> {
                            FloatingGalleryGridCard(
                                folderTitle = title,
                                images = curImages,
                                isLoading = loading,
                                onImageClick = { index ->
                                    if (index in curImages.indices) {
                                        saveCurrentGridBounds()
                                        viewerIndexFlow.value = index
                                        if (viewerExtentPx <= 0f) {
                                            val curBounds = resolveScreenBounds()
                                            viewerExtentPx = (290f * density).coerceIn(
                                                150f * density,
                                                minOf(curBounds.width * 0.78f, curBounds.usableHeight * 0.68f)
                                            )
                                        }
                                        floatingGalleryModeFlow.value = FloatingGalleryMode.IMAGE
                                        updateViewerSizeForItem(curImages[index], keepCentered = true)
                                    }
                                },
                                onChangeFolder = {
                                    saveCurrentGridBounds()
                                    dismissFloatingGallery()
                                    onChangeFolder()
                                },
                                onDismiss = {
                                    saveCurrentGridBounds()
                                    dismissFloatingGallery()
                                },
                                onMoveBy = { dx, dy ->
                                    moveFloatingGalleryWindow(dx, dy)
                                    saveCurrentGridBounds()
                                },
                                onResizeBy = { dx, dy ->
                                    resizeFloatingGridWindow(dx, dy)
                                }
                            )
                        }
                        FloatingGalleryMode.IMAGE -> {
                            FloatingImageViewerCard(
                                images = curImages,
                                currentIndex = curIndex,
                                onSelectIndex = { newIdx ->
                                    if (newIdx in curImages.indices) {
                                        viewerIndexFlow.value = newIdx
                                        updateViewerSizeForItem(curImages[newIdx], keepCentered = true)
                                    }
                                },
                                onDeleteCurrent = {
                                    val list = viewerImagesFlow.value
                                    val idx = viewerIndexFlow.value
                                    val target = list.getOrNull(idx) ?: return@FloatingImageViewerCard
                                    scope.launch {
                                        val deleted = withContext(Dispatchers.IO) {
                                            SafStorageHelper.deleteCapturedUri(context, target.uri)
                                        }
                                        if (deleted) {
                                            GalleryRepository.evictFromCache(target.uri)
                                            Toast.makeText(context, "Deleted ${target.name}", Toast.LENGTH_SHORT).show()
                                            val updated = list.toMutableList().apply { removeAt(idx) }
                                            viewerImagesFlow.value = updated
                                            if (updated.isEmpty()) {
                                                floatingGalleryModeFlow.value = FloatingGalleryMode.GRID
                                                restoreGridWindowBounds(keepCentered = true)
                                            } else {
                                                val nextIdx = idx.coerceAtMost(updated.lastIndex)
                                                viewerIndexFlow.value = nextIdx
                                                updateViewerSizeForItem(updated[nextIdx], keepCentered = true)
                                            }
                                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                                            !Environment.isExternalStorageManager()
                                        ) {
                                            Toast.makeText(
                                                context,
                                                "Grant All Files Access to delete images",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            val permIntent = Intent(context, TrampolineActivity::class.java).apply {
                                                action = TrampolineActivity.ACTION_REQUEST_ALL_FILES
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                            }
                                            runCatching { context.startActivity(permIntent) }
                                        } else {
                                            Toast.makeText(context, "Could not delete image", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onReopenGrid = {
                                    floatingGalleryModeFlow.value = FloatingGalleryMode.GRID
                                    restoreGridWindowBounds(keepCentered = true)
                                },
                                onClose = { dismissFloatingGallery() },
                                onMoveBy = { dx, dy -> moveFloatingGalleryWindow(dx, dy) },
                                onResizeBy = { dx, dy -> resizeFloatingViewer(dx, dy) }
                            )
                        }
                    }
                }
            }
        }

        owner.onCreate()
        floatingGalleryParams = params
        floatingGalleryOwner = owner
        floatingGalleryView = view
        runCatching { windowManager.addView(view, params) }
            .onFailure { dismissFloatingGallery() }
    }

    private fun saveCurrentGridBounds() {
        val params = floatingGalleryParams ?: return
        if (floatingGalleryModeFlow.value != FloatingGalleryMode.GRID) return
        gridWidthPx = params.width
        gridHeightPx = params.height
        gridWindowX = params.x
        gridWindowY = params.y
    }

    private fun moveFloatingGalleryWindow(dx: Float, dy: Float) {
        val params = floatingGalleryParams ?: return
        val view = floatingGalleryView ?: return
        val bounds = resolveScreenBounds()
        val maxX = (bounds.width - params.width).coerceAtLeast(0)
        val minY = bounds.topInset
        val maxY = (bounds.height - bounds.bottomInset - params.height).coerceAtLeast(minY)
        params.x = (params.x + dx.roundToInt()).coerceIn(0, maxX)
        params.y = (params.y + dy.roundToInt()).coerceIn(minY, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun resizeFloatingGridWindow(dx: Float, dy: Float) {
        val params = floatingGalleryParams ?: return
        val view = floatingGalleryView ?: return
        val density = context.resources.displayMetrics.density
        val bounds = resolveScreenBounds()

        val minW = (220f * density).roundToInt()
        val minH = (240f * density).roundToInt()
        val maxW = (bounds.width - params.x - (8f * density).roundToInt()).coerceAtLeast(minW)
        val maxH = (bounds.height - bounds.bottomInset - params.y - (8f * density).roundToInt())
            .coerceAtLeast(minH)

        val newW = (params.width + dx.roundToInt()).coerceIn(minW, maxW)
        val newH = (params.height + dy.roundToInt()).coerceIn(minH, maxH)
        params.width = newW
        params.height = newH
        gridWidthPx = newW
        gridHeightPx = newH
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun restoreGridWindowBounds(keepCentered: Boolean) {
        val params = floatingGalleryParams ?: return
        val view = floatingGalleryView ?: return
        val density = context.resources.displayMetrics.density
        val bounds = resolveScreenBounds()
        val minW = (220f * density).roundToInt()
        val minH = (240f * density).roundToInt()
        val maxW = (bounds.width - (16f * density).roundToInt()).coerceAtLeast(minW)
        val maxH = (bounds.usableHeight - (24f * density).roundToInt()).coerceAtLeast(minH)

        val newW = gridWidthPx.coerceIn(minW, maxW)
        val newH = gridHeightPx.coerceIn(minH, maxH)

        if (keepCentered) {
            val centerX = params.x + params.width / 2
            val centerY = params.y + params.height / 2
            params.x = centerX - newW / 2
            params.y = centerY - newH / 2
        }

        params.width = newW
        params.height = newH
        val maxX = (bounds.width - newW).coerceAtLeast(0)
        val minY = bounds.topInset
        val maxY = (bounds.height - bounds.bottomInset - newH).coerceAtLeast(minY)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(minY, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun resizeFloatingViewer(dx: Float, dy: Float) {
        val item = viewerImagesFlow.value.getOrNull(viewerIndexFlow.value) ?: return
        val density = context.resources.displayMetrics.density
        val bounds = resolveScreenBounds()
        val minExtent = 140f * density
        val maxExtent = maxOf(bounds.width * 0.92f, bounds.usableHeight * 0.85f)
        val diagonalDelta = (dx + dy) * 0.72f
        viewerExtentPx = (viewerExtentPx + diagonalDelta).coerceIn(minExtent, maxExtent)
        updateViewerSizeForItem(item, keepCentered = false)
    }

    private fun updateViewerSizeForItem(item: GalleryImageItem, keepCentered: Boolean) {
        val params = floatingGalleryParams ?: return
        val view = floatingGalleryView ?: return
        val density = context.resources.displayMetrics.density
        val bounds = resolveScreenBounds()
        val (newW, newH) = computeAspectWindowSize(item.aspectRatio, viewerExtentPx, bounds, density)

        if (keepCentered) {
            val centerX = params.x + params.width / 2
            val centerY = params.y + params.height / 2
            params.x = centerX - newW / 2
            params.y = centerY - newH / 2
        }

        params.width = newW
        params.height = newH
        val maxX = (bounds.width - newW).coerceAtLeast(0)
        val minY = bounds.topInset
        val maxY = (bounds.height - bounds.bottomInset - newH).coerceAtLeast(minY)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(minY, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun computeAspectWindowSize(
        aspectRatio: Float,
        targetExtentPx: Float,
        bounds: ScreenBounds,
        density: Float
    ): Pair<Int, Int> {
        val ratio = aspectRatio.coerceIn(0.22f, 4.5f)
        val maxW = (bounds.width - (16f * density)).coerceAtLeast(140f * density)
        val maxH = (bounds.usableHeight - (24f * density)).coerceAtLeast(140f * density)

        var w: Float
        var h: Float
        if (ratio >= 1f) {
            w = targetExtentPx
            h = w / ratio
        } else {
            h = targetExtentPx
            w = h * ratio
        }

        if (w > maxW) {
            val scale = maxW / w
            w *= scale
            h *= scale
        }
        if (h > maxH) {
            val scale = maxH / h
            w *= scale
            h *= scale
        }

        val minSide = 96f * density
        if (w < minSide && h < minSide) {
            val up = minSide / maxOf(w, h)
            w *= up
            h *= up
        }

        return Pair(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
    }

    private data class ScreenBounds(
        val width: Int,
        val height: Int,
        val topInset: Int,
        val bottomInset: Int
    ) {
        val usableHeight: Int get() = (height - topInset - bottomInset).coerceAtLeast(1)
    }

    private fun resolveScreenBounds(): ScreenBounds {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return ScreenBounds(
                width = bounds.width(),
                height = bounds.height(),
                topInset = insets.top,
                bottomInset = insets.bottom
            )
        }
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(dm)
        val statusBarEstimate = (28f * context.resources.displayMetrics.density).roundToInt()
        val navBarEstimate = (48f * context.resources.displayMetrics.density).roundToInt()
        return ScreenBounds(dm.widthPixels, dm.heightPixels, statusBarEstimate, navBarEstimate)
    }

    fun dismissShutterFlash() {
        flashView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        flashOwner?.onDestroy()
        flashView = null
        flashOwner = null
    }

    fun dismissQuickPreviewPill() {
        previewAutoHideJob?.cancel()
        previewAutoHideJob = null
        previewView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        previewOwner?.onDestroy()
        previewView = null
        previewOwner = null
        currentPreviewThumbnail?.let { thumb ->
            if (!thumb.isRecycled) thumb.recycle()
        }
        currentPreviewThumbnail = null
    }

    fun dismissFloatingGallery() {
        floatingGalleryView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        floatingGalleryOwner?.onDestroy()
        floatingGalleryView = null
        floatingGalleryOwner = null
        floatingGalleryParams = null
    }

    fun releaseAll() {
        mainHandler.removeCallbacksAndMessages(null)
        dismissShutterFlash()
        dismissQuickPreviewPill()
        dismissFloatingGallery()
    }
}
