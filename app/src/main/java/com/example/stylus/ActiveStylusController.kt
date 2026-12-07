package com.example.stylus

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.roundToInt

enum class StylusPhase {
    UNAVAILABLE,
    READY,
    HOVERING,
    TOUCHING,
    ERASER,
    BUTTON_PRESSED
}

data class ActiveStylusState(
    val isHardwareDetected: Boolean = false,
    val deviceName: String? = null,
    val isBluetoothStylus: Boolean = false,
    val supportsHover: Boolean = false,
    val supportsPressure: Boolean = false,
    val supportsTilt: Boolean = false,
    val batteryPercent: Int? = null,
    val phase: StylusPhase = StylusPhase.UNAVAILABLE,
    val pointerX: Float = -1f,
    val pointerY: Float = -1f,
    val pressure: Float = 0f,
    val tiltDegrees: Int = 0,
    val orientationDegrees: Int = 0,
    val hoverDistance: Float = 0f,
    val primaryButtonDown: Boolean = false,
    val secondaryButtonDown: Boolean = false,
    val lastEventTimestampMs: Long = 0L
) {
    val isPointerActive: Boolean
        get() = pointerX >= 0f && pointerY >= 0f && (
            phase == StylusPhase.HOVERING ||
                phase == StylusPhase.TOUCHING ||
                phase == StylusPhase.ERASER ||
                phase == StylusPhase.BUTTON_PRESSED
            )

    val statusShortLabel: String
        get() = when (phase) {
            StylusPhase.HOVERING -> "HOVER"
            StylusPhase.ERASER -> "ERASER"
            StylusPhase.BUTTON_PRESSED -> if (secondaryButtonDown) "BTN 2" else "BTN 1"
            StylusPhase.TOUCHING -> {
                val pct = (pressure * 100f).roundToInt().coerceIn(0, 100)
                if (pct in 1..99) "P $pct%" else "ACTIVE"
            }
            StylusPhase.READY -> {
                if (batteryPercent != null) "RDY $batteryPercent%" else "READY"
            }
            StylusPhase.UNAVAILABLE -> "NO PEN"
        }
}

/**
 * 100% real Android Active Stylus hardware & MotionEvent controller.
 * Monitors InputManager for physical/EMR/USI/Bluetooth stylus devices and processes
 * live hover, contact, pressure, tilt, orientation, eraser-tip, and barrel button events.
 */
class ActiveStylusController(context: Context) {

    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(ActiveStylusState())
    val state: StateFlow<ActiveStylusState> = _state.asStateFlow()

    private var isRegistered = false
    private var observedRealStylusEvent = false

    private val staleHoverCleanupRunnable = Runnable {
        val current = _state.value
        if (current.phase == StylusPhase.HOVERING || current.phase == StylusPhase.BUTTON_PRESSED) {
            _state.value = current.copy(
                phase = if (current.isHardwareDetected) StylusPhase.READY else StylusPhase.UNAVAILABLE,
                pointerX = -1f,
                pointerY = -1f,
                pressure = 0f,
                hoverDistance = 0f,
                primaryButtonDown = false,
                secondaryButtonDown = false
            )
        }
    }

