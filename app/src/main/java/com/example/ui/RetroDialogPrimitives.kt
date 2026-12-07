package com.example.ui

import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.annotation.AnnotationRenderer
import com.example.annotation.BrushCatalog
import com.example.annotation.BrushStyle
import com.example.annotation.InkPoint
import com.example.annotation.InkStroke
import com.example.annotation.JetpackInkEngine
import com.example.annotation.mapPressure
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroAmberFillBottom
import com.example.ui.theme.RetroAmberFillTop
import com.example.ui.theme.RetroCardBg
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldMid
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroMossHighlight
import com.example.ui.theme.RetroMossMid
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroTextWarm
import com.example.ui.theme.RetroVoid
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Unified retro stepped pixel-art espresso & gold dialog frame matching the Pen/Brush reference
 * image and MoreToolsDialogCard: double golden border, moss-green pixel horizon, straddling
 * top-center title plaque, and top-right pixel '✕' close button.
 */
@Composable
fun RetroToolDialogShell(
    title: String,
    testTag: String,
    onDismiss: () -> Unit,
    maxWidth: Dp = 368.dp,
    maxHeight: Dp = 560.dp,
    headerIcon: (@Composable () -> Unit)? = null,
    scrollable: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val clampedMaxW = maxWidth.coerceAtLeast(264.dp)

    Box(
        modifier = modifier
            .widthIn(min = minOf(316.dp, clampedMaxW), max = clampedMaxW)
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        PixelDoubleFrameCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            outerAccentTop = RetroGoldCream,
            outerAccentBottom = RetroGoldDeep,
            innerBorderColor = RetroGoldInner,
            fillTop = RetroCardBg,
            fillBottom = RetroVoid,
            showMossHills = true,
            mossHeight = 20.dp
        ) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                    .padding(start = 13.dp, end = 13.dp, top = 26.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                content = content
            )
        }

        // Straddling Top-Center Golden Title Plaque
        PixelSurfaceBox(
            modifier = Modifier.align(Alignment.TopCenter),
            fillTop = Color(0xFF2D200B),
            fillBottom = Color(0xFF170F05),
            borderTopColor = RetroGoldCream,
            borderBottomColor = RetroGoldDeep,
            borderWidth = 2.dp,
            stepSize = 2.5.dp,
            cornerSteps = 2,
            bottomLipColor = RetroGoldLip
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                PixelDiamondSparkleIcon(modifier = Modifier.size(9.dp))
                if (headerIcon != null) {
                    headerIcon()
                }
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        letterSpacing = 0.2.sp,
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFFFFF0C4), Color(0xFFF3BA45), Color(0xFFD88820))
                        )
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                PixelDiamondSparkleIcon(modifier = Modifier.size(9.dp))
            }
        }

        // Straddling Top-Right Pixel Close ('✕') Button
        val closeInteraction = remember { MutableInteractionSource() }
        val closePressed by closeInteraction.collectIsPressedAsState()
        val closeScale by animateFloatAsState(
            targetValue = if (closePressed) 0.88f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "dialog_close_scale"
        )
        PixelSurfaceBox(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 4.dp)
                .size(34.dp)
                .scale(closeScale)
                .clickable(
                    interactionSource = closeInteraction,
                    indication = null,
                    role = Role.Button
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDismiss()
                }
                .testTag("${testTag}_close")
                .semantics { contentDescription = "Close $title" },
            fillTop = Color(0xFF281D0A),
            fillBottom = Color(0xFF150E04),
            borderTopColor = RetroGoldCream,
            borderBottomColor = RetroGoldDeep,
            borderWidth = 1.6.dp,
            stepSize = 2.dp,
            cornerSteps = 2,
            bottomLipColor = RetroGoldLip
        ) {
            Text(
                text = "✕",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = RetroTextCream
                )
            )
        }
    }
}

