package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.annotation.CurveChannel
import com.example.annotation.CurvePreset
import com.example.annotation.InkBlock
import com.example.annotation.InkText
import com.example.annotation.PenButtonSettings
import com.example.annotation.PenClickAction
import com.example.annotation.PenHoldAction
import com.example.annotation.ResponseCurve
import com.example.annotation.StickerCategories
import com.example.annotation.StickyColors
import com.example.annotation.pressureProfiles
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroTextWarm
import com.example.ui.theme.RetroVoid
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.bringFocusedFieldIntoView(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var wasFocused by remember { mutableStateOf(false) }
    return this.bringIntoViewRequester(requester).onFocusChanged { focusState ->
        if (focusState.isFocused && !wasFocused) {
            scope.launch { requester.bringIntoView() }
        }
        wasFocused = focusState.isFocused
    }
}

@Composable
fun TextToolDialogCard(
    existingText: InkText?,
    onSave: (text: String, font: String, size: Float, bold: Boolean, italic: Boolean, underline: Boolean, alignment: String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    maxWidth: Dp = 360.dp,
    maxHeight: Dp = 540.dp
) {
    var content by remember(existingText?.id) { mutableStateOf(existingText?.text ?: "") }
    var font by remember(existingText?.id) { mutableStateOf(existingText?.font ?: "Sans") }
    var size by remember(existingText?.id) { mutableFloatStateOf(existingText?.size ?: 22f) }
    var bold by remember(existingText?.id) { mutableStateOf(existingText?.bold ?: false) }
    var italic by remember(existingText?.id) { mutableStateOf(existingText?.italic ?: false) }
    var underline by remember(existingText?.id) { mutableStateOf(existingText?.underline ?: false) }
    var alignment by remember(existingText?.id) { mutableStateOf(existingText?.alignment ?: "Start") }

    RetroToolDialogShell(
        title = if (existingText != null) "Edit Text" else "Add Text",
        testTag = "text_tool_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtTextIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .background(Color(0xFF0F0A04))
                    .border(1.2.dp, RetroGoldInner)
                    .padding(8.dp)
            ) {
                if (content.isEmpty()) {
                    Text(
                        text = "Type annotation text...",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = RetroTextMuted)
                    )
                }
                BasicTextField(
                    value = content,
                    onValueChange = { content = it },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        color = RetroTextCream
                    ),
                    cursorBrush = SolidColor(RetroAmberBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringFocusedFieldIntoView()
                        .testTag("text_dialog_input")
                )
            }
        }

        RetroSectionCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("Sans", "Serif", "Mono").forEach { f ->
                    RetroSelectableChip(
                        label = f,
                        selected = font == f,
                        onClick = { font = f },
                        testTag = "text_font_${f.lowercase()}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                RetroSelectableChip("B", bold, { bold = !bold }, "text_bold", Modifier.weight(1f))
                RetroSelectableChip("I", italic, { italic = !italic }, "text_italic", Modifier.weight(1f))
                RetroSelectableChip("U", underline, { underline = !underline }, "text_underline", Modifier.weight(1f))
                RetroSelectableChip("L", alignment == "Start", { alignment = "Start" }, "text_align_l", Modifier.weight(1f))
                RetroSelectableChip("C", alignment == "Center", { alignment = "Center" }, "text_align_c", Modifier.weight(1f))
                RetroSelectableChip("R", alignment == "End", { alignment = "End" }, "text_align_r", Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Font Size", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroTextCream))
                RetroStepperPill(
                    label = "${size.roundToInt()} pt",
                    onDecrement = { size = (size - 2f).coerceIn(12f, 64f) },
                    onIncrement = { size = (size + 2f).coerceIn(12f, 64f) }
                )
            }
            RetroPixelSlider(value = size, valueRange = 12f..64f, onValueChange = { size = it })
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onDelete != null) {
                RetroPrimaryButton(
                    label = "Delete",
                    onClick = onDelete,
                    destructive = true,
                    testTag = "text_delete_button",
                    modifier = Modifier.weight(1f)
                )
            }
            RetroPrimaryButton(
                label = if (existingText != null) "Update" else "Place Text",
                onClick = { onSave(content, font, size, bold, italic, underline, alignment) },
                testTag = "text_save_button",
                modifier = Modifier.weight(1.4f)
            )
        }
    }
}

