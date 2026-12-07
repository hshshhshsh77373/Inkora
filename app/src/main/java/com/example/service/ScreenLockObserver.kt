package com.example.service

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Tracks device screen-off and keyguard lock/unlock transitions so floating overlays
 * never appear on the lock screen and automatically return once unlocked.
 */
class ScreenLockObserver(
    private val context: Context,
    private val onLockStateChanged: (isLocked: Boolean) -> Unit
) {
    private var isRegistered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onLockStateChanged(true)
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> onLockStateChanged(isDeviceLocked())
            }
        }
    }

    fun isDeviceLocked(): Boolean {
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            ?: return false
        return keyguardManager.isKeyguardLocked
    }

    fun register() {
        if (isRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        isRegistered = true
    }

    fun unregister() {
        if (!isRegistered) return
        runCatching { context.unregisterReceiver(receiver) }
        isRegistered = false
    }
}
