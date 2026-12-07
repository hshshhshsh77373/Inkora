package com.example.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.annotation.BrushCatalog
import com.example.annotation.BrushStyle
import com.example.annotation.NaturalMediaRenderer
import com.example.annotation.colorWithAlpha
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroAmberFillBottom
import com.example.ui.theme.RetroAmberFillTop
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroTextWarm
import com.example.ui.theme.RetroVoid
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pixel-for-pixel retro Pen / Brush dialog matching the user's attached reference design
 * with 100% real Folio BrushCatalog presets, JetpackInkEngine & NaturalMediaRenderer wave previews,
 * Size stepper + slider, Opacity slider, Pressure Response slider, and collapsible brush-specific
 * Bristles & Paint Load / Texture & Grain / Nib Angle controls, plus Pen-only Neon and Scale.
 *
 * Brush presets preserve their opacity while inheriting the selected toolbar ink color.
 */
@Composable
fun BrushDialogCard(
    selectedBrush: BrushStyle,
    savedPresets: List<BrushStyle>,
    onSelectBrushType: (String) -> Unit,
    onSelectVariant: (BrushStyle) -> Unit,
    onSelectPreset: (String) -> Unit,
    onUpdateBrush: ((BrushStyle) -> BrushStyle) -> Unit,
    onAddPreset: () -> Unit,
    onDeletePreset: () -> Unit,
    onResetPreset: () -> Unit,
    onDismiss: () -> Unit,
    maxWidth: Dp = 368.dp,
    maxHeight: Dp = 580.dp,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var showAdvanced by remember(selectedBrush.name) { mutableStateOf(false) }

    val widthRange = BrushCatalog.widthRange(selectedBrush.name)
    val widthStep = BrushCatalog.widthStep(selectedBrush.name)
    val pressureResponsive = BrushCatalog.pressureResponsive(selectedBrush.name)
    val isPaint = selectedBrush.name == "Paint brush"
    val isNatural = NaturalMediaRenderer.supports(selectedBrush.name)
    val isAngled = BrushCatalog.angled(selectedBrush.name)
    val hasAdvancedSection = isNatural || isAngled

    val opacityFraction = (AndroidColor.alpha(selectedBrush.color) / 255f).coerceIn(0.08f, 1f)
    val formattedSize = String.format(Locale.US, "%.1f px", selectedBrush.width)
    val headerSummary = "${selectedBrush.label.ifBlank { selectedBrush.name }} · $formattedSize"

    // Combine catalog variants and any custom saved presets of this brush type
    val catalogVariants = remember(selectedBrush.name) { BrushCatalog.forType(selectedBrush.name) }
    val customSameType = remember(savedPresets, selectedBrush.name) {
        savedPresets.filter { preset ->
            preset.name == selectedBrush.name &&
                catalogVariants.none { it.variant == preset.variant && it.label == preset.label }
        }
    }

    RetroToolDialogShell(
        title = "Pen / Brush",
        testTag = "pen_brush_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = { PixelPenIcon(modifier = Modifier.size(16.dp)) },
        modifier = modifier
    ) {
        // Row 1: Preset Name & Size Pill + Reset / Add / Delete icon buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PixelSurfaceBox(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp),
                fillTop = Color(0xFF211709),
                fillBottom = Color(0xFF140D04),
                borderTopColor = RetroGoldSoft,
                borderBottomColor = RetroGoldInner,
                borderWidth = 1.2.dp,
                stepSize = 1.8.dp,
                cornerSteps = 2,
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = headerSummary,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = RetroTextCream
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp)
                )
            }
            RetroActionIconButton(
                onClick = onResetPreset,
                testTag = "brush_reset_button",
                contentDescriptionText = "Reset brush preset"
            ) {
                Text("↺", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = RetroTextCream))
            }
            RetroActionIconButton(
                onClick = onAddPreset,
                testTag = "brush_add_button",
                contentDescriptionText = "Add brush preset"
            ) {
                Text("+", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = RetroTextCream))
            }
            RetroActionIconButton(
                onClick = onDeletePreset,
                testTag = "brush_delete_button",
                contentDescriptionText = "Delete brush preset"
            ) {
                PixelTrashMiniIcon(modifier = Modifier.size(14.dp))
            }
        }

        // Rows 2-3: 6x2 Grid of ALL 12 Folio Brush Types
        val row1Types = BrushCatalog.brushTypeOrder.take(6)
        val row2Types = BrushCatalog.brushTypeOrder.drop(6)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row1Types.forEach { typeName ->
                    BrushTypeTile(
                        typeName = typeName,
                        selected = selectedBrush.name == typeName,
                        iconColor = selectedBrush.color,
                        onClick = { onSelectBrushType(typeName) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row2Types.forEach { typeName ->
                    BrushTypeTile(
                        typeName = typeName,
                        selected = selectedBrush.name == typeName,
                        iconColor = selectedBrush.color,
                        onClick = { onSelectBrushType(typeName) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Row 4: Horizontal row of Variant / Saved Preset Cards with live JetpackInkEngine previews
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            catalogVariants.forEach { variant ->
                val isSelected = selectedBrush.name == variant.name && selectedBrush.variant == variant.variant &&
                    customSameType.none { it.presetId == selectedBrush.presetId }
                val cardBrush = if (isSelected) selectedBrush else variant
                BrushVariantCard(
                    brush = cardBrush,
                    selected = isSelected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectVariant(variant)
                    }
                )
            }
            customSameType.forEach { custom ->
                val isSelected = selectedBrush.presetId == custom.presetId
                BrushVariantCard(
                    brush = custom,
                    selected = isSelected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectPreset(custom.presetId)
                    }
                )
            }
        }

        // Row 5: Full-Width Live Brush Wave Preview on Warm Cream Grid Paper
        BrushWavePreview(
            style = selectedBrush,
            height = 56.dp,
            waveCycles = 1.6f
        )

        // Row 6: Size Card (↔ Size + < 10.0 px > Stepper + Pixel Gold Slider)
        RetroSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "↔",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = RetroGoldCream)
                    )
                    Text(
                        text = "Size",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RetroTextCream)
                    )
                }
                RetroStepperPill(
                    label = formattedSize,
                    onDecrement = {
                        onUpdateBrush { it.copy(width = (it.width - widthStep).coerceIn(widthRange)) }
                    },
                    onIncrement = {
                        onUpdateBrush { it.copy(width = (it.width + widthStep).coerceIn(widthRange)) }
                    }
                )
            }
            RetroPixelSlider(
                value = selectedBrush.width.coerceIn(widthRange),
                valueRange = widthRange,
                onValueChange = { v ->
                    val snapped = ((v / widthStep).roundToInt() * widthStep).coerceIn(widthRange)
                    onUpdateBrush { it.copy(width = snapped) }
                }
            )
        }

        // Neon uses opaque ink, so opacity is hidden while that effect is enabled.
        if (selectedBrush.name != "Pen" || !selectedBrush.neon) {
            RetroSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        PixelCheckerMiniIcon(modifier = Modifier.size(13.dp))
                        Text(
                            text = "Opacity",
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RetroTextCream)
                        )
                    }
                    Text(
                        text = "${(opacityFraction * 100f).roundToInt()}%",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RetroGoldCream)
                    )
                }
                RetroPixelSlider(
                    value = opacityFraction,
                    valueRange = 0.1f..1f,
                    onValueChange = { frac ->
                        onUpdateBrush { it.copy(color = colorWithAlpha(selectedBrush.color, frac)) }
                    }
                )
            }
        }

        // Row 8: Pressure Response Card (or constant-width info for Fineliner/Marker/Highlighter/Gel pen)
        RetroSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "∿",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = RetroGoldCream)
                    )
                    Text(
                        text = "Pressure Response",
                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RetroTextCream)
                    )
                }
                Text(
                    text = if (pressureResponsive) "${(selectedBrush.sensitivity * 100f).roundToInt()}%" else "Fixed",
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RetroGoldCream)
                )
            }
            if (pressureResponsive) {
                RetroPixelSlider(
                    value = selectedBrush.sensitivity.coerceIn(0f, 1f),
                    valueRange = 0f..1f,
                    onValueChange = { s -> onUpdateBrush { it.copy(sensitivity = s) } }
                )
                Text(
                    text = "Higher makes light pressure fuller. Curves: Pressure in the toolbox.",
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, lineHeight = 12.sp, color = RetroTextMuted)
                )
            } else {
                Text(
                    text = "${selectedBrush.name} draws at constant width regardless of pressure.",
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, lineHeight = 12.5.sp, color = RetroTextMuted)
                )
            }
        }

        // Row 9: Collapsible Bristles & Paint Load / Texture & Angle / Nib Angle Card + Footer Note
        RetroSectionCard {
            if (hasAdvancedSection) {
                val sectionTitle = when {
                    isPaint -> "Bristles & Paint Load"
                    isNatural && isAngled -> "Texture & Nib Angle"
                    isNatural -> "Texture & Grain"
                    else -> "Nib Angle"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PixelBristlesMiniIcon(modifier = Modifier.size(16.dp))
                        Text(
                            text = sectionTitle,
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = RetroTextCream)
                        )
                    }
                    PixelSurfaceBox(
                        modifier = Modifier
                            .height(24.dp)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showAdvanced = !showAdvanced
                            }
                            .testTag("brush_advanced_toggle"),
                        fillTop = Color(0xFF281E0B),
                        fillBottom = Color(0xFF161005),
                        borderTopColor = RetroGoldSoft,
                        borderBottomColor = RetroGoldInner,
                        borderWidth = 1.1.dp,
                        stepSize = 1.6.dp,
                        cornerSteps = 1
                    ) {
                        Text(
                            text = if (showAdvanced) "Hide ▴" else "Show ▾",
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = RetroGoldCream),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                if (showAdvanced) {
                    if (isNatural) {
                        val texLabel = if (isPaint) "Dryness / Paint Runout" else if (selectedBrush.name == "Spray") "Scatter Density" else "Paper Tooth"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(texLabel, style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = RetroTextWarm))
                            Text("${(selectedBrush.texture * 100f).roundToInt()}%", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = RetroGoldCream))
                        }
                        RetroPixelSlider(
                            value = selectedBrush.texture.coerceIn(0f, 1f),
                            valueRange = 0f..1f,
                            onValueChange = { t -> onUpdateBrush { it.copy(texture = t) } }
                        )

                        val grainLabel = if (isPaint) "Bristle Spread" else if (selectedBrush.name == "Spray") "Droplet Size" else "Grain Scale"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(grainLabel, style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = RetroTextWarm))
                            Text(String.format(Locale.US, "%.1f×", selectedBrush.grain), style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = RetroGoldCream))
                        }
                        RetroPixelSlider(
                            value = selectedBrush.grain.coerceIn(0.4f, 4f),
                            valueRange = 0.4f..4f,
                            onValueChange = { g -> onUpdateBrush { it.copy(grain = g) } }
                        )
                    }

                    if (isAngled) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Nib Angle", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = RetroTextWarm))
                            Text("${selectedBrush.angle.roundToInt()}°", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = RetroGoldCream))
                        }
                        RetroPixelSlider(
                            value = selectedBrush.angle.coerceIn(-90f, 90f),
                            valueRange = -90f..90f,
                            onValueChange = { a -> onUpdateBrush { it.copy(angle = a) } }
                        )
                    }

                }
            }

            Text(
                text = "Sizes are canvas px at 100% zoom. Pressure brushes draw up to about 2× at full pressure.",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, lineHeight = 12.sp, color = RetroTextMuted)
            )
        }

        if (selectedBrush.name == "Pen") {
            RetroSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PixelBristlesMiniIcon(modifier = Modifier.size(16.dp))
                    Text(
                        text = "Neon & Scale",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = RetroTextCream
                        )
                    )
                }
                RetroToggleRow(
                    title = "Neon",
                    subtitle = "Glow halo and a bright white core",
                    checked = selectedBrush.neon,
                    onCheckedChange = { enabled -> onUpdateBrush { it.copy(neon = enabled) } },
                    testTag = "brush_neon_toggle"
                )
                if (selectedBrush.neon) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Glow intensity",
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = RetroTextWarm)
                        )
                        Text(
                            "${(selectedBrush.neonStrength.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = RetroGoldCream)
                        )
                    }
                    RetroPixelSlider(
                        value = selectedBrush.neonStrength.coerceIn(0f, 1f),
                        valueRange = 0f..1f,
                        onValueChange = { strength ->
                            onUpdateBrush { it.copy(neonStrength = strength.coerceIn(0f, 1f)) }
                        }
                    )
                }
                RetroToggleRow(
                    title = "Scale",
                    subtitle = if (selectedBrush.scale) "Stroke width scales with canvas zoom" else "Keep stroke width constant on screen",
                    checked = selectedBrush.scale,
                    onCheckedChange = { scale -> onUpdateBrush { it.copy(scale = scale) } },
                    testTag = "brush_scale_toggle"
                )
            }
        }
    }
}