@Composable
fun StickyEditDialogCard(
    block: InkBlock,
    onSave: (text: String, fillColor: Int, textSize: Float) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 360.dp,
    maxHeight: Dp = 520.dp
) {
    var content by remember(block.id) { mutableStateOf(block.text) }
    var fillColor by remember(block.id) { mutableIntStateOf(block.fill) }
    var textSize by remember(block.id) { mutableFloatStateOf(block.textSize) }

    RetroToolDialogShell(
        title = "Sticky Note",
        testTag = "sticky_edit_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelStickyIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(Color(fillColor))
                    .border(1.4.dp, RetroGoldInner)
                    .padding(9.dp)
            ) {
                if (content.isEmpty()) {
                    Text(
                        text = "Write your sticky note...",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = Color(0x883A3326))
                    )
                }
                BasicTextField(
                    value = content,
                    onValueChange = { content = it },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = Color(0xFF2E261A)
                    ),
                    cursorBrush = SolidColor(Color(0xFF2E261A)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringFocusedFieldIntoView()
                        .testTag("sticky_edit_input")
                )
            }
        }

        RetroSectionCard {
            Text("Paper Color", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroTextCream))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StickyColors.forEachIndexed { idx, c ->
                    val selected = fillColor == c
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(
                                width = if (selected) 2.6.dp else 1.2.dp,
                                color = if (selected) RetroGoldCream else Color(0xFF523D1B),
                                shape = CircleShape
                            )
                            .clickable(role = Role.Button) { fillColor = c }
                            .testTag("sticky_color_$idx")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Text Size", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroTextCream))
                RetroStepperPill(
                    label = "${textSize.roundToInt()} pt",
                    onDecrement = { textSize = (textSize - 2f).coerceIn(11f, 32f) },
                    onIncrement = { textSize = (textSize + 2f).coerceIn(11f, 32f) }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RetroPrimaryButton(
                label = "Delete",
                onClick = onDelete,
                destructive = true,
                testTag = "sticky_delete_button",
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "Save Note",
                onClick = { onSave(content, fillColor, textSize); onDismiss() },
                testTag = "sticky_save_button",
                modifier = Modifier.weight(1.4f)
            )
        }
    }
}

