package com.example.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EdgeSide
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroButtonBg
import com.example.ui.theme.RetroButtonDark
import com.example.ui.theme.RetroCardBg
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroHeaderBg
import com.example.ui.theme.RetroMossLight
import com.example.ui.theme.RetroMossMid
import com.example.ui.theme.RetroVoid

@Composable
fun HandmadeShutterEmblem(
    edgeSide: EdgeSide,
    isPressed: Boolean,
    isCapturing: Boolean,
    justSaved: Boolean,
    tapPulseKey: Int = 0,
    modifier: Modifier = Modifier
) {
    val tapBounce = remember { Animatable(1f) }
    LaunchedEffect(tapPulseKey) {
        if (tapPulseKey > 0) {
            tapBounce.snapTo(0.80f)
            tapBounce.animateTo(
                targetValue = 1.07f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessHigh)
            )
            tapBounce.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = when {
            isCapturing -> 0.84f
            isPressed -> 0.82f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "floating_orb_scale"
    )

    val isDocked = edgeSide == EdgeSide.LEFT || edgeSide == EdgeSide.RIGHT
    val edgeConnectProgress by animateFloatAsState(
        targetValue = if (isDocked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "edge_connect_progress"
    )

    // Subtle tuck toward the connected screen edge when docked
    val tuckOffsetX by animateDpAsState(
        targetValue = when (edgeSide) {
            EdgeSide.LEFT -> (-3).dp
            EdgeSide.RIGHT -> 3.dp
            EdgeSide.NONE -> 0.dp
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "edge_tuck_offset"
    )

    Box(
        modifier = modifier
            .size(width = 62.dp, height = 58.dp),
        contentAlignment = Alignment.Center
    ) {
        // Animated golden pixel edge-connection rail + soft directional glow when snapped to LEFT/RIGHT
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
                    // Directional golden aura bridging the left screen edge to the floating icon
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
                        topLeft = Offset(0f, railTop - 3.dp.toPx()),
                        size = Size(size.width, railH + 6.dp.toPx())
                    )
                    // Crisp golden-cream pixel dock rail flush to the left edge
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep)
                        ),
                        topLeft = Offset(0f, railTop),
                        size = Size(railW, railH),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                } else {
                    // Directional golden aura bridging the right screen edge to the floating icon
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
                        topLeft = Offset(0f, railTop - 3.dp.toPx()),
                        size = Size(size.width, railH + 6.dp.toPx())
                    )
                    // Crisp golden-cream pixel dock rail flush to the right edge
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep)
                        ),
                        topLeft = Offset(size.width - railW, railTop),
                        size = Size(railW, railH),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                }
            }
        }

        // Fully transparent Inkora floating icon (zero background or border plate)
        Image(
            painter = painterResource(id = R.drawable.ic_floating_inkora),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(54.dp)
                .offset(x = tuckOffsetX)
                .scale(pressScale * tapBounce.value)
        )
    }
}

@Composable
fun HandmadeVectorBadgeButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    testTag: String,
    accentColor: Color = RetroGoldCream,
    fillTop: Color = RetroButtonBg,
    fillBottom: Color = RetroButtonDark,
    borderBottomColor: Color = RetroGoldDeep,
    bottomLipColor: Color? = RetroGoldLip,
    size: Dp = 46.dp,
    iconSize: Dp = 22.dp,
    onClick: () -> Unit
) {
    PixelSurfaceBox(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription },
        fillTop = fillTop,
        fillBottom = fillBottom,
        borderTopColor = accentColor,
        borderBottomColor = borderBottomColor,
        borderWidth = 1.6.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = bottomLipColor
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier
                .padding(bottom = if (bottomLipColor != null) 1.5.dp else 0.dp)
                .size(iconSize)
        )
    }
}

