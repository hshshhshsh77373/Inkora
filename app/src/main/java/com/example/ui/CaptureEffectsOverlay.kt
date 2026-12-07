package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.SavedCaptureResult
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanShutter
import com.example.ui.theme.ObsidianVoid
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun ShutterFlashOverlay(onFinished: () -> Unit) {
    val alpha = remember { Animatable(0.95f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 220)
        )
        onFinished()
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val a = alpha.value
        val borderWidth = 10.dp.toPx()
        drawRect(
            color = Color.White.copy(alpha = a * 0.22f),
            size = size
        )
        drawRect(
            brush = Brush.linearGradient(listOf(CyanBright, CyanShutter, CyanBright)),
            topLeft = Offset(borderWidth / 2f, borderWidth / 2f),
            size = Size(size.width - borderWidth, size.height - borderWidth),
            alpha = a,
            style = Stroke(width = borderWidth)
        )
    }
}

@Composable
fun QuickPreviewPill(
    capture: SavedCaptureResult,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val enterScale = remember(capture.uri) { Animatable(1.30f) }
    val enterAlpha = remember(capture.uri) { Animatable(0f) }
    val enterOffsetY = remember(capture.uri) { Animatable(-with(density) { 20.dp.toPx() }) }
    val dragOffsetX = remember(capture.uri) { Animatable(0f) }

    LaunchedEffect(capture.uri) {
        launch {
            enterAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 150)
            )
        }
        launch {
            enterScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.74f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            enterOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val previewBitmap = remember(capture.thumbnail) {
        capture.thumbnail?.asImageBitmap()
    }

    // Larger, high-clarity preview sizing in bottom-right, preserving exact aspect ratio
    val (cardWidthDp, cardHeightDp) = remember(capture.thumbnail) {
        val thumb = capture.thumbnail
        if (thumb != null && thumb.width > 0 && thumb.height > 0) {
            val maxW = 228f
            val maxH = 310f
            val fitScale = minOf(maxW / thumb.width.toFloat(), maxH / thumb.height.toFloat())
            val exactW = thumb.width * fitScale
            val exactH = thumb.height * fitScale
            Pair(exactW.coerceAtLeast(124f).dp, exactH.coerceAtLeast(94f).dp)
        } else {
            Pair(140.dp, 268.dp)
        }
    }

    val dismissDistancePx = with(density) { 64.dp.toPx() }
    val slideOutTargetPx = with(density) { 300.dp.toPx() }
    val cardShape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .safeDrawingPadding()
            .padding(start = 14.dp, bottom = 22.dp, end = 16.dp, top = 12.dp)
    ) {
        // Animated Column placing large un-encircled action icons cleanly above the preview top edge
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = enterScale.value
                    scaleY = enterScale.value
                    translationY = enterOffsetY.value
                    translationX = dragOffsetX.value
                    val swipeFade = (1f - (abs(dragOffsetX.value) / (slideOutTargetPx * 0.9f)))
                        .coerceIn(0.15f, 1f)
                    alpha = enterAlpha.value * swipeFade
                }
                .pointerInput(capture.uri) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val currentX = dragOffsetX.value
                            if (abs(currentX) > dismissDistancePx) {
                                val target = if (currentX < 0f) -slideOutTargetPx else slideOutTargetPx
                                scope.launch {
                                    dragOffsetX.animateTo(target, tween(140))
                                    onDismiss()
                                }
                            } else {
                                scope.launch {
                                    dragOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.72f,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetX.animateTo(0f, spring())
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                dragOffsetX.snapTo(dragOffsetX.value + dragAmount)
                            }
                        }
                    )
                }
        ) {
            // Top Edge Action Row: Extra-large standalone handcrafted Delete (left) & Share (right)
            Row(
                modifier = Modifier.width(cardWidthDp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clickable(
                            role = Role.Button,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDelete
                        )
                        .semantics { contentDescription = "Delete screenshot" }
                        .testTag("preview_delete_button"),
                    contentAlignment = Alignment.Center
                ) {
                    HandmadeDeleteIcon(modifier = Modifier.size(44.dp))
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clickable(
                            role = Role.Button,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onShare
                        )
                        .semantics { contentDescription = "Share screenshot" }
                        .testTag("preview_share_button"),
                    contentAlignment = Alignment.Center
                ) {
                    HandmadeShareIcon(modifier = Modifier.size(44.dp))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Pure unobstructed screenshot thumbnail card (zero text, zero inner icons)
            Box(
                modifier = Modifier
                    .size(width = cardWidthDp, height = cardHeightDp)
                    .shadow(20.dp, cardShape, spotColor = CyanShutter.copy(alpha = 0.34f))
                    .clip(cardShape)
                    .background(ObsidianVoid)
                    .border(1.5.dp, CyanShutter.copy(alpha = 0.65f), cardShape)
                    .clickable(onClick = onOpen)
                    .testTag("quick_preview_card")
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Screenshot preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
