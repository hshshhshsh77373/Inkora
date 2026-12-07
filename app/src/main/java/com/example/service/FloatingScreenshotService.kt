package com.example.service

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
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
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.R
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
import kotlin.math.roundToInt

class FloatingScreenshotService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var preferences: SnapEdgePreferences
    private lateinit var captureManager: ScreenCaptureManager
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

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        preferences = SnapEdgePreferences(applicationContext)
        effectsPresenter = CaptureEffectsPresenter(
            context = applicationContext,
            windowManager = windowManager,
            overlayWindowType = overlayWindowType(),
            preferences = preferences,
            scope = serviceScope
        )
        annotationPresenter = AnnotationOverlayPresenter(
            context = applicationContext,
            windowManager = windowManager,
            overlayWindowType = overlayWindowType(),
            mainOrbViewProvider = { bubbleView },
            onMainOrbVisibilityChanged = { visible ->
                bubbleView?.visibility = if (visible) View.VISIBLE else View.GONE
            },
            onSaveCaptureRequested = {
                performFullScreenCapture(fromToolbarSave = true)
            },
            onSaveCaptureWithoutStatusBarRequested = {
                performFullScreenCapture(fromToolbarSave = true, removeStatusBar = true)
            },
            onPickImageRequested = {
                launchAnnotationImagePicker()
            }
        )
        captureManager = ScreenCaptureManager(applicationContext) {
            stopFloatingAndFinish()
        }
        screenLockObserver = ScreenLockObserver(this) { isLocked ->
            handleLockStateChange(isLocked)
        }
        screenLockObserver.register()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopFloatingAndFinish()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Int.MIN_VALUE)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                startForegroundWithProjectionType()

                if (resultData == null || !captureManager.initialize(resultCode, resultData)) {
                    stopFloatingAndFinish()
                    return START_NOT_STICKY
                }

                if (!Settings.canDrawOverlays(this)) {
                    stopFloatingAndFinish()
                    return START_NOT_STICKY
                }

                isFloatingDesired = true
                ServiceRuntimeState.setFloatingActive(true)
                ScreenshotTileService.requestSync(this)

                if (!screenLockObserver.isDeviceLocked()) {
                    serviceScope.launch {
                        val snapshot = preferences.getSnapshot()
                        edgeSideFlow.value = snapshot.edgeSide
                        if (!screenLockObserver.isDeviceLocked()) {
                            showFloatingBubble(snapshot)
                        }
                    }
                }
            }
            ACTION_REFRESH_PANEL -> {
                // Reopen or keep panel synced after picking folder
                serviceScope.launch {
                    val snapshot = preferences.getSnapshot()
                    if (bubbleView != null && panelView == null) {
                        showLongPressPanel(snapshot)
                    }
                }
            }
            ACTION_OPEN_GALLERY -> {
                openGalleryGrid()
            }
            ACTION_INSERT_ANNOTATION_IMAGE -> {
                val uriStr = intent.getStringExtra(EXTRA_IMAGE_URI)
                if (!uriStr.isNullOrBlank() && ::annotationPresenter.isInitialized) {
                    annotationPresenter.insertPickedImage(Uri.parse(uriStr))
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun launchAnnotationImagePicker() {
        val pickIntent = Intent(this, TrampolineActivity::class.java).apply {
            action = TrampolineActivity.ACTION_PICK_ANNOTATION_IMAGE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(pickIntent)
    }

    private fun openGalleryGrid() {
        dismissLongPressPanel()
        effectsPresenter.showGalleryGrid {
            val pickIntent = Intent(
                this@FloatingScreenshotService,
                TrampolineActivity::class.java
            ).apply {
                action = TrampolineActivity.ACTION_PICK_GALLERY_FOLDER
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(pickIntent)
        }
    }

    private fun startForegroundWithProjectionType() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, FloatingScreenshotService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            501,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val settingsIntent = Intent(this, TrampolineActivity::class.java).apply {
            action = "android.service.quicksettings.action.QS_TILE_PREFERENCES"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val settingsPendingIntent = PendingIntent.getActivity(
            this,
            502,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_snapedge)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(settingsPendingIntent)
            .addAction(
                R.drawable.ic_handmade_close,
                getString(R.string.notification_action_disable),
                stopPendingIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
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
            overlayWindowType(),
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
                        onDragBy = { dx, dy ->
                            updateBubbleDrag(dx, dy)
                        },
                        onDragEnd = {
                            snapOrPersistBubblePosition()
                        }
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

    private fun performFullScreenCapture(
        fromToolbarSave: Boolean = false,
        removeStatusBar: Boolean = false
    ) {
        if (!captureManager.hasActiveProjection()) {
            relaunchProjectionConsent()
            return
        }

        dismissLongPressPanel()
        effectsPresenter.dismissQuickPreviewPill()
        isCapturingFlow.value = true

        captureManager.captureOnce(
            onBeforeCapture = {
                if (fromToolbarSave) {
                    annotationPresenter.setChromeHiddenForCapture(true)
                } else {
                    bubbleView?.visibility = View.INVISIBLE
                }
            },
            onAfterCapture = {
                isCapturingFlow.value = false
                if (fromToolbarSave) {
                    annotationPresenter.setChromeHiddenForCapture(false)
                } else {
                    bubbleView?.visibility = View.VISIBLE
                }
            },
            onBitmapCaptured = { bitmap ->
                effectsPresenter.saveAndPresentCapture(
                    bitmap,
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
            },
            onError = { err ->
                isCapturingFlow.value = false
                if (fromToolbarSave) {
                    annotationPresenter.setChromeHiddenForCapture(false)
                } else {
                    bubbleView?.visibility = View.VISIBLE
                }
                if (err is SecurityException || !captureManager.hasActiveProjection()) {
                    relaunchProjectionConsent()
                } else {
                    Toast.makeText(
                        applicationContext,
                        "Capture failed: ${err.localizedMessage ?: "Try again"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    private fun relaunchProjectionConsent() {
        val intent = Intent(this, TrampolineActivity::class.java).apply {
            action = TrampolineActivity.ACTION_ENABLE_FLOATING
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    private fun showLongPressPanel(initialSettings: SnapEdgeSettings) {
        if (panelView != null) return

        isEditingSessionFlow.value = false
        ServiceRuntimeState.postStatusBanner(null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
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
                            // Consume clicks on card so backdrop doesn't dismiss when interacting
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
                                                    "Session '$safeName' set (${err.localizedMessage ?: "folder ready on capture"})"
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
                                            this@FloatingScreenshotService,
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

    private fun openAnnotationToolbar() {
        dismissLongPressPanel()
        effectsPresenter.dismissQuickPreviewPill()
        annotationPresenter.openToolbar()
    }

    private fun handleLockStateChange(isLocked: Boolean) {
        if (isLocked) {
            annotationPresenter.dismissAll()
            effectsPresenter.releaseAll()
            dismissLongPressPanel()
            removeFloatingBubble()
        } else if (isFloatingDesired && bubbleView == null) {
            serviceScope.launch {
                val snapshot = preferences.getSnapshot()
                edgeSideFlow.value = snapshot.edgeSide
                if (!screenLockObserver.isDeviceLocked()) {
                    showFloatingBubble(snapshot)
                }
            }
        }
    }

    private fun stopFloatingAndFinish() {
        isFloatingDesired = false
        ServiceRuntimeState.setFloatingActive(false)
        ScreenshotTileService.requestSync(this)
        if (::annotationPresenter.isInitialized) {
            annotationPresenter.dismissAll()
        }
        effectsPresenter.releaseAll()
        dismissLongPressPanel()
        removeFloatingBubble()
        captureManager.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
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

    override fun onDestroy() {
        isFloatingDesired = false
        if (::screenLockObserver.isInitialized) {
            screenLockObserver.unregister()
        }
        ServiceRuntimeState.setFloatingActive(false)
        ScreenshotTileService.requestSync(this)
        if (::annotationPresenter.isInitialized) {
            annotationPresenter.dismissAll()
        }
        effectsPresenter.releaseAll()
        dismissLongPressPanel()
        removeFloatingBubble()
        captureManager.release()
        serviceScope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.action.START_FLOATING"
        const val ACTION_STOP = "com.example.action.STOP_FLOATING"
        const val ACTION_REFRESH_PANEL = "com.example.action.REFRESH_PANEL"
        const val ACTION_OPEN_GALLERY = "com.example.action.OPEN_GALLERY"
        const val ACTION_INSERT_ANNOTATION_IMAGE = "com.example.action.INSERT_ANNOTATION_IMAGE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_IMAGE_URI = "extra_image_uri"

        private const val CHANNEL_ID = "snapedge_capture_channel"
        private const val NOTIFICATION_ID = 7401
    }
}
