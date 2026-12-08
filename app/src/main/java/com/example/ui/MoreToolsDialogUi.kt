package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroCardBg
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldMid
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroVoid

/**
 * Pixel-identical "More Tools" connected dialog opened from the floating annotation toolbar's MORE button.
 * Settings is intentionally inert; the other tiles invoke their supplied tool actions.
 */
@Composable
fun MoreToolsDialogCard(
    onDismiss: () -> Unit,
    isFillActive: Boolean = false,
    isRulerActive: Boolean = false,
    isZoomModified: Boolean = false,
    isFocusActive: Boolean = false,
    isSpeedActive: Boolean = false,
    isTaperActive: Boolean = false,
    isTapeActive: Boolean = false,
    hasClipboard: Boolean = false,
    onOpenText: () -> Unit = {},
    onOpenCalculator: () -> Unit = {},
    onOpenInsert: () -> Unit = {},
    onOpenStickers: () -> Unit = {},
    onOpenTimer: () -> Unit = {},
    onOpenCountdown: () -> Unit = {},
    onOpenSpeed: () -> Unit = {},
    onOpenTaper: () -> Unit = {},
    onOpenTape: () -> Unit = {},
    onOpenFill: () -> Unit = {},
    onToggleRuler: () -> Unit = {},
    onOpenZoom: () -> Unit = {},
    onOpenPressure: () -> Unit = {},
    onOpenGestures: () -> Unit = {},
    onToggleFocus: () -> Unit = {},
    onPaste: () -> Unit = {},
    onOpenClearAll: () -> Unit = {},
    maxWidth: androidx.compose.ui.unit.Dp = 356.dp,
    maxHeight: androidx.compose.ui.unit.Dp = 580.dp,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val closeCd = stringResource(R.string.cd_close_more_tools)
    val clampedMax = maxWidth.coerceAtLeast(256.dp)

    Box(
        modifier = modifier
            .widthIn(min = minOf(310.dp, clampedMax), max = clampedMax)
            .fillMaxWidth()
            .testTag("more_tools_dialog")
    ) {
        // Main retro pixel double-framed card shifted slightly down so top title & X button straddle border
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
            mossHeight = 22.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight - 38.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 13.dp, end = 13.dp, top = 26.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Section 1: Insert & Content (4 tiles)
                MoreToolsSectionBox(
                    title = "Insert & Content",
                    headerIcon = { PixelBookSectionIcon(modifier = Modifier.size(15.dp)) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MoreToolTile(
                            label = "Text",
                            testTag = "more_tool_text",
                            onClick = onOpenText,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtTextIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Insert",
                            testTag = "more_tool_insert",
                            onClick = onOpenInsert,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtInsertIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Stickers",
                            testTag = "more_tool_stickers",
                            onClick = onOpenStickers,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtStickersIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Fill",
                            testTag = "more_tool_fill",
                            isActive = isFillActive,
                            onClick = onOpenFill,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtFillIcon(modifier = Modifier.size(23.dp)) }
                        )
                    }
                }

                MoreToolsSectionBox(
                    title = "Time Tools",
                    headerIcon = { PixelClockSectionIcon(modifier = Modifier.size(15.dp)) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MoreToolTile(
                            label = "Timer",
                            testTag = "more_tool_timer",
                            onClick = onOpenTimer,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtTimerIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Countdown",
                            testTag = "more_tool_countdown",
                            onClick = onOpenCountdown,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtCountdownIcon(modifier = Modifier.size(23.dp)) }
                        )
                    }
                }

                MoreToolsSectionBox(
                    title = "Ink Tools",
                    headerIcon = { PixelInkToolsSectionIcon(modifier = Modifier.size(15.dp)) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MoreToolTile(
                            label = "Speed",
                            testTag = "more_tool_speed",
                            isActive = isSpeedActive,
                            onClick = onOpenSpeed,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtSpeedIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Taper",
                            testTag = "more_tool_taper",
                            isActive = isTaperActive,
                            onClick = onOpenTaper,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtTaperIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Tape",
                            testTag = "more_tool_tape",
                            isActive = isTapeActive,
                            onClick = onOpenTape,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtTapeIcon(modifier = Modifier.size(23.dp)) }
                        )
                    }
                }

                // Section 2: View & Assist (5 tiles)
                MoreToolsSectionBox(
                    title = "View & Assist",
                    headerIcon = { PixelTargetSectionIcon(modifier = Modifier.size(15.dp)) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MoreToolTile(
                            label = "Ruler",
                            testTag = "more_tool_ruler",
                            compact = true,
                            isActive = isRulerActive,
                            onClick = onToggleRuler,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtRulerIcon(modifier = Modifier.size(22.dp)) }
                        )
                        MoreToolTile(
                            label = "Zoom",
                            testTag = "more_tool_zoom",
                            compact = true,
                            isActive = isZoomModified,
                            onClick = onOpenZoom,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtZoomIcon(modifier = Modifier.size(22.dp)) }
                        )
                        MoreToolTile(
                            label = "Pressure",
                            testTag = "more_tool_pressure",
                            compact = true,
                            onClick = onOpenPressure,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtPressureIcon(modifier = Modifier.size(22.dp)) }
                        )
                        MoreToolTile(
                            label = "Gestures",
                            testTag = "more_tool_gestures",
                            compact = true,
                            onClick = onOpenGestures,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtGesturesIcon(modifier = Modifier.size(22.dp)) }
                        )
                        MoreToolTile(
                            label = "Focus",
                            testTag = "more_tool_focus",
                            compact = true,
                            isActive = isFocusActive,
                            onClick = onToggleFocus,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtFocusIcon(modifier = Modifier.size(22.dp)) }
                        )
                    }
                }

                // Section 3: Utilities
                MoreToolsSectionBox(
                    title = "Utilities",
                    headerIcon = { PixelWrenchSectionIcon(modifier = Modifier.size(15.dp)) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MoreToolTile(
                            label = "Calculator",
                            testTag = "more_tool_calculator",
                            onClick = onOpenCalculator,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtCalculatorIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Paste",
                            testTag = "more_tool_paste",
                            enabled = hasClipboard,
                            onClick = onPaste,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtPasteIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Clear All",
                            testTag = "more_tool_clear_all",
                            onClick = onOpenClearAll,
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtClearAllIcon(modifier = Modifier.size(23.dp)) }
                        )
                        MoreToolTile(
                            label = "Settings",
                            testTag = "more_tool_settings",
                            modifier = Modifier.weight(1f),
                            icon = { PixelMtSettingsIcon(modifier = Modifier.size(23.dp)) }
                        )
                    }
                }
            }
        }

        // Straddling Top-Center "✦ More Tools ✦" Title Plaque
        MoreToolsHeaderPlaque(
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Straddling Top-Right Pixel Close ('X') Button
        val closeInteraction = remember { MutableInteractionSource() }
        val closePressed by closeInteraction.collectIsPressedAsState()
        val closeScale by animateFloatAsState(
            targetValue = if (closePressed) 0.88f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "more_close_scale"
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
                .testTag("more_tools_close_button")
                .semantics { contentDescription = closeCd },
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
private fun MoreToolsHeaderPlaque(modifier: Modifier = Modifier) {
    PixelSurfaceBox(
        modifier = modifier,
        fillTop = Color(0xFF2A1D0A),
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
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
        ) {
            PixelDiamondSparkleIcon(modifier = Modifier.size(9.dp))
            Text(
                text = "More Tools",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.5.sp,
                    letterSpacing = 0.3.sp,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFFEFC2), Color(0xFFF3BA45), Color(0xFFD88820))
                    )
                ),
                maxLines = 1
            )
            PixelDiamondSparkleIcon(modifier = Modifier.size(9.dp))
        }
    }
}

