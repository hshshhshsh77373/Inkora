package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.RetroCardBg
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldMid
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroMossDark
import com.example.ui.theme.RetroMossHighlight
import com.example.ui.theme.RetroMossLight
import com.example.ui.theme.RetroMossMid
import com.example.ui.theme.RetroPanelDark
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroVoid
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Builds an authentic pixel-art staircase-notched rectangle path.
 * [steps] controls how many pixel steps form each corner (1 = chamfered pixel pill,
 * 2 = crisp pixel button/card, 3 = chunky outer frame corner).
 */
internal fun buildSteppedPixelPath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    stepPx: Float,
    steps: Int = 2
): Path {
    val w = (right - left).coerceAtLeast(0f)
    val h = (bottom - top).coerceAtLeast(0f)
    val maxStep = minOf(w, h) / (steps * 2f + 1f)
    val s = stepPx.coerceAtMost(maxStep).coerceAtLeast(0f)
    val path = Path()
    if (s <= 0.1f || steps <= 0) {
        path.moveTo(left, top)
        path.lineTo(right, top)
        path.lineTo(right, bottom)
        path.lineTo(left, bottom)
        path.close()
        return path
    }

    val total = s * steps
    // Start top edge after top-left steps
    path.moveTo(left + total, top)
    // Top edge to top-right steps
    path.lineTo(right - total, top)
    // Top-right staircase going right & down
    for (i in 1..steps) {
        path.lineTo(right - total + s * (i - 1), top + s * i)
        path.lineTo(right - total + s * i, top + s * i)
    }
    // Right edge
    path.lineTo(right, bottom - total)
    // Bottom-right staircase going left & down
    for (i in 1..steps) {
        path.lineTo(right - s * i, bottom - total + s * (i - 1))
        path.lineTo(right - s * i, bottom - total + s * i)
    }
    // Bottom edge
    path.lineTo(left + total, bottom)
    // Bottom-left staircase going left & up
    for (i in 1..steps) {
        path.lineTo(left + total - s * (i - 1), bottom - s * i)
        path.lineTo(left + total - s * i, bottom - s * i)
    }
    // Left edge
    path.lineTo(left, top + total)
    // Top-left staircase going right & up
    for (i in 1..steps) {
        path.lineTo(left + s * i, top + total - s * (i - 1))
        path.lineTo(left + s * i, top + total - s * i)
    }
    path.close()
    return path
}

/**
 * Pixel-art moss/grass rolling hill silhouette matching the bottom of all SnapEdge retro cards.
 */
private val MOSS_HILL_PROFILE = floatArrayOf(
    0.58f, 0.72f, 0.92f, 0.92f, 0.78f, 0.68f, 0.52f, 0.42f,
    0.42f, 0.56f, 0.64f, 0.50f, 0.36f, 0.28f, 0.24f, 0.28f,
    0.34f, 0.24f, 0.16f, 0.14f, 0.22f, 0.32f, 0.42f, 0.56f,
    0.68f, 0.80f, 0.80f, 0.66f, 0.54f, 0.42f, 0.32f, 0.24f,
    0.18f, 0.16f, 0.24f, 0.32f, 0.40f, 0.34f, 0.28f, 0.40f,
    0.54f, 0.66f, 0.58f, 0.46f, 0.54f, 0.70f, 0.88f, 0.94f,
    0.82f, 0.64f
)

internal fun DrawScope.drawPixelMossHills(
    left: Float,
    right: Float,
    bottom: Float,
    maxHeightPx: Float,
    pixelSizePx: Float
) {
    val spanW = right - left
    if (spanW <= 0f || maxHeightPx <= 0f || pixelSizePx <= 0f) return

    val px = pixelSizePx.coerceAtLeast(2f)
    val cols = ceil(spanW / px).toInt().coerceAtLeast(1)
    val maxRows = (maxHeightPx / px).roundToInt().coerceAtLeast(3)

    for (col in 0 until cols) {
        val x = left + col * px
        val cellW = minOf(px + 0.5f, right - x)
        if (cellW <= 0f) continue

        val t = if (cols <= 1) 0f else col.toFloat() / (cols - 1).toFloat()
        val profileIdx = (t * (MOSS_HILL_PROFILE.lastIndex)).roundToInt()
            .coerceIn(0, MOSS_HILL_PROFILE.lastIndex)
        val heightFactor = MOSS_HILL_PROFILE[profileIdx]
        val hillRows = (heightFactor * maxRows).roundToInt().coerceAtLeast(1)

        for (r in 0 until hillRows) {
            val y = bottom - (r + 1) * px
            val distFromTop = hillRows - 1 - r
            val color = when {
                distFromTop == 0 && (col % 3 == 0 || heightFactor > 0.75f) -> RetroMossHighlight
                distFromTop == 0 -> RetroMossLight
                distFromTop == 1 -> if (col % 2 == 0) RetroMossLight else RetroMossMid
                distFromTop == 2 -> RetroMossMid
                else -> RetroMossDark
            }
            drawRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(cellW, px + 0.5f)
            )
        }
    }
}

