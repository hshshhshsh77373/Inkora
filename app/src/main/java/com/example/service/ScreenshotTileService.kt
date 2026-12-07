package com.example.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Environment
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.data.ServiceRuntimeState
import com.example.data.SnapEdgePreferences
import com.example.ui.TrampolineActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ScreenshotTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile
    private var allFilesPromptedCached = false

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTileVisuals()
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTileVisuals()
    }

    override fun onClick() {
        super.onClick()
        val isActive = ServiceRuntimeState.isFloatingActive.value

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val a11yService = SnapEdgeAccessibilityService.getInstance()
            val canProceedDirectly = isActive ||
                Environment.isExternalStorageManager() ||
                allFilesPromptedCached
            if (a11yService != null && canProceedDirectly) {
                val nextActive = !isActive
                a11yService.setFloatingEnabled(nextActive)
                refreshTileVisualsWithState(nextActive)
                return
            }
        }

        if (isActive) {
            val stopIntent = Intent(this, FloatingScreenshotService::class.java).apply {
                action = FloatingScreenshotService.ACTION_STOP
            }
            startService(stopIntent)
            ServiceRuntimeState.setFloatingActive(false)
            updateTileNow(isActive = false, sessionName = null)
        } else {
            val triggerEnable = {
                val intent = Intent(this, TrampolineActivity::class.java).apply {
                    action = TrampolineActivity.ACTION_ENABLE_FLOATING
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pendingIntent = PendingIntent.getActivity(
                        this,
                        REQ_CODE_TILE_ENABLE,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pendingIntent)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(intent)
                }
            }

            if (isLocked) {
                unlockAndRun { triggerEnable() }
            } else {
                triggerEnable()
            }
        }
    }

    private fun refreshTileVisuals() {
        refreshTileVisualsWithState(ServiceRuntimeState.isFloatingActive.value)
    }

    private fun refreshTileVisualsWithState(active: Boolean) {
        scope.launch {
            val snapshot = runCatching { SnapEdgePreferences(applicationContext).getSnapshot() }
                .getOrNull()
            allFilesPromptedCached = snapshot?.allFilesPrompted ?: false
            updateTileNow(
                isActive = active,
                sessionName = snapshot?.sessionName,
                shotCount = snapshot?.sessionShotCount ?: 0
            )
        }
    }

    private fun updateTileNow(isActive: Boolean, sessionName: String?, shotCount: Int = 0) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_snapedge)
        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

        val statusText = if (isActive) {
            if (!sessionName.isNullOrBlank()) {
                val countSuffix = if (shotCount > 0) " ($shotCount)" else ""
                "${getString(R.string.tile_status_enabled)} • $sessionName$countSuffix"
            } else {
                getString(R.string.tile_status_enabled)
            }
        } else {
            getString(R.string.tile_status_disabled)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = statusText
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = statusText
        }
        tile.contentDescription = "${getString(R.string.tile_label)}: $statusText"
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val REQ_CODE_TILE_ENABLE = 4101

        fun requestSync(context: Context) {
            runCatching {
                requestListeningState(
                    context,
                    ComponentName(context, ScreenshotTileService::class.java)
                )
            }
        }
    }
}
