package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.annotation.AnnotationToolDialogType
import com.example.annotation.BrushCatalog
import com.example.annotation.BrushStyle
import com.example.annotation.InkTapeStyle
import com.example.annotation.TapeMode
import com.example.annotation.TapePattern
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun InkEffectDialogCard(
    dialogType: AnnotationToolDialogType,
    brush: BrushStyle,
    onApply: (BrushStyle) -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp,
    maxHeight: Dp
) {
    val isSpeed = dialogType == AnnotationToolDialogType.SPEED
    var width by remember(dialogType, brush.presetId) { mutableFloatStateOf(brush.width) }
    val initialPressureEnabled = if (isSpeed) brush.speedPressureEnabled else brush.taperPressureEnabled
    val initialPressureMinFactor = if (isSpeed) brush.speedPressureMinFactor else brush.taperPressureMinFactor
    var pressureEnabled by remember(dialogType, brush.presetId) { mutableStateOf(initialPressureEnabled) }
    var sensitivity by remember(dialogType, brush.presetId) {
        mutableFloatStateOf(minFactorToSensitivity(initialPressureMinFactor))
    }
    var strength by remember(dialogType, brush.presetId) {
        mutableFloatStateOf(
            if (brush.speedConfigured) brush.speedStrength / MAX_SPEED_STRENGTH * 100f
            else DEFAULT_SPEED_STRENGTH / MAX_SPEED_STRENGTH * 100f
        )
    }
    var smoothing by remember(dialogType, brush.presetId) { mutableFloatStateOf(brush.speedSmoothing) }
    var topSpeed by remember(dialogType, brush.presetId) { mutableFloatStateOf(speedToControl(brush.speedTop)) }
    var tipWidth by remember(dialogType, brush.presetId) { mutableFloatStateOf(brush.taperMinFactor * 100f) }
    val preview = brush.copy(
        width = width,
        effectPressureEnabled = pressureEnabled,
        effectPressureMinFactor = sensitivityToMinFactor(sensitivity),
        effectSpeedEnabled = isSpeed,
        speedStrength = if (isSpeed) sensitivityToStrength(strength) else 0f,
        speedSmoothing = smoothing,
        speedTop = controlToSpeed(topSpeed),
        taperEnabled = !isSpeed,
        taperMinFactor = tipWidth / 100f
    )
    val name = if (isSpeed) "Speed" else "Taper"
    val range = BrushCatalog.widthRange(brush.name)

    RetroToolDialogShell(
        title = "$name Pen",
        testTag = if (isSpeed) "speed_tool_dialog" else "taper_tool_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = {
            if (isSpeed) PixelMtSpeedIcon(Modifier.size(16.dp)) else PixelMtTaperIcon(Modifier.size(16.dp))
        }
    ) {
        RetroSectionCard {
            Text(
                text = "${brush.label.uppercase()}  ·  LIVE PREVIEW",
                style = retroLabelStyle(color = RetroGoldCream)
            )
            BrushWavePreview(
                style = preview,
                height = 62.dp,
                waveCycles = if (isSpeed) 2.2f else 1.2f,
                fitToHeight = true,
                modifier = Modifier.testTag("ink_effect_preview")
            )
        }
        RetroSectionCard {
            Text(text = "BRUSH FEEL", style = retroLabelStyle(color = RetroAmberBright))
            InkEffectSlider(
                label = "Width",
                value = width,
                range = range,
                suffix = " px",
                onValueChange = { width = it }
            )
            RetroPrimaryButton(
                label = if (pressureEnabled) "Pressure: ON" else "Pressure: OFF",
                onClick = { pressureEnabled = !pressureEnabled },
                testTag = "ink_effect_pressure",
                secondary = !pressureEnabled,
                modifier = Modifier.fillMaxWidth()
            )
            if (pressureEnabled) {
                InkEffectSlider(
                    label = "Sensitivity",
                    value = sensitivity,
                    range = 0f..100f,
                    suffix = "%",
                    onValueChange = { sensitivity = it }
                )
            }
            if (isSpeed) {
                InkEffectSlider(
                    label = "Thinning",
                    value = strength,
                    range = 0f..100f,
                    suffix = "%",
                    onValueChange = { strength = it }
                )
                InkEffectSlider(
                    label = "Smoothing",
                    value = smoothing,
                    range = 0f..100f,
                    suffix = "%",
                    onValueChange = { smoothing = it }
                )
                InkEffectSlider(
                    label = "Top speed",
                    value = topSpeed,
                    range = 0f..100f,
                    suffix = "%",
                    onValueChange = { topSpeed = it }
                )
            } else {
                InkEffectSlider(
                    label = "Tip width percentage",
                    value = tipWidth,
                    range = 0f..100f,
                    suffix = "%",
                    onValueChange = { tipWidth = it }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RetroPrimaryButton(
                label = "Cancel",
                onClick = onDismiss,
                testTag = "ink_effect_cancel",
                secondary = true,
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "Use $name",
                onClick = {
                    onApply(
                        brush.copy(
                            width = width.coerceIn(range.start, range.endInclusive),
                            speedStrength = if (isSpeed) sensitivityToStrength(strength) else brush.speedStrength,
                            speedConfigured = if (isSpeed) true else brush.speedConfigured,
                            speedSmoothing = smoothing.coerceIn(0f, 100f),
                            speedTop = controlToSpeed(topSpeed),
                            speedPressureEnabled = if (isSpeed) pressureEnabled else brush.speedPressureEnabled,
                            speedPressureMinFactor = if (isSpeed) {
                                sensitivityToMinFactor(sensitivity)
                            } else {
                                brush.speedPressureMinFactor
                            },
                            taperPressureEnabled = if (!isSpeed) pressureEnabled else brush.taperPressureEnabled,
                            taperPressureMinFactor = if (!isSpeed) {
                                sensitivityToMinFactor(sensitivity)
                            } else {
                                brush.taperPressureMinFactor
                            },
                            taperEnabled = !isSpeed,
                            taperMinFactor = if (!isSpeed) tipWidth / 100f else brush.taperMinFactor
                        )
                    )
                },
                testTag = "ink_effect_apply",
                modifier = Modifier.weight(1.3f)
            )
        }
    }
}

@Composable
fun TapeConfigDialogCard(
    style: InkTapeStyle,
    onApply: (InkTapeStyle) -> Unit,
    onRevealAll: () -> Unit,
    onCoverAll: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp,
    maxHeight: Dp
) {
    var current by remember(style) { mutableStateOf(style) }
    val colors = listOf(
        0xFFFFD66B.toInt(),
        0xFF71DCC8.toInt(),
        0xFFEE8E94.toInt(),
        0xFF8DAAFF.toInt(),
        0xFFC9A3F2.toInt(),
        0xFFF2E9D1.toInt()
    )
    RetroToolDialogShell(
        title = "Study Tape",
        testTag = "tape_tool_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtTapeIcon(Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Text(text = "PREVIEW", style = retroLabelStyle(color = RetroGoldCream))
            TapePreview(current, Modifier.fillMaxWidth().height(64.dp))
        }
        RetroSectionCard {
            Text(text = "LAYOUT", style = retroLabelStyle(color = RetroAmberBright))
            ChoiceRow(
                options = TapeMode.entries.map { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                selected = TapeMode.entries.indexOf(current.mode),
                testTag = "tape_mode"
            ) { selected -> current = current.copy(mode = TapeMode.entries[selected]) }
            Text(text = "PATTERN", style = retroLabelStyle(color = RetroAmberBright))
            ChoiceRow(
                options = TapePattern.entries.map { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                selected = TapePattern.entries.indexOf(current.pattern),
                testTag = "tape_pattern"
            ) { selected -> current = current.copy(pattern = TapePattern.entries[selected]) }
            if (current.mode != TapeMode.RECTANGLE) {
                InkEffectSlider(
                    label = "Band width",
                    value = current.widthDp,
                    range = 8f..120f,
                    suffix = " dp",
                    onValueChange = { current = current.copy(widthDp = it) }
                )
            }
        }
        RetroSectionCard {
            Text(text = "TAPE COLOUR", style = retroLabelStyle(color = RetroAmberBright))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                colors.forEachIndexed { index, color ->
                    Box(
                        modifier = Modifier
                            .size(if (current.color == color) 34.dp else 28.dp)
                            .clip(CircleShape)
                            .background(Color(color))
                            .clickable { current = current.copy(color = color) }
                            .testTag("tape_color_$index"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (current.color == color) {
                            Canvas(Modifier.size(19.dp)) {
                                drawCircle(Color(0xFF241806), style = Stroke(width = 2.dp.toPx()))
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RetroPrimaryButton(
                label = "Reveal all",
                onClick = onRevealAll,
                testTag = "tape_reveal_all",
                secondary = true,
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "Cover all",
                onClick = onCoverAll,
                testTag = "tape_cover_all",
                secondary = true,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "Draw over notes to cover them. Tap covered tape to peel it back; tap again to restore.",
            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, color = RetroTextMuted)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RetroPrimaryButton(
                label = "Cancel",
                onClick = onDismiss,
                testTag = "tape_cancel",
                secondary = true,
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "Start taping",
                onClick = { onApply(current) },
                testTag = "tape_apply",
                modifier = Modifier.weight(1.3f)
            )
        }
    }
}

@Composable
private fun InkEffectSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    suffix: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = retroLabelStyle(color = RetroTextCream))
            Text(
                text = "${value.roundToInt()}$suffix",
                style = retroLabelStyle(color = RetroGoldCream),
                textAlign = TextAlign.End
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(30.dp)
        )
    }
}

@Composable
private fun ChoiceRow(
    options: List<String>,
    selected: Int,
    testTag: String,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, option ->
            RetroPrimaryButton(
                label = option,
                onClick = { onSelect(index) },
                testTag = "${testTag}_$index",
                secondary = index != selected,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TapePreview(style: InkTapeStyle, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = Color(0xFF1B1408),
            topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
            size = size
        )
        val bandHeight = if (style.mode == TapeMode.RECTANGLE) size.height * 0.55f else size.height * 0.32f
        val bandTop = (size.height - bandHeight) / 2f
        drawRoundRect(
            color = Color(style.color),
            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.12f, bandTop),
            size = androidx.compose.ui.geometry.Size(size.width * 0.76f, bandHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(bandHeight / 2f)
        )
        val detail = if (Color(style.color).luminance() > 0.45f) Color(0x883E2B0D) else Color(0x88FFF0C0)
        when (style.pattern) {
            TapePattern.SOLID -> Unit
            TapePattern.STRIPES -> {
                var x = -size.height
                while (x < size.width + size.height) {
                    drawLine(detail, androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), 1.5.dp.toPx())
                    x += 12.dp.toPx()
                }
            }
            TapePattern.DOTS -> {
                var x = size.width * 0.2f
                while (x < size.width * 0.9f) {
                    drawCircle(detail, 2.dp.toPx(), androidx.compose.ui.geometry.Offset(x, size.height / 2f))
                    x += 12.dp.toPx()
                }
            }
            TapePattern.GRID -> {
                var x = size.width * 0.15f
                while (x < size.width * 0.9f) {
                    drawLine(detail, androidx.compose.ui.geometry.Offset(x, bandTop), androidx.compose.ui.geometry.Offset(x, bandTop + bandHeight), 1.dp.toPx())
                    x += 12.dp.toPx()
                }
            }
        }
    }
}

private fun retroLabelStyle(color: Color) = TextStyle(
    fontFamily = JetBrainsMonoFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 9.sp,
    color = color
)

private fun minFactorToSensitivity(minFactor: Float): Float =
    ((1f - minFactor.coerceIn(0.1f, 1f)) / 0.9f * 100f).coerceIn(0f, 100f)

private fun sensitivityToMinFactor(value: Float): Float =
    (1f - value.coerceIn(0f, 100f) / 100f * 0.9f).coerceIn(0.1f, 1f)

private fun speedToControl(speed: Float): Float =
    (50f + 50f * (ln((speed / SPEED_HI).coerceAtLeast(0.001f).toDouble()) / ln(3.0)).toFloat())
        .coerceIn(0f, 100f)

private fun controlToSpeed(value: Float): Float =
    (SPEED_HI * 3.0.pow(((value.coerceIn(0f, 100f) - 50f) / 50f).toDouble()))
        .toFloat().coerceIn(SPEED_HI / 3f, SPEED_HI * 3f)

private fun sensitivityToStrength(value: Float): Float =
    (value.coerceIn(0f, 100f) / 100f * MAX_SPEED_STRENGTH)

private const val SPEED_HI = 0.6f
private const val MAX_SPEED_STRENGTH = 0.92f
private const val DEFAULT_SPEED_STRENGTH = 0.8f