/**
 * Outer retro pixel-art double-framed panel (cream-gold outer stepped border,
 * espresso trench, inner muted-gold stepped border, optional bottom pixel moss hills).
 */
@Composable
fun PixelDoubleFrameCard(
    modifier: Modifier = Modifier,
    outerAccentTop: Color = RetroGoldCream,
    outerAccentBottom: Color = RetroGoldDeep,
    innerBorderColor: Color = RetroGoldInner,
    fillTop: Color = RetroCardBg,
    fillBottom: Color = RetroVoid,
    showMossHills: Boolean = true,
    mossHeight: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.drawBehind {
            val step = 3.dp.toPx()
            val outerStroke = 2.6.dp.toPx()
            val trenchInset = 4.6.dp.toPx()
            val innerStroke = 1.4.dp.toPx()
            val lipPx = 2.5.dp.toPx()

            // Soft warm outer drop glow / shadow
            val shadowPath = buildSteppedPixelPath(
                left = 1.dp.toPx(),
                top = 2.dp.toPx(),
                right = size.width - 1.dp.toPx(),
                bottom = size.height,
                stepPx = step,
                steps = 3
            )
            drawPath(path = shadowPath, color = Color.Black.copy(alpha = 0.55f))

            // 3D Bottom golden lip bevel
            val lipPath = buildSteppedPixelPath(
                left = 0f,
                top = lipPx,
                right = size.width,
                bottom = size.height,
                stepPx = step,
                steps = 3
            )
            drawPath(path = lipPath, color = RetroGoldLip)

            // Main outer stepped silhouette filled dark espresso
            val outerBodyPath = buildSteppedPixelPath(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height - lipPx,
                stepPx = step,
                steps = 3
            )
            drawPath(
                path = outerBodyPath,
                brush = Brush.verticalGradient(listOf(fillTop, fillBottom))
            )

            // Outer bright cream-gold -> amber-gold stepped border
            val outerBorderPath = buildSteppedPixelPath(
                left = outerStroke / 2f,
                top = outerStroke / 2f,
                right = size.width - outerStroke / 2f,
                bottom = size.height - lipPx - outerStroke / 2f,
                stepPx = step,
                steps = 3
            )
            drawPath(
                path = outerBorderPath,
                brush = Brush.verticalGradient(
                    colors = listOf(outerAccentTop, RetroGoldMid, outerAccentBottom)
                ),
                style = Stroke(width = outerStroke)
            )

            // Inner muted-gold stepped border
            val innerPath = buildSteppedPixelPath(
                left = trenchInset,
                top = trenchInset,
                right = size.width - trenchInset,
                bottom = size.height - lipPx - trenchInset,
                stepPx = (step * 0.72f),
                steps = 2
            )
            drawPath(
                path = innerPath,
                color = innerBorderColor,
                style = Stroke(width = innerStroke)
            )

            // Pixel moss hills along bottom inside the inner border
            if (showMossHills) {
                val mossInsetX = trenchInset + innerStroke + 2.dp.toPx()
                val mossBottom = size.height - lipPx - trenchInset - innerStroke * 0.5f
                drawPixelMossHills(
                    left = mossInsetX,
                    right = size.width - mossInsetX,
                    bottom = mossBottom,
                    maxHeightPx = mossHeight.toPx(),
                    pixelSizePx = 4.2.dp.toPx()
                )
            }
        },
        content = content
    )
}

/**
 * Standalone pixel moss strip for overlaying on top of scrollable content (e.g., Gallery grid).
 */
@Composable
fun PixelMossHillsStrip(
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    pixelSize: Dp = 4.4.dp
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        drawPixelMossHills(
            left = 0f,
            right = size.width,
            bottom = size.height,
            maxHeightPx = size.height,
            pixelSizePx = pixelSize.toPx()
        )
    }
}

/**
 * Crisp pixel-stepped box/button surface with gradient fill and optional 2-tone bevel border.
 */
