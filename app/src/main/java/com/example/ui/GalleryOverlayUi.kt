package com.example.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GalleryImageItem
import com.example.data.GalleryRepository
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroAmberFillBottom
import com.example.ui.theme.RetroAmberFillTop
import com.example.ui.theme.RetroButtonBg
import com.example.ui.theme.RetroButtonDark
import com.example.ui.theme.RetroCardBg
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldDivider
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldMid
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroHeaderBg
import com.example.ui.theme.RetroReadyBg
import com.example.ui.theme.RetroReadyBorder
import com.example.ui.theme.RetroReadyText
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextWarm
import com.example.ui.theme.RetroVoid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FloatingGalleryGridCard(
    folderTitle: String,
    images: List<GalleryImageItem>,
    isLoading: Boolean,
    onImageClick: (index: Int) -> Unit,
    onChangeFolder: () -> Unit,
    onDismiss: () -> Unit,
    onMoveBy: (dx: Float, dy: Float) -> Unit,
    onResizeBy: (dx: Float, dy: Float) -> Unit
) {
    var isDraggingWindow by remember { mutableStateOf(false) }
    var dragLastX by remember { mutableFloatStateOf(0f) }
    var dragLastY by remember { mutableFloatStateOf(0f) }

    PixelDoubleFrameCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("floating_gallery_grid"),
        outerAccentTop = if (isDraggingWindow) RetroAmberBright else RetroGoldCream,
        outerAccentBottom = if (isDraggingWindow) RetroGoldLip else RetroGoldDeep,
        showMossHills = false
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(RetroVoid)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Draggable top header with stacked gallery icon, title, count badge, grip pill, Change Folder, Close
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RetroHeaderBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Drag region covers icon, title, count, grip pill, and folder title
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .pointerInteropFilter { event ->
                                    when (event.actionMasked) {
                                        MotionEvent.ACTION_DOWN -> {
                                            dragLastX = event.rawX
                                            dragLastY = event.rawY
                                            isDraggingWindow = true
                                            true
                                        }
                                        MotionEvent.ACTION_MOVE -> {
                                            val dx = event.rawX - dragLastX
                                            val dy = event.rawY - dragLastY
                                            dragLastX = event.rawX
                                            dragLastY = event.rawY
                                            onMoveBy(dx, dy)
                                            true
                                        }
                                        MotionEvent.ACTION_UP,
                                        MotionEvent.ACTION_CANCEL -> {
                                            isDraggingWindow = false
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .testTag("gallery_grid_drag_handle")
                        ) {
                            HandmadeGalleryIcon(
                                modifier = Modifier.size(34.dp),
                                stacked = true
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Text(
                                        text = "Gallery",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RetroTextCream,
                                        maxLines = 1
                                    )
                                    PixelBadgePill(
                                        text = "${images.size}",
                                        fillColor = RetroReadyBg,
                                        borderColor = RetroReadyBorder,
                                        textColor = RetroReadyText
                                    )
                                    // Two-tone horizontal drag grip pill matching reference
                                    Row(
                                        modifier = Modifier
                                            .width(34.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1.1f)
                                                .fillMaxSize()
                                                .background(RetroGoldSoft)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(0.9f)
                                                .fillMaxSize()
                                                .background(Color(0xFF7A633C))
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = folderTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RetroTextCream,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val changeCd = stringResource(R.string.cd_gallery_change_folder)
                            PixelSurfaceBox(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clickable(role = Role.Button, onClick = onChangeFolder)
                                    .semantics { contentDescription = changeCd }
                                    .testTag("gallery_change_folder_button"),
                                fillTop = Color(0xFF2B1E0B),
                                fillBottom = Color(0xFF1B1206),
                                borderTopColor = RetroAmberBright,
                                borderBottomColor = RetroGoldDeep,
                                borderWidth = 1.6.dp,
                                stepSize = 2.dp,
                                cornerSteps = 2,
                                bottomLipColor = RetroGoldLip
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_handmade_folder_pick),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(bottom = 1.5.dp)
                                        .size(22.dp)
                                )
                            }

                            val closeCd = stringResource(R.string.cd_close_panel)
                            PixelSurfaceBox(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clickable(role = Role.Button, onClick = onDismiss)
                                    .semantics { contentDescription = closeCd }
                                    .testTag("gallery_close_button"),
                                fillTop = RetroButtonBg,
                                fillBottom = RetroButtonDark,
                                borderTopColor = RetroGoldCream,
                                borderBottomColor = RetroGoldMid,
                                borderWidth = 1.6.dp,
                                stepSize = 2.dp,
                                cornerSteps = 2,
                                bottomLipColor = RetroGoldLip
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_handmade_close),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(bottom = 1.5.dp)
                                        .size(19.dp)
                                )
                            }
                        }
                    }

                    // Crisp bronze-gold header bottom divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(RetroGoldDivider)
                    )
                }

                // Grid Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            CircularProgressIndicator(color = RetroAmberBright)
                        }
                        images.isEmpty() -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                HandmadeGalleryIcon(
                                    modifier = Modifier.size(44.dp),
                                    stacked = true
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No images in this folder",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RetroTextCream
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Pick another directory to browse.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RetroTextWarm
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                PixelSurfaceBox(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clickable(role = Role.Button, onClick = onChangeFolder)
                                        .testTag("gallery_empty_pick_folder"),
                                    fillTop = RetroAmberFillTop,
                                    fillBottom = RetroAmberFillBottom,
                                    borderTopColor = RetroGoldCream,
                                    borderBottomColor = RetroAmberBright,
                                    borderWidth = 1.5.dp,
                                    stepSize = 2.dp,
                                    cornerSteps = 2,
                                    bottomLipColor = RetroGoldLip
                                ) {
                                    Text(
                                        text = "Choose Folder",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = RetroVoid,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 82.dp),
                                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 34.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("gallery_image_grid")
                            ) {
                                itemsIndexed(
                                    items = images,
                                    key = { _, item -> item.uri.toString() }
                                ) { index, item ->
                                    GalleryThumbnailCell(
                                        item = item,
                                        onClick = { onImageClick(index) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Pixel Moss Hills strip overlaid inside the golden frame
            PixelMossHillsStrip(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 2.dp),
                height = 22.dp,
                pixelSize = 4.2.dp
            )
        }

        // Bottom-Right Corner Resize Grip Handle (same style as single image viewer)
        CornerResizeHandle(
            onResizeBy = onResizeBy,
            testTag = "gallery_grid_resize_handle",
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

@Composable
private fun GalleryThumbnailCell(
    item: GalleryImageItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.uri) {
        value = withContext(Dispatchers.IO) {
            GalleryRepository.loadSampledBitmap(context, item.uri, 320)
        }
    }

    val tileShape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.80f)
            .clip(tileShape)
            .background(RetroVoid)
            .border(1.8.dp, RetroGoldCream, tileShape)
            .clickable(onClick = onClick)
            .testTag("gallery_grid_item"),
        contentAlignment = Alignment.Center
    ) {
        val bmp = thumbBitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(RetroCardBg)
            )
        }
    }
}

