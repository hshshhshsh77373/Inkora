package com.example.service

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.annotation.ScreenColorSamplingCallbacks
import com.example.data.EdgeSide
import com.example.data.SafStorageHelper
import com.example.data.ServiceRuntimeState
import com.example.data.SnapEdgePreferences
import com.example.data.SnapEdgeSettings
import com.example.ui.FloatingShutterBubble
import com.example.ui.LongPressControlCard
import com.example.ui.TrampolineActivity
import com.example.ui.theme.SnapEdgeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

class SnapEdgeAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var preferences: SnapEdgePreferences
    private lateinit var effectsPresenter: CaptureEffectsPresenter
    private lateinit var annotationPresenter: AnnotationOverlayPresenter

    private var bubbleView: ComposeView? = null
    private var bubbleLifecycleOwner: OverlayLifecycleOwner? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var panelView: ComposeView? = null
    private var panelLifecycleOwner: OverlayLifecycleOwner? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var snapAnimator: ValueAnimator? = null
    private var isFloatingDesired: Boolean = false
    private lateinit var screenLockObserver: ScreenLockObserver

    private val edgeSideFlow = MutableStateFlow(EdgeSide.RIGHT)
    private val isCapturingFlow = MutableStateFlow(false)
    private val justSavedFlow = MutableStateFlow(false)
    private val isEditingSessionFlow = MutableStateFlow(false)
    private var isStylusInterceptionActive: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        preferences = SnapEdgePreferences(applicationContext)
        effectsPresenter = CaptureEffectsPresenter(
            context = applicationContext,
            windowManager = windowManager,
            overlayWindowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            preferences = preferences,
            scope = serviceScope
        )
        annotationPresenter = AnnotationOverlayPresenter(
            context = applicationContext,
            windowManager = windowManager,
            overlayWindowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            mainOrbViewProvider = { bubbleView },
            onMainOrbVisibilityChanged = { visible ->
                bubbleView?.visibility = if (visible) View.VISIBLE else View.GONE
            },
            onStylusInterceptionRequested = { enabled ->
                setStylusInterceptionEnabled(enabled)
            },
            onSaveCaptureRequested = {
                performFullScreenCapture(fromToolbarSave = true)
            },
            onSaveCaptureWithoutStatusBarRequested = {
                performFullScreenCapture(fromToolbarSave = true, removeStatusBar = true)
            },
            onPickImageRequested = {
                launchAnnotationImagePicker()
            },
            onPickScreenColorRequested = { initialColor, callbacks ->
                requestScreenColorSample(initialColor, callbacks)
            }
        )
        screenLockObserver = ScreenLockObserver(this) { isLocked ->
            handleLockStateChange(isLocked)
        }
        screenLockObserver.register()
        instanceRef = WeakReference(this)

        if (pendingShowOnConnect) {
            pendingShowOnConnect = false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()) {
                setFloatingEnabled(true)
            } else {
                ScreenshotTileService.requestSync(this)
            }
        } else {
            ScreenshotTileService.requestSync(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Zero-overhead: no accessibility event listening required.
    }

    override fun onMotionEvent(event: MotionEvent) {
        if (::annotationPresenter.isInitialized && annotationPresenter.isCanvasStylusActive) {
            annotationPresenter.onGlobalStylusMotionEvent(event)
        }
        super.onMotionEvent(event)
    }

    /**
     * On Android 14+ (API 34+), exclusively intercepts active stylus MotionEvents (SOURCE_STYLUS &
     * SOURCE_BLUETOOTH_STYLUS) while leaving finger touch events (SOURCE_TOUCHSCREEN) untouched
     * so the user can operate the phone normally with fingers while annotating with an active stylus.
     */
    private fun setStylusInterceptionEnabled(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        if (isStylusInterceptionActive == enabled) return
        val info = runCatching { serviceInfo }.getOrNull() ?: return
        info.motionEventSources = if (enabled) {
            InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_BLUETOOTH_STYLUS
        } else {
            0
        }
        runCatching {
            serviceInfo = info
            isStylusInterceptionActive = enabled
        }
    }

    override fun onInterrupt() {
        setStylusInterceptionEnabled(false)
        setFloatingEnabled(false)
    }

    override fun onDestroy() {
        setStylusInterceptionEnabled(false)
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        if (::screenLockObserver.isInitialized) {
            screenLockObserver.unregister()
        }
        setFloatingEnabled(false)
        serviceScope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    fun setFloatingEnabled(enabled: Boolean) {
        isFloatingDesired = enabled
        if (enabled) {
            ServiceRuntimeState.setFloatingActive(true)
            ScreenshotTileService.requestSync(this)
            if (::screenLockObserver.isInitialized && screenLockObserver.isDeviceLocked()) {
                hideOverlaysWhileLocked()
                return
            }
            serviceScope.launch {
                val snapshot = preferences.getSnapshot()
                edgeSideFlow.value = snapshot.edgeSide
                showFloatingBubble(snapshot)
            }
        } else {
            hideOverlaysWhileLocked()
            ServiceRuntimeState.setFloatingActive(false)
            ScreenshotTileService.requestSync(this)
        }
    }

    private fun handleLockStateChange(isLocked: Boolean) {
        if (isLocked) {
            hideOverlaysWhileLocked()
        } else if (isFloatingDesired && bubbleView == null) {
            serviceScope.launch {
                val snapshot = preferences.getSnapshot()
                edgeSideFlow.value = snapshot.edgeSide
                if (!::screenLockObserver.isInitialized || !screenLockObserver.isDeviceLocked()) {
                    showFloatingBubble(snapshot)
                }
            }
        }
    }

    private fun hideOverlaysWhileLocked() {
        if (::annotationPresenter.isInitialized) {
            annotationPresenter.dismissAll()
        }
        if (::effectsPresenter.isInitialized) {
            effectsPresenter.releaseAll()
        }
        dismissLongPressPanel()
        removeFloatingBubble()
    }

    private fun openAnnotationToolbar() {
        dismissLongPressPanel()
        effectsPresenter.dismissQuickPreviewPill()
        annotationPresenter.openToolbar()
    }

    private fun launchAnnotationImagePicker() {
        val pickIntent = Intent(this, TrampolineActivity::class.java).apply {
            action = TrampolineActivity.ACTION_PICK_ANNOTATION_IMAGE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(pickIntent)
    }

    fun insertAnnotationImage(uri: Uri) {
        if (::annotationPresenter.isInitialized) {
            annotationPresenter.insertPickedImage(uri)
        }
    }

    fun reopenPanelIfActive() {
        if (bubbleView != null && panelView == null) {
            serviceScope.launch {
                val snapshot = preferences.getSnapshot()
                showLongPressPanel(snapshot)
            }
        }
    }

    fun openGalleryGrid() {
        dismissLongPressPanel()
        effectsPresenter.showGalleryGrid {
            val pickIntent = Intent(
                this@SnapEdgeAccessibilityService,
                TrampolineActivity::class.java
            ).apply {
                action = TrampolineActivity.ACTION_PICK_GALLERY_FOLDER
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(pickIntent)
        }
    }

    private fun showFloatingBubble(initialSettings: SnapEdgeSettings) {
        if (bubbleView != null) return

        val (screenW, screenH, topInset, bottomInset) = resolveScreenBounds()
        val density = resources.displayMetrics.density
        val bubbleW = (62f * density).roundToInt()
        val bubbleH = (58f * density).roundToInt()

        val maxX = (screenW - bubbleW).coerceAtLeast(0)
        val startX = when (initialSettings.edgeSide) {
            EdgeSide.LEFT -> 0
            EdgeSide.RIGHT -> maxX
            EdgeSide.NONE -> (maxX * initialSettings.xFraction).roundToInt().coerceIn(0, maxX)
        }
        val usableH = (screenH - topInset - bottomInset - bubbleH).coerceAtLeast(1)
        val startY = topInset + (usableH * initialSettings.yFraction).roundToInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        val owner = OverlayLifecycleOwner()
        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                SnapEdgeTheme {
                    val edgeSide by edgeSideFlow.collectAsState()
                    val isCapturing by isCapturingFlow.collectAsState()
                    val justSaved by justSavedFlow.collectAsState()

                    FloatingShutterBubble(
                        edgeSide = edgeSide,
                        isCapturing = isCapturing,
                        justSaved = justSaved,
                        onSingleTap = { openAnnotationToolbar() },
                        onDoubleTapCapture = { performFullScreenCapture() },
                        onLongPressOpenPanel = {
                            serviceScope.launch {
                                val current = preferences.getSnapshot()
                                showLongPressPanel(current)
                            }
                        },
                        onDragStart = {
                            snapAnimator?.cancel()
                            edgeSideFlow.value = EdgeSide.NONE
                        },
                        onDragBy = { dx, dy -> updateBubbleDrag(dx, dy) },
                        onDragEnd = { snapOrPersistBubblePosition() }
                    )
                }
            }
        }

        owner.onCreate()
        bubbleParams = params
        bubbleLifecycleOwner = owner
        bubbleView = composeView
        windowManager.addView(composeView, params)
    }

    private fun performFullScreenCapture(
        fromToolbarSave: Boolean = false,
        removeStatusBar: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(this, "Requires Android 11+ for zero-prompt capture", Toast.LENGTH_SHORT).show()
            return
        }
        if (isCapturingFlow.value) return
        captureWithAccessibility(
            fromToolbarSave = fromToolbarSave,
            removeStatusBar = removeStatusBar
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun requestScreenColorSample(
        initialColor: Int,
        callbacks: ScreenColorSamplingCallbacks
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(
                this,
                "Screen color sampling requires Android 11 or later",
                Toast.LENGTH_LONG
            ).show()
            return false
        }
        if (isCapturingFlow.value) {
            Toast.makeText(this, "Wait for the current capture to finish", Toast.LENGTH_SHORT).show()
            return false
        }
        isCapturingFlow.value = true
        mainHandler.postDelayed({
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val hardwareBuffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            val bitmap = try {
                                Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)?.let { hardwareBitmap ->
                                    hardwareBitmap.copy(Bitmap.Config.ARGB_8888, false).also {
                                        hardwareBitmap.recycle()
                                    }
                                }
                            } catch (error: Exception) {
                                Toast.makeText(
                                    applicationContext,
                                    "Could not read the screen image: ${error.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                                null
                            } finally {
                                hardwareBuffer.close()
                            }
                            isCapturingFlow.value = false
                            if (bitmap == null) {
                                Toast.makeText(
                                    applicationContext,
                                    "Screen color sampling returned an empty image",
                                    Toast.LENGTH_SHORT
                                ).show()
                                callbacks.onError()
                                return
                            }
                            try {
                                annotationPresenter.beginScreenColorSampling(
                                    bitmap,
                                    initialColor,
                                    callbacks
                                )
                            } catch (error: Exception) {
                                Toast.makeText(
                                    applicationContext,
                                    "Could not start screen color sampling: ${error.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                                callbacks.onError()
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            isCapturingFlow.value = false
                            Toast.makeText(
                                applicationContext,
                                "Screen color sampling failed (code $errorCode)",
                                Toast.LENGTH_SHORT
                            ).show()
                            callbacks.onError()
                        }
                    }
                )
            } catch (error: Exception) {
                isCapturingFlow.value = false
                Toast.makeText(
                    applicationContext,
                    "Could not capture screen for color sampling: ${error.message}",
                    Toast.LENGTH_LONG
                ).show()
                callbacks.onError()
            }
        }, 150L)
        return true
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun captureWithAccessibility(
        fromToolbarSave: Boolean = false,
        removeStatusBar: Boolean = false
    ) {
        dismissLongPressPanel()
        effectsPresenter.dismissQuickPreviewPill()
        isCapturingFlow.value = true
        if (fromToolbarSave) {
            // Hide toolbar, More Tools popup, and stylus hover reticle while keeping canvas + all annotations visible
            annotationPresenter.setChromeHiddenForCapture(true)
        } else {
            bubbleView?.visibility = View.INVISIBLE
        }

        mainHandler.postDelayed({
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val hwBuffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        var softwareBitmap: Bitmap? = null
                        try {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                            if (hwBitmap != null) {
                                softwareBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                hwBitmap.recycle()
                            }
                        } finally {
                            hwBuffer.close()
                        }

                        isCapturingFlow.value = false
                        if (fromToolbarSave) {
                            annotationPresenter.setChromeHiddenForCapture(false)
                        } else {
                            bubbleView?.visibility = View.VISIBLE
                        }

                        val bmp = softwareBitmap
                        if (bmp == null) {
                            Toast.makeText(
                                applicationContext,
                                "Screenshot capture returned empty buffer",
                                Toast.LENGTH_SHORT
                            ).show()
                            return
                        }

                        effectsPresenter.saveAndPresentCapture(
                            bmp,
                            recycleSource = true,
                            removeStatusBar = removeStatusBar
                        )
                        if (!fromToolbarSave) {
                            serviceScope.launch {
                                justSavedFlow.value = true
                                delay(850L)
                                justSavedFlow.value = false
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        if (fromToolbarSave) {
                            annotationPresenter.setChromeHiddenForCapture(false)
                        } else {
                            bubbleView?.visibility = View.VISIBLE
                        }
                        isCapturingFlow.value = false
                        val message = when (errorCode) {
                            ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> "Wait 1s between captures"
                            ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> "Capture blocked by secure app window"
                            else -> "Screenshot failed (code $errorCode)"
                        }
                        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }, if (fromToolbarSave) 95L else 85L)
    }

    private fun updateBubbleDrag(dx: Float, dy: Float) {
        val params = bubbleParams ?: return
        val view = bubbleView ?: return
        val (screenW, screenH, topInset, bottomInset) = resolveScreenBounds()

        val viewW = view.width.takeIf { it > 0 } ?: (62f * resources.displayMetrics.density).roundToInt()
        val viewH = view.height.takeIf { it > 0 } ?: (58f * resources.displayMetrics.density).roundToInt()

        val maxX = (screenW - viewW).coerceAtLeast(0)
        val minY = topInset
        val maxY = (screenH - bottomInset - viewH).coerceAtLeast(minY)

        params.x = (params.x + dx.roundToInt()).coerceIn(0, maxX)
        params.y = (params.y + dy.roundToInt()).coerceIn(minY, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun snapOrPersistBubblePosition() {
        val params = bubbleParams ?: return
        val view = bubbleView ?: return
        val (screenW, screenH, topInset, bottomInset) = resolveScreenBounds()
        val viewW = view.width.takeIf { it > 0 } ?: (62f * resources.displayMetrics.density).roundToInt()
        val viewH = view.height.takeIf { it > 0 } ?: (58f * resources.displayMetrics.density).roundToInt()
        val maxX = (screenW - viewW).coerceAtLeast(0)

        val density = resources.displayMetrics.density
        val snapGapPx = (14f * density).roundToInt()

        val distFromLeft = params.x
        val distFromRight = (maxX - params.x).coerceAtLeast(0)

        val targetEdge: EdgeSide
        val targetX: Int
        when {
            distFromLeft <= snapGapPx -> {
                targetEdge = EdgeSide.LEFT
                targetX = 0
            }
            distFromRight <= snapGapPx -> {
                targetEdge = EdgeSide.RIGHT
                targetX = maxX
            }
            else -> {
                targetEdge = EdgeSide.NONE
                targetX = params.x
            }
        }

        val usableH = (screenH - topInset - bottomInset - viewH).coerceAtLeast(1)
        val xFraction = if (maxX > 0) (targetX.toFloat() / maxX).coerceIn(0f, 1f) else 0.5f
        val yFraction = ((params.y - topInset).toFloat() / usableH).coerceIn(0.08f, 0.86f)

        if (targetEdge == EdgeSide.NONE) {
            edgeSideFlow.value = EdgeSide.NONE
            serviceScope.launch { preferences.saveBubblePosition(EdgeSide.NONE, xFraction, yFraction) }
            return
        }

        snapAnimator?.cancel()
        val startX = params.x
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 210L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val curView = bubbleView ?: return@addUpdateListener
                val curParams = bubbleParams ?: return@addUpdateListener
                curParams.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(curView, curParams) }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    edgeSideFlow.value = targetEdge
                    serviceScope.launch { preferences.saveBubblePosition(targetEdge, xFraction, yFraction) }
                }
            })
            start()
        }
    }

    private fun showLongPressPanel(initialSettings: SnapEdgeSettings) {
        if (panelView != null) return

        if (::annotationPresenter.isInitialized) {
            annotationPresenter.setStylusTemporarilyPaused(true)
        }
        isEditingSessionFlow.value = false
        ServiceRuntimeState.postStatusBanner(null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val owner = OverlayLifecycleOwner()
        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    dismissLongPressPanel()
                    true
                } else {
                    false
                }
            }
            setContent {
                SnapEdgeTheme {
                    val settings by preferences.settingsFlow.collectAsState(initial = initialSettings)
                    val statusBanner by ServiceRuntimeState.statusBanner.collectAsState()
                    val isEditingSession by isEditingSessionFlow.collectAsState()
                    var cardVisible by remember { mutableStateOf(false) }

                    LaunchedEffect(Unit) {
                        cardVisible = true
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.36f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                dismissLongPressPanel()
                            }
                            .safeDrawingPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedVisibility(
                            visible = cardVisible,
                            enter = fadeIn() + scaleIn(initialScale = 0.92f),
                            exit = fadeOut() + scaleOut(targetScale = 0.92f)
                        ) {
                            Box(
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                            ) {
                                LongPressControlCard(
                                    settings = settings,
                                    statusMessage = statusBanner,
                                    isEditingSession = isEditingSession,
                                    onStartEditingSession = {
                                        isEditingSessionFlow.value = true
                                        setPanelFocusable(true)
                                    },
                                    onCancelEditingSession = {
                                        isEditingSessionFlow.value = false
                                        setPanelFocusable(false)
                                    },
                                    onConfirmNewSession = { rawName ->
                                        isEditingSessionFlow.value = false
                                        setPanelFocusable(false)
                                        val safeName = SafStorageHelper.sanitizeSessionName(rawName)
                                        serviceScope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                SafStorageHelper.createSessionFolderNow(
                                                    context = applicationContext,
                                                    treeUriString = settings.folderTreeUriString,
                                                    rawSessionName = safeName
                                                )
                                            }
                                            preferences.saveSessionName(safeName)
                                            ScreenshotTileService.requestSync(applicationContext)
                                            result.onSuccess { path ->
                                                ServiceRuntimeState.postStatusBanner("Session '$safeName' created • $path")
                                            }.onFailure { err ->
                                                ServiceRuntimeState.postStatusBanner(
                                                    "Session '$safeName' set (${err.localizedMessage ?: "ready"})"
                                                )
                                            }
                                        }
                                    },
                                    onSelectFormat = { fmt ->
                                        serviceScope.launch {
                                            preferences.saveCaptureFormat(fmt)
                                            ServiceRuntimeState.postStatusBanner("Format set to ${fmt.label}")
                                        }
                                    },
                                    onOpenGallery = {
                                        openGalleryGrid()
                                    },
                                    onPickFolder = {
                                        dismissLongPressPanel()
                                        val pickIntent = Intent(
                                            this@SnapEdgeAccessibilityService,
                                            TrampolineActivity::class.java
                                        ).apply {
                                            action = TrampolineActivity.ACTION_PICK_FOLDER
                                            putExtra(TrampolineActivity.EXTRA_REOPEN_PANEL, true)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                        }
                                        startActivity(pickIntent)
                                    },
                                    onOpenGoogleFiles = {
                                        dismissLongPressPanel()
                                        val opened = SafStorageHelper.openFolderInGoogleFiles(
                                            context = applicationContext,
                                            treeUriString = settings.folderTreeUriString,
                                            rawSessionName = settings.sessionName
                                        )
                                        if (!opened) {
                                            Toast.makeText(
                                                applicationContext,
                                                "No Files app found to open folder",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onDismiss = { dismissLongPressPanel() }
                                )
                            }
                        }
                    }
                }
            }
        }

        owner.onCreate()
        panelParams = params
        panelLifecycleOwner = owner
        panelView = composeView
        windowManager.addView(composeView, params)
    }

    private fun setPanelFocusable(focusable: Boolean) {
        val view = panelView ?: return
        val params = panelParams ?: return
        params.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        runCatching {
            windowManager.updateViewLayout(view, params)
            if (focusable) {
                view.requestFocus()
            }
        }
    }

    private fun dismissLongPressPanel() {
        isEditingSessionFlow.value = false
        panelView?.let { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        panelLifecycleOwner?.onDestroy()
        panelView = null
        panelLifecycleOwner = null
        panelParams = null
        if (::annotationPresenter.isInitialized) {
            annotationPresenter.setStylusTemporarilyPaused(false)
        }
    }

    private fun removeFloatingBubble() {
        snapAnimator?.cancel()
        snapAnimator = null
        bubbleView?.let { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        bubbleLifecycleOwner?.onDestroy()
        bubbleView = null
        bubbleLifecycleOwner = null
        bubbleParams = null
    }

    private data class ScreenBounds(
        val width: Int,
        val height: Int,
        val topInset: Int,
        val bottomInset: Int
    )

    private fun resolveScreenBounds(): ScreenBounds {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return ScreenBounds(
                width = bounds.width(),
                height = bounds.height(),
                topInset = insets.top,
                bottomInset = insets.bottom
            )
        }
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(dm)
        val statusBarEstimate = (28f * resources.displayMetrics.density).roundToInt()
        val navBarEstimate = (48f * resources.displayMetrics.density).roundToInt()
        return ScreenBounds(dm.widthPixels, dm.heightPixels, statusBarEstimate, navBarEstimate)
    }

    companion object {
        private var instanceRef: WeakReference<SnapEdgeAccessibilityService>? = null
        @Volatile
        var pendingShowOnConnect: Boolean = false

        fun getInstance(): SnapEdgeAccessibilityService? = instanceRef?.get()

        fun isAccessibilityEnabled(context: Context): Boolean {
            if (instanceRef?.get() != null) return true
            val expected = ComponentName(context, SnapEdgeAccessibilityService::class.java).flattenToString()
            val shortName = ComponentName(context, SnapEdgeAccessibilityService::class.java).flattenToShortString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any {
                it.equals(expected, ignoreCase = true) || it.equals(shortName, ignoreCase = true)
            }
        }

        fun buildAdbOneTimeCommand(context: Context): String {
            val pkg = context.packageName
            val component = ComponentName(context, SnapEdgeAccessibilityService::class.java).flattenToString()
            return "adb shell sh -c 'appops set $pkg ACCESS_RESTRICTED_SETTINGS allow; " +
                "cur=\$(settings get secure enabled_accessibility_services); " +
                "svc=\"$component\"; " +
                "case \"\$cur\" in *\"\$svc\"*) ;; \"\"|null) settings put secure enabled_accessibility_services \"\$svc\" ;; *) settings put secure enabled_accessibility_services \"\$cur:\$svc\" ;; esac; " +
                "settings put secure accessibility_enabled 1'"
        }
    }
}
