package com.example.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroVoid
import kotlin.math.roundToInt

private val pickerShades = listOf(
    0.18f to 1f, 0.34f to 1f, 0.52f to 1f, 0.72f to 1f, 0.88f to 1f, 1f to 1f,
    1f to 0.86f, 1f to 0.72f, 1f to 0.58f, 1f to 0.44f, 1f to 0.30f, 1f to 0.18f
)

@Composable
fun InkColorDialogCard(
    initialColor: Int,
    recentColors: List<Int>,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
    onPickScreenColor: (Int) -> Unit,
    maxWidth: androidx.compose.ui.unit.Dp,
    maxHeight: androidx.compose.ui.unit.Dp
) {
    val focusManager = LocalFocusManager.current
    var draftColor by remember(initialColor) { mutableIntStateOf(initialColor or (0xFF shl 24)) }
    var tab by remember { mutableIntStateOf(0) }
    val hsv = remember(initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColor, it) }
    }
    var hue by remember(initialColor) { mutableFloatStateOf(hsv[0]) }
    var saturation by remember(initialColor) { mutableFloatStateOf(hsv[1]) }
    var value by remember(initialColor) { mutableFloatStateOf(hsv[2]) }

    fun updateColor(color: Int) {
        val opaque = color or (0xFF shl 24)
        draftColor = opaque
        val next = FloatArray(3)
        AndroidColor.colorToHSV(opaque, next)
        if (next[1] > 0.0001f && next[2] > 0.0001f) hue = next[0]
        if (next[2] > 0.0001f) saturation = next[1]
        value = next[2]
    }

    fun colorAtSpectrum(x: Float, y: Float, size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        saturation = (x / size.width).coerceIn(0f, 1f)
        value = (1f - y / size.height).coerceIn(0f, 1f)
        draftColor = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
    }

    RetroToolDialogShell(
        title = "Color Picker",
        testTag = "ink_color_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelColorIcon(Modifier.size(16.dp)) }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ColorPickerTab(
                label = "SWATCHES",
                selected = tab == 0,
                modifier = Modifier.weight(1f),
                onClick = { tab = 0 }
            )
            ColorPickerTab(
                label = "SPECTRUM",
                selected = tab == 1,
                modifier = Modifier.weight(1f),
                onClick = { tab = 1 }
            )
            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 36.dp)
                    .clickable(role = Role.Button) {
                        focusManager.clearFocus()
                        onPickScreenColor(draftColor)
                    }
                    .testTag("ink_color_eyedropper")
                    .semantics { contentDescription = "Pick a color from the screen" },
                contentAlignment = Alignment.Center
            ) {
                PixelSurfaceBox(
                    modifier = Modifier.fillMaxWidth().height(36.dp),
                    fillTop = Color(0xFF251A0B),
                    fillBottom = Color(0xFF140D04),
                    borderTopColor = RetroGoldSoft,
                    borderBottomColor = RetroGoldInner,
                    borderWidth = 1.4.dp,
                    stepSize = 1.5.dp,
                    cornerSteps = 1
                ) {
                    EyedropperPixelIcon(Modifier.size(20.dp))
                }
            }
        }

        if (tab == 0) {
            RecentColorRow(recentColors, draftColor, ::updateColor)
            SwatchMatrix(
                selectedColor = draftColor,
                onSelect = ::updateColor,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f)
            )
            ColorValueFieldsWithPreview(color = draftColor, onColorChange = ::updateColor)
        } else {
            ColorPreviewCard(
                originalColor = initialColor,
                color = draftColor,
                modifier = Modifier.fillMaxWidth()
            )
            SpectrumPicker(
                hue = hue,
                saturation = saturation,
                value = value,
                selectedColor = draftColor,
                onSpectrum = ::colorAtSpectrum,
                onHue = { nextHue ->
                    hue = nextHue
                    draftColor = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
                }
            )
            ColorValueFields(color = draftColor, onColorChange = ::updateColor)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RetroPrimaryButton(
                label = "Cancel",
                onClick = onDismiss,
                testTag = "ink_color_cancel",
                secondary = true,
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "✓  Apply",
                onClick = { onApply(draftColor) },
                testTag = "ink_color_apply",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ColorPreviewCard(
    originalColor: Int,
    color: Int,
    modifier: Modifier = Modifier
) {
    val red = AndroidColor.red(color)
    val green = AndroidColor.green(color)
    val blue = AndroidColor.blue(color)
    Row(
        modifier = modifier
            .border(1.dp, RetroGoldInner, androidx.compose.foundation.shape.RoundedCornerShape(7.dp))
            .background(Color(0xFF1A1208), androidx.compose.foundation.shape.RoundedCornerShape(7.dp))
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                .background(Color(color))
                .border(1.5.dp, RetroGoldCream, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                .testTag("ink_color_preview")
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(originalColor))
                    .border(1.dp, RetroTextCream, CircleShape)
                    .semantics { contentDescription = "Original color" }
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            androidx.compose.material3.Text(
                text = "LIVE COLOR",
                color = RetroTextMuted,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp
            )
            androidx.compose.material3.Text(
                text = "#${hexColor(color)}",
                color = RetroGoldCream,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
            androidx.compose.material3.Text(
                text = "RGB  $red  $green  $blue",
                color = RetroTextCream,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun ColorPickerTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    PixelSurfaceBox(
        modifier = modifier
            .height(36.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("ink_color_tab_${label.lowercase()}"),
        fillTop = if (selected) Color(0xFFDA941D) else Color(0xFF251A0B),
        fillBottom = if (selected) Color(0xFF9B5E0A) else Color(0xFF140D04),
        borderTopColor = if (selected) RetroGoldCream else RetroGoldSoft,
        borderBottomColor = if (selected) Color(0xFFB27112) else RetroGoldInner,
        borderWidth = 1.4.dp,
        stepSize = 1.5.dp,
        cornerSteps = 1
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            if (label == "SWATCHES") {
                SwatchGridIcon(Modifier.size(14.dp))
            } else {
                SpectrumIcon(Modifier.size(15.dp))
            }
            androidx.compose.material3.Text(
                text = label,
                color = if (selected) RetroVoid else RetroTextCream,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RecentColorRow(
    colors: List<Int>,
    selectedColor: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ink_color_recent_colors"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.take(8).forEachIndexed { index, color ->
            val selected = color == selectedColor
            Box(
                modifier = Modifier
                    .size(27.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .then(
                        if (selected) Modifier.border(2.dp, RetroGoldCream, CircleShape)
                        else Modifier.border(1.dp, Color(0xFF110A04), CircleShape)
                    )
                    .clickable(role = Role.Button) { onSelect(color) }
                    .testTag("ink_color_recent_$index")
                    .semantics { contentDescription = "Recent color ${hexColor(color)}" }
            )
        }
        repeat((8 - colors.take(8).size).coerceAtLeast(0)) {
            Spacer(Modifier.size(27.dp))
        }
    }
}

@Composable
private fun SwatchMatrix(
    selectedColor: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .border(1.3.dp, RetroGoldCream, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val col = (down.position.x * 13f / size.width).toInt().coerceIn(0, 12)
                    val row = (down.position.y * 13f / size.height).toInt().coerceIn(0, 12)
                    onSelect(swatchColor(row, col))
                    down.consume()
                }
            }
            .testTag("ink_color_swatch_matrix")
    ) {
        val cellWidth = size.width / 13f
        val cellHeight = size.height / 13f
        for (row in 0 until 13) {
            for (col in 0 until 13) {
                val color = swatchColor(row, col)
                val left = (col * size.width / 13f).roundToInt().toFloat()
                val top = (row * size.height / 13f).roundToInt().toFloat()
                val right = ((col + 1) * size.width / 13f).roundToInt().toFloat()
                val bottom = ((row + 1) * size.height / 13f).roundToInt().toFloat()
                drawRect(Color(color), Offset(left, top), androidx.compose.ui.geometry.Size(right - left, bottom - top))
                if ((color and 0x00FFFFFF) == (selectedColor and 0x00FFFFFF)) {
                    drawRect(
                        color = RetroGoldCream,
                        topLeft = Offset(left + cellWidth * 0.08f, top + cellHeight * 0.08f),
                        size = androidx.compose.ui.geometry.Size(cellWidth * 0.84f, cellHeight * 0.84f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }
    }
}

private fun swatchColor(row: Int, col: Int): Int {
    if (row == 12) {
        val gray = ((1f - col / 12f) * 255f).roundToInt()
        return AndroidColor.rgb(gray, gray, gray)
    }
    val (sat, brightness) = pickerShades[row]
    return AndroidColor.HSVToColor(floatArrayOf(col * 360f / 13f, sat, brightness))
}

@Composable
private fun SpectrumPicker(
    hue: Float,
    saturation: Float,
    value: Float,
    selectedColor: Int,
    onSpectrum: (Float, Float, IntSize) -> Unit,
    onHue: (Float) -> Unit
) {
    val pureHue = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    Column(
        modifier = Modifier.height(260.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onSpectrum(down.position.x, down.position.y, IntSize(size.width, size.height))
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            onSpectrum(change.position.x, change.position.y, IntSize(size.width, size.height))
                            change.consume()
                        }
                    }
                }
                .testTag("ink_color_spectrum_field")
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, pureHue)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val marker = Offset(saturation * size.width, (1f - value) * size.height)
            drawCircle(RetroGoldCream, 8.dp.toPx(), marker, style = Stroke(width = 2.5.dp.toPx()))
            drawCircle(
                color = Color(selectedColor),
                radius = 3.8.dp.toPx(),
                center = marker
            )
            drawRect(RetroGoldCream, style = Stroke(1.3.dp.toPx()))
        }
        HueBar(hue = hue, onHue = onHue)
    }
}

@Composable
private fun HueBar(hue: Float, onHue: (Float) -> Unit) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onHue((down.position.x / size.width * 360f).coerceIn(0f, 360f))
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        onHue((change.position.x / size.width * 360f).coerceIn(0f, 360f))
                        change.consume()
                    }
                }
            }
            .testTag("ink_color_hue_bar")
    ) {
        val spectrum = (0..12).map { Color(AndroidColor.HSVToColor(floatArrayOf(it * 30f, 1f, 1f))) }
        val trackHeight = 12.dp.toPx()
        val top = (size.height - trackHeight) / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(spectrum),
            topLeft = Offset(0f, top),
            size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
        )
        val x = hue / 360f * size.width
        drawCircle(Color(0xFF120B04), 9.dp.toPx(), Offset(x, size.height / 2f))
        drawCircle(RetroGoldCream, 7.dp.toPx(), Offset(x, size.height / 2f), style = Stroke(2.dp.toPx()))
        drawCircle(Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f))), 4.5.dp.toPx(), Offset(x, size.height / 2f))
    }
}

