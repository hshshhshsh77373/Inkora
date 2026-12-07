package com.example.ui

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EdgeSide
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Draggable, edge-snapping, 100% transparent floating icon shown when the user taps the EYE button
 * on the annotation toolbar. While this icon is shown, all annotations + canvas are hidden (not cleared)
 * and stylus interception is disabled so the stylus works normally on the phone.
 * Tapping this icon restores the previous toolbar position + canvas + annotations.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FloatingEyeHiddenIcon(
    edgeSide: EdgeSide,
    onTapRestore: () -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val touchSlop = remember(context) { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val cd = stringResource(R.string.cd_floating_eye_hidden)

    var isPressed by remember { mutableStateOf(false) }
    var downRawX by remember { mutableStateOf(0f) }
    var downRawY by remember { mutableStateOf(0f) }
    var lastRawX by remember { mutableStateOf(0f) }
    var lastRawY by remember { mutableStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var tapPulseKey by remember { mutableIntStateOf(0) }

    val openScale = remember { Animatable(0.75f) }
    val openAlpha = remember { Animatable(0f) }
    val tapBounce = remember { Animatable(1f) }

    val restoreRunnable = remember {
        Runnable {
            onTapRestore()
        }
    }

    LaunchedEffect(Unit) {
        launch { openAlpha.animateTo(1f, animationSpec = tween(140)) }
        launch {
            openScale.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    LaunchedEffect(tapPulseKey) {
        if (tapPulseKey > 0) {
            tapBounce.snapTo(0.80f)
            tapBounce.animateTo(
                targetValue = 1.08f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessHigh)
            )
            tapBounce.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "eye_hidden_orb_scale"
    )

    val isDocked = edgeSide == EdgeSide.LEFT || edgeSide == EdgeSide.RIGHT
    val edgeConnectProgress by animateFloatAsState(
        targetValue = if (isDocked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "eye_hidden_edge_connect"
    )

    val tuckOffsetX by animateDpAsState(
        targetValue = when (edgeSide) {
            EdgeSide.LEFT -> (-3).dp
            EdgeSide.RIGHT -> 3.dp
            EdgeSide.NONE -> 0.dp
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "eye_hidden_tuck_offset"
    )

    Box(
        modifier = Modifier
            .size(width = 92.dp, height = 50.dp)
            .graphicsLayer {
                scaleX = openScale.value
                scaleY = openScale.value
                alpha = openAlpha.value
            }
            .testTag("floating_eye_hidden_icon")
            .semantics { contentDescription = cd }
            .pointerInteropFilter { event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        isDragging = false
                        isPressed = true
                        handler.removeCallbacks(restoreRunnable)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val totalDist = hypot(event.rawX - downRawX, event.rawY - downRawY)
                        if (!isDragging && totalDist > touchSlop) {
                            isDragging = true
                            onDragStart()
                        }
                        if (isDragging) {
                            val dx = event.rawX - lastRawX
                            val dy = event.rawY - lastRawY
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            onDragBy(dx, dy)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        isPressed = false
                        if (isDragging) {
                            isDragging = false
                            onDragEnd()
                        } else {
                            tapPulseKey += 1
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            handler.removeCallbacks(restoreRunnable)
                            handler.postDelayed(restoreRunnable, 95L)
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(restoreRunnable)
                        isPressed = false
                        if (isDragging) {
                            isDragging = false
                            onDragEnd()
                        }
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Golden pixel edge-connection rail when docked to left/right edge
        if (edgeConnectProgress > 0.01f && edgeSide != EdgeSide.NONE) {
            Canvas(
                modifier = Modifier
                    .align(if (edgeSide == EdgeSide.LEFT) Alignment.CenterStart else Alignment.CenterEnd)
                    .width(18.dp)
                    .fillMaxHeight()
            ) {
                val p = edgeConnectProgress.coerceIn(0f, 1f)
                val railW = 3.5.dp.toPx() * p
                val railH = (size.height * 0.62f) * p
                val railTop = (size.height - railH) * 0.5f

                if (edgeSide == EdgeSide.LEFT) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                RetroAmberBright.copy(alpha = 0.42f * p),
                                RetroGoldCream.copy(alpha = 0.14f * p),
                                Color.Transparent
                            ),
                            startX = 0f,
                            endX = size.width
                        ),
                        topLeft = Offset(0f, railTop - 4.dp.toPx()),
                        size = Size(size.width, railH + 8.dp.toPx())
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep)
                        ),
                        topLeft = Offset(0f, railTop),
                        size = Size(railW, railH)
                    )
                } else {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                RetroGoldCream.copy(alpha = 0.14f * p),
                                RetroAmberBright.copy(alpha = 0.42f * p)
                            ),
                            startX = 0f,
                            endX = size.width
                        ),
                        topLeft = Offset(0f, railTop - 4.dp.toPx()),
                        size = Size(size.width, railH + 8.dp.toPx())
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep)
                        ),
                        topLeft = Offset(size.width - railW, railTop),
                        size = Size(railW, railH)
                    )
                }
            }
        }

        // Exact transparent attached image with zero added background or frame
        Image(
            painter = painterResource(id = R.drawable.ic_floating_eye_hidden),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset(x = tuckOffsetX)
                .padding(horizontal = 4.dp)
                .size(width = 84.dp, height = 42.dp)
                .scale(pressScale * tapBounce.value)
        )
    }
}