@Composable
fun HandmadeDeleteIcon(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val center = Offset(w * 0.5f, h * 0.52f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(CoralAlert.copy(alpha = 0.36f), Color.Transparent),
                center = center,
                radius = s * 0.54f
            ),
            radius = s * 0.54f,
            center = center
        )

        val bodyPath = Path().apply {
            moveTo(w * 0.25f, h * 0.33f)
            lineTo(w * 0.75f, h * 0.33f)
            lineTo(w * 0.70f, h * 0.79f)
            quadraticTo(w * 0.69f, h * 0.87f, w * 0.60f, h * 0.87f)
            lineTo(w * 0.40f, h * 0.87f)
            quadraticTo(w * 0.31f, h * 0.87f, w * 0.30f, h * 0.79f)
            close()
        }

        val handlePath = Path().apply {
            moveTo(w * 0.38f, h * 0.23f)
            lineTo(w * 0.38f, h * 0.16f)
            quadraticTo(w * 0.38f, h * 0.11f, w * 0.44f, h * 0.11f)
            lineTo(w * 0.56f, h * 0.11f)
            quadraticTo(w * 0.62f, h * 0.11f, w * 0.62f, h * 0.16f)
            lineTo(w * 0.62f, h * 0.23f)
        }

        val haloStroke = Stroke(width = s * 0.145f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(path = bodyPath, color = RetroVoid.copy(alpha = 0.92f), style = haloStroke)
        rotate(degrees = -5f, pivot = Offset(w * 0.5f, h * 0.24f)) {
            drawPath(path = handlePath, color = RetroVoid.copy(alpha = 0.92f), style = haloStroke)
            drawLine(
                color = RetroVoid.copy(alpha = 0.92f),
                start = Offset(w * 0.17f, h * 0.24f),
                end = Offset(w * 0.83f, h * 0.24f),
                strokeWidth = s * 0.16f,
                cap = StrokeCap.Round
            )
        }

        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    RetroHeaderBg.copy(alpha = 0.94f),
                    RetroVoid.copy(alpha = 0.95f)
                )
            )
        )
        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    CoralAlert.copy(alpha = 0.28f),
                    CoralAlert.copy(alpha = 0.12f)
                )
            )
        )
        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFF92A5), CoralAlert)
            ),
            style = Stroke(width = s * 0.072f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val ribBrush = Brush.verticalGradient(listOf(Color(0xFFFFB5C2), CoralAlert))
        drawLine(
            brush = ribBrush,
            start = Offset(w * 0.42f, h * 0.46f),
            end = Offset(w * 0.435f, h * 0.74f),
            strokeWidth = s * 0.064f,
            cap = StrokeCap.Round
        )
        drawLine(
            brush = ribBrush,
            start = Offset(w * 0.58f, h * 0.46f),
            end = Offset(w * 0.565f, h * 0.74f),
            strokeWidth = s * 0.064f,
            cap = StrokeCap.Round
        )

        rotate(degrees = -5f, pivot = Offset(w * 0.5f, h * 0.24f)) {
            val lidBrush = Brush.horizontalGradient(
                colors = listOf(CoralAlert, Color(0xFFFFA5B5), CoralAlert)
            )
            drawPath(
                path = handlePath,
                brush = lidBrush,
                style = Stroke(width = s * 0.068f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawLine(
                brush = lidBrush,
                start = Offset(w * 0.17f, h * 0.24f),
                end = Offset(w * 0.83f, h * 0.24f),
                strokeWidth = s * 0.088f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun HandmadeShareIcon(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val center = Offset(w * 0.5f, h * 0.5f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(RetroAmberBright.copy(alpha = 0.36f), Color.Transparent),
                center = center,
                radius = s * 0.54f
            ),
            radius = s * 0.54f,
            center = center
        )

        val pLeft = Offset(w * 0.23f, h * 0.50f)
        val pTop = Offset(w * 0.75f, h * 0.21f)
        val pBot = Offset(w * 0.75f, h * 0.79f)
        val nodes = listOf(pLeft, pTop, pBot)
        val nodeR = s * 0.132f

        drawLine(
            color = RetroVoid.copy(alpha = 0.92f),
            start = pLeft,
            end = pTop,
            strokeWidth = s * 0.165f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = RetroVoid.copy(alpha = 0.92f),
            start = pLeft,
            end = pBot,
            strokeWidth = s * 0.165f,
            cap = StrokeCap.Round
        )
        for (node in nodes) {
            drawCircle(
                color = RetroVoid.copy(alpha = 0.94f),
                radius = nodeR + s * 0.062f,
                center = node
            )
        }

        drawLine(
            brush = Brush.linearGradient(listOf(RetroAmberBright, RetroGoldCream), start = pLeft, end = pTop),
            start = pLeft,
            end = pTop,
            strokeWidth = s * 0.082f,
            cap = StrokeCap.Round
        )
        drawLine(
            brush = Brush.linearGradient(listOf(RetroAmberBright, RetroGoldCream), start = pLeft, end = pBot),
            start = pLeft,
            end = pBot,
            strokeWidth = s * 0.082f,
            cap = StrokeCap.Round
        )

        for (node in nodes) {
            drawCircle(
                color = RetroHeaderBg,
                radius = nodeR,
                center = node
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep),
                    start = Offset(node.x - nodeR, node.y - nodeR),
                    end = Offset(node.x + nodeR, node.y + nodeR)
                ),
                radius = nodeR,
                center = node,
                style = Stroke(width = s * 0.072f)
            )
            drawCircle(
                color = RetroGoldCream,
                radius = nodeR * 0.36f,
                center = node
            )
        }
    }
}

/**
 * Golden circular pixel-crisp info emblem matching the top-right Info button in the Control Card.
 */
@Composable
fun HandmadeInfoIcon(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val center = Offset(w * 0.5f, h * 0.5f)
        val outerR = s * 0.43f

        // Warm recessed dark core
        drawCircle(
            color = RetroCardBg,
            radius = outerR,
            center = center
        )

        // Bold golden-amber ring
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFCD968), RetroAmberBright, RetroGoldDeep)
            ),
            radius = outerR,
            center = center,
            style = Stroke(width = s * 0.095f)
        )

        // Crisp square-pixel golden dot of 'i'
        val dotSize = s * 0.135f
        drawRect(
            color = Color(0xFFFCD968),
            topLeft = Offset(w * 0.5f - dotSize / 2f, h * 0.25f),
            size = Size(dotSize, dotSize)
        )

        // Crisp golden stem of 'i'
        val stemW = s * 0.13f
        drawRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFCD968), RetroAmberBright)),
            topLeft = Offset(w * 0.5f - stemW / 2f, h * 0.45f),
            size = Size(stemW, h * 0.30f)
        )
    }
}

