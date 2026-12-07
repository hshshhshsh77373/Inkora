package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.annotation.AnnotationTool
import com.example.annotation.EraserMode
import com.example.annotation.LaserColors
import com.example.annotation.LaserFadeSeconds
import com.example.annotation.LaserMode
import com.example.annotation.LassoKind
import com.example.annotation.ShapeGeometry
import com.example.annotation.ShapeKind
import com.example.annotation.ShapeLibrary
import com.example.annotation.ShapeLineStyle
import com.example.annotation.SolidPen
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroAmberFillBottom
import com.example.ui.theme.RetroAmberFillTop
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroTextWarm
import com.example.ui.theme.RetroVoid
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun EraserDialogCard(
    mode: EraserMode,
    width: Float,
    autoDeselect: Boolean,
    onModeChange: (EraserMode) -> Unit,
    onWidthChange: (Float) -> Unit,
    onAutoDeselectChange: (Boolean) -> Unit,
    onClearAllClick: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 356.dp,
    maxHeight: Dp = 520.dp
) {
    RetroToolDialogShell(
        title = "Eraser",
        testTag = "eraser_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelEraseIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Text(
                text = "Eraser Mode",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EraserMode.entries.forEach { entry ->
                    val shortLabel = when (entry) {
                        EraserMode.Pixel -> "Pixel"
                        EraserMode.Stroke -> "Stroke"
                        EraserMode.Lasso -> "Lasso"
                    }
                    val selected = mode == entry
                    PixelSurfaceBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clickable(role = Role.Button) { onModeChange(entry) }
                            .testTag("eraser_mode_${entry.name.lowercase()}"),
                        fillTop = if (selected) RetroAmberFillTop else Color(0xFF22180A),
                        fillBottom = if (selected) RetroAmberFillBottom else Color(0xFF140D04),
                        borderTopColor = if (selected) RetroGoldCream else Color(0xFF8C723C),
                        borderBottomColor = if (selected) RetroAmberBright else Color(0xFF59441E),
                        borderWidth = if (selected) 1.6.dp else 1.1.dp,
                        stepSize = 1.6.dp,
                        cornerSteps = 1,
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FolioEraserModeGlyph(
                                mode = entry,
                                color = if (selected) RetroVoid else RetroTextCream,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = shortLabel,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = if (selected) RetroVoid else RetroTextCream
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Text(
                text = when (mode) {
                    EraserMode.Pixel -> "Slices strokes cleanly right where you rub, including filled regions."
                    EraserMode.Stroke -> "Removes entire strokes with a single touch."
                    EraserMode.Lasso -> "Draw a loop to erase all strokes and objects inside."
                },
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, lineHeight = 13.sp, color = RetroTextMuted)
            )
        }

        if (mode != EraserMode.Lasso) {
            RetroSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "↔ Diameter",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
                    )
                    RetroStepperPill(
                        label = "${width.roundToInt()} px",
                        onDecrement = { onWidthChange((width - 1f).coerceIn(4f, 80f)) },
                        onIncrement = { onWidthChange((width + 1f).coerceIn(4f, 80f)) }
                    )
                }
                RetroPixelSlider(
                    value = width.coerceIn(4f, 80f),
                    valueRange = 4f..80f,
                    onValueChange = onWidthChange
                )
            }
        }

        RetroSectionCard {
            RetroToggleRow(
                title = "Auto-deselect",
                subtitle = "Return to your previous pen immediately after lifting the eraser.",
                checked = autoDeselect,
                onCheckedChange = onAutoDeselectChange,
                testTag = "eraser_auto_deselect_toggle"
            )
        }

        RetroPrimaryButton(
            label = "Clear All Annotations",
            onClick = onClearAllClick,
            testTag = "eraser_clear_all_button",
            destructive = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun LaserDialogCard(
    color: Int,
    activeColor: Int,
    mode: LaserMode,
    fadeSeconds: Float,
    onColorChange: (Int) -> Unit,
    onModeChange: (LaserMode) -> Unit,
    onFadeChange: (Float) -> Unit,
    onTurnOffLaser: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 356.dp,
    maxHeight: Dp = 500.dp
) {
    RetroToolDialogShell(
        title = "Laser Pointer",
        testTag = "laser_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelLaserIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Text(
                text = "Beam Color",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LaserColors.forEachIndexed { idx, c ->
                    val selected = color == c
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(
                                width = if (selected) 3.dp else 1.5.dp,
                                color = if (selected) RetroGoldCream else Color(0xFF473416),
                                shape = CircleShape
                            )
                            .clickable(role = Role.Button) { onColorChange(c) }
                            .testTag("laser_color_$idx")
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(activeColor))
                        .border(
                            width = if (color == activeColor) 3.dp else 1.5.dp,
                            color = if (color == activeColor) RetroGoldCream else Color(0xFF473416),
                            shape = CircleShape
                        )
                        .clickable(role = Role.Button) { onColorChange(activeColor) }
                        .semantics { contentDescription = "Current ink color" }
                        .testTag("laser_color_active")
                )
            }
        }

        RetroSectionCard {
            Text(
                text = "Pointer Style",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RetroSelectableChip(
                    label = "Trail Line",
                    selected = mode == LaserMode.Line,
                    onClick = { onModeChange(LaserMode.Line) },
                    testTag = "laser_mode_line",
                    modifier = Modifier.weight(1f)
                )
                RetroSelectableChip(
                    label = "Spotlight Dot",
                    selected = mode == LaserMode.Dot,
                    onClick = { onModeChange(LaserMode.Dot) },
                    testTag = "laser_mode_dot",
                    modifier = Modifier.weight(1f)
                )
                RetroSelectableChip(
                    label = "Dashed Line",
                    selected = mode == LaserMode.Dashed,
                    onClick = { onModeChange(LaserMode.Dashed) },
                    testTag = "laser_mode_dashed",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        RetroSectionCard {
            Text(
                text = "Idle Fade Delay",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
            )
            Text(
                text = "The laser starts fading after no laser activity for this long.",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, lineHeight = 12.sp, color = RetroTextMuted)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                LaserFadeSeconds.forEach { sec ->
                    val label = if (sec < 1f) "${sec}s" else "${sec.toInt()}s"
                    RetroSelectableChip(
                        label = label,
                        selected = kotlin.math.abs(fadeSeconds - sec) < 0.1f,
                        onClick = { onFadeChange(sec) },
                        testTag = "laser_fade_$label",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        RetroPrimaryButton(
            label = "Turn Off Laser",
            onClick = onTurnOffLaser,
            testTag = "laser_turn_off_button",
            secondary = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ShapesDialogCard(
    selectedKind: ShapeKind,
    lineStyle: ShapeLineStyle,
    strokeWidth: Float,
    filled: Boolean,
    onSelectKind: (ShapeKind) -> Unit,
    onLineStyleChange: (ShapeLineStyle) -> Unit,
    onWidthChange: (Float) -> Unit,
    onFilledChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 368.dp,
    maxHeight: Dp = 560.dp
) {
    val initialGroupIdx = remember(selectedKind) {
        ShapeLibrary.groups.indexOfFirst { selectedKind in it.second }.coerceAtLeast(0)
    }
    var activeGroupIdx by remember { mutableIntStateOf(initialGroupIdx) }
    val activeShapes = ShapeLibrary.groups[activeGroupIdx].second

    RetroToolDialogShell(
        title = "Shapes",
        testTag = "shapes_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelShapesIcon(modifier = Modifier.size(16.dp)) }
    ) {
        // Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ShapeLibrary.groups.forEachIndexed { idx, (name, _) ->
                RetroSelectableChip(
                    label = name,
                    selected = activeGroupIdx == idx,
                    onClick = { activeGroupIdx = idx },
                    testTag = "shape_cat_${name.lowercase().replace(' ', '_')}"
                )
            }
        }

        // Shape Grid (6 columns) with real vector geometry previews via ShapeGeometry.coded
        RetroSectionCard {
            val rows = activeShapes.chunked(6)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        rowItems.forEach { kind ->
                            val isSelected = selectedKind == kind
                            PixelSurfaceBox(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clickable(role = Role.Button) { onSelectKind(kind) }
                                    .testTag("shape_item_${kind.name.lowercase()}"),
                                fillTop = if (isSelected) RetroAmberFillTop else Color(0xFF22180A),
                                fillBottom = if (isSelected) RetroAmberFillBottom else Color(0xFF140D04),
                                borderTopColor = if (isSelected) RetroGoldCream else Color(0xFF8C723C),
                                borderBottomColor = if (isSelected) RetroAmberBright else Color(0xFF59441E),
                                borderWidth = if (isSelected) 1.6.dp else 1.1.dp,
                                stepSize = 1.6.dp,
                                cornerSteps = 1
                            ) {
                                ShapeMiniGlyph(
                                    kind = kind,
                                    tint = if (isSelected) RetroVoid else RetroGoldCream,
                                    modifier = Modifier.size(26.dp, 22.dp)
                                )
                            }
                        }
                        repeat(6 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Text(
                text = "Selected: ${selectedKind.label}",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = RetroGoldCream)
            )
        }

        // Line Style + Fill Toggle
        RetroSectionCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ShapeLineStyle.entries.forEach { style ->
                    RetroSelectableChip(
                        label = style.label.replace("Dash dot", "Dash·Dot"),
                        selected = lineStyle == style,
                        onClick = { onLineStyleChange(style) },
                        testTag = "shape_line_${style.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            RetroToggleRow(
                title = "Fill Shape",
                subtitle = if (selectedKind.closed) "Adds translucent fill inside closed shapes." else "Current shape is an open line/connector.",
                checked = filled && selectedKind.closed,
                onCheckedChange = { if (selectedKind.closed) onFilledChange(it) },
                testTag = "shape_fill_toggle"
            )
        }

        // Line Width Slider
        RetroSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "↔ Stroke Width",
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
                )
                RetroStepperPill(
                    label = "${strokeWidth.roundToInt()} px",
                    onDecrement = { onWidthChange((strokeWidth - 1f).coerceIn(0.5f, 32f)) },
                    onIncrement = { onWidthChange((strokeWidth + 1f).coerceIn(0.5f, 32f)) }
                )
            }
            RetroPixelSlider(
                value = strokeWidth.coerceIn(0.5f, 32f),
                valueRange = 0.5f..32f,
                onValueChange = onWidthChange
            )
        }
    }
}

@Composable
private fun ShapeMiniGlyph(kind: ShapeKind, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pts = ShapeGeometry.coded(
            kind = kind,
            start = Offset(0.1f, 0.1f),
            end = Offset(0.9f, 0.9f),
            width = size.width,
            height = size.height,
            arrowHeadSize = size.minDimension * 0.35f
        )
        val solidPath = Path()
        val hiddenPath = Path()
        var previous: Pair<Offset, Float>? = null
        pts.forEach { (point, code) ->
            if (code == SolidPen.SILHOUETTE || code == SolidPen.FILLED) {
                previous = null
                return@forEach
            }
            if (code == SolidPen.LIFT) {
                previous = point to code
                return@forEach
            }
            val from = previous
            val target = if (code == SolidPen.EDGE) solidPath else hiddenPath
            if (from == null || from.second != code) {
                target.moveTo((from?.first ?: point).x * size.width, (from?.first ?: point).y * size.height)
            }
            target.lineTo(point.x * size.width, point.y * size.height)
            previous = point to code
        }
        drawPath(
            path = solidPath,
            color = tint,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = hiddenPath,
            color = tint.copy(alpha = 0.45f),
            style = Stroke(
                width = 1.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))
            )
        )
    }
}