@Composable
private fun ColorValueFieldsWithPreview(color: Int, onColorChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                .background(Color(color))
                .border(1.5.dp, RetroGoldCream, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                .testTag("ink_color_preview")
        )
        Box(modifier = Modifier.weight(1f)) {
            ColorValueFields(color = color, onColorChange = onColorChange)
        }
    }
}

@Composable
private fun ColorValueFields(color: Int, onColorChange: (Int) -> Unit) {
    val red = AndroidColor.red(color)
    val green = AndroidColor.green(color)
    val blue = AndroidColor.blue(color)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, RetroGoldInner, androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
            .background(Color(0xFF1A1208), androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
            .padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        ColorInput("HEX", hexColor(color), Modifier.weight(1.15f), KeyboardType.Ascii) { text ->
            text.take(6).toLongOrNull(16)?.takeIf { text.length == 6 }?.toInt()?.let {
                onColorChange(0xFF000000.toInt() or it)
            }
        }
        ColorInput("R", red.toString(), Modifier.weight(0.65f), KeyboardType.Number) { text ->
            text.toIntOrNull()?.takeIf { it in 0..255 }?.let { onColorChange((color and 0xFF00FFFF.toInt()) or (it shl 16)) }
        }
        ColorInput("G", green.toString(), Modifier.weight(0.65f), KeyboardType.Number) { text ->
            text.toIntOrNull()?.takeIf { it in 0..255 }?.let { onColorChange((color and 0xFFFF00FF.toInt()) or (it shl 8)) }
        }
        ColorInput("B", blue.toString(), Modifier.weight(0.65f), KeyboardType.Number) { text ->
            text.toIntOrNull()?.takeIf { it in 0..255 }?.let { onColorChange((color and 0xFFFFFF00.toInt()) or it) }
        }
    }
}