@Composable
private fun MoreToolsSectionBox(
    title: String,
    headerIcon: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        // Section bordered container shifted slightly down so the ribbon straddles top-left
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 11.dp)
                .drawBehind {
                    val stroke = 1.3.dp.toPx()
                    val half = stroke / 2f
                    val body = buildSteppedPixelPath(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        stepPx = 2.5.dp.toPx(),
                        steps = 2
                    )
                    drawPath(
                        path = body,
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF1B1307), Color(0xFF120C04))
                        )
                    )
                    val border = buildSteppedPixelPath(
                        left = half,
                        top = half,
                        right = size.width - half,
                        bottom = size.height - half,
                        stepPx = 2.5.dp.toPx(),
                        steps = 2
                    )
                    drawPath(
                        path = border,
                        brush = Brush.verticalGradient(listOf(RetroGoldSoft, RetroGoldInner)),
                        style = Stroke(width = stroke)
                    )
                }
                .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 9.dp)
        ) {
            content()
        }

        // Straddling Top-Left Ribbon Header Tab
        PixelSurfaceBox(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 5.dp),
            fillTop = Color(0xFF281E0B),
            fillBottom = Color(0xFF181106),
            borderTopColor = RetroGoldCream,
            borderBottomColor = RetroGoldMid,
            borderWidth = 1.3.dp,
            stepSize = 2.dp,
            cornerSteps = 2
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                headerIcon()
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.2.sp,
                        color = RetroTextCream
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MoreToolTile(
    label: String,
    testTag: String,
    compact: Boolean = false,
    isActive: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var tapAnimKey by remember { mutableIntStateOf(0) }
    var tapFlash by remember { mutableStateOf(false) }
    val tapBounce = remember { Animatable(1f) }

    LaunchedEffect(tapAnimKey) {
        if (tapAnimKey > 0) {
            tapFlash = true
            tapBounce.snapTo(0.82f)
            kotlinx.coroutines.delay(80L)
            tapBounce.animateTo(
                1.05f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessHigh)
            )
            tapFlash = false
            tapBounce.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val activePress = isPressed || tapFlash
    val highlighted = activePress || isActive
    val holdScale by animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "more_tile_scale"
    )
    val pressOffsetY by animateFloatAsState(
        targetValue = if (activePress) 2f else 0f,
        animationSpec = tween(70),
        label = "more_tile_push"
    )
    val borderTop by animateColorAsState(
        targetValue = when {
            activePress -> RetroGoldCream
            isActive -> RetroAmberBright
            else -> Color(0xFFD6B46A)
        },
        animationSpec = tween(90),
        label = "more_tile_border"
    )
    val fillTop by animateColorAsState(
        targetValue = when {
            activePress -> Color(0xFF6B4610)
            isActive -> Color(0xFF53360B)
            else -> Color(0xFF231A0A)
        },
        animationSpec = tween(90),
        label = "more_tile_fill"
    )

    PixelSurfaceBox(
        modifier = modifier
            .height(if (compact) 54.dp else 56.dp)
            .graphicsLayer {
                val s = holdScale * tapBounce.value
                scaleX = s
                scaleY = s
                translationY = pressOffsetY * density
                alpha = if (enabled) 1f else 0.42f
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button
            ) {
                tapAnimKey += 1
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick?.invoke()
            }
            .testTag(testTag)
            .semantics { contentDescription = label },
        fillTop = fillTop,
        fillBottom = if (highlighted) Color(0xFF382307) else Color(0xFF150F06),
        borderTopColor = borderTop,
        borderBottomColor = if (highlighted) RetroAmberBright else Color(0xFF9C7B3C),
        borderWidth = if (highlighted) 1.7.dp else 1.3.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = if (highlighted) RetroAmberBright else Color(0xFF563F18)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 2.dp else 4.dp, vertical = 4.dp)
        ) {
            icon()
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compact) 9.sp else 10.sp,
                    lineHeight = 11.sp,
                    letterSpacing = (-0.2).sp,
                    color = if (isActive) RetroGoldCream else RetroTextCream
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
