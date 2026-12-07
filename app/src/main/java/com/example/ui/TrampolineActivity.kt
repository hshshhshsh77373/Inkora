package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.data.SafStorageHelper
import com.example.data.ServiceRuntimeState
import com.example.data.SnapEdgePreferences
import com.example.data.SnapEdgeSettings
import com.example.service.FloatingScreenshotService
import com.example.service.ScreenshotTileService
import com.example.service.SnapEdgeAccessibilityService
import com.example.ui.theme.RetroAmberBright
import com.example.ui.theme.RetroAmberFillBottom
import com.example.ui.theme.RetroAmberFillTop
import com.example.ui.theme.RetroButtonBg
import com.example.ui.theme.RetroButtonDark
import com.example.ui.theme.RetroCardBg
import com.example.ui.theme.RetroGoldCream
import com.example.ui.theme.RetroGoldDeep
import com.example.ui.theme.RetroGoldInner
import com.example.ui.theme.RetroGoldLip
import com.example.ui.theme.RetroGoldMid
import com.example.ui.theme.RetroTextCream
import com.example.ui.theme.RetroTextMuted
import com.example.ui.theme.RetroTextWarm
import com.example.ui.theme.RetroVoid
import com.example.ui.theme.SnapEdgeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TrampolineActivity : ComponentActivity() {

    private enum class UiMode {
        NONE,
        ACCESSIBILITY_SETUP,
        ALL_FILES_PERMISSION,
        OVERLAY_PERMISSION,
        QS_PREFERENCES
    }

    private lateinit var preferences: SnapEdgePreferences
    private var activeAction: String? = null
    private var reopenPanelOnFinish: Boolean = false
    private var notificationAsked: Boolean = false
    private var waitingForOverlayReturn: Boolean = false
    private var waitingForAllFilesReturn: Boolean = false
    private var projectionLaunched: Boolean = false
    private var uiModeState by mutableStateOf(UiMode.NONE)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        continueEnableFlow()
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        projectionLaunched = false
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, FloatingScreenshotService::class.java).apply {
                action = FloatingScreenshotService.ACTION_START
                putExtra(FloatingScreenshotService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(FloatingScreenshotService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
            finish()
        } else {
            ServiceRuntimeState.setFloatingActive(false)
            ScreenshotTileService.requestSync(this)
            Toast.makeText(this, "Screen capture permission is needed to snap screenshots", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, takeFlags) }

            lifecycleScope.launch {
                val displayPath = SafStorageHelper.formatTreeUriDisplayPath(uri)
                preferences.saveFolderLocation(uri.toString(), displayPath)
                val settings = preferences.getSnapshot()
                withContext(Dispatchers.IO) {
                    SafStorageHelper.createSessionFolderNow(
                        context = applicationContext,
                        treeUriString = uri.toString(),
                        rawSessionName = settings.sessionName
                    )
                }
                ServiceRuntimeState.postStatusBanner("Location: $displayPath / ${settings.sessionName}")
                Toast.makeText(
                    applicationContext,
                    "Save folder: $displayPath",
                    Toast.LENGTH_SHORT
                ).show()

                if (reopenPanelOnFinish && ServiceRuntimeState.isFloatingActive.value) {
                    notifyReopenPanel()
                }
                if (activeAction == ACTION_PICK_FOLDER) {
                    finish()
                }
            }
        } else {
            if (reopenPanelOnFinish && ServiceRuntimeState.isFloatingActive.value) {
                notifyReopenPanel()
            }
            if (activeAction == ACTION_PICK_FOLDER) {
                finish()
            }
        }
    }

    private val galleryFolderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, takeFlags) }

            lifecycleScope.launch {
                val displayPath = SafStorageHelper.formatTreeUriDisplayPath(uri)
                preferences.saveGalleryFolder(uri.toString(), displayPath)
                Toast.makeText(
                    applicationContext,
                    "Gallery folder: $displayPath",
                    Toast.LENGTH_SHORT
                ).show()
                notifyReopenGallery()
                if (activeAction == ACTION_PICK_GALLERY_FOLDER) {
                    finish()
                }
            }
        } else {
            notifyReopenGallery()
            if (activeAction == ACTION_PICK_GALLERY_FOLDER) {
                finish()
            }
        }
    }

    private val annotationImagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            deliverPickedAnnotationImage(uri)
        }
        finish()
    }

    private fun deliverPickedAnnotationImage(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val a11y = SnapEdgeAccessibilityService.getInstance()
            if (a11y != null) {
                a11y.insertAnnotationImage(uri)
                return
            }
        }
        startService(
            Intent(applicationContext, FloatingScreenshotService::class.java).apply {
                action = FloatingScreenshotService.ACTION_INSERT_ANNOTATION_IMAGE
                putExtra(FloatingScreenshotService.EXTRA_IMAGE_URI, uri.toString())
            }
        )
    }

    private fun notifyReopenPanel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val a11y = SnapEdgeAccessibilityService.getInstance()
            if (a11y != null) {
                a11y.reopenPanelIfActive()
                return
            }
        }
        startService(
            Intent(applicationContext, FloatingScreenshotService::class.java).apply {
                action = FloatingScreenshotService.ACTION_REFRESH_PANEL
            }
        )
    }

    private fun notifyReopenGallery(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val a11y = SnapEdgeAccessibilityService.getInstance()
            if (a11y != null) {
                a11y.openGalleryGrid()
                return true
            }
        }
        if (ServiceRuntimeState.isFloatingActive.value) {
            startService(
                Intent(applicationContext, FloatingScreenshotService::class.java).apply {
                    action = FloatingScreenshotService.ACTION_OPEN_GALLERY
                }
            )
            return true
        }
        return false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = SnapEdgePreferences(applicationContext)

        setContent {
            SnapEdgeTheme {
                when (uiModeState) {
                    UiMode.NONE -> Box(modifier = Modifier.fillMaxSize())
                    UiMode.ACCESSIBILITY_SETUP -> {
                        LaunchedEffect(Unit) {
                            while (true) {
                                delay(400L)
                                val a11y = SnapEdgeAccessibilityService.getInstance()
                                if (a11y != null) {
                                    continueEnableFlow()
                                    break
                                }
                            }
                        }
                        AccessibilitySetupDialogCard(
                            onOpenAccessibilityClick = { launchAccessibilitySettings() },
                            onOpenAppInfoClick = { launchAppInfoSettings() },
                            onCopyAdbClick = { copyAdbCommand() },
                            onCancelClick = {
                                SnapEdgeAccessibilityService.pendingShowOnConnect = false
                                ServiceRuntimeState.setFloatingActive(false)
                                ScreenshotTileService.requestSync(this)
                                finish()
                            }
                        )
                    }
                    UiMode.ALL_FILES_PERMISSION -> AllFilesPermissionDialogCard(
                        onGrantClick = {
                            lifecycleScope.launch {
                                preferences.setAllFilesPrompted(true)
                            }
                            launchAllFilesSettings()
                        },
                        onSkipClick = {
                            lifecycleScope.launch {
                                preferences.setAllFilesPrompted(true)
                                if (activeAction == ACTION_REQUEST_ALL_FILES) {
                                    finish()
                                } else {
                                    continueEnableFlow(skipAllFilesCheck = true)
                                }
                            }
                        }
                    )
                    UiMode.OVERLAY_PERMISSION -> OverlayPermissionDialogCard(
                        onGrantClick = { launchOverlaySettings() },
                        onCancelClick = {
                            ServiceRuntimeState.setFloatingActive(false)
                            ScreenshotTileService.requestSync(this)
                            finish()
                        }
                    )
                    UiMode.QS_PREFERENCES -> QuickSettingsPrefsDialog(
                        preferences = preferences,
                        onToggleFloating = { currentlyActive ->
                            if (currentlyActive) {
                                val a11y = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    SnapEdgeAccessibilityService.getInstance()
                                } else {
                                    null
                                }
                                if (a11y != null) {
                                    a11y.setFloatingEnabled(false)
                                } else {
                                    startService(
                                        Intent(this, FloatingScreenshotService::class.java).apply {
                                            action = FloatingScreenshotService.ACTION_STOP
                                        }
                                    )
                                }
                            } else {
                                uiModeState = UiMode.NONE
                                activeAction = ACTION_ENABLE_FLOATING
                                continueEnableFlow()
                            }
                        },
                        onPickFolder = {
                            reopenPanelOnFinish = false
                            folderPickerLauncher.launch(null)
                        },
                        onCreateSession = { rawName ->
                            val safeName = SafStorageHelper.sanitizeSessionName(rawName)
                            lifecycleScope.launch {
                                val current = preferences.getSnapshot()
                                val res = withContext(Dispatchers.IO) {
                                    SafStorageHelper.createSessionFolderNow(
                                        context = applicationContext,
                                        treeUriString = current.folderTreeUriString,
                                        rawSessionName = safeName
                                    )
                                }
                                preferences.saveSessionName(safeName)
                                ScreenshotTileService.requestSync(applicationContext)
                                res.onSuccess { path ->
                                    ServiceRuntimeState.postStatusBanner("Session '$safeName' created • $path")
                                }
                            }
                        },
                        onSelectFormat = { fmt ->
                            lifecycleScope.launch {
                                preferences.saveCaptureFormat(fmt)
                                ServiceRuntimeState.postStatusBanner("Format set to ${fmt.label}")
                            }
                        },
                        onOpenGallery = {
                            if (notifyReopenGallery()) {
                                finish()
                            } else {
                                Toast.makeText(
                                    applicationContext,
                                    "Turn on Inkora floating orb first to browse floating Gallery",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onOpenGoogleFiles = { settings ->
                            SafStorageHelper.openFolderInGoogleFiles(
                                context = applicationContext,
                                treeUriString = settings.folderTreeUriString,
                                rawSessionName = settings.sessionName
                            )
                        },
                        onOpenAppInfo = { launchAppInfoSettings() },
                        onDismiss = { finish() }
                    )
                }
            }
        }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uiModeState == UiMode.ACCESSIBILITY_SETUP) {
            val a11y = SnapEdgeAccessibilityService.getInstance()
            if (a11y != null) {
                continueEnableFlow()
                return
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            (waitingForAllFilesReturn || uiModeState == UiMode.ALL_FILES_PERMISSION) &&
            Environment.isExternalStorageManager()
        ) {
            waitingForAllFilesReturn = false
            if (activeAction == ACTION_REQUEST_ALL_FILES) {
                Toast.makeText(this, "All Files Access granted", Toast.LENGTH_SHORT).show()
                finish()
            } else {
                continueEnableFlow(skipAllFilesCheck = true)
            }
            return
        }
        if (activeAction == ACTION_ENABLE_FLOATING &&
            (waitingForOverlayReturn || uiModeState == UiMode.OVERLAY_PERMISSION) &&
            Settings.canDrawOverlays(this)
        ) {
            waitingForOverlayReturn = false
            continueEnableFlow()
        }
    }

    private fun handleIntent(intent: Intent?) {
        activeAction = intent?.action
        reopenPanelOnFinish = intent?.getBooleanExtra(EXTRA_REOPEN_PANEL, false) == true

        when (activeAction) {
            ACTION_ENABLE_FLOATING -> {
                notificationAsked = false
                projectionLaunched = false
                uiModeState = UiMode.NONE
                continueEnableFlow()
            }
            ACTION_REQUEST_ALL_FILES -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    !Environment.isExternalStorageManager()
                ) {
                    uiModeState = UiMode.ALL_FILES_PERMISSION
                } else {
                    finish()
                }
            }
            ACTION_PICK_FOLDER -> {
                uiModeState = UiMode.NONE
                folderPickerLauncher.launch(null)
            }
            ACTION_PICK_GALLERY_FOLDER -> {
                uiModeState = UiMode.NONE
                galleryFolderPickerLauncher.launch(null)
            }
            ACTION_PICK_ANNOTATION_IMAGE -> {
                uiModeState = UiMode.NONE
                annotationImagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            "android.service.quicksettings.action.QS_TILE_PREFERENCES",
            Intent.ACTION_MAIN,
            null -> {
                uiModeState = UiMode.QS_PREFERENCES
            }
            else -> finish()
        }
    }

    private fun continueEnableFlow(skipAllFilesCheck: Boolean = false) {
        // On Android 11+ (API 30+), use One-Time Accessibility Capture: zero MediaProjection popups ever!
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val a11y = SnapEdgeAccessibilityService.getInstance()
            if (a11y == null) {
                SnapEdgeAccessibilityService.pendingShowOnConnect = true
                uiModeState = UiMode.ACCESSIBILITY_SETUP
                return
            }

            if (!skipAllFilesCheck && !Environment.isExternalStorageManager()) {
                lifecycleScope.launch {
                    val alreadyPrompted = preferences.getSnapshot().allFilesPrompted
                    if (!alreadyPrompted) {
                        SnapEdgeAccessibilityService.pendingShowOnConnect = false
                        uiModeState = UiMode.ALL_FILES_PERMISSION
                    } else {
                        a11y.setFloatingEnabled(true)
                        finish()
                    }
                }
            } else {
                a11y.setFloatingEnabled(true)
                finish()
            }
            return
        }

        // Fallback for Android 7-10 (API 24-29): Overlay + MediaProjection
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationAsked) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationAsked = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            uiModeState = UiMode.OVERLAY_PERMISSION
            return
        }

        if (!projectionLaunched) {
            uiModeState = UiMode.NONE
            projectionLaunched = true
            val projectionManager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
        }
    }

    private fun launchAccessibilitySettings() {
        SnapEdgeAccessibilityService.pendingShowOnConnect = true
        val componentName = ComponentName(this, SnapEdgeAccessibilityService::class.java).flattenToString()
        val targetedIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            val args = Bundle().apply {
                putString(":settings:fragment_args_key", componentName)
            }
            putExtra(":settings:fragment_args_key", componentName)
            putExtra(":settings:show_fragment_args", args)
        }
        val launched = runCatching {
            startActivity(targetedIntent)
            true
        }.getOrDefault(false)

        if (!launched) {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure {
                    Toast.makeText(
                        this,
                        "Open Settings > Accessibility > Inkora",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    private fun launchAllFilesSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        waitingForAllFilesReturn = true
        val candidates = listOf(
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            ),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
        )
        for (candidate in candidates) {
            val launched = runCatching {
                startActivity(candidate)
                true
            }.getOrDefault(false)
            if (launched) return
        }
        waitingForAllFilesReturn = false
        Toast.makeText(
            this,
            "Open Settings > Apps > Inkora > All files access",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun launchAppInfoSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(this, "Open Settings > Apps > Inkora", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyAdbCommand() {
        val cmd = SnapEdgeAccessibilityService.buildAdbOneTimeCommand(this)
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Inkora ADB Setup", cmd))
        Toast.makeText(this, "One-time ADB command copied", Toast.LENGTH_SHORT).show()
    }

    private fun launchOverlaySettings() {
        waitingForOverlayReturn = true
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
        for (candidate in candidates) {
            val launched = runCatching {
                startActivity(candidate)
                true
            }.getOrDefault(false)
            if (launched) return
        }
        waitingForOverlayReturn = false
        Toast.makeText(
            this,
            "Open Settings > Apps > Inkora > Display over other apps",
            Toast.LENGTH_LONG
        ).show()
    }

    companion object {
        const val ACTION_ENABLE_FLOATING = "com.example.action.ENABLE_FLOATING"
        const val ACTION_PICK_FOLDER = "com.example.action.PICK_FOLDER"
        const val ACTION_PICK_GALLERY_FOLDER = "com.example.action.PICK_GALLERY_FOLDER"
        const val ACTION_PICK_ANNOTATION_IMAGE = "com.example.action.PICK_ANNOTATION_IMAGE"
        const val ACTION_REQUEST_ALL_FILES = "com.example.action.REQUEST_ALL_FILES"
        const val EXTRA_REOPEN_PANEL = "extra_reopen_panel"
    }
}

@Composable
private fun AccessibilitySetupDialogCard(
    onOpenAccessibilityClick: () -> Unit,
    onOpenAppInfoClick: () -> Unit,
    onCopyAdbClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    val context = LocalContext.current
    val adbCommand = remember(context) { SnapEdgeAccessibilityService.buildAdbOneTimeCommand(context) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        PixelDoubleFrameCard(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth(),
            showMossHills = true,
            mossHeight = 18.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 26.dp)
            ) {
                Text(
                    text = stringResource(R.string.setup_once_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = RetroTextCream
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.setup_once_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RetroTextWarm
                )
                Spacer(modifier = Modifier.height(14.dp))

                PixelSurfaceBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(role = Role.Button, onClick = onOpenAccessibilityClick)
                        .testTag("setup_accessibility_button"),
                    fillTop = RetroAmberFillTop,
                    fillBottom = RetroAmberFillBottom,
                    borderTopColor = RetroGoldCream,
                    borderBottomColor = RetroAmberBright,
                    borderWidth = 1.6.dp,
                    stepSize = 2.dp,
                    cornerSteps = 2,
                    bottomLipColor = RetroGoldLip
                ) {
                    Text(
                        text = stringResource(R.string.setup_once_cta),
                        style = MaterialTheme.typography.labelLarge,
                        color = RetroVoid,
                        modifier = Modifier.padding(bottom = 1.5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.setup_once_restricted_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = RetroAmberBright
                )
                Spacer(modifier = Modifier.height(6.dp))
                PixelSurfaceBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(role = Role.Button, onClick = onOpenAppInfoClick)
                        .testTag("setup_app_info_button"),
                    fillTop = RetroButtonBg,
                    fillBottom = RetroButtonDark,
                    borderTopColor = RetroGoldCream,
                    borderBottomColor = RetroGoldMid,
                    borderWidth = 1.5.dp,
                    stepSize = 2.dp,
                    cornerSteps = 2,
                    bottomLipColor = RetroGoldLip
                ) {
                    Text(
                        text = stringResource(R.string.setup_once_app_info),
                        style = MaterialTheme.typography.labelLarge,
                        color = RetroTextCream,
                        modifier = Modifier.padding(bottom = 1.5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                PixelSurfaceBox(
                    modifier = Modifier.fillMaxWidth(),
                    fillTop = RetroCardBg,
                    fillBottom = RetroVoid,
                    borderTopColor = RetroGoldInner,
                    borderBottomColor = RetroGoldInner,
                    borderWidth = 1.3.dp,
                    stepSize = 2.dp,
                    cornerSteps = 2,
                    contentAlignment = Alignment.CenterStart
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.setup_once_adb_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = RetroTextMuted
                            )
                            TextButton(
                                onClick = onCopyAdbClick,
                                modifier = Modifier.testTag("setup_copy_adb_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.setup_once_copy_adb),
                                    color = RetroAmberBright
                                )
                            }
                        }
                        Text(
                            text = adbCommand,
                            style = MaterialTheme.typography.bodySmall,
                            color = RetroGoldCream,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onCancelClick,
                        modifier = Modifier.testTag("setup_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_permission_cancel),
                            color = RetroTextWarm
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllFilesPermissionDialogCard(
    onGrantClick: () -> Unit,
    onSkipClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        PixelDoubleFrameCard(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            showMossHills = true,
            mossHeight = 18.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 26.dp)
            ) {
                Text(
                    text = stringResource(R.string.all_files_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = RetroTextCream
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.all_files_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RetroTextWarm
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onSkipClick,
                        modifier = Modifier.testTag("all_files_skip_button")
                    ) {
                        Text(
                            text = stringResource(R.string.all_files_skip),
                            color = RetroTextWarm
                        )
                    }
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    PixelSurfaceBox(
                        modifier = Modifier
                            .height(44.dp)
                            .clickable(role = Role.Button, onClick = onGrantClick)
                            .testTag("all_files_grant_button"),
                        fillTop = RetroAmberFillTop,
                        fillBottom = RetroAmberFillBottom,
                        borderTopColor = RetroGoldCream,
                        borderBottomColor = RetroAmberBright,
                        borderWidth = 1.5.dp,
                        stepSize = 2.dp,
                        cornerSteps = 2,
                        bottomLipColor = RetroGoldLip
                    ) {
                        Text(
                            text = stringResource(R.string.all_files_cta),
                            style = MaterialTheme.typography.labelLarge,
                            color = RetroVoid,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayPermissionDialogCard(
    onGrantClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        PixelDoubleFrameCard(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            showMossHills = true,
            mossHeight = 18.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 26.dp)
            ) {
                Text(
                    text = stringResource(R.string.overlay_permission_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = RetroTextCream
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.overlay_permission_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RetroTextWarm
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onCancelClick,
                        modifier = Modifier.testTag("overlay_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_permission_cancel),
                            color = RetroTextWarm
                        )
                    }
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    PixelSurfaceBox(
                        modifier = Modifier
                            .height(44.dp)
                            .clickable(role = Role.Button, onClick = onGrantClick)
                            .testTag("overlay_grant_button"),
                        fillTop = RetroAmberFillTop,
                        fillBottom = RetroAmberFillBottom,
                        borderTopColor = RetroGoldCream,
                        borderBottomColor = RetroAmberBright,
                        borderWidth = 1.5.dp,
                        stepSize = 2.dp,
                        cornerSteps = 2,
                        bottomLipColor = RetroGoldLip
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_permission_cta),
                            style = MaterialTheme.typography.labelLarge,
                            color = RetroVoid,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSettingsPrefsDialog(
    preferences: SnapEdgePreferences,
    onToggleFloating: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onCreateSession: (String) -> Unit,
    onSelectFormat: (com.example.data.CaptureFormat) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenGoogleFiles: (SnapEdgeSettings) -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    val settings by preferences.settingsFlow.collectAsState(initial = SnapEdgeSettings())
    val isActive by ServiceRuntimeState.isFloatingActive.collectAsState()
    val statusBanner by ServiceRuntimeState.statusBanner.collectAsState()
    var isEditingSession by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            LongPressControlCard(
                settings = settings,
                statusMessage = statusBanner,
                isEditingSession = isEditingSession,
                onStartEditingSession = { isEditingSession = true },
                onCancelEditingSession = { isEditingSession = false },
                onConfirmNewSession = { name ->
                    isEditingSession = false
                    onCreateSession(name)
                },
                onSelectFormat = onSelectFormat,
                onOpenGallery = onOpenGallery,
                onPickFolder = onPickFolder,
                onOpenGoogleFiles = { onOpenGoogleFiles(settings) },
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(12.dp))
            PixelSurfaceBox(
                modifier = Modifier
                    .width(324.dp)
                    .height(50.dp)
                    .clickable(role = Role.Button) { onToggleFloating(isActive) }
                    .testTag("qs_prefs_toggle_button"),
                fillTop = if (isActive) RetroButtonBg else RetroAmberFillTop,
                fillBottom = if (isActive) RetroButtonDark else RetroAmberFillBottom,
                borderTopColor = RetroGoldCream,
                borderBottomColor = if (isActive) RetroGoldDeep else RetroAmberBright,
                borderWidth = 1.6.dp,
                stepSize = 2.dp,
                cornerSteps = 2,
                bottomLipColor = RetroGoldLip
            ) {
                Text(
                    text = if (isActive) {
                        stringResource(R.string.qs_prefs_disable)
                    } else {
                        stringResource(R.string.qs_prefs_enable)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isActive) RetroTextCream else RetroVoid,
                    modifier = Modifier.padding(bottom = 1.5.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val appInfoCd = stringResource(R.string.cd_open_app_info)
            PixelSurfaceBox(
                modifier = Modifier
                    .width(324.dp)
                    .clickable(role = Role.Button, onClick = onOpenAppInfo)
                    .semantics { contentDescription = appInfoCd }
                    .testTag("qs_prefs_app_info_card"),
                fillTop = RetroCardBg,
                fillBottom = RetroVoid,
                borderTopColor = RetroGoldCream,
                borderBottomColor = RetroGoldDeep,
                borderWidth = 1.6.dp,
                stepSize = 2.2.dp,
                cornerSteps = 2,
                bottomLipColor = RetroGoldLip,
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PixelSurfaceBox(
                        modifier = Modifier.size(40.dp),
                        fillTop = RetroButtonBg,
                        fillBottom = RetroButtonDark,
                        borderTopColor = RetroAmberBright,
                        borderBottomColor = RetroGoldMid,
                        borderWidth = 1.4.dp,
                        stepSize = 1.8.dp,
                        cornerSteps = 2
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = RetroGoldCream,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.qs_prefs_app_info_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = RetroTextCream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.qs_prefs_app_info_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = RetroTextWarm,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    PixelSurfaceBox(
                        modifier = Modifier.size(32.dp),
                        fillTop = RetroButtonBg,
                        fillBottom = RetroVoid,
                        borderTopColor = RetroGoldInner,
                        borderBottomColor = RetroGoldInner,
                        borderWidth = 1.2.dp,
                        stepSize = 1.5.dp,
                        cornerSteps = 1
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = RetroAmberBright,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