@Composable
private fun ColorInput(
    label: String,
    value: String,
    modifier: Modifier,
    keyboardType: KeyboardType,
    onEdit: (String) -> Unit
) {
    var text by remember(label) { mutableStateOf(value) }
    LaunchedEffect(value) { text = value }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.Text(
            text = label,
            color = RetroTextCream,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(top = 3.dp)
                .border(1.dp, RetroGoldSoft, androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                .background(Color(0xFF100A04), androidx.compose.foundation.shape.RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = text,
                onValueChange = { next ->
                    val filtered = if (label == "HEX") {
                        next.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.take(6).uppercase()
                    } else {
                        next.filter { it.isDigit() }.take(3)
                    }
                    text = filtered
                    onEdit(filtered)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ink_color_input_${label.lowercase()}"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = TextStyle(
                    color = RetroTextCream,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}

private fun hexColor(color: Int) = (color and 0x00FFFFFF).toString(16).padStart(6, '0').uppercase()

@Composable
private fun SwatchGridIcon(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cell = size.minDimension / 2.7f
        val gap = cell * 0.28f
        for (row in 0..1) for (col in 0..1) {
            drawRect(
                RetroGoldCream,
                Offset(col * (cell + gap), row * (cell + gap)),
                androidx.compose.ui.geometry.Size(cell, cell),
                style = Stroke(1.4.dp.toPx())
            )
        }
    }
}

@Composable
private fun SpectrumIcon(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val colors = (0..6).map { Color(AndroidColor.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }
        drawCircle(brush = Brush.sweepGradient(colors), radius = size.minDimension * 0.45f)
        drawCircle(color = Color(0xFF201608), radius = size.minDimension * 0.17f)
    }
}

@Composable
private fun EyedropperPixelIcon(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val step = size.minDimension / 8f
        val paint = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.68f, size.height * 0.14f)
            lineTo(size.width * 0.86f, size.height * 0.32f)
            lineTo(size.width * 0.36f, size.height * 0.82f)
            lineTo(size.width * 0.14f, size.height * 0.88f)
            lineTo(size.width * 0.20f, size.height * 0.66f)
            close()
        }
        drawPath(paint, Color(0xFF180F05))
        drawLine(
            RetroGoldCream,
            Offset(size.width * 0.68f, size.height * 0.14f),
            Offset(size.width * 0.86f, size.height * 0.32f),
            step,
            cap = StrokeCap.Square
        )
        drawLine(
            RetroGoldCream,
            Offset(size.width * 0.78f, size.height * 0.24f),
            Offset(size.width * 0.28f, size.height * 0.74f),
            step * 1.4f,
            cap = StrokeCap.Square
        )
        drawLine(
            Color(0xFFFFC23A),
            Offset(size.width * 0.17f, size.height * 0.84f),
            Offset(size.width * 0.36f, size.height * 0.79f),
            step,
            cap = StrokeCap.Square
        )
    }
}