@Composable
private fun BrushTypeTile(
    typeName: String,
    selected: Boolean,
    iconColor: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    PixelSurfaceBox(
        modifier = modifier
            .height(50.dp)
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("brush_type_${typeName.lowercase().replace(' ', '_')}"),
        fillTop = if (selected) RetroAmberFillTop else Color(0xFF23190A),
        fillBottom = if (selected) RetroAmberFillBottom else Color(0xFF140D04),
        borderTopColor = if (selected) RetroGoldCream else Color(0xFF9F8245),
        borderBottomColor = if (selected) RetroAmberBright else Color(0xFF5D4620),
        borderWidth = if (selected) 1.7.dp else 1.2.dp,
        stepSize = 1.8.dp,
        cornerSteps = 2,
        bottomLipColor = if (selected) RetroGoldLip else Color(0xFF0E0903)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FolioBrushGlyph(
                name = typeName,
                color = iconColor,
                modifier = Modifier.size(width = 16.dp, height = 20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = BrushCatalog.displayTypeTitle(typeName),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.4.sp,
                    lineHeight = 8.4.sp,
                    letterSpacing = (-0.2).sp,
                    color = if (selected) RetroVoid else RetroTextCream
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BrushVariantCard(
    brush: BrushStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    PixelSurfaceBox(
        modifier = Modifier
            .width(114.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("brush_variant_${brush.variant.ifBlank { brush.presetId }}"),
        fillTop = if (selected) Color(0xFF33230C) else Color(0xFF1E1609),
        fillBottom = if (selected) Color(0xFF1B1205) else Color(0xFF120C04),
        borderTopColor = if (selected) RetroGoldCream else Color(0xFF8C723C),
        borderBottomColor = if (selected) RetroAmberBright else Color(0xFF59441E),
        borderWidth = if (selected) 1.9.dp else 1.2.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = if (selected) RetroGoldLip else Color(0xFF0F0A03),
        contentAlignment = Alignment.TopStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            BrushWavePreview(
                style = brush,
                height = 34.dp,
                waveCycles = 1.4f
            )
            Text(
                text = brush.label.ifBlank { brush.name },
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    color = if (selected) RetroGoldCream else RetroTextCream
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = String.format(Locale.US, "%.1f px", brush.width),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    color = RetroTextMuted
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PixelCheckerMiniIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = size.minDimension / 4f
        for (r in 0 until 4) {
            for (c in 0 until 4) {
                drawRect(
                    color = if ((r + c) % 2 == 0) RetroGoldCream else Color(0xFF4D3B1B),
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}

@Composable
private fun PixelTrashMiniIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 12f
        drawRect(RetroTextCream, Offset(2f * u, 2.5f * u), Size(8f * u, 1.2f * u))
        drawRect(RetroTextCream, Offset(4.5f * u, 1f * u), Size(3f * u, 1.5f * u))
        drawRect(RetroTextCream, Offset(3f * u, 4.2f * u), Size(6f * u, 6.5f * u), style = Stroke(width = 1.2f * u))
        drawLine(RetroTextCream, Offset(5f * u, 5.5f * u), Offset(5f * u, 9.2f * u), strokeWidth = 1f * u)
        drawLine(RetroTextCream, Offset(7f * u, 5.5f * u), Offset(7f * u, 9.2f * u), strokeWidth = 1f * u)
    }
}

@Composable
private fun PixelBristlesMiniIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 12f
        drawRect(RetroAmberBright, Offset(2.2f * u, 7f * u), Size(7.6f * u, 3.6f * u))
        for (i in 0..3) {
            val x = (2.6f + i * 2.1f) * u
            drawLine(RetroGoldCream, Offset(x, 1.5f * u), Offset(x + 0.3f * u, 7f * u), strokeWidth = 1.3f * u)
        }
    }
}
