package com.example.ui

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.annotation.AnnotationToolDialogType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroVoid

enum class ClockWidgetMode {
    STOPWATCH,
    COUNTDOWN
}

data class ClockWidgetConfig(
    val mode: ClockWidgetMode,
    val durationMillis: Long
)

data class ClockWidgetSession(
    val config: ClockWidgetConfig,
    val elapsedBeforeCurrentRun: Long = 0L,
    val runStartedAtElapsedRealtime: Long? = null
) {
    val isRunning: Boolean
        get() = runStartedAtElapsedRealtime != null
}

@Composable
fun TimeToolDialogCard(
    dialogType: AnnotationToolDialogType,
    onDismiss: () -> Unit,
    onPlaceNow: (ClockWidgetConfig) -> Unit,
    onBeginDrag: (ClockWidgetConfig, Offset) -> Unit,
    onDragBy: (Offset) -> Unit,
    onFinishDrag: () -> Unit,
    maxWidth: androidx.compose.ui.unit.Dp,
    maxHeight: androidx.compose.ui.unit.Dp
) {
    val mode = if (dialogType == AnnotationToolDialogType.COUNTDOWN) {
        ClockWidgetMode.COUNTDOWN
    } else {
        ClockWidgetMode.STOPWATCH
    }
    var hours by remember(dialogType) { mutableIntStateOf(0) }
    var minutes by remember(dialogType) {
        mutableIntStateOf(if (mode == ClockWidgetMode.COUNTDOWN) 5 else 0)
    }
    var seconds by remember(dialogType) { mutableIntStateOf(0) }
    val config = ClockWidgetConfig(
        mode = mode,
        durationMillis = ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L
    )
    val title = if (mode == ClockWidgetMode.COUNTDOWN) "Countdown" else "Timer"

    RetroToolDialogShell(
        title = title,
        testTag = if (mode == ClockWidgetMode.COUNTDOWN) "countdown_dialog" else "timer_dialog",
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        headerIcon = {
            if (mode == ClockWidgetMode.COUNTDOWN) {
                PixelMtCountdownIcon(Modifier.size(16.dp))
            } else {
                PixelMtTimerIcon(Modifier.size(16.dp))
            }
        }
    ) {
        RetroSectionCard {
            Text(
                text = if (mode == ClockWidgetMode.COUNTDOWN) "SET COUNTDOWN" else "STOPWATCH",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = RetroGoldCream
                )
            )
            if (mode == ClockWidgetMode.COUNTDOWN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    TimeUnitAdjuster(
                        label = "HOURS",
                        value = hours,
                        maxValue = 99,
                        onValueChange = { hours = it },
                        modifier = Modifier.weight(1f)
                    )
                    TimeUnitAdjuster(
                        label = "MINUTES",
                        value = minutes,
                        maxValue = 59,
                        onValueChange = { minutes = it },
                        modifier = Modifier.weight(1f)
                    )
                    TimeUnitAdjuster(
                        label = "SECONDS",
                        value = seconds,
                        maxValue = 59,
                        onValueChange = { seconds = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text = "Counts up from zero. Pause, resume, or reset it anytime.",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = RetroTextMuted
                    )
                )
            }
        }

        RetroSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "FLOATING WIDGET",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = RetroTextCream
                    )
                )
                Text(
                    text = "HOLD + DRAG TO PLACE",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        color = RetroAmberBright
                    )
                )
            }
            ClockWidgetPreview(
                config = config,
                onBeginDrag = onBeginDrag,
                onDragBy = onDragBy,
                onFinishDrag = onFinishDrag
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RetroPrimaryButton(
                label = "Cancel",
                onClick = onDismiss,
                testTag = "clock_widget_cancel",
                secondary = true,
                modifier = Modifier.weight(1f)
            )
            RetroPrimaryButton(
                label = "Place at center",
                onClick = { onPlaceNow(config) },
                testTag = "clock_widget_place",
                enabled = mode != ClockWidgetMode.COUNTDOWN || config.durationMillis > 0L,
                modifier = Modifier.weight(1.4f)
            )
        }
    }
}

@Composable
private fun TimeUnitAdjuster(
    label: String,
    value: Int,
    maxValue: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = RetroTextMuted
            )
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TimeStepButton("−", "decrease_${label.lowercase()}") {
                onValueChange((value - 1).coerceAtLeast(0))
            }
            Text(
                text = value.toString().padStart(2, '0'),
                modifier = Modifier.width(28.dp),
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = RetroGoldCream
                )
            )
            TimeStepButton("+", "increase_${label.lowercase()}") {
                onValueChange((value + 1).coerceAtMost(maxValue))
            }
        }
    }
}

@Composable
private fun TimeStepButton(label: String, testTag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(25.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag("clock_step_$testTag"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = RetroGoldCream
            )
        )
    }
}