@Composable
fun PixelSurfaceBox(
    modifier: Modifier = Modifier,
    fillTop: Color = RetroPanelDark,
    fillBottom: Color = fillTop,
    borderTopColor: Color = RetroGoldSoft,
    borderBottomColor: Color = borderTopColor,
    borderWidth: Dp = 1.5.dp,
    stepSize: Dp = 2.dp,
    cornerSteps: Int = 2,
    bottomLipColor: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.drawBehind {
            val strokePx = borderWidth.toPx()
            val stepPx = stepSize.toPx()
            val lipPx = if (bottomLipColor != null) 2.dp.toPx() else 0f

            if (bottomLipColor != null && lipPx > 0f) {
                val lipPath = buildSteppedPixelPath(
                    left = 0f,
                    top = lipPx,
                    right = size.width,
                    bottom = size.height,
                    stepPx = stepPx,
                    steps = cornerSteps
                )
                drawPath(path = lipPath, color = bottomLipColor)
            }

            val bodyBottom = size.height - lipPx
            val bodyPath = buildSteppedPixelPath(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = bodyBottom,
                stepPx = stepPx,
                steps = cornerSteps
            )
            drawPath(
                path = bodyPath,
                brush = Brush.verticalGradient(listOf(fillTop, fillBottom))
            )

            if (strokePx > 0f) {
                val half = strokePx / 2f
                val borderPath = buildSteppedPixelPath(
                    left = half,
                    top = half,
                    right = size.width - half,
                    bottom = bodyBottom - half,
                    stepPx = stepPx,
                    steps = cornerSteps
                )
                drawPath(
                    path = borderPath,
                    brush = Brush.verticalGradient(listOf(borderTopColor, borderBottomColor)),
                    style = Stroke(width = strokePx)
                )
            }
        },
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Compact 1-step pixel-notched badge pill (READY, 12 shots, Instant, Within 1.0s, 21, etc.).
 */
@Composable
fun PixelBadgePill(
    text: String,
    fillColor: Color,
    borderColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    PixelSurfaceBox(
        modifier = modifier,
        fillTop = fillColor,
        fillBottom = fillColor,
        borderTopColor = borderColor,
        borderBottomColor = borderColor,
        borderWidth = 1.3.dp,
        stepSize = 2.dp,
        cornerSteps = 1
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
        )
    }
}

/**
 * Pointed hexagonal pixel ribbon tag sitting on top-left border of SAVE LOCATION / CURRENT SESSION cards.
 */
@Composable
fun PixelTitledSectionCard(
    ribbonTitle: String,
    modifier: Modifier = Modifier,
    contentPaddingTop: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxWidth()) {
        // Section body padded down so the ribbon straddles the top border cleanly
        PixelSurfaceBox(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 9.dp),
            fillTop = RetroCardBg,
            fillBottom = RetroVoid,
            borderTopColor = RetroGoldSoft,
            borderBottomColor = RetroGoldMid,
            borderWidth = 1.4.dp,
            stepSize = 2.2.dp,
            cornerSteps = 2,
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 12.dp,
                        end = 9.dp,
                        top = contentPaddingTop,
                        bottom = 10.dp
                    ),
                content = content
            )
        }

        // Pointed hexagonal ribbon header straddling top-left border
        PixelPointedRibbon(
            text = ribbonTitle,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp)
        )
    }
}

@Composable
private fun PixelPointedRibbon(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .drawBehind {
                val tip = 5.5.dp.toPx()
                val stroke = 1.4.dp.toPx()
                val half = stroke / 2f
                val midY = size.height / 2f
                val ribbonPath = Path().apply {
                    moveTo(tip, half)
                    lineTo(size.width - tip, half)
                    lineTo(size.width - half, midY)
                    lineTo(size.width - tip, size.height - half)
                    lineTo(tip, size.height - half)
                    lineTo(half, midY)
                    close()
                }
                drawPath(
                    path = ribbonPath,
                    brush = Brush.verticalGradient(listOf(Color(0xFF2B210C), Color(0xFF1A1307)))
                )
                drawPath(
                    path = ribbonPath,
                    brush = Brush.verticalGradient(listOf(RetroGoldCream, RetroGoldMid)),
                    style = Stroke(width = stroke)
                )
            }
            .padding(horizontal = 11.dp, vertical = 2.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = RetroTextCream,
            maxLines = 1
        )
    }
}

/**
 * Guide section divider header: pixel-notched dark badge on left + horizontal cream-gold line to right edge.
 */
@Composable
fun PixelSectionDividerHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PixelSurfaceBox(
            fillTop = Color(0xFF211808),
            fillBottom = Color(0xFF150F05),
            borderTopColor = RetroGoldCream,
            borderBottomColor = RetroGoldMid,
            borderWidth = 1.5.dp,
            stepSize = 2.dp,
            cornerSteps = 1
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = RetroTextCream,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.5.dp)
            )
        }
        Spacer(modifier = Modifier.width(0.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.6.dp)
                .background(RetroGoldSoft)
        )
    }
}