/**
 * Pixel-styled Gallery icon:
 * - [stacked] = false: single golden frame with olive-green mountains & gold sun (Control Card button).
 * - [stacked] = true: stacked double golden frame with vivid cyan-blue mountains & gold sun (Gallery header).
 */
@Composable
fun HandmadeGalleryIcon(
    modifier: Modifier = Modifier,
    stacked: Boolean = true
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)

        if (stacked) {
            // Back stacked photo frame peeking top-right (matches Gallery header image)
            val backLeft = w * 0.20f
            val backTop = h * 0.08f
            val backW = w * 0.72f
            val backH = h * 0.66f
            val backPath = buildSteppedPixelPath(
                left = backLeft,
                top = backTop,
                right = backLeft + backW,
                bottom = backTop + backH,
                stepPx = s * 0.06f,
                steps = 1
            )
            drawPath(path = backPath, color = RetroHeaderBg)
            drawPath(
                path = backPath,
                color = RetroAmberBright,
                style = Stroke(width = s * 0.07f)
            )

            // Front main dark frame
            val fLeft = w * 0.06f
            val fTop = h * 0.22f
            val fW = w * 0.72f
            val fH = h * 0.70f
            val frontPath = buildSteppedPixelPath(
                left = fLeft,
                top = fTop,
                right = fLeft + fW,
                bottom = fTop + fH,
                stepPx = s * 0.06f,
                steps = 1
            )
            drawPath(path = frontPath, color = RetroVoid)

            // Crisp sky-blue pixel mountains inside front frame
            val mPath = Path().apply {
                moveTo(fLeft + fW * 0.08f, fTop + fH * 0.88f)
                lineTo(fLeft + fW * 0.38f, fTop + fH * 0.44f)
                lineTo(fLeft + fW * 0.56f, fTop + fH * 0.64f)
                lineTo(fLeft + fW * 0.74f, fTop + fH * 0.40f)
                lineTo(fLeft + fW * 0.92f, fTop + fH * 0.88f)
                close()
            }
            drawPath(
                path = mPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF7DD3FC), Color(0xFF38BDF8), Color(0xFF0EA5E9))
                )
            )

            // Bright golden sun dot
            val sunR = s * 0.082f
            drawCircle(
                color = Color(0xFFFDE047),
                radius = sunR,
                center = Offset(fLeft + fW * 0.30f, fTop + fH * 0.30f)
            )

            // Outer golden-cream frame border
            drawPath(
                path = frontPath,
                brush = Brush.verticalGradient(listOf(RetroGoldCream, RetroAmberBright)),
                style = Stroke(width = s * 0.075f)
            )
        } else {
            // Single pixel frame with olive-green hills & golden sun (matches Control Card Gallery button)
            val fLeft = w * 0.07f
            val fTop = h * 0.14f
            val fW = w * 0.86f
            val fH = h * 0.72f
            val framePath = buildSteppedPixelPath(
                left = fLeft,
                top = fTop,
                right = fLeft + fW,
                bottom = fTop + fH,
                stepPx = s * 0.06f,
                steps = 1
            )
            drawPath(path = framePath, color = RetroVoid)

            // Olive-moss mountain peaks inside frame
            val mPath = Path().apply {
                moveTo(fLeft + fW * 0.08f, fTop + fH * 0.86f)
                lineTo(fLeft + fW * 0.34f, fTop + fH * 0.48f)
                lineTo(fLeft + fW * 0.52f, fTop + fH * 0.66f)
                lineTo(fLeft + fW * 0.73f, fTop + fH * 0.36f)
                lineTo(fLeft + fW * 0.92f, fTop + fH * 0.86f)
                close()
            }
            drawPath(
                path = mPath,
                brush = Brush.verticalGradient(listOf(RetroMossLight, RetroMossMid))
            )

            // Bright warm yellow sun dot top-left
            drawCircle(
                color = Color(0xFFFDE047),
                radius = s * 0.085f,
                center = Offset(fLeft + fW * 0.27f, fTop + fH * 0.32f)
            )

            // Crisp golden frame rim
            drawPath(
                path = framePath,
                brush = Brush.verticalGradient(listOf(RetroGoldCream, RetroAmberBright)),
                style = Stroke(width = s * 0.085f)
            )
        }
    }
}