@Composable
private fun ClockWidgetPreview(
    config: ClockWidgetConfig,
    onBeginDrag: (ClockWidgetConfig, Offset) -> Unit,
    onDragBy: (Offset) -> Unit,
    onFinishDrag: () -> Unit
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(94.dp)
            .onGloballyPositioned { origin = it.positionInWindow() }
            .pointerInput(config, origin) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onBeginDrag(config, origin + it) },
                    onDrag = { change, amount ->
                        change.consume()
                        onDragBy(Offset(amount.x, amount.y))
                    },
                    onDragEnd = onFinishDrag,
                    onDragCancel = onFinishDrag
                )
            }
            .testTag("clock_widget_preview"),
        contentAlignment = Alignment.Center
    ) {
        PreviewClockWidget(config)
    }
}

@Composable
private fun PreviewClockWidget(config: ClockWidgetConfig) {
    PixelSurfaceBox(
        modifier = Modifier.fillMaxWidth().height(86.dp),
        fillTop = Color(0xFF2A1D0B),
        fillBottom = Color(0xFF130C04),
        borderTopColor = RetroGoldCream,
        borderBottomColor = RetroGoldDeep,
        borderWidth = 1.8.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = RetroGoldInner
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (config.mode == ClockWidgetMode.COUNTDOWN) "COUNTDOWN" else "STOPWATCH",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = RetroAmberBright
                    )
                )
                Text(
                    text = if (config.mode == ClockWidgetMode.COUNTDOWN) {
                        formatClock(config.durationMillis)
                    } else {
                        "00:00:00"
                    },
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = RetroGoldCream
                    )
                )
            }
            PixelDiamondSparkleIcon(Modifier.size(22.dp))
        }
    }
}

@Composable
fun FloatingClockWidget(
    session: ClockWidgetSession,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    onCountdownFinished: () -> Unit,
    onDragBy: (Offset) -> Unit
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(session.runStartedAtElapsedRealtime) {
        while (session.isRunning) {
            now = SystemClock.elapsedRealtime()
            kotlinx.coroutines.delay(200L)
        }
        now = SystemClock.elapsedRealtime()
    }
    val elapsed = session.elapsedBeforeCurrentRun +
        (session.runStartedAtElapsedRealtime?.let { (now - it).coerceAtLeast(0L) } ?: 0L)
    val remaining = (session.config.durationMillis - elapsed).coerceAtLeast(0L)
    val isDone = session.config.mode == ClockWidgetMode.COUNTDOWN && remaining == 0L
    LaunchedEffect(isDone, session.isRunning) {
        if (isDone && session.isRunning) onCountdownFinished()
    }
    val shownTime = if (session.config.mode == ClockWidgetMode.COUNTDOWN) remaining else elapsed

    PixelSurfaceBox(
        modifier = Modifier
            .width(230.dp)
            .height(112.dp)
            .testTag("floating_clock_widget"),
        fillTop = Color(0xFF2A1D0B),
        fillBottom = Color(0xFF130C04),
        borderTopColor = if (isDone) Color(0xFFFF8067) else RetroGoldCream,
        borderBottomColor = if (isDone) Color(0xFF8F3022) else RetroGoldDeep,
        borderWidth = 2.dp,
        stepSize = 2.dp,
        cornerSteps = 2,
        bottomLipColor = RetroGoldInner
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDrag = { change, amount ->
                                change.consume()
                                onDragBy(Offset(amount.x, amount.y))
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (session.config.mode == ClockWidgetMode.COUNTDOWN) "COUNTDOWN" else "STOPWATCH",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (isDone) Color(0xFFFF8067) else RetroAmberBright
                    )
                )
                Text(
                    text = "DRAG",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        color = RetroTextMuted
                    )
                )
            }
            Text(
                text = formatClock(shownTime),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    color = if (isDone) Color(0xFFFF8067) else RetroGoldCream
                ),
                maxLines = 1
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                ClockWidgetAction(
                    label = if (isDone) "DONE" else if (session.isRunning) "PAUSE" else "START",
                    testTag = "clock_widget_toggle",
                    modifier = Modifier.weight(1f),
                    onClick = { if (!isDone) onToggle() }
                )
                ClockWidgetAction(
                    label = "RESET",
                    testTag = "clock_widget_reset",
                    modifier = Modifier.weight(1f),
                    onClick = onReset
                )
                ClockWidgetAction(
                    label = "×",
                    testTag = "clock_widget_close",
                    modifier = Modifier.width(34.dp),
                    onClick = onClose
                )
            }
        }
    }
}

@Composable
private fun ClockWidgetAction(
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(25.dp)
            .clip(RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = RetroTextCream
            )
        )
    }
}

private fun formatClock(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds / 60L) % 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}