@Composable
fun LassoDialogCard(
    kind: LassoKind,
    autoSwitch: Boolean,
    hasClipboard: Boolean,
    onKindChange: (LassoKind) -> Unit,
    onAutoSwitchChange: (Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onPaste: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 356.dp,
    maxHeight: Dp = 480.dp
) {
    RetroToolDialogShell(
        title = "Lasso Select",
        testTag = "lasso_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelLassoIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Text(
                text = "Selection Shape",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                LassoKind.entries.forEach { entry ->
                    RetroSelectableChip(
                        label = entry.label,
                        selected = kind == entry,
                        onClick = { onKindChange(entry) },
                        testTag = "lasso_kind_${entry.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = "Draw around strokes or tap any sticky note, text, or sticker to move, resize, rotate, flip, duplicate, or delete.",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, lineHeight = 13.sp, color = RetroTextMuted)
            )
        }

        RetroSectionCard {
            RetroToggleRow(
                title = "Auto-switch to Pen",
                subtitle = "Return to your pen automatically when tapping empty space.",
                checked = autoSwitch,
                onCheckedChange = onAutoSwitchChange,
                testTag = "lasso_auto_switch_toggle"
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RetroPrimaryButton(
                label = "Select All",
                onClick = onSelectAll,
                testTag = "lasso_select_all_button",
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "Paste",
                onClick = onPaste,
                enabled = hasClipboard,
                secondary = true,
                testTag = "lasso_paste_button",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun FillDialogCard(
    fillOpacity: Float,
    onOpacityChange: (Float) -> Unit,
    onUseFill: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 356.dp,
    maxHeight: Dp = 440.dp
) {
    RetroToolDialogShell(
        title = "Fill Tool",
        testTag = "fill_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtFillIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fill Opacity",
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
                )
                Text(
                    text = "${(fillOpacity * 100f).roundToInt()}%",
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroGoldCream)
                )
            }
            RetroPixelSlider(
                value = fillOpacity.coerceIn(0.1f, 1f),
                valueRange = 0.1f..1f,
                onValueChange = onOpacityChange
            )
            Text(
                text = "Tap inside any closed shape or drawn loop on the canvas to toggle its fill.",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, lineHeight = 13.sp, color = RetroTextMuted)
            )
        }

        RetroPrimaryButton(
            label = "Use Fill Tool",
            onClick = onUseFill,
            testTag = "fill_activate_button",
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ZoomDialogCard(
    zoom: Float,
    isPanActive: Boolean,
    onZoomChange: (Float) -> Unit,
    onResetZoom: () -> Unit,
    onTogglePanMode: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 356.dp,
    maxHeight: Dp = 480.dp
) {
    // Logarithmic mapping from 0.5x to 5.0x matching Folio's ZoomPopover
    val minZ = 0.5f
    val maxZ = 5f
    val sliderPos = (ln((zoom.coerceIn(minZ, maxZ) / minZ).toDouble()) / ln((maxZ / minZ).toDouble())).toFloat()

    RetroToolDialogShell(
        title = "Zoom & Pan",
        testTag = "zoom_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelMtZoomIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Canvas Zoom",
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
                )
                RetroStepperPill(
                    label = "${(zoom * 100f).roundToInt()}%",
                    onDecrement = { onZoomChange((zoom / 1.25f).coerceIn(minZ, maxZ)) },
                    onIncrement = { onZoomChange((zoom * 1.25f).coerceIn(minZ, maxZ)) }
                )
            }
            RetroPixelSlider(
                value = sliderPos.coerceIn(0f, 1f),
                valueRange = 0f..1f,
                onValueChange = { pos ->
                    val next = (minZ * (maxZ / minZ).toDouble().pow(pos.toDouble())).toFloat()
                    onZoomChange(next)
                }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(1f to "100%", 1.5f to "150%", 2f to "200%", 3f to "300%").forEach { (z, label) ->
                    RetroSelectableChip(
                        label = label,
                        selected = kotlin.math.abs(zoom - z) < 0.08f,
                        onClick = { onZoomChange(z) },
                        testTag = "zoom_preset_$label",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        RetroSectionCard {
            RetroToggleRow(
                title = "Pan Canvas Mode",
                subtitle = "Drag anywhere with stylus or finger to move the zoomed annotation canvas.",
                checked = isPanActive,
                onCheckedChange = { onTogglePanMode() },
                testTag = "zoom_pan_mode_toggle"
            )
        }

        RetroPrimaryButton(
            label = "Reset to 100%",
            onClick = onResetZoom,
            secondary = true,
            testTag = "zoom_reset_button",
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ClearAllDialogCard(
    onConfirmClear: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 340.dp
) {
    RetroToolDialogShell(
        title = "Clear All",
        testTag = "clear_all_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = 320.dp,
        headerIcon = { PixelMtClearAllIcon(modifier = Modifier.size(16.dp)) }
    ) {
        RetroSectionCard {
            Text(
                text = "Clear all ink strokes, shapes, sticky notes, text, stickers, and images from this canvas?",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp, lineHeight = 16.sp, color = RetroTextCream)
            )
            Text(
                text = "You can tap Undo right away if you change your mind.",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, color = RetroTextMuted)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RetroPrimaryButton(
                label = "Cancel",
                onClick = onDismiss,
                secondary = true,
                testTag = "clear_all_cancel_button",
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "Clear All",
                onClick = onConfirmClear,
                destructive = true,
                testTag = "clear_all_confirm_button",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Compact floating retro action bar shown when strokes, sticky notes, text, or stickers are selected.
 */
@Composable
fun SelectionActionPillBar(
    canEdit: Boolean,
    canColor: Boolean,
    onEdit: () -> Unit,
    onColor: () -> Unit,
    onCopy: () -> Unit,
    onDuplicate: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onRotate: () -> Unit,
    onScaleUp: () -> Unit,
    onScaleDown: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    PixelSurfaceBox(
        modifier = modifier.testTag("selection_action_bar"),
        fillTop = Color(0xFF281D0B),
        fillBottom = Color(0xFF150E04),
        borderTopColor = RetroGoldCream,
        borderBottomColor = RetroGoldInner,
        borderWidth = 1.6.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = RetroGoldLip
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canEdit) {
                SelectionPillButton("Edit", onEdit, highlight = true, testTag = "sel_edit")
            }
            SelectionPillButton("Copy", onCopy, testTag = "sel_copy")
            SelectionPillButton("Dup", onDuplicate, testTag = "sel_dup")
            if (canColor) {
                SelectionPillButton("Color", onColor, highlight = true, testTag = "sel_color")
            }
            SelectionPillButton("⇄", onFlipH, testTag = "sel_fliph")
            SelectionPillButton("⇅", onFlipV, testTag = "sel_flipv")
            SelectionPillButton("↻15°", onRotate, testTag = "sel_rot")
            SelectionPillButton("+", onScaleUp, testTag = "sel_scale_up")
            SelectionPillButton("−", onScaleDown, testTag = "sel_scale_down")
            SelectionPillButton("Del", onDelete, destructive = true, testTag = "sel_del")
            SelectionPillButton("✓", onDone, highlight = true, testTag = "sel_done")
        }
    }
}

@Composable
private fun SelectionPillButton(
    label: String,
    onClick: () -> Unit,
    highlight: Boolean = false,
    destructive: Boolean = false,
    testTag: String
) {
    PixelSurfaceBox(
        modifier = Modifier
            .height(28.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        fillTop = when {
            destructive -> Color(0xFFA62D25)
            highlight -> RetroAmberFillTop
            else -> Color(0xFF231909)
        },
        fillBottom = when {
            destructive -> Color(0xFF701B16)
            highlight -> RetroAmberFillBottom
            else -> Color(0xFF140D04)
        },
        borderTopColor = if (destructive) Color(0xFFFF8878) else RetroGoldSoft,
        borderBottomColor = if (destructive) Color(0xFF7D1F1A) else RetroGoldInner,
        borderWidth = 1.1.dp,
        stepSize = 1.5.dp,
        cornerSteps = 1
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = if (highlight) RetroVoid else RetroTextCream
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 7.dp)
        )
    }
}