@Composable
fun RetroSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = 1.3.dp.toPx()
                val half = stroke / 2f
                val body = buildSteppedPixelPath(0f, 0f, size.width, size.height, 2.2.dp.toPx(), 2)
                drawPath(
                    path = body,
                    brush = Brush.verticalGradient(listOf(Color(0xFF1D1408), Color(0xFF130D04)))
                )
                val border = buildSteppedPixelPath(half, half, size.width - half, size.height - half, 2.2.dp.toPx(), 2)
                drawPath(
                    path = border,
                    brush = Brush.verticalGradient(listOf(RetroGoldSoft, RetroGoldInner)),
                    style = Stroke(width = stroke)
                )
            }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        content = content
    )
}

@Composable
fun RetroPixelSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    fun updateFromX(x: Float) {
        val frac = (x / trackWidthPx).coerceIn(0f, 1f)
        onValueChange(valueRange.start + frac * span)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(valueRange) {
                detectTapGestures { offset -> updateFromX(offset.x) }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    updateFromX(change.position.x)
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
            val cy = size.height / 2f
            val trackH = 6.dp.toPx()
            val thumbW = 11.dp.toPx()
            val thumbH = 17.dp.toPx()
            val padX = thumbW / 2f
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val thumbCenterX = padX + usableW * fraction

            // Track background (olive/espresso recessed rail)
            drawRect(
                color = Color(0xFF4A4225),
                topLeft = Offset(padX, cy - trackH / 2f),
                size = Size(usableW, trackH)
            )
            drawRect(
                color = Color(0xFF9F8948),
                topLeft = Offset(padX, cy - trackH / 2f),
                size = Size(usableW, trackH),
                style = Stroke(width = 1.dp.toPx())
            )
            // Filled amber-gold bar
            val fillW = (thumbCenterX - padX).coerceAtLeast(0f)
            if (fillW > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(listOf(RetroAmberFillBottom, RetroAmberBright)),
                    topLeft = Offset(padX, cy - trackH / 2f),
                    size = Size(fillW, trackH)
                )
            }
            // Stepped rectangular gold thumb
            val tx = thumbCenterX - thumbW / 2f
            val ty = cy - thumbH / 2f
            val thumbPath = buildSteppedPixelPath(tx, ty, tx + thumbW, ty + thumbH, 1.8.dp.toPx(), 1)
            drawPath(
                path = thumbPath,
                brush = Brush.verticalGradient(listOf(RetroGoldCream, RetroAmberBright, RetroGoldDeep))
            )
            drawPath(
                path = thumbPath,
                color = RetroVoid,
                style = Stroke(width = 1.3.dp.toPx())
            )
        }
    }
}

@Composable
fun RetroStepperPill(
    label: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    PixelSurfaceBox(
        modifier = modifier.height(28.dp),
        fillTop = Color(0xFF231909),
        fillBottom = Color(0xFF150E04),
        borderTopColor = RetroGoldSoft,
        borderBottomColor = RetroGoldInner,
        borderWidth = 1.2.dp,
        stepSize = 1.8.dp,
        cornerSteps = 2
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clickable(role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDecrement()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "‹",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = RetroGoldCream
                    )
                )
            }
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = RetroTextCream
                ),
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clickable(role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onIncrement()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "›",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = RetroGoldCream
                    )
                )
            }
        }
    }
}

@Composable
fun RetroActionIconButton(
    onClick: () -> Unit,
    testTag: String,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "icon_btn_scale"
    )
    PixelSurfaceBox(
        modifier = modifier
            .size(width = 34.dp, height = 30.dp)
            .scale(scale)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag(testTag)
            .semantics { contentDescription = contentDescriptionText },
        fillTop = if (pressed) Color(0xFF5D3C0E) else Color(0xFF241A09),
        fillBottom = if (pressed) Color(0xFF332007) else Color(0xFF150E04),
        borderTopColor = if (pressed) RetroGoldCream else RetroGoldSoft,
        borderBottomColor = RetroGoldInner,
        borderWidth = 1.3.dp,
        stepSize = 1.8.dp,
        cornerSteps = 2,
        bottomLipColor = Color(0xFF523912)
    ) {
        icon()
    }
}