private enum class ViewerTouchMode {
    NONE,
    SWIPE_PAGER,
    WINDOW_MOVE,
    PINCH_ZOOM,
    PAN_ZOOMED,
    PINCH_COOLDOWN
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FloatingImageViewerCard(
    images: List<GalleryImageItem>,
    currentIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onDeleteCurrent: () -> Unit,
    onReopenGrid: () -> Unit,
    onClose: () -> Unit,
    onMoveBy: (dx: Float, dy: Float) -> Unit,
    onResizeBy: (dx: Float, dy: Float) -> Unit
) {
    val item = images.getOrNull(currentIndex) ?: return
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val handler = remember { Handler(Looper.getMainLooper()) }
    val viewConfig = remember(context) { ViewConfiguration.get(context) }
    val touchSlop = remember(viewConfig) { viewConfig.scaledTouchSlop.toFloat() }
    val doubleTapSlopPx = remember(viewConfig) { viewConfig.scaledDoubleTapSlop.toFloat() }
    val doubleTapTimeoutMs = remember { ViewConfiguration.getDoubleTapTimeout().toLong() }
    val swipeThresholdPx = with(density) { 46.dp.toPx() }

    // Zoom & pan state (synchronous updates during gestures, spring animation on settle / double-tap)
    var zoomTransform by remember { mutableStateOf(ZoomTransform()) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var hasRequestedHiRes by remember(item.uri) { mutableStateOf(false) }

    val baseBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.uri) {
        value = withContext(Dispatchers.IO) {
            GalleryRepository.loadSampledBitmap(context, item.uri, 1440)
        }
    }

    LaunchedEffect(zoomTransform.scale, item.uri) {
        if (zoomTransform.scale > 1.5f && !hasRequestedHiRes) {
            hasRequestedHiRes = true
        }
    }

    val hiResBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.uri, key2 = hasRequestedHiRes) {
        if (!hasRequestedHiRes) {
            value = null
            return@produceState
        }
        val needsUpgrade = item.width <= 0 || item.height <= 0 || item.width > 1440 || item.height > 1440
        if (!needsUpgrade) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            GalleryRepository.loadSampledBitmap(context, item.uri, 2560)
        }
    }

    val displayBitmap = hiResBitmap?.takeIf { !it.isRecycled } ?: baseBitmap?.takeIf { !it.isRecycled }

    // Prefetch neighbor images smoothly for instant left/right swipe
    LaunchedEffect(currentIndex, images) {
        withContext(Dispatchers.IO) {
            images.getOrNull(currentIndex + 1)?.let {
                GalleryRepository.loadSampledBitmap(context, it.uri, 1280)
            }
            images.getOrNull(currentIndex - 1)?.let {
                GalleryRepository.loadSampledBitmap(context, it.uri, 1280)
            }
        }
    }

    // Image body touch state:
    // - 2-finger pinch = focal-point zoom + pan
    // - Double-tap = spring zoom in (2.5x) / reset (1.0x)
    // - Zoomed 1-finger drag = pan within image bounds
    // - 1x 1-finger horizontal swipe = Next/Prev, hold-drag / vertical = Move Window
    var touchMode by remember { mutableStateOf(ViewerTouchMode.NONE) }
    var isHoldMoveHighlight by remember { mutableStateOf(false) }
    var downRawX by remember { mutableFloatStateOf(0f) }
    var downRawY by remember { mutableFloatStateOf(0f) }
    var lastRawX by remember { mutableFloatStateOf(0f) }
    var lastRawY by remember { mutableFloatStateOf(0f) }
    var downLocalX by remember { mutableFloatStateOf(0f) }
    var downLocalY by remember { mutableFloatStateOf(0f) }
    var lastLocalX by remember { mutableFloatStateOf(0f) }
    var lastLocalY by remember { mutableFloatStateOf(0f) }
    var didDragOrMultiTouch by remember { mutableStateOf(false) }

    // Double-tap tracking
    var lastTapUpTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var lastTapY by remember { mutableFloatStateOf(0f) }

    // Multi-touch pinch tracking
    var pinchPointerId0 by remember { mutableIntStateOf(MotionEvent.INVALID_POINTER_ID) }
    var pinchPointerId1 by remember { mutableIntStateOf(MotionEvent.INVALID_POINTER_ID) }
    var prevPinchSpan by remember { mutableFloatStateOf(0f) }
    var prevPinchMidX by remember { mutableFloatStateOf(0f) }
    var prevPinchMidY by remember { mutableFloatStateOf(0f) }

    val swipeOffsetX = remember { Animatable(0f) }

    val holdToDragRunnable = remember {
        Runnable {
            if (touchMode == ViewerTouchMode.NONE &&
                zoomTransform.scale <= ImageZoomMath.ZOOM_ACTIVE_THRESHOLD
            ) {
                touchMode = ViewerTouchMode.WINDOW_MOVE
                isHoldMoveHighlight = true
                didDragOrMultiTouch = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            handler.removeCallbacksAndMessages(null)
            zoomAnimJob?.cancel()
        }
    }

    // Reset zoom and gesture state whenever active image changes
    LaunchedEffect(item.uri) {
        zoomAnimJob?.cancel()
        zoomAnimJob = null
        zoomTransform = ZoomTransform()
        touchMode = ViewerTouchMode.NONE
        isHoldMoveHighlight = false
        lastTapUpTimeMs = 0L
        swipeOffsetX.snapTo(0f)
    }

    fun activeImageDims(): Pair<Int, Int> {
        val bmp = displayBitmap
        val w = bmp?.width?.takeIf { it > 0 } ?: item.width
        val h = bmp?.height?.takeIf { it > 0 } ?: item.height
        return w to h
    }

    // Re-clamp pan if floating window is resized while zoomed
    LaunchedEffect(containerSize, displayBitmap) {
        if (zoomTransform.scale > ImageZoomMath.MIN_ZOOM &&
            containerSize.width > 0 &&
            containerSize.height > 0
        ) {
            val (imgW, imgH) = activeImageDims()
            val (clampedX, clampedY) = ImageZoomMath.clampPan(
                panX = zoomTransform.panX,
                panY = zoomTransform.panY,
                containerW = containerSize.width.toFloat(),
                containerH = containerSize.height.toFloat(),
                imageW = imgW,
                imageH = imgH,
                scale = zoomTransform.scale
            )
            if (clampedX != zoomTransform.panX || clampedY != zoomTransform.panY) {
                zoomTransform = zoomTransform.copy(panX = clampedX, panY = clampedY)
            }
        }
    }

    fun animateZoomTo(target: ZoomTransform) {
        zoomAnimJob?.cancel()
        val start = zoomTransform
        if (!ImageZoomMath.needsSettle(start, target)) {
            zoomTransform = target
            return
        }
        zoomAnimJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { fraction, _ ->
                zoomTransform = ZoomTransform(
                    scale = start.scale + (target.scale - start.scale) * fraction,
                    panX = start.panX + (target.panX - start.panX) * fraction,
                    panY = start.panY + (target.panY - start.panY) * fraction
                )
            }
            zoomTransform = target
        }
    }

    fun settleZoomIfNeeded() {
        val (imgW, imgH) = activeImageDims()
        val target = ImageZoomMath.computeSettleTarget(
            current = zoomTransform,
            containerW = containerSize.width.toFloat(),
            containerH = containerSize.height.toFloat(),
            imageW = imgW,
            imageH = imgH
        )
        if (ImageZoomMath.needsSettle(zoomTransform, target)) {
            animateZoomTo(target)
        }
    }

    fun anchorPinchPointers(event: MotionEvent, excludeIndex: Int = -1): Boolean {
        var idx0 = -1
        var idx1 = -1
        for (i in 0 until event.pointerCount) {
            if (i == excludeIndex) continue
            if (idx0 == -1) {
                idx0 = i
            } else {
                idx1 = i
                break
            }
        }
        if (idx0 == -1 || idx1 == -1) return false
        pinchPointerId0 = event.getPointerId(idx0)
        pinchPointerId1 = event.getPointerId(idx1)
        val x0 = event.getX(idx0)
        val y0 = event.getY(idx0)
        val x1 = event.getX(idx1)
        val y1 = event.getY(idx1)
        prevPinchSpan = hypot(x1 - x0, y1 - y0)
        prevPinchMidX = (x0 + x1) / 2f
        prevPinchMidY = (y0 + y1) / 2f
        return true
    }

    // Top drag strip state
    var topDragLastX by remember { mutableFloatStateOf(0f) }
    var topDragLastY by remember { mutableFloatStateOf(0f) }

    val isZoomed = zoomTransform.scale > ImageZoomMath.ZOOM_ACTIVE_THRESHOLD
    val isPinching = touchMode == ViewerTouchMode.PINCH_ZOOM
    val viewerAccentTop = when {
        isHoldMoveHighlight -> RetroAmberBright
        isPinching -> RetroGoldCream
        else -> RetroGoldCream
    }
    val viewerAccentBottom = when {
        isHoldMoveHighlight -> RetroGoldLip
        isPinching -> RetroAmberBright
        else -> RetroGoldDeep
    }

    PixelDoubleFrameCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("floating_image_viewer"),
        outerAccentTop = viewerAccentTop,
        outerAccentBottom = viewerAccentBottom,
        showMossHills = false
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(RetroVoid)
        ) {
        // 1. Interactive Image Surface (pinch-to-zoom, double-tap zoom, pan when zoomed, swipe/move at 1x)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { containerSize = it }
                .pointerInteropFilter { event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            zoomAnimJob?.cancel()
                            touchMode = ViewerTouchMode.NONE
                            isHoldMoveHighlight = false
                            didDragOrMultiTouch = false
                            downRawX = event.rawX
                            downRawY = event.rawY
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            downLocalX = event.x
                            downLocalY = event.y
                            lastLocalX = event.x
                            lastLocalY = event.y
                            handler.removeCallbacks(holdToDragRunnable)
                            val isPotentialDoubleTap = lastTapUpTimeMs > 0L &&
                                (event.eventTime - lastTapUpTimeMs) <= doubleTapTimeoutMs
                            if (zoomTransform.scale <= ImageZoomMath.ZOOM_ACTIVE_THRESHOLD &&
                                !isPotentialDoubleTap
                            ) {
                                handler.postDelayed(holdToDragRunnable, 210L)
                            }
                            true
                        }
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            handler.removeCallbacks(holdToDragRunnable)
                            zoomAnimJob?.cancel()
                            isHoldMoveHighlight = false
                            didDragOrMultiTouch = true
                            lastTapUpTimeMs = 0L
                            if (touchMode == ViewerTouchMode.SWIPE_PAGER) {
                                scope.launch { swipeOffsetX.snapTo(0f) }
                            }
                            if (anchorPinchPointers(event)) {
                                touchMode = ViewerTouchMode.PINCH_ZOOM
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            when (touchMode) {
                                ViewerTouchMode.PINCH_ZOOM -> {
                                    val idx0 = event.findPointerIndex(pinchPointerId0)
                                    val idx1 = event.findPointerIndex(pinchPointerId1)
                                    if (idx0 >= 0 && idx1 >= 0) {
                                        val x0 = event.getX(idx0)
                                        val y0 = event.getY(idx0)
                                        val x1 = event.getX(idx1)
                                        val y1 = event.getY(idx1)
                                        val currSpan = hypot(x1 - x0, y1 - y0)
                                        val currMidX = (x0 + x1) / 2f
                                        val currMidY = (y0 + y1) / 2f
                                        val (imgW, imgH) = activeImageDims()
                                        zoomTransform = ImageZoomMath.applyPinchStep(
                                            current = zoomTransform,
                                            prevSpan = prevPinchSpan,
                                            currSpan = currSpan,
                                            prevMidX = prevPinchMidX,
                                            prevMidY = prevPinchMidY,
                                            currMidX = currMidX,
                                            currMidY = currMidY,
                                            containerW = containerSize.width.toFloat(),
                                            containerH = containerSize.height.toFloat(),
                                            imageW = imgW,
                                            imageH = imgH
                                        )
                                        prevPinchSpan = currSpan
                                        prevPinchMidX = currMidX
                                        prevPinchMidY = currMidY
                                    } else if (event.pointerCount >= 2) {
                                        anchorPinchPointers(event)
                                    }
                                }
                                ViewerTouchMode.PINCH_COOLDOWN -> Unit
                                ViewerTouchMode.PAN_ZOOMED -> {
                                    val dx = event.x - lastLocalX
                                    val dy = event.y - lastLocalY
                                    lastLocalX = event.x
                                    lastLocalY = event.y
                                    val (imgW, imgH) = activeImageDims()
                                    val (clampedX, clampedY) = ImageZoomMath.clampPan(
                                        panX = zoomTransform.panX + dx,
                                        panY = zoomTransform.panY + dy,
                                        containerW = containerSize.width.toFloat(),
                                        containerH = containerSize.height.toFloat(),
                                        imageW = imgW,
                                        imageH = imgH,
                                        scale = zoomTransform.scale
                                    )
                                    zoomTransform = zoomTransform.copy(panX = clampedX, panY = clampedY)
                                }
                                ViewerTouchMode.SWIPE_PAGER -> {
                                    val totalDx = event.rawX - downRawX
                                    scope.launch { swipeOffsetX.snapTo(totalDx) }
                                }
                                ViewerTouchMode.WINDOW_MOVE -> {
                                    val dx = event.rawX - lastRawX
                                    val dy = event.rawY - lastRawY
                                    lastRawX = event.rawX
                                    lastRawY = event.rawY
                                    onMoveBy(dx, dy)
                                }
                                ViewerTouchMode.NONE -> {
                                    if (zoomTransform.scale > ImageZoomMath.ZOOM_ACTIVE_THRESHOLD) {
                                        val dist = hypot(event.x - downLocalX, event.y - downLocalY)
                                        if (dist > touchSlop) {
                                            didDragOrMultiTouch = true
                                            touchMode = ViewerTouchMode.PAN_ZOOMED
                                            val dx = event.x - lastLocalX
                                            val dy = event.y - lastLocalY
                                            lastLocalX = event.x
                                            lastLocalY = event.y
                                            val (imgW, imgH) = activeImageDims()
                                            val (clampedX, clampedY) = ImageZoomMath.clampPan(
                                                panX = zoomTransform.panX + dx,
                                                panY = zoomTransform.panY + dy,
                                                containerW = containerSize.width.toFloat(),
                                                containerH = containerSize.height.toFloat(),
                                                imageW = imgW,
                                                imageH = imgH,
                                                scale = zoomTransform.scale
                                            )
                                            zoomTransform = zoomTransform.copy(panX = clampedX, panY = clampedY)
                                        }
                                    } else {
                                        val totalDx = event.rawX - downRawX
                                        val totalDy = event.rawY - downRawY
                                        val dist = hypot(totalDx, totalDy)
                                        if (dist > touchSlop) {
                                            didDragOrMultiTouch = true
                                            handler.removeCallbacks(holdToDragRunnable)
                                            touchMode = if (abs(totalDx) >= abs(totalDy) * 0.9f) {
                                                ViewerTouchMode.SWIPE_PAGER
                                            } else {
                                                ViewerTouchMode.WINDOW_MOVE
                                            }
                                            if (touchMode == ViewerTouchMode.SWIPE_PAGER) {
                                                scope.launch { swipeOffsetX.snapTo(totalDx) }
                                            } else {
                                                val dx = event.rawX - lastRawX
                                                val dy = event.rawY - lastRawY
                                                lastRawX = event.rawX
                                                lastRawY = event.rawY
                                                onMoveBy(dx, dy)
                                            }
                                        }
                                    }
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_POINTER_UP -> {
                            val upIndex = event.actionIndex
                            if (touchMode == ViewerTouchMode.PINCH_ZOOM) {
                                if (event.pointerCount - 1 >= 2) {
                                    anchorPinchPointers(event, excludeIndex = upIndex)
                                } else {
                                    pinchPointerId0 = MotionEvent.INVALID_POINTER_ID
                                    pinchPointerId1 = MotionEvent.INVALID_POINTER_ID
                                    val remainIndex = if (upIndex == 0) 1 else 0
                                    if (remainIndex in 0 until event.pointerCount) {
                                        lastLocalX = event.getX(remainIndex)
                                        lastLocalY = event.getY(remainIndex)
                                        downLocalX = lastLocalX
                                        downLocalY = lastLocalY
                                    }
                                    touchMode = if (zoomTransform.scale > ImageZoomMath.ZOOM_ACTIVE_THRESHOLD) {
                                        ViewerTouchMode.PAN_ZOOMED
                                    } else {
                                        ViewerTouchMode.PINCH_COOLDOWN
                                    }
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_UP,
                        MotionEvent.ACTION_CANCEL -> {
                            handler.removeCallbacks(holdToDragRunnable)
                            isHoldMoveHighlight = false
                            pinchPointerId0 = MotionEvent.INVALID_POINTER_ID
                            pinchPointerId1 = MotionEvent.INVALID_POINTER_ID

                            val isCleanTap = event.actionMasked == MotionEvent.ACTION_UP &&
                                !didDragOrMultiTouch &&
                                touchMode == ViewerTouchMode.NONE

                            if (isCleanTap) {
                                val now = event.eventTime
                                val tapX = event.x
                                val tapY = event.y
                                val isDoubleTap = lastTapUpTimeMs > 0L &&
                                    (now - lastTapUpTimeMs) <= doubleTapTimeoutMs &&
                                    hypot(tapX - lastTapX, tapY - lastTapY) <= doubleTapSlopPx
                                if (isDoubleTap) {
                                    lastTapUpTimeMs = 0L
                                    val (imgW, imgH) = activeImageDims()
                                    val target = ImageZoomMath.computeDoubleTapTarget(
                                        current = zoomTransform,
                                        tapX = tapX,
                                        tapY = tapY,
                                        containerW = containerSize.width.toFloat(),
                                        containerH = containerSize.height.toFloat(),
                                        imageW = imgW,
                                        imageH = imgH
                                    )
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    animateZoomTo(target)
                                } else {
                                    lastTapUpTimeMs = now
                                    lastTapX = tapX
                                    lastTapY = tapY
                                    settleZoomIfNeeded()
                                }
                            } else {
                                when (touchMode) {
                                    ViewerTouchMode.PINCH_ZOOM,
                                    ViewerTouchMode.PINCH_COOLDOWN,
                                    ViewerTouchMode.PAN_ZOOMED -> {
                                        settleZoomIfNeeded()
                                    }
                                    ViewerTouchMode.SWIPE_PAGER -> {
                                        val deltaX = swipeOffsetX.value
                                        val navigated = when {
                                            deltaX < -swipeThresholdPx && currentIndex < images.lastIndex -> {
                                                onSelectIndex(currentIndex + 1)
                                                true
                                            }
                                            deltaX > swipeThresholdPx && currentIndex > 0 -> {
                                                onSelectIndex(currentIndex - 1)
                                                true
                                            }
                                            else -> false
                                        }
                                        scope.launch {
                                            if (navigated) {
                                                swipeOffsetX.snapTo(0f)
                                            } else {
                                                swipeOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                            }
                                        }
                                    }
                                    ViewerTouchMode.WINDOW_MOVE,
                                    ViewerTouchMode.NONE -> Unit
                                }
                            }

                            touchMode = ViewerTouchMode.NONE
                            true
                        }
                        else -> false
                    }
                }
                .testTag("viewer_zoom_surface"),
            contentAlignment = Alignment.Center
        ) {
            val bmp = displayBitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomTransform.scale
                            scaleY = zoomTransform.scale
                            translationX = zoomTransform.panX + swipeOffsetX.value * 0.55f
                            translationY = zoomTransform.panY
                        }
                )
            } else {
                CircularProgressIndicator(color = RetroAmberBright, modifier = Modifier.size(28.dp))
            }
        }

        // 2. Top Translucent Drag Bar with Handcrafted Delete (left), Drag Pill (center), Grid & Close (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            RetroVoid.copy(alpha = 0.80f),
                            RetroVoid.copy(alpha = 0.32f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Handcrafted Delete Icon
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDeleteCurrent
                    )
                    .semantics { contentDescription = "Delete image" }
                    .testTag("viewer_delete_button"),
                contentAlignment = Alignment.Center
            ) {
                HandmadeDeleteIcon(modifier = Modifier.size(30.dp))
            }

            // Center: Direct Drag-to-Move Grip Strip + crisp counter
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .pointerInteropFilter { event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                topDragLastX = event.rawX
                                topDragLastY = event.rawY
                                isHoldMoveHighlight = true
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val dx = event.rawX - topDragLastX
                                val dy = event.rawY - topDragLastY
                                topDragLastX = event.rawX
                                topDragLastY = event.rawY
                                onMoveBy(dx, dy)
                                true
                            }
                            MotionEvent.ACTION_UP,
                            MotionEvent.ACTION_CANCEL -> {
                                isHoldMoveHighlight = false
                                true
                            }
                            else -> false
                        }
                    }
                    .testTag("viewer_drag_handle"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier
                            .width(34.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxSize()
                                .background(RetroGoldSoft)
                        )
                        Box(
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxSize()
                                .background(Color(0xFF7A633C))
                        )
                    }
                    if (images.size > 1) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${currentIndex + 1}/${images.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RetroTextCream
                        )
                    }
                }
            }

            // Right: Back to Grid + Close buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                PixelSurfaceBox(
                    modifier = Modifier
                        .size(38.dp)
                        .clickable(role = Role.Button, onClick = onReopenGrid)
                        .testTag("viewer_grid_button"),
                    fillTop = RetroButtonBg.copy(alpha = 0.90f),
                    fillBottom = RetroButtonDark.copy(alpha = 0.92f),
                    borderTopColor = RetroAmberBright,
                    borderBottomColor = RetroGoldDeep,
                    borderWidth = 1.4.dp,
                    stepSize = 1.8.dp,
                    cornerSteps = 2
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = "Back to gallery grid",
                        tint = RetroGoldCream,
                        modifier = Modifier.size(18.dp)
                    )
                }

                PixelSurfaceBox(
                    modifier = Modifier
                        .size(38.dp)
                        .clickable(role = Role.Button, onClick = onClose)
                        .testTag("viewer_close_button"),
                    fillTop = RetroButtonBg.copy(alpha = 0.90f),
                    fillBottom = RetroButtonDark.copy(alpha = 0.92f),
                    borderTopColor = RetroGoldCream,
                    borderBottomColor = RetroGoldMid,
                    borderWidth = 1.4.dp,
                    stepSize = 1.8.dp,
                    cornerSteps = 2
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_handmade_close),
                        contentDescription = "Close floating viewer",
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // 3. Bottom-Left Zoom Level Pill (visible while zooming/zoomed, tap to reset to 1.0x)
        AnimatedVisibility(
            visible = isZoomed || isPinching,
            enter = fadeIn() + scaleIn(initialScale = 0.86f),
            exit = fadeOut() + scaleOut(targetScale = 0.86f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 6.dp, bottom = 2.dp)
        ) {
            val resetZoomCd = stringResource(R.string.cd_viewer_reset_zoom)
            val zoomLabel = stringResource(R.string.viewer_zoom_badge_format, zoomTransform.scale)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            animateZoomTo(ZoomTransform())
                        }
                    )
                    .semantics { contentDescription = resetZoomCd }
                    .testTag("viewer_zoom_reset_button"),
                contentAlignment = Alignment.CenterStart
            ) {
                PixelSurfaceBox(
                    fillTop = RetroButtonBg.copy(alpha = 0.92f),
                    fillBottom = RetroVoid.copy(alpha = 0.92f),
                    borderTopColor = RetroAmberBright,
                    borderBottomColor = RetroGoldDeep,
                    borderWidth = 1.4.dp,
                    stepSize = 2.dp,
                    cornerSteps = 1
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = zoomLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = RetroGoldCream
                        )
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = RetroAmberBright,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        }

        // 4. Bottom-Right Corner Resize Grip Handle
        CornerResizeHandle(
            onResizeBy = onResizeBy,
            testTag = "viewer_resize_handle",
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CornerResizeHandle(
    onResizeBy: (dx: Float, dy: Float) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var resizeLastX by remember { mutableFloatStateOf(0f) }
    var resizeLastY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(44.dp)
            .pointerInteropFilter { event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        resizeLastX = event.rawX
                        resizeLastY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - resizeLastX
                        val dy = event.rawY - resizeLastY
                        resizeLastX = event.rawX
                        resizeLastY = event.rawY
                        onResizeBy(dx, dy)
                        true
                    }
                    else -> true
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.BottomEnd
    ) {
        Canvas(
            modifier = Modifier
                .padding(6.dp)
                .size(20.dp)
        ) {
            val p = Path().apply {
                moveTo(size.width * 0.25f, size.height * 0.90f)
                lineTo(size.width * 0.90f, size.height * 0.90f)
                lineTo(size.width * 0.90f, size.height * 0.25f)
            }
            drawPath(
                path = p,
                color = RetroVoid.copy(alpha = 0.88f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = p,
                brush = Brush.linearGradient(listOf(RetroGoldCream, RetroAmberBright)),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}