    private val deviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            refreshHardwareStatus()
        }

        override fun onInputDeviceRemoved(deviceId: Int) {
            refreshHardwareStatus()
        }

        override fun onInputDeviceChanged(deviceId: Int) {
            refreshHardwareStatus()
        }
    }

    fun start() {
        if (isRegistered) return
        isRegistered = true
        inputManager.registerInputDeviceListener(deviceListener, mainHandler)
        refreshHardwareStatus()
    }

    fun stop() {
        if (!isRegistered) return
        isRegistered = false
        mainHandler.removeCallbacks(staleHoverCleanupRunnable)
        runCatching { inputManager.unregisterInputDeviceListener(deviceListener) }
    }

    fun refreshHardwareStatus() {
        var foundStylus = observedRealStylusEvent
        var bestName: String? = _state.value.deviceName
        var isBt = false
        var hasHover = _state.value.supportsHover
        var hasPressure = _state.value.supportsPressure
        var hasTilt = _state.value.supportsTilt
        var batteryPct: Int? = null

        val ids = runCatching { inputManager.inputDeviceIds }.getOrDefault(IntArray(0))
        for (id in ids) {
            val device = runCatching { inputManager.getInputDevice(id) }.getOrNull() ?: continue
            val isStdStylus = device.supportsSource(InputDevice.SOURCE_STYLUS)
            val isBtStylus = device.supportsSource(InputDevice.SOURCE_BLUETOOTH_STYLUS)
            if (!isStdStylus && !isBtStylus) continue

            foundStylus = true
            if (isBtStylus) isBt = true
            if (bestName == null || isBtStylus) {
                bestName = device.name
            }

            if (device.getMotionRange(MotionEvent.AXIS_DISTANCE, InputDevice.SOURCE_STYLUS) != null ||
                device.getMotionRange(MotionEvent.AXIS_DISTANCE) != null
            ) {
                hasHover = true
            }
            if (device.getMotionRange(MotionEvent.AXIS_PRESSURE, InputDevice.SOURCE_STYLUS) != null ||
                device.getMotionRange(MotionEvent.AXIS_PRESSURE) != null
            ) {
                hasPressure = true
            }
            if (device.getMotionRange(MotionEvent.AXIS_TILT, InputDevice.SOURCE_STYLUS) != null ||
                device.getMotionRange(MotionEvent.AXIS_TILT) != null
            ) {
                hasTilt = true
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val battery = runCatching { device.batteryState }.getOrNull()
                if (battery != null && battery.isPresent && battery.capacity >= 0f) {
                    batteryPct = (battery.capacity * 100f).roundToInt().coerceIn(0, 100)
                }
            }
        }

        val current = _state.value
        val nextPhase = when {
            !foundStylus -> StylusPhase.UNAVAILABLE
            current.phase == StylusPhase.UNAVAILABLE -> StylusPhase.READY
            else -> current.phase
        }

        _state.value = current.copy(
            isHardwareDetected = foundStylus,
            deviceName = bestName,
            isBluetoothStylus = isBt,
            supportsHover = hasHover,
            supportsPressure = hasPressure,
            supportsTilt = hasTilt,
            batteryPercent = batteryPct,
            phase = nextPhase
        )
    }

    /**
     * Processes raw Android touch & generic motion events (including ACTION_HOVER_ENTER/MOVE/EXIT).
     * Optional [coordOffsetX]/[coordOffsetY] convert global screen coordinates (from AccessibilityService)
     * into canvas window local coordinates so the reticle aligns sub-pixel accurately under the tip.
     * Returns true if this event came from an active stylus or stylus eraser.
     */
    fun onMotionEvent(
        event: MotionEvent,
        coordOffsetX: Float = 0f,
        coordOffsetY: Float = 0f
    ): Boolean {
        val pointerIndex = findStylusPointerIndex(event)
        if (pointerIndex < 0) return false

        observedRealStylusEvent = true
        val toolType = event.getToolType(pointerIndex)
        val isEraser = toolType == MotionEvent.TOOL_TYPE_ERASER
        val x = event.getX(pointerIndex) - coordOffsetX
        val y = event.getY(pointerIndex) - coordOffsetY
        val pressure = event.getPressure(pointerIndex).coerceIn(0f, 1.5f).coerceAtMost(1f)
        val tiltRad = event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex)
        val orientRad = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, pointerIndex)
        val distance = event.getAxisValue(MotionEvent.AXIS_DISTANCE, pointerIndex).coerceAtLeast(0f)

        val tiltDeg = ((tiltRad * 180.0 / PI).roundToInt()).coerceIn(0, 90)
        val orientDeg = ((orientRad * 180.0 / PI).roundToInt())

        val btnState = event.buttonState
        val primaryBtn = (btnState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
        val secondaryBtn = (btnState and MotionEvent.BUTTON_STYLUS_SECONDARY) != 0
        val anyBarrelBtn = primaryBtn || secondaryBtn

        val current = _state.value
        val deviceName = event.device?.name ?: current.deviceName
        var batteryPct = current.batteryPercent
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val b = runCatching { event.device?.batteryState }.getOrNull()
            if (b != null && b.isPresent && b.capacity >= 0f) {
                batteryPct = (b.capacity * 100f).roundToInt().coerceIn(0, 100)
            }
        }

        mainHandler.removeCallbacks(staleHoverCleanupRunnable)

        val action = event.actionMasked
        val nextState = when (action) {
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE -> {
                mainHandler.postDelayed(staleHoverCleanupRunnable, HOVER_STALE_TIMEOUT_MS)
                val phase = when {
                    isEraser -> StylusPhase.ERASER
                    anyBarrelBtn -> StylusPhase.BUTTON_PRESSED
                    else -> StylusPhase.HOVERING
                }
                current.copy(
                    isHardwareDetected = true,
                    deviceName = deviceName,
                    supportsHover = true,
                    supportsTilt = current.supportsTilt || tiltDeg > 0,
                    batteryPercent = batteryPct,
                    phase = phase,
                    pointerX = x,
                    pointerY = y,
                    pressure = 0f,
                    tiltDegrees = tiltDeg,
                    orientationDegrees = orientDeg,
                    hoverDistance = distance,
                    primaryButtonDown = primaryBtn,
                    secondaryButtonDown = secondaryBtn,
                    lastEventTimestampMs = event.eventTime
                )
            }

            MotionEvent.ACTION_HOVER_EXIT -> {
                // Keep READY cleanly when stylus lifts out of hover range
                current.copy(
                    isHardwareDetected = true,
                    deviceName = deviceName,
                    batteryPercent = batteryPct,
                    phase = StylusPhase.READY,
                    pointerX = -1f,
                    pointerY = -1f,
                    pressure = 0f,
                    hoverDistance = 0f,
                    primaryButtonDown = false,
                    secondaryButtonDown = false,
                    lastEventTimestampMs = event.eventTime
                )
            }

            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_MOVE -> {
                val phase = when {
                    isEraser -> StylusPhase.ERASER
                    anyBarrelBtn -> StylusPhase.BUTTON_PRESSED
                    else -> StylusPhase.TOUCHING
                }
                current.copy(
                    isHardwareDetected = true,
                    deviceName = deviceName,
                    supportsPressure = current.supportsPressure || (pressure > 0f && pressure < 1f),
                    supportsTilt = current.supportsTilt || tiltDeg > 0,
                    batteryPercent = batteryPct,
                    phase = phase,
                    pointerX = x,
                    pointerY = y,
                    pressure = pressure,
                    tiltDegrees = tiltDeg,
                    orientationDegrees = orientDeg,
                    hoverDistance = 0f,
                    primaryButtonDown = primaryBtn,
                    secondaryButtonDown = secondaryBtn,
                    lastEventTimestampMs = event.eventTime
                )
            }

            MotionEvent.ACTION_BUTTON_PRESS -> {
                mainHandler.postDelayed(staleHoverCleanupRunnable, HOVER_STALE_TIMEOUT_MS)
                current.copy(
                    isHardwareDetected = true,
                    deviceName = deviceName,
                    batteryPercent = batteryPct,
                    phase = StylusPhase.BUTTON_PRESSED,
                    pointerX = x,
                    pointerY = y,
                    tiltDegrees = tiltDeg,
                    orientationDegrees = orientDeg,
                    hoverDistance = distance,
                    primaryButtonDown = primaryBtn || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && event.actionButton == MotionEvent.BUTTON_STYLUS_PRIMARY),
                    secondaryButtonDown = secondaryBtn || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && event.actionButton == MotionEvent.BUTTON_STYLUS_SECONDARY),
                    lastEventTimestampMs = event.eventTime
                )
            }

            MotionEvent.ACTION_BUTTON_RELEASE,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_CANCEL -> {
                current.copy(
                    isHardwareDetected = true,
                    deviceName = deviceName,
                    batteryPercent = batteryPct,
                    phase = StylusPhase.READY,
                    pointerX = -1f,
                    pointerY = -1f,
                    pressure = 0f,
                    hoverDistance = 0f,
                    primaryButtonDown = false,
                    secondaryButtonDown = false,
                    lastEventTimestampMs = event.eventTime
                )
            }

            else -> current
        }

        _state.value = nextState
        return true
    }

    private fun findStylusPointerIndex(event: MotionEvent): Int =
        Companion.findStylusPointerIndex(event)

    companion object {
        private const val HOVER_STALE_TIMEOUT_MS = 1600L

        fun isActiveStylusEvent(event: MotionEvent): Boolean =
            findStylusPointerIndex(event) >= 0

        fun findStylusPointerIndex(event: MotionEvent): Int {
            val count = event.pointerCount
            for (i in 0 until count) {
                val type = event.getToolType(i)
                if (type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER) {
                    return i
                }
            }
            val src = event.source
            val isStylusSource = (src and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS ||
                (src and InputDevice.SOURCE_BLUETOOTH_STYLUS) == InputDevice.SOURCE_BLUETOOTH_STYLUS
            return if (isStylusSource && count > 0) 0 else -1
        }
    }
}