@Composable
fun RetroSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val fillTop by animateColorAsState(
        targetValue = if (selected) RetroAmberFillTop else Color(0xFF241A0A),
        animationSpec = tween(100),
        label = "chip_fill"
    )
    val fillBottom by animateColorAsState(
        targetValue = if (selected) RetroAmberFillBottom else Color(0xFF150E05),
        animationSpec = tween(100),
        label = "chip_fill_bottom"
    )
    PixelSurfaceBox(
        modifier = modifier
            .height(32.dp)
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag(testTag),
        fillTop = fillTop,
        fillBottom = fillBottom,
        borderTopColor = if (selected) RetroGoldCream else Color(0xFF9F8145),
        borderBottomColor = if (selected) RetroAmberBright else Color(0xFF634C22),
        borderWidth = if (selected) 1.6.dp else 1.2.dp,
        stepSize = 1.8.dp,
        cornerSteps = 2,
        bottomLipColor = if (selected) RetroGoldLip else Color(0xFF110B03)
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                color = if (selected) RetroVoid else RetroTextCream
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Composable
fun RetroToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .testTag(testTag)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = RetroTextCream
                )
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        lineHeight = 12.5.sp,
                        color = RetroTextMuted
                    )
                )
            }
        }
        PixelSurfaceBox(
            modifier = Modifier.size(width = 46.dp, height = 24.dp),
            fillTop = if (checked) Color(0xFF4F691A) else Color(0xFF23190B),
            fillBottom = if (checked) Color(0xFF2F400E) else Color(0xFF140D04),
            borderTopColor = if (checked) RetroMossHighlight else RetroGoldInner,
            borderBottomColor = if (checked) RetroMossMid else Color(0xFF5A4420),
            borderWidth = 1.3.dp,
            stepSize = 1.6.dp,
            cornerSteps = 1,
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(16.dp)
                    .background(if (checked) RetroGoldCream else Color(0xFF8C7449))
            )
        }
    }
}