@Composable
fun InsertDialogCard(
    onPickImage: () -> Unit,
    onInsertTimestamp: (String) -> Unit,
    onAddSticky: () -> Unit,
    onOpenStickers: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 356.dp,
    maxHeight: Dp = 480.dp
) {
    val formats = remember {
        listOf(
            "Date & Time" to "EEE, dd MMM yyyy • HH:mm",
            "Date Only" to "dd MMM yyyy",
            "Time Only" to "HH:mm:ss"
        )
    }
    var selectedFmtIdx by remember { mutableIntStateOf(0) }
    val previewStamp = remember(selectedFmtIdx) {
        SimpleDateFormat(formats[selectedFmtIdx].second, Locale.getDefault()).format(Date())
    }

    RetroToolDialogShell(
        title = "Insert",
        testTag = "insert_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtInsertIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Text("Media & Notes", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream))
            RetroPrimaryButton(
                label = "Insert Image from Photos",
                onClick = onPickImage,
                testTag = "insert_pick_image_button",
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RetroPrimaryButton(
                    label = "Sticky Note",
                    onClick = onAddSticky,
                    secondary = true,
                    testTag = "insert_sticky_button",
                    modifier = Modifier.weight(1f)
                )
                RetroPrimaryButton(
                    label = "Stickers",
                    onClick = onOpenStickers,
                    secondary = true,
                    testTag = "insert_stickers_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        RetroSectionCard {
            Text("Date / Timestamp Card", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                formats.forEachIndexed { idx, (label, _) ->
                    RetroSelectableChip(
                        label = label,
                        selected = selectedFmtIdx == idx,
                        onClick = { selectedFmtIdx = idx },
                        testTag = "insert_ts_fmt_$idx",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = "Preview: $previewStamp",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = RetroGoldCream)
            )
            RetroPrimaryButton(
                label = "Stamp onto Canvas",
                onClick = { onInsertTimestamp(formats[selectedFmtIdx].second) },
                testTag = "insert_timestamp_confirm_button",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StickersDialogCard(
    onPickSticker: (String) -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 360.dp,
    maxHeight: Dp = 500.dp
) {
    var categoryIdx by remember { mutableIntStateOf(0) }
    val emojis = StickerCategories[categoryIdx].second

    RetroToolDialogShell(
        title = "Stickers",
        testTag = "stickers_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtStickersIcon(modifier = Modifier.size(16.dp)) }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            StickerCategories.forEachIndexed { idx, (icon, _) ->
                RetroSelectableChip(
                    label = icon,
                    selected = categoryIdx == idx,
                    onClick = { categoryIdx = idx },
                    testTag = "sticker_cat_$idx",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        RetroSectionCard {
            val rows = emojis.chunked(6)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { emoji ->
                            PixelSurfaceBox(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clickable(role = Role.Button) { onPickSticker(emoji) }
                                    .testTag("sticker_item_$emoji"),
                                fillTop = Color(0xFF23190A),
                                fillBottom = Color(0xFF140D04),
                                borderTopColor = Color(0xFF8C723C),
                                borderBottomColor = Color(0xFF56421C),
                                borderWidth = 1.dp,
                                stepSize = 1.5.dp,
                                cornerSteps = 1
                            ) {
                                Text(text = emoji, fontSize = 20.sp, textAlign = TextAlign.Center)
                            }
                        }
                        repeat(6 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
fun PressureCurvesDialogCard(
    threshold: Float,
    pressureCurve: ResponseCurve,
    pressureEnabled: Boolean,
    velocityCurve: ResponseCurve,
    velocityEnabled: Boolean,
    tiltCurve: ResponseCurve,
    tiltEnabled: Boolean,
    onThresholdChange: (Float) -> Unit,
    onCurveChange: (CurveChannel, ResponseCurve) -> Unit,
    onCurveEnabledChange: (CurveChannel, Boolean) -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 368.dp,
    maxHeight: Dp = 560.dp
) {
    var activeChannel by remember { mutableStateOf(CurveChannel.Pressure) }
    val currentCurve = when (activeChannel) {
        CurveChannel.Pressure -> pressureCurve
        CurveChannel.Velocity -> velocityCurve
        CurveChannel.Tilt -> tiltCurve
    }
    val currentEnabled = when (activeChannel) {
        CurveChannel.Pressure -> pressureEnabled
        CurveChannel.Velocity -> velocityEnabled
        CurveChannel.Tilt -> tiltEnabled
    }

    RetroToolDialogShell(
        title = "Pressure Curves",
        testTag = "pressure_curves_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtPressureIcon(modifier = Modifier.size(16.dp)) }
    ) {
        // Channel selector tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            CurveChannel.entries.forEach { channel ->
                RetroSelectableChip(
                    label = channel.label,
                    selected = activeChannel == channel,
                    onClick = { activeChannel = channel },
                    testTag = "curve_tab_${channel.key}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Interactive Fritsch-Carlson Spline Editor
        RetroSectionCard {
            RetroToggleRow(
                title = "Enable ${activeChannel.label} Curve",
                checked = currentEnabled,
                onCheckedChange = { onCurveEnabledChange(activeChannel, it) },
                testTag = "curve_enable_toggle"
            )

            CurveSplineEditor(
                curve = currentCurve,
                enabled = currentEnabled,
                onCurveChange = { onCurveChange(activeChannel, it) }
            )

            // Curve Presets
            val presets = listOf(CurvePreset.Linear, CurvePreset.Exponential, CurvePreset.Logarithmic, CurvePreset.SCurve, CurvePreset.InverseS)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                presets.take(3).forEach { preset ->
                    RetroSelectableChip(
                        label = preset.label,
                        selected = currentCurve.preset == preset,
                        onClick = { onCurveChange(activeChannel, ResponseCurve.of(preset)) },
                        testTag = "curve_preset_${preset.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                presets.drop(3).forEach { preset ->
                    RetroSelectableChip(
                        label = preset.label,
                        selected = currentCurve.preset == preset,
                        onClick = { onCurveChange(activeChannel, ResponseCurve.of(preset)) },
                        testTag = "curve_preset_${preset.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Activation Threshold
        RetroSectionCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Activation Threshold", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroTextCream))
                Text("${(threshold * 100f).roundToInt()}%", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroGoldCream))
            }
            RetroPixelSlider(value = threshold, valueRange = 0f..0.35f, onValueChange = onThresholdChange)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                pressureProfiles.forEach { profile ->
                    RetroSelectableChip(
                        label = profile.name,
                        selected = kotlin.math.abs(threshold - profile.threshold) < 0.015f,
                        onClick = { onThresholdChange(profile.threshold) },
                        testTag = "pressure_profile_${profile.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CurveSplineEditor(
    curve: ResponseCurve,
    enabled: Boolean,
    onCurveChange: (ResponseCurve) -> Unit
) {
    var draggingIndex by remember(curve) { mutableIntStateOf(-1) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(144.dp)
            .background(Color(0xFF100B04))
            .border(1.2.dp, RetroGoldInner)
            .padding(10.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .pointerInput(curve, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val nx = (offset.x / size.width).coerceIn(0.05f, 0.95f)
                        val ny = (1f - offset.y / size.height).coerceIn(0f, 1f)
                        val nearest = curve.points.indices.minByOrNull { i ->
                            val p = curve.points[i]
                            hypot(p.x * size.width - offset.x, (1f - p.y) * size.height - offset.y)
                        }
                        if (nearest != null && nearest > 0 && nearest < curve.points.lastIndex) {
                            val p = curve.points[nearest]
                            val d = hypot(p.x * size.width - offset.x, (1f - p.y) * size.height - offset.y)
                            if (d < 26f && curve.points.size > 2) {
                                // Tap existing interior node to remove it
                                onCurveChange(curve.withPoints(curve.points.filterIndexed { i, _ -> i != nearest }))
                                return@detectTapGestures
                            }
                        }
                        if (curve.points.size < 6) {
                            onCurveChange(curve.withPoints(curve.points + Offset(nx, ny)))
                        }
                    }
                }
                .pointerInput(curve, enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            draggingIndex = curve.points.indices.minByOrNull { i ->
                                val p = curve.points[i]
                                hypot(p.x * size.width - offset.x, (1f - p.y) * size.height - offset.y)
                            }?.takeIf { idx ->
                                val p = curve.points[idx]
                                hypot(p.x * size.width - offset.x, (1f - p.y) * size.height - offset.y) < 42f
                            } ?: -1
                        },
                        onDragEnd = { draggingIndex = -1 },
                        onDragCancel = { draggingIndex = -1 },
                        onDrag = { change, _ ->
                            if (draggingIndex !in curve.points.indices) return@detectDragGestures
                            change.consume()
                            val nx = when (draggingIndex) {
                                0 -> 0f
                                curve.points.lastIndex -> 1f
                                else -> (change.position.x / size.width).coerceIn(0.04f, 0.96f)
                            }
                            val ny = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                            val updated = curve.points.toMutableList()
                            updated[draggingIndex] = Offset(nx, ny)
                            onCurveChange(curve.withPoints(updated))
                        }
                    )
                }
        ) {
            // Grid lines
            for (i in 1..3) {
                val fx = size.width * i / 4f
                val fy = size.height * i / 4f
                drawLine(Color(0x33D8B66E), Offset(fx, 0f), Offset(fx, size.height), strokeWidth = 1f)
                drawLine(Color(0x33D8B66E), Offset(0f, fy), Offset(size.width, fy), strokeWidth = 1f)
            }
            // Linear reference diagonal
            drawLine(Color(0x448C723C), Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 1.2f)

            // Evaluate smooth Fritsch-Carlson spline
            val path = Path()
            val steps = 64
            for (i in 0..steps) {
                val x = i / steps.toFloat()
                val y = curve.value(x)
                val px = x * size.width
                val py = (1f - y) * size.height
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(
                path = path,
                color = if (enabled) RetroAmberBright else RetroTextMuted,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )
            // Control points
            curve.points.forEach { p ->
                val center = Offset(p.x * size.width, (1f - p.y) * size.height)
                drawCircle(color = RetroVoid, radius = 6.dp.toPx(), center = center)
                drawCircle(
                    color = if (enabled) RetroGoldCream else RetroTextMuted,
                    radius = 5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun GesturesDialogCard(
    fingerDraws: Boolean,
    holdToSnapShape: Boolean,
    penButtons: PenButtonSettings,
    onFingerDrawsChange: (Boolean) -> Unit,
    onHoldToSnapChange: (Boolean) -> Unit,
    onUpdatePenButtons: ((PenButtonSettings) -> PenButtonSettings) -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 364.dp,
    maxHeight: Dp = 560.dp
) {
    RetroToolDialogShell(
        title = "Gestures & Pen",
        testTag = "gestures_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtGesturesIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            RetroToggleRow(
                title = "Write with Finger",
                subtitle = "Off = Active Stylus Only (fingers keep using your phone normally!). On = Finger also draws.",
                checked = fingerDraws,
                onCheckedChange = onFingerDrawsChange,
                testTag = "gestures_finger_draws_toggle"
            )
            RetroToggleRow(
                title = "Hold to Straighten",
                subtitle = "Pause stylus briefly at the end of a stroke to snap into a crisp straight line.",
                checked = holdToSnapShape,
                onCheckedChange = onHoldToSnapChange,
                testTag = "gestures_hold_snap_toggle"
            )
        }

        RetroSectionCard {
            Text("Stylus Barrel Primary Click", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroTextCream))
            PenClickActionGrid(
                selected = penButtons.primaryClick,
                onSelect = { action -> onUpdatePenButtons { it.copy(primaryClick = action) } },
                tagPrefix = "pen_primary"
            )
        }

        RetroSectionCard {
            Text("Stylus Barrel Secondary Click", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroTextCream))
            PenClickActionGrid(
                selected = penButtons.secondaryClick,
                onSelect = { action -> onUpdatePenButtons { it.copy(secondaryClick = action) } },
                tagPrefix = "pen_secondary"
            )
        }

        RetroSectionCard {
            Text("Hold Stylus Button While Drawing", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RetroTextCream))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                PenHoldAction.entries.forEach { action ->
                    RetroSelectableChip(
                        label = action.label,
                        selected = penButtons.hold == action,
                        onClick = { onUpdatePenButtons { it.copy(hold = action) } },
                        testTag = "pen_hold_${action.key}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PenClickActionGrid(
    selected: PenClickAction,
    onSelect: (PenClickAction) -> Unit,
    tagPrefix: String
) {
    val rows = PenClickAction.entries.chunked(3)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { action ->
                    RetroSelectableChip(
                        label = action.label.replace("Switch ", "").replace("Previous ", "Prev "),
                        selected = selected == action,
                        onClick = { onSelect(action) },
                        testTag = "${tagPrefix}_${action.key}",
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}
