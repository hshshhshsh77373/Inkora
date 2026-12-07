package com.example.ui

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CaptureFormat
import com.example.data.EdgeSide
import com.example.data.SnapEdgeSettings
import com.example.ui.theme.AmberSession
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.RetroAmberBgDark
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroAmberFillBottom
import com.example.ui.theme.RetroAmberFillTop
import com.example.ui.theme.RetroButtonBg
import com.example.ui.theme.RetroButtonDark
import com.example.ui.theme.RetroCardBg
import com.example.ui.theme.RetroFilesBgBottom
import com.example.ui.theme.RetroFilesBgTop
import com.example.ui.theme.RetroFolderBtnBg
import com.example.ui.theme.RetroGalleryBgBottom
import com.example.ui.theme.RetroGalleryBgTop
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldMid
import com.example.ui.theme.RetroGoldSoft
import com.example.ui.theme.RetroGreenDot
import com.example.ui.theme.RetroGreenDotHighlight
import com.example.ui.theme.RetroGuideDoubleBg
import com.example.ui.theme.RetroGuideDoubleBorder
import com.example.ui.theme.RetroGuideDoubleIcon
import com.example.ui.theme.RetroGuideDragBg
import com.example.ui.theme.RetroGuideDragBorder
import com.example.ui.theme.RetroGuideDragIcon
import com.example.ui.theme.RetroGuideHoldBg
import com.example.ui.theme.RetroGuideHoldBorder
import com.example.ui.theme.RetroGuideHoldIcon
import com.example.ui.theme.RetroGuideTapBg
import com.example.ui.theme.RetroGuideTapBorder
import com.example.ui.theme.RetroGuideTapIcon
import com.example.ui.theme.RetroPanelDark
import com.example.ui.theme.RetroReadyBg
import com.example.ui.theme.RetroReadyBorder
import com.example.ui.theme.RetroReadyText
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroTextWarm
import com.example.ui.theme.RetroVoid
import kotlin.math.hypot

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FloatingShutterBubble(
    edgeSide: EdgeSide,
    isCapturing: Boolean,
    justSaved: Boolean,
    onSingleTap: () -> Unit,
    onDoubleTapCapture: () -> Unit,
    onLongPressOpenPanel: () -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val touchSlop = remember(context) { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }
    val handler = remember { Handler(Looper.getMainLooper()) }

    var isPressed by remember { mutableStateOf(false) }
    var downRawX by remember { mutableStateOf(0f) }
    var downRawY by remember { mutableStateOf(0f) }
    var lastRawX by remember { mutableStateOf(0f) }
    var lastRawY by remember { mutableStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var waitingSecondTap by remember { mutableStateOf(false) }
    var tapPulseKey by remember { mutableStateOf(0) }

    val openSingleTapRunnable = remember {
        Runnable {
            onSingleTap()
        }
    }

    val singleTapRunnable = remember {
        Runnable {
            waitingSecondTap = false
            handler.removeCallbacks(openSingleTapRunnable)
            handler.postDelayed(openSingleTapRunnable, 90L)
        }
    }

    val longPressRunnable = remember {
        Runnable {
            if (!isDragging && isPressed) {
                waitingSecondTap = false
                handler.removeCallbacks(singleTapRunnable)
                handler.removeCallbacks(openSingleTapRunnable)
                longPressTriggered = true
                isPressed = false
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongPressOpenPanel()
            }
        }
    }

    val cdBubble = stringResource(R.string.cd_floating_shutter)

    Box(
        modifier = Modifier
            .testTag("floating_shutter_bubble")
            .semantics { contentDescription = cdBubble }
            .pointerInteropFilter { event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        isDragging = false
                        longPressTriggered = false
                        isPressed = true
                        handler.removeCallbacks(openSingleTapRunnable)
                        if (waitingSecondTap) {
                            // Freeze pending single-tap timer so a 2nd press near 1s never fires early mid-tap
                            handler.removeCallbacks(singleTapRunnable)
                        }
                        handler.removeCallbacks(longPressRunnable)
                        handler.postDelayed(longPressRunnable, 440L)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val totalDist = hypot(event.rawX - downRawX, event.rawY - downRawY)
                        if (!isDragging && !longPressTriggered && totalDist > touchSlop) {
                            isDragging = true
                            waitingSecondTap = false
                            handler.removeCallbacks(singleTapRunnable)
                            handler.removeCallbacks(openSingleTapRunnable)
                            handler.removeCallbacks(longPressRunnable)
                            onDragStart()
                        }
                        if (isDragging) {
                            val dx = event.rawX - lastRawX
                            val dy = event.rawY - lastRawY
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            onDragBy(dx, dy)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        handler.removeCallbacks(longPressRunnable)
                        isPressed = false
                        if (isDragging) {
                            isDragging = false
                            onDragEnd()
                        } else if (!longPressTriggered) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (waitingSecondTap) {
                                waitingSecondTap = false
                                handler.removeCallbacks(singleTapRunnable)
                                handler.removeCallbacks(openSingleTapRunnable)
                                onDoubleTapCapture()
                            } else {
                                tapPulseKey += 1
                                waitingSecondTap = true
                                handler.postDelayed(singleTapRunnable, 320L)
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(longPressRunnable)
                        handler.removeCallbacks(openSingleTapRunnable)
                        isPressed = false
                        if (isDragging) {
                            isDragging = false
                            onDragEnd()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        HandmadeShutterEmblem(
            edgeSide = edgeSide,
            isPressed = isPressed,
            isCapturing = isCapturing,
            justSaved = justSaved,
            tapPulseKey = tapPulseKey
        )
    }
}

@Composable
fun LongPressControlCard(
    settings: SnapEdgeSettings,
    statusMessage: String?,
    isEditingSession: Boolean,
    onStartEditingSession: () -> Unit,
    onCancelEditingSession: () -> Unit,
    onConfirmNewSession: (String) -> Unit,
    onSelectFormat: (CaptureFormat) -> Unit,
    onOpenGallery: (() -> Unit)? = null,
    onPickFolder: () -> Unit,
    onOpenGoogleFiles: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftSession by remember(settings.sessionName, isEditingSession) {
        mutableStateOf("")
    }
    var showInfoBack by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current

    val flipRotation by animateFloatAsState(
        targetValue = if (showInfoBack) 180f else 0f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "control_card_flip"
    )

    LaunchedEffect(isEditingSession) {
        if (isEditingSession) {
            showInfoBack = false
            focusRequester.requestFocus()
        }
    }

    Box(
        modifier = Modifier
            .width(324.dp)
            .graphicsLayer {
                rotationY = flipRotation
                cameraDistance = 14f * density.density
            }
    ) {
        if (flipRotation <= 90f) {
            PixelDoubleFrameCard(
                modifier = Modifier.fillMaxWidth(),
                showMossHills = true,
                mossHeight = 20.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 26.dp)
                ) {
                    // Header row: SnapEdge pixel pill + READY badge (left), Info & Close pixel buttons (right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            PixelSurfaceBox(
                                fillTop = Color(0xFF221A0B),
                                fillBottom = Color(0xFF150F06),
                                borderTopColor = RetroGoldCream,
                                borderBottomColor = RetroGoldDeep,
                                borderWidth = 1.6.dp,
                                stepSize = 2.dp,
                                cornerSteps = 2,
                                bottomLipColor = RetroGoldLip
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.padding(
                                        start = 9.dp,
                                        end = 10.dp,
                                        top = 5.dp,
                                        bottom = 7.dp
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(RetroGreenDot)
                                            .border(1.dp, RetroGreenDotHighlight.copy(alpha = 0.55f), CircleShape)
                                    )
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RetroTextCream,
                                        maxLines = 1
                                    )
                                }
                            }

                            PixelBadgePill(
                                text = "READY",
                                fillColor = RetroReadyBg,
                                borderColor = RetroReadyBorder,
                                textColor = RetroReadyText
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            PixelSurfaceBox(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable(role = Role.Button) {
                                        if (isEditingSession) onCancelEditingSession()
                                        showInfoBack = true
                                    }
                                    .semantics { contentDescription = "How to use Inkora" }
                                    .testTag("info_flip_button"),
                                fillTop = RetroButtonBg,
                                fillBottom = RetroButtonDark,
                                borderTopColor = RetroGoldCream,
                                borderBottomColor = RetroGoldDeep,
                                borderWidth = 1.6.dp,
                                stepSize = 2.dp,
                                cornerSteps = 2,
                                bottomLipColor = RetroGoldLip
                            ) {
                                HandmadeInfoIcon(
                                    modifier = Modifier
                                        .padding(bottom = 1.5.dp)
                                        .size(26.dp)
                                )
                            }

                            HandmadeVectorBadgeButton(
                                iconRes = R.drawable.ic_handmade_close,
                                contentDescription = stringResource(R.string.cd_close_panel),
                                testTag = "close_panel_button",
                                accentColor = RetroGoldCream,
                                fillTop = RetroButtonBg,
                                fillBottom = RetroButtonDark,
                                borderBottomColor = RetroGoldDeep,
                                bottomLipColor = RetroGoldLip,
                                size = 44.dp,
                                iconSize = 20.dp,
                                onClick = onDismiss
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Save Location Card Row with pointed hexagonal ribbon header
                    PixelTitledSectionCard(
                        ribbonTitle = "SAVE LOCATION"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${settings.folderDisplayPath} / ${settings.sessionName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = RetroTextCream,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )

                            HandmadeVectorBadgeButton(
                                iconRes = R.drawable.ic_handmade_folder_pick,
                                contentDescription = stringResource(R.string.cd_pick_folder),
                                testTag = "pick_folder_button",
                                accentColor = RetroGoldCream,
                                fillTop = RetroFolderBtnBg,
                                fillBottom = Color(0xFF1E260B),
                                borderBottomColor = RetroGoldMid,
                                bottomLipColor = null,
                                size = 46.dp,
                                iconSize = 24.dp,
                                onClick = onPickFolder
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Current Session Row + Counter + Inline Session Creator
                    PixelTitledSectionCard(
                        ribbonTitle = "CURRENT SESSION"
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(RetroAmberBright)
                                    )
                                    Text(
                                        text = settings.sessionName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = RetroTextCream,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val shotLabel = if (settings.sessionShotCount == 1) {
                                        "1 shot"
                                    } else {
                                        "${settings.sessionShotCount} shots"
                                    }
                                    PixelBadgePill(
                                        text = shotLabel,
                                        fillColor = RetroAmberBgDark,
                                        borderColor = RetroAmberBright,
                                        textColor = RetroAmberBright
                                    )
                                }

                                HandmadeVectorBadgeButton(
                                    iconRes = R.drawable.ic_handmade_new_session,
                                    contentDescription = stringResource(R.string.cd_new_session),
                                    testTag = "new_session_button",
                                    accentColor = RetroGoldCream,
                                    fillTop = RetroButtonBg,
                                    fillBottom = RetroButtonDark,
                                    borderBottomColor = RetroGoldMid,
                                    bottomLipColor = null,
                                    size = 46.dp,
                                    iconSize = 24.dp,
                                    onClick = {
                                        if (isEditingSession) {
                                            onCancelEditingSession()
                                        } else {
                                            onStartEditingSession()
                                        }
                                    }
                                )
                            }

                            AnimatedVisibility(
                                visible = isEditingSession,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, end = 2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = draftSession,
                                            onValueChange = { draftSession = it },
                                            placeholder = {
                                                Text(
                                                    text = "New session name…",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = RetroTextMuted
                                                )
                                            },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = RetroTextCream),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    if (draftSession.isNotBlank()) {
                                                        onConfirmNewSession(draftSession)
                                                    }
                                                }
                                            ),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = RetroAmberBright,
                                                unfocusedBorderColor = RetroGoldInner,
                                                focusedContainerColor = RetroCardBg,
                                                unfocusedContainerColor = RetroCardBg,
                                                cursorColor = RetroAmberBright
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(focusRequester)
                                                .testTag("session_name_input")
                                        )

                                        IconButton(
                                            onClick = {
                                                if (draftSession.isNotBlank()) {
                                                    onConfirmNewSession(draftSession)
                                                }
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (draftSession.isNotBlank()) RetroAmberFillTop else RetroButtonBg
                                                )
                                                .border(
                                                    1.4.dp,
                                                    if (draftSession.isNotBlank()) RetroGoldCream else RetroGoldInner,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .testTag("confirm_session_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = stringResource(R.string.cd_confirm_session),
                                                tint = if (draftSession.isNotBlank()) RetroVoid else RetroTextMuted
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Hit Enter to create folder & save future captures there",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RetroTextWarm
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Capture Format Selector Row (PNG / WEBP / JPG)
                    PixelSurfaceBox(
                        modifier = Modifier.fillMaxWidth(),
                        fillTop = RetroVoid,
                        fillBottom = RetroVoid,
                        borderTopColor = RetroGoldCream,
                        borderBottomColor = RetroGoldMid,
                        borderWidth = 1.5.dp,
                        stepSize = 2.dp,
                        cornerSteps = 2
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CaptureFormat.entries.forEach { fmt ->
                                val selected = settings.captureFormat == fmt
                                if (selected) {
                                    PixelSurfaceBox(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 38.dp)
                                            .clickable(role = Role.Button) { onSelectFormat(fmt) }
                                            .testTag("format_${fmt.label.lowercase()}"),
                                        fillTop = RetroAmberFillTop,
                                        fillBottom = RetroAmberFillBottom,
                                        borderTopColor = RetroGoldCream,
                                        borderBottomColor = RetroAmberBright,
                                        borderWidth = 1.5.dp,
                                        stepSize = 2.dp,
                                        cornerSteps = 1,
                                        bottomLipColor = RetroGoldLip
                                    ) {
                                        Text(
                                            text = fmt.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RetroVoid,
                                            modifier = Modifier.padding(bottom = 1.5.dp)
                                        )
                                    }
                                } else {
                                    PixelSurfaceBox(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 38.dp)
                                            .clickable(role = Role.Button) { onSelectFormat(fmt) }
                                            .testTag("format_${fmt.label.lowercase()}"),
                                        fillTop = Color(0xFF241C0C),
                                        fillBottom = Color(0xFF1A1408),
                                        borderTopColor = Color(0xFF4F3E1E),
                                        borderBottomColor = Color(0xFF3A2D15),
                                        borderWidth = 1.dp,
                                        stepSize = 1.5.dp,
                                        cornerSteps = 1
                                    ) {
                                        Text(
                                            text = fmt.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RetroTextCream
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Gallery Action Row
                    if (onOpenGallery != null) {
                        val galleryCd = stringResource(R.string.cd_open_gallery)
                        PixelSurfaceBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button, onClick = onOpenGallery)
                                .semantics { contentDescription = galleryCd }
                                .testTag("panel_gallery_button"),
                            fillTop = RetroGalleryBgTop,
                            fillBottom = RetroGalleryBgBottom,
                            borderTopColor = RetroGoldCream,
                            borderBottomColor = RetroAmberBright,
                            borderWidth = 1.5.dp,
                            stepSize = 2.dp,
                            cornerSteps = 2,
                            bottomLipColor = RetroGoldLip
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = 10.dp,
                                    bottom = 12.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                HandmadeGalleryIcon(
                                    modifier = Modifier.size(22.dp),
                                    stacked = false
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Gallery",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RetroAmberBright,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Google Files Full-Width Olive-Moss Bar
                    val openFilesCd = stringResource(R.string.cd_open_files)
                    PixelSurfaceBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clickable(role = Role.Button, onClick = onOpenGoogleFiles)
                            .testTag("open_google_files_button")
                            .semantics { contentDescription = openFilesCd },
                        fillTop = RetroFilesBgTop,
                        fillBottom = RetroFilesBgBottom,
                        borderTopColor = RetroGoldCream,
                        borderBottomColor = RetroGoldSoft,
                        borderWidth = 1.6.dp,
                        stepSize = 2.2.dp,
                        cornerSteps = 2,
                        bottomLipColor = RetroGoldLip
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_handmade_google_files),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = "Google Files",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RetroTextCream,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(1.5.dp)
                                        .height(20.dp)
                                        .background(RetroGoldMid.copy(alpha = 0.85f))
                                )
                                Text(
                                    text = "/${settings.sessionName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RetroTextCream,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = RetroReadyText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        } else {
            ControlCardGuideBackFace(
                onFlipToFront = { showInfoBack = false },
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
private fun ControlCardGuideBackFace(
    onFlipToFront: () -> Unit,
    onDismiss: () -> Unit
) {
    val scrollState = rememberScrollState()

    PixelDoubleFrameCard(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { rotationY = 180f },
        showMossHills = true,
        mossHeight = 22.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 28.dp)
        ) {
            // Back Face Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    PixelSurfaceBox(
                        modifier = Modifier
                            .size(44.dp)
                            .clickable(role = Role.Button, onClick = onFlipToFront)
                            .semantics { contentDescription = "Back to controls" }
                            .testTag("info_back_button"),
                        fillTop = RetroButtonBg,
                        fillBottom = RetroButtonDark,
                        borderTopColor = RetroGoldCream,
                        borderBottomColor = RetroGoldDeep,
                        borderWidth = 1.6.dp,
                        stepSize = 2.dp,
                        cornerSteps = 2,
                        bottomLipColor = RetroGoldLip
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to controls",
                            tint = RetroTextCream,
                            modifier = Modifier
                                .padding(bottom = 1.5.dp)
                                .size(22.dp)
                        )
                    }

                    Column {
                        Text(
                            text = "Inkora Guide",
                            style = MaterialTheme.typography.titleMedium,
                            color = RetroTextCream,
                            maxLines = 1
                        )
                        Text(
                            text = "GESTURES & TIPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = RetroAmberBright,
                            maxLines = 1
                        )
                    }
                }

                HandmadeVectorBadgeButton(
                    iconRes = R.drawable.ic_handmade_close,
                    contentDescription = stringResource(R.string.cd_close_panel),
                    testTag = "info_close_button",
                    accentColor = RetroGoldCream,
                    fillTop = RetroButtonBg,
                    fillBottom = RetroButtonDark,
                    borderBottomColor = RetroGoldDeep,
                    bottomLipColor = RetroGoldLip,
                    size = 44.dp,
                    iconSize = 20.dp,
                    onClick = onDismiss
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GuideSectionLabel(text = "SHUTTER GESTURES")

                GuideItemRow(
                    icon = Icons.Rounded.Edit,
                    iconBgColor = RetroGuideTapBg,
                    iconBorderColor = RetroGuideTapBorder,
                    iconTint = RetroGuideTapIcon,
                    badgeBgColor = Color(0xFF261E0B),
                    badgeBorderColor = RetroGoldSoft,
                    badgeTextColor = RetroTextCream,
                    title = "Single Tap",
                    badge = "Toolbar",
                    description = "Reserved for the floating annotation toolbar over any screen."
                )
                GuideItemRow(
                    icon = Icons.Rounded.PhotoCamera,
                    iconBgColor = RetroGuideDoubleBg,
                    iconBorderColor = RetroGuideDoubleBorder,
                    iconTint = RetroGuideDoubleIcon,
                    badgeBgColor = RetroGuideDoubleBg,
                    badgeBorderColor = RetroGuideDoubleBorder,
                    badgeTextColor = RetroGuideDoubleIcon,
                    title = "Double Tap",
                    badge = "Within 1.0s",
                    description = "Tap twice within 1 second to capture the full screen."
                )
                GuideItemRow(
                    icon = Icons.Rounded.TouchApp,
                    iconBgColor = RetroGuideHoldBg,
                    iconBorderColor = RetroGuideHoldBorder,
                    iconTint = RetroGuideHoldIcon,
                    badgeBgColor = RetroAmberBgDark,
                    badgeBorderColor = RetroGuideHoldBorder,
                    badgeTextColor = RetroGuideHoldIcon,
                    title = "Hold (Long Press)",
                    badge = "0.44s",
                    description = "Opens Controls to switch save folder, sessions, PNG/WEBP/JPG, Gallery, or Files."
                )
                GuideItemRow(
                    icon = Icons.Rounded.OpenWith,
                    iconBgColor = RetroGuideDragBg,
                    iconBorderColor = RetroGuideDragBorder,
                    iconTint = RetroGuideDragIcon,
                    badgeBgColor = RetroGuideDragBg,
                    badgeBorderColor = RetroGuideDragBorder,
                    badgeTextColor = RetroGuideDragIcon,
                    title = "Drag & Magnetic Snap",
                    badge = "14dp Edge",
                    description = "Drag the orb anywhere. Release within 14dp of left/right edges to dock into a tab."
                )

                Spacer(modifier = Modifier.height(4.dp))
                GuideSectionLabel(text = "GALLERY, PREVIEW & PRIVACY")

                GuideItemRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    iconBgColor = RetroGuideHoldBg,
                    iconBorderColor = RetroGuideHoldBorder,
                    iconTint = RetroGuideHoldIcon,
                    badgeBgColor = RetroAmberBgDark,
                    badgeBorderColor = RetroGuideHoldBorder,
                    badgeTextColor = RetroGuideHoldIcon,
                    title = "Floating Gallery & Viewer",
                    badge = "Floating",
                    description = "Browse folder images in a draggable, resizable floating grid (remembers last folder) right over other apps. Tap a photo to lock that same floating window to its exact aspect ratio — swipe left/right for next/prev, hold or drag top bar to move, corner to resize, or top trash to delete."
                )
                GuideItemRow(
                    icon = Icons.Rounded.FolderOpen,
                    iconBgColor = RetroGuideTapBg,
                    iconBorderColor = RetroGuideTapBorder,
                    iconTint = RetroGuideTapIcon,
                    badgeBgColor = Color(0xFF261E0B),
                    badgeBorderColor = RetroGoldSoft,
                    badgeTextColor = RetroTextCream,
                    title = "Preview & Sessions",
                    badge = "5.5s",
                    description = "Tap bottom-right preview to view, swipe sideways to hide, or use top Delete & Share icons."
                )
                GuideItemRow(
                    icon = Icons.Rounded.Tune,
                    iconBgColor = RetroGuideHoldBg,
                    iconBorderColor = RetroGuideHoldBorder,
                    iconTint = RetroGuideHoldIcon,
                    badgeBgColor = RetroAmberBgDark,
                    badgeBorderColor = RetroGuideHoldBorder,
                    badgeTextColor = RetroGuideHoldIcon,
                    title = "PNG • WEBP • JPG",
                    badge = "Formats",
                    description = "PNG for crisp UI/text, WEBP for smaller sharp shots, JPG for lightweight photo sharing."
                )
                GuideItemRow(
                    icon = Icons.Rounded.Lock,
                    iconBgColor = Color(0xFF331118),
                    iconBorderColor = CoralAlert,
                    iconTint = Color(0xFFFF7A90),
                    badgeBgColor = Color(0xFF331118),
                    badgeBorderColor = CoralAlert,
                    badgeTextColor = Color(0xFFFF98A9),
                    title = "Lock Guard & Quick Tile",
                    badge = "Auto",
                    description = "Automatically hides on lock screen. Toggle the orb anytime from Notification Quick Settings."
                )
            }
        }
    }
}

@Composable
private fun GuideSectionLabel(text: String) {
    PixelSectionDividerHeader(
        text = text,
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

@Composable
private fun GuideItemRow(
    icon: ImageVector,
    iconBgColor: Color,
    iconBorderColor: Color,
    iconTint: Color,
    badgeBgColor: Color,
    badgeBorderColor: Color,
    badgeTextColor: Color,
    title: String,
    badge: String,
    description: String
) {
    PixelSurfaceBox(
        modifier = Modifier.fillMaxWidth(),
        fillTop = RetroCardBg,
        fillBottom = RetroVoid,
        borderTopColor = RetroGoldSoft,
        borderBottomColor = RetroGoldMid,
        borderWidth = 1.4.dp,
        stepSize = 2.2.dp,
        cornerSteps = 2,
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            PixelSurfaceBox(
                modifier = Modifier.size(42.dp),
                fillTop = iconBgColor,
                fillBottom = iconBgColor.copy(alpha = 0.85f),
                borderTopColor = iconBorderColor,
                borderBottomColor = iconBorderColor,
                borderWidth = 1.6.dp,
                stepSize = 2.dp,
                cornerSteps = 2
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = RetroTextCream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    PixelBadgePill(
                        text = badge,
                        fillColor = badgeBgColor,
                        borderColor = badgeBorderColor,
                        textColor = badgeTextColor
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = RetroTextWarm
                )
            }
        }
    }
}