@Composable
fun RetroPrimaryButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    destructive: Boolean = false,
    secondary: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val fillTop = when {
        !enabled -> Color(0xFF2A2215)
        destructive -> Color(0xFFB3322A)
        secondary -> Color(0xFF281D0C)
        else -> RetroAmberFillTop
    }
    val fillBottom = when {
        !enabled -> Color(0xFF1A140B)
        destructive -> Color(0xFF7A1D18)
        secondary -> Color(0xFF171006)
        else -> RetroAmberFillBottom
    }
    val borderTop = when {
        !enabled -> Color(0xFF5A4C32)
        destructive -> Color(0xFFFF8878)
        secondary -> RetroGoldSoft
        else -> RetroGoldCream
    }
    val textColor = when {
        !enabled -> RetroTextMuted
        destructive -> RetroTextCream
        secondary -> RetroTextCream
        else -> RetroVoid
    }
    PixelSurfaceBox(
        modifier = modifier
            .height(36.dp)
            .clickable(enabled = enabled, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag(testTag),
        fillTop = fillTop,
        fillBottom = fillBottom,
        borderTopColor = borderTop,
        borderBottomColor = if (destructive) Color(0xFF7D1F1A) else RetroGoldDeep,
        borderWidth = 1.5.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = if (destructive) Color(0xFF541410) else RetroGoldLip
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = textColor
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

/**
 * Renders a REAL live brush stroke wave using Folio's exact [JetpackInkEngine] (including Jetpack Ink
 * pressure pens, angled Calligraphy/Fountain nibs, and NaturalMedia Pencil/Chalk/Spray/Paint bristles)
 * on warm cream graph-paper parchment matching the Pen/Brush reference image!
 */
@Composable
fun BrushWavePreview(
    style: BrushStyle,
    height: Dp = 54.dp,
    waveCycles: Float = 1.5f,
    fitToHeight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val previewEngine = remember { JetpackInkEngine() }
    DisposableEffect(previewEngine) {
        onDispose { previewEngine.release() }
    }

    val responsive = BrushCatalog.pressureResponsive(style.name)
    val previewStroke = remember(
        style.name, style.width, style.color, style.sensitivity,
        style.texture, style.grain, style.angle, style.variant, style.neon, style.neonStrength,
        style.speedStrength, style.speedSmoothing, style.speedTop, style.taperEnabled, style.taperMinFactor,
        style.effectSpeedEnabled, style.effectPressureEnabled, style.effectPressureMinFactor, waveCycles, fitToHeight
    ) {
        val count = 48
        val pts = (0..count).map { i ->
            val t = i / count.toFloat()
            val x = 0.08f + t * 0.84f
            val y = 0.50f + sin(t * 2.0 * PI * waveCycles).toFloat() * 0.24f
            val rawP = if (responsive) (0.14f + sin(t * PI).toFloat() * 0.84f) else 0.75f
            InkPoint(
                x = x,
                y = y,
                pressure = if (fitToHeight) rawP else style.mapPressure(rawP),
                elapsedMillis = i * 8L
            )
        }
        InkStroke(
            id = "preview_${style.name}_${style.variant}_${style.width}_${style.color}_${style.sensitivity}_${style.texture}_${style.grain}_${style.angle}_${style.neon}_${style.neonStrength}",
            brush = style.name,
            width = style.width.coerceAtMost(28f),
            color = style.color,
            points = pts,
            engine = JetpackInkEngine.FORMAT,
            texture = style.texture,
            grain = style.grain,
            angle = style.angle,
            variant = style.variant,
            neon = style.name == "Pen" && style.neon,
            neonStrength = style.neonStrength.coerceIn(0f, 1f),
            speedStrength = if (fitToHeight) style.speedStrength else 0f,
            speedEnabled = fitToHeight && style.effectSpeedEnabled,
            speedSmoothing = style.speedSmoothing,
            speedTop = style.speedTop,
            taperEnabled = fitToHeight && style.taperEnabled,
            taperMinFactor = style.taperMinFactor,
            pressureEnabled = fitToHeight && style.effectPressureEnabled,
            pressureMinFactor = style.effectPressureMinFactor
        )
    }

    val gridPaint = remember {
        Paint().apply {
            color = 0x26A6854B
            strokeWidth = 1f
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                val step = 2.dp.toPx()
                val bg = buildSteppedPixelPath(0f, 0f, size.width, size.height, step, 2)
                drawPath(
                    path = bg,
                    brush = Brush.verticalGradient(listOf(Color(0xFFF8EBC8), Color(0xFFEEDAB0)))
                )
                val border = buildSteppedPixelPath(1f, 1f, size.width - 1f, size.height - 1f, step, 2)
                drawPath(
                    path = border,
                    color = RetroGoldInner,
                    style = Stroke(width = 1.3.dp.toPx())
                )
            }
            .padding(2.dp)
            .clipToBounds()
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(height)) {
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                val renderedStroke = if (fitToHeight) {
                    fittedEffectPreview(previewStroke, style, size.width, size.height, density, waveCycles)
                } else {
                    previewStroke
                }
                // Subtle warm graph-paper grid matching reference screenshot
                val cell = 9.dp.toPx()
                var gx = cell
                while (gx < size.width) {
                    nc.drawLine(gx, 0f, gx, size.height, gridPaint)
                    gx += cell
                }
                var gy = cell
                while (gy < size.height) {
                    nc.drawLine(0f, gy, size.width, gy, gridPaint)
                    gy += cell
                }
                if (style.name == "Pen" && style.neon) {
                    val neonStroke = renderedStroke.copy(
                        color = AnnotationRenderer.neonBodyColor(renderedStroke.color)
                    )
                    AnnotationRenderer.drawNeonGlow(
                        nc, renderedStroke.points, renderedStroke.width, neonStroke.color,
                        previewStroke.neonStrength, size.width, size.height, 1f
                    )
                    if (renderedStroke.taperEnabled || renderedStroke.speedEnabled || renderedStroke.speedStrength > 0f) {
                        AnnotationRenderer.drawStroke(nc, neonStroke, size.width, size.height, density = density)
                    } else {
                        previewEngine.draw(nc, neonStroke, size.width, size.height, 1f)
                    }
                    AnnotationRenderer.drawNeonCore(
                        nc, renderedStroke.points, renderedStroke.width, size.width, size.height
                    )
                } else {
                    if (renderedStroke.taperEnabled || renderedStroke.speedEnabled || renderedStroke.speedStrength > 0f) {
                        AnnotationRenderer.drawStroke(nc, renderedStroke, size.width, size.height, density = density)
                    } else {
                        previewEngine.draw(nc, renderedStroke, size.width, size.height, 1f)
                    }
                }

            }
        }
    }
}

private fun fittedEffectPreview(
    source: InkStroke,
    style: BrushStyle,
    width: Float,
    height: Float,
    density: Float,
    waveCycles: Float
): InkStroke {
    if (width <= 0f || height <= 0f) return source
    val safeDensity = density.coerceAtLeast(0.1f)
    val brushWidthDp = style.width.coerceAtLeast(0.1f)
    val targetWidthPx = min(max(brushWidthDp * safeDensity, 1.5f), height * 0.55f)
    val scale = targetWidthPx / (brushWidthDp * safeDensity)
    val canvasWidth = width / scale
    val canvasHeight = height / scale
    val dp = safeDensity / scale
    val pad = min(16f * dp + brushWidthDp / 2f, canvasWidth * 0.25f)
    val centerY = canvasHeight / 2f
    val room = max(canvasHeight / 2f - brushWidthDp / 2f - 5f * dp, 0f)
    val amplitude = min(room, canvasHeight * 0.27f)
    val turns = waveCycles.toDouble()
    val lightest = if (style.effectSpeedEnabled) 0.55 else 0.2
    var elapsed = 0.0
    var previousX = 0.0
    var previousY = 0.0
    val count = 120
    val points = (0 until count).map { index ->
        val fraction = index / (count - 1f)
        val u = fraction.toDouble()
        val phase = 2.0 * PI * turns * u
        val x = pad + fraction * (canvasWidth - 2f * pad)
        val y = centerY + amplitude * cos(phase).toFloat() * (1f - 0.2f * fraction)
        if (index > 0) {
            val speed = 0.05 + (0.7 - 0.05) * abs(sin(phase)).pow(3.0)
            elapsed += hypot(x - previousX, y - previousY) / dp / speed
        }
        val pressure = lightest + (1.0 - lightest) *
            (0.5 - 0.5 * cos(2.0 * PI * u)).pow(0.7)
        previousX = x.toDouble()
        previousY = y.toDouble()
        InkPoint(
            x = x * scale / width,
            y = y * scale / height,
            pressure = pressure.toFloat(),
            elapsedMillis = elapsed.roundToLong()
        )
    }
    return source.copy(
        width = targetWidthPx * 600f / width,
        points = points,
        pressureEnabled = style.effectPressureEnabled,
        pressureMinFactor = style.effectPressureMinFactor,
        speedEnabled = style.effectSpeedEnabled,
        speedStrength = style.speedStrength,
        speedSmoothing = style.speedSmoothing,
        speedTop = style.speedTop,
        taperEnabled = style.taperEnabled,
        taperMinFactor = style.taperMinFactor
    )
}
