package com.example.annotation

import android.content.SharedPreferences
import android.graphics.Color
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Fallback ink RGB for preset defaults. The selected toolbar ink color replaces RGB at use time,
 * while per-brush alpha (including Highlighter translucency) remains intact.
 */
const val HARDCODED_INK_RGB: Int = 0x001E5BFF
const val HARDCODED_INK_COLOR: Int = (0xFF shl 24) or HARDCODED_INK_RGB
val DEFAULT_INK_COLOR_RECENTS = listOf(
    0xFF141318.toInt(),
    0xFF6D2944.toInt(),
    0xFFFFC233.toInt(),
    0xFFF04C91.toInt(),
    0xFFF5F1E8.toInt(),
    0xFF9B70F4.toInt(),
    0xFF48D8D2.toInt(),
    0xFF11C987.toInt()
)

fun applyHardcodedInkRgb(colorInt: Int): Int {
    val alpha = Color.alpha(colorInt)
    return (alpha shl 24) or HARDCODED_INK_RGB
}

fun colorWithAlpha(rgbColor: Int, alphaFraction: Float): Int {
    val a = (alphaFraction.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(12, 255)
    return (a shl 24) or (rgbColor and 0x00FFFFFF)
}

enum class AnnotationTool {
    PEN,
    SPEED,
    TAPER,
    TAPE,
    ERASER,
    LASER,
    SHAPE,
    LASSO,
    FILL,
    PAN
}

enum class AnnotationToolDialogType {
    MORE_TOOLS,
    TIMER,
    COUNTDOWN,
    SPEED,
    TAPER,
    TAPE,
    COLOR_PICKER,
    PEN_BRUSH,
    ERASER,
    LASER,
    SHAPES,
    LASSO,
    TEXT,
    STICKY_EDIT,
    INSERT,
    STICKERS,
    FILL,
    ZOOM,
    PRESSURE,
    GESTURES,
    CLEAR_ALL
}

data class InkPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 0.5f,
    val elapsedMillis: Long = 0L
)

data class InkStroke(
    val id: String = UUID.randomUUID().toString(),
    val brush: String,
    val width: Float,
    val color: Int,
    val points: List<InkPoint>,
    val engine: String = JetpackInkEngine.FORMAT,
    val filled: Boolean = false,
    val fillColor: Int? = null,
    val lineStyle: String = "solid",
    val texture: Float = 0.65f,
    val grain: Float = 1f,
    val angle: Float = 0f,
    val variant: String = "",
    val neon: Boolean = false,
    val neonStrength: Float = 0.6f,
    val speedStrength: Float = 0f,
    val speedEnabled: Boolean = false,
    val speedSmoothing: Float = 25f,
    val speedTop: Float = 0.6f,
    val pressureEnabled: Boolean = true,
    val pressureMinFactor: Float = 0.35f,
    val taperEnabled: Boolean = false,
    val taperMinFactor: Float = 0.5f,
    val creationOrder: Long = 0L
)

enum class TapeMode { STRAIGHT, RECTANGLE, FREEHAND }
enum class TapePattern { SOLID, STRIPES, DOTS, GRID }

data class InkTapeStyle(
    val mode: TapeMode = TapeMode.STRAIGHT,
    val pattern: TapePattern = TapePattern.STRIPES,
    val widthDp: Float = 28f,
    val color: Int = 0xFFFFD66B.toInt()
)

data class InkTape(
    val id: String = UUID.randomUUID().toString(),
    val points: List<InkPoint>,
    val style: InkTapeStyle,
    val peeled: Boolean = false,
    val creationOrder: Long = 0L
)

data class InkText(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val x: Float = 0.12f,
    val y: Float = 0.25f,
    val size: Float = 22f,
    val color: Int = HARDCODED_INK_COLOR,
    val font: String = "Sans",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val alignment: String = "Start",
    val lineSpacing: Float = 1f,
    val kind: String = "plain", // "plain" or "timestamp"
    val boxWidth: Float = 0.45f,
    val rotation: Float = 0f,
    val flipX: Boolean = false,
    val flipY: Boolean = false
)

data class InkImage(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val x: Float = 0.25f,
    val y: Float = 0.28f,
    val width: Float = 0.36f,
    val height: Float = 0.24f,
    val rotation: Float = 0f,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val isSticker: Boolean = false,
    val stickerEmoji: String = ""
)

data class InkBlock(
    val id: String = UUID.randomUUID().toString(),
    val kind: String = STICKY,
    val x: Float = 0.22f,
    val y: Float = 0.26f,
    val width: Float = 0.42f,
    val height: Float = 0.24f,
    val fill: Int = StickyColors.first(),
    val text: String = "",
    val textSize: Float = 16f,
    val textColor: Int = StickyInk
) {
    companion object {
        const val STICKY = "sticky"
    }
}

data class AnnotationSnapshot(
    val strokes: List<InkStroke> = emptyList(),
    val texts: List<InkText> = emptyList(),
    val images: List<InkImage> = emptyList(),
    val blocks: List<InkBlock> = emptyList(),
    val tapes: List<InkTape> = emptyList()
)

data class ScreenColorSamplingCallbacks(
    val onPreview: (Int) -> Unit,
    val onSet: () -> Unit,
    val onCancel: () -> Unit,
    val onError: () -> Unit
)

data class BrushStyle(
    val name: String,
    val width: Float,
    val color: Int,
    val eraser: Boolean = false,
    val sensitivity: Float = 0.5f,
    val presetId: String = name,
    val label: String = name,
    val texture: Float = 0.65f,
    val grain: Float = 1f,
    val angle: Float = 0f,
    val variant: String = "",
    val neon: Boolean = false,
    val neonStrength: Float = 0.6f,
    val scale: Boolean = true,
    val speedStrength: Float = 0f,
    val speedConfigured: Boolean = false,
    val speedSmoothing: Float = 25f,
    val speedTop: Float = 0.6f,
    val effectSpeedEnabled: Boolean = false,
    val speedPressureEnabled: Boolean = true,
    val speedPressureMinFactor: Float = 0.35f,
    val taperPressureEnabled: Boolean = true,
    val taperPressureMinFactor: Float = 0.45f,
    val effectPressureEnabled: Boolean = true,
    val effectPressureMinFactor: Float = 0.35f,
    val taperEnabled: Boolean = false,
    val taperMinFactor: Float = 0.5f
) {
    fun widthAtZoom(zoom: Float): Float =
        if (name == "Pen" && !scale) width / zoom.coerceAtLeast(0.1f) else width
}

data class PressureProfile(val name: String, val threshold: Float)

val pressureProfiles = listOf(
    PressureProfile("Soft", 0.03f),
    PressureProfile("Balanced", 0.08f),
    PressureProfile("Firm", 0.16f)
)

enum class CurveChannel(val key: String, val label: String) {
    Pressure("pressure", "Pressure"),
    Velocity("velocity", "Velocity"),
    Tilt("tilt", "Tilt")
}

enum class CurvePreset(val label: String, val points: List<Offset>) {
    Linear("Linear", listOf(Offset(0f, 0f), Offset(0.5f, 0.5f), Offset(1f, 1f))),
    Exponential("Exponential", listOf(Offset(0f, 0f), Offset(0.66f, 0.33f), Offset(1f, 1f))),
    Logarithmic("Logarithmic", listOf(Offset(0f, 0f), Offset(0.33f, 0.66f), Offset(1f, 1f))),
    SCurve("S-curve", listOf(Offset(0f, 0f), Offset(0.3f, 0.12f), Offset(0.7f, 0.88f), Offset(1f, 1f))),
    InverseS("Inverse S", listOf(Offset(0f, 0f), Offset(0.25f, 0.42f), Offset(0.75f, 0.58f), Offset(1f, 1f))),
    Custom("Custom", emptyList())
}

/**
 * Exact Folio monotone cubic (Fritsch-Carlson) spline through sorted control points.
 * Tangents are precomputed so [value] is allocation-free on the input path.
 */
class ResponseCurve(val preset: CurvePreset, points: List<Offset>) {
    val points: List<Offset> = sanitize(points)
    private val xs = FloatArray(this.points.size) { this.points[it].x }
    private val ys = FloatArray(this.points.size) { this.points[it].y }
    private val ms = FloatArray(this.points.size)

    init {
        val n = xs.size
        val d = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
        if (n == 2) {
            ms[0] = d[0]
            ms[1] = d[0]
        } else {
            for (i in 1 until n - 1) {
                val h0 = xs[i] - xs[i - 1]
                val h1 = xs[i + 1] - xs[i]
                ms[i] = if (d[i - 1] * d[i] <= 0f) 0f
                else 3f * (h0 + h1) / ((2f * h1 + h0) / d[i - 1] + (h1 + 2f * h0) / d[i])
            }
            ms[0] = endTangent(xs[1] - xs[0], xs[2] - xs[1], d[0], d[1])
            ms[n - 1] = endTangent(xs[n - 1] - xs[n - 2], xs[n - 2] - xs[n - 3], d[n - 2], d[n - 3])
        }
        for (i in 0 until n - 1) {
            if (d[i] == 0f) {
                ms[i] = 0f
                ms[i + 1] = 0f
                continue
            }
            val a = ms[i] / d[i]
            val b = ms[i + 1] / d[i]
            val s = a * a + b * b
            if (s > 9f) {
                val t = 3f / sqrt(s)
                ms[i] = t * a * d[i]
                ms[i + 1] = t * b * d[i]
            }
        }
    }

    fun value(input: Float): Float {
        val x = if (input.isNaN()) 0f else input.coerceIn(0f, 1f)
        var i = 0
        while (i < xs.size - 2 && x > xs[i + 1]) i++
        val h = xs[i + 1] - xs[i]
        val t = ((x - xs[i]) / h).coerceIn(0f, 1f)
        val t2 = t * t
        val t3 = t2 * t
        return ((2f * t3 - 3f * t2 + 1f) * ys[i] +
            (t3 - 2f * t2 + t) * h * ms[i] +
            (-2f * t3 + 3f * t2) * ys[i + 1] +
            (t3 - t2) * h * ms[i + 1]).coerceIn(0f, 1f)
    }

    fun withPoints(points: List<Offset>) = ResponseCurve(CurvePreset.Custom, points)
    fun encode(): String = points.joinToString(";") { "${it.x},${it.y}" }
    override fun equals(other: Any?) = other is ResponseCurve && other.preset == preset && other.points == points
    override fun hashCode() = preset.hashCode() * 31 + points.hashCode()

    companion object {
        fun of(preset: CurvePreset) = ResponseCurve(preset, preset.points)

        fun decode(preset: String?, points: String?): ResponseCurve? {
            val kind = CurvePreset.entries.firstOrNull { it.name == preset } ?: return null
            val parsed = points?.split(';')?.mapNotNull { pair ->
                val parts = pair.split(',')
                val x = parts.getOrNull(0)?.toFloatOrNull()
                val y = parts.getOrNull(1)?.toFloatOrNull()
                if (x != null && y != null && x.isFinite() && y.isFinite()) Offset(x, y) else null
            }.orEmpty()
            return if (parsed.size >= 2) ResponseCurve(kind, parsed)
            else if (kind != CurvePreset.Custom) of(kind) else null
        }

        private fun endTangent(h0: Float, h1: Float, d0: Float, d1: Float): Float {
            val m = ((2f * h0 + h1) * d0 - h0 * d1) / (h0 + h1)
            return when {
                m * d0 <= 0f -> 0f
                d0 * d1 <= 0f && abs(m) > 3f * abs(d0) -> 3f * d0
                else -> m
            }
        }

        private fun sanitize(points: List<Offset>): List<Offset> {
            val sorted = points.filter { it.x.isFinite() && it.y.isFinite() }.sortedBy { it.x }
            if (sorted.size < 2) return CurvePreset.Linear.points
            val out = ArrayList<Offset>(sorted.size)
            sorted.forEachIndexed { index, p ->
                val x = when (index) {
                    0 -> 0f
                    sorted.lastIndex -> 1f
                    else -> p.x.coerceIn(0.01f, 0.99f)
                }
                if (out.isNotEmpty() && x - out.last().x < 0.005f) return@forEachIndexed
                out += Offset(x, p.y.coerceIn(out.lastOrNull()?.y ?: 0f, 1f))
            }
            if (out.last().x < 1f) out[out.lastIndex] = Offset(1f, out.last().y)
            return if (out.size < 2) CurvePreset.Linear.points else out
        }
    }
}

val defaultPressureCurve = ResponseCurve.of(CurvePreset.Exponential)
val defaultVelocityCurve = ResponseCurve.of(CurvePreset.Linear)
val defaultTiltCurve = ResponseCurve.of(CurvePreset.Logarithmic)

fun curveScale(input: Float, curve: ResponseCurve): Float {
    val x = input.coerceIn(0f, 1f)
    if (x < 0.015f) return 1f
    return (curve.value(x) / x).coerceIn(0.2f, 2.5f)
}

fun penPressure(raw: Float, threshold: Float, curve: ResponseCurve?): Float {
    if (!raw.isFinite()) return 0f
    val normalized = ((raw.coerceIn(0f, 1f) - threshold) / maxOf(0.0001f, 1f - threshold)).coerceIn(0f, 1f)
    return curve?.value(normalized) ?: normalized
}

fun sensitivityCurve(pressure: Float, sensitivity: Float): Float =
    Math.pow(pressure.coerceIn(0f, 1f).toDouble(), 1.8 - sensitivity.coerceIn(0f, 1f) * 1.6).toFloat()

fun BrushStyle.mapPressure(pressure: Float): Float =
    if (!eraser) sensitivityCurve(pressure, sensitivity) else pressure.coerceIn(0f, 1f)

enum class ShapeKind(val label: String, val closed: Boolean = true) {
    Line("Line", false), WavyLine("Wavy line", false), Curve("Curve", false), Arrow("Arrow", false), DoubleArrow("Double arrow", false),
    Rectangle("Rectangle"), RoundedRectangle("Rounded rectangle"), Square("Square"), Parallelogram("Parallelogram"), Trapezoid("Trapezoid"),
    Triangle("Triangle"), RightTriangle("Right triangle"), Diamond("Diamond"), Pentagon("Pentagon"), Hexagon("Hexagon"),
    Ellipse("Ellipse"), Circle("Circle"), Star("Star"), Cross("Cross"),
    Cube("Cube"), Cuboid("Cuboid"), Pyramid("Pyramid"),
    Cone("Cone"), Cylinder("Cylinder"), Sphere("Sphere"),
    Capsule("Terminator"), Octagon("Octagon"), Heart("Heart"), Cloud("Cloud"), Pie("Pie"), Crescent("Crescent"), Arc("Arc", false),
    PredefinedProcess("Predefined process", false), InternalStorage("Internal storage", false), Document("Document"), ManualInput("Manual input"),
    ManualOperation("Manual operation"), OffPage("Off-page connector"), Delay("Delay"), Display("Display"),
    SummingJunction("Summing junction", false), OrJunction("Or junction", false), Merge("Merge"),
    FlowPreparation("Preparation"), MultiDocument("Multiple documents"), FlowDatabase("Database"), DirectAccessStorage("Direct access storage"),
    StoredData("Stored data"), FlowSort("Sort"),
    BlockRight("Right arrow"), BlockLeft("Left arrow"), BlockUp("Up arrow"), BlockDown("Down arrow"), BlockLeftRight("Left-right arrow"),
    BlockUpDown("Up-down arrow"), BlockFourWay("Four-way arrow"), Chevron("Chevron"), HomePlate("Pentagon arrow"),
    CalloutRect("Speech bubble"), CalloutRounded("Rounded speech bubble"), CalloutOval("Oval speech bubble"), Starburst("Starburst"),
    Ring("Ring"), FreePolygon("Free polygon"),
    BentArrow("Bent arrow"), UTurnArrow("U-turn arrow"), NotchedRightArrow("Notched right arrow"),
    CurvedRightArrow("Curved right arrow"), CurvedLeftArrow("Curved left arrow"), CircularArrow("Circular arrow"),
    StripedRightArrow("Striped right arrow"), BentUpArrow("Bent-up arrow"), LeftUpArrow("Left-up arrow"),
    ThoughtBubble("Thought bubble"), LineCallout("Line callout"),
    Hemisphere("Hemisphere"), TriPrism("Triangular prism"), Frustum("Frustum"), Axes2D("Axes", false), Axes3D("3D axes", false),
    NumberGrid("Number grid", false), Angle("Angle", false), RightAngle("Right angle", false), Brace("Curly brace", false), Bracket("Bracket", false), Paren("Parenthesis", false),
    Tetrahedron("Tetrahedron"), HexagonalPrism("Hexagonal prism"), NumberLine("Number line", false),
    ElbowLine("Elbow connector", false), ElbowArrow("Elbow arrow connector", false), ElbowDouble("Elbow double arrow connector", false),
    SCurve("Curved connector", false), SCurveArrow("Curved arrow connector", false), SCurveDouble("Curved double arrow connector", false),
    RoundedConnector("Rounded connector", false), RoundedArrowConnector("Rounded arrow connector", false), RoundedDoubleArrowConnector("Rounded double arrow connector", false),
    Inheritance("Inheritance", false), Aggregation("Aggregation", false), Composition("Composition", false),
    Realization("Realization", false), Dependency("Dependency", false),
    UmlAssociationElbow("Association elbow", false), UmlInheritanceElbow("Inheritance elbow", false),
    UmlRealizationElbow("Realization elbow", false), UmlDependencyElbow("Dependency elbow", false),
    UmlAggregationElbow("Aggregation elbow", false), UmlCompositionElbow("Composition elbow", false)
}

enum class ShapeLineStyle(val label: String) {
    Solid("Solid"),
    Dotted("Dotted"),
    Dashed("Dashed"),
    DashDot("Dash dot")
}

enum class LassoKind(val label: String) {
    Smart("Smart"),
    Freeform("Freehand"),
    Rectangle("Rectangle")
}

enum class EraserMode(val label: String) {
    Pixel("Pixel Eraser"),
    Stroke("Stroke Eraser"),
    Lasso("Lasso Eraser")
}

enum class LaserMode {
    Line,
    Dot,
    Dashed
}

val LaserColors = listOf(0xFFFF2D2D, 0xFFFF7A00, 0xFF1EE61E, 0xFF1E5BFF, 0xFFB01EFF, 0xFFFF1E9E).map { it.toInt() }
val LaserFadeSeconds = listOf(0.5f, 1f, 2f, 4f)
const val LASER_FADE_OUT_MS = 350f

class LaserMark(val colorInt: Int, val mode: LaserMode) {
    val points = mutableListOf<Offset>()
}

internal fun laserAlphaForIdleTime(
    idleMillis: Long,
    idleDelayMillis: Long,
    fadeDurationMillis: Long,
    active: Boolean
): Float {
    if (active || idleMillis < idleDelayMillis) return 1f
    if (fadeDurationMillis <= 0L) return 0f
    return (1f - (idleMillis - idleDelayMillis).toFloat() / fadeDurationMillis)
        .coerceIn(0f, 1f)
}

val StickyColors = listOf(
    0xFFFDDC8C.toInt(),
    0xFFA8D8FF.toInt(),
    0xFFFFA6D2.toInt(),
    0xFFB6EBB0.toInt(),
    0xFFD9C7FF.toInt(),
    0xFFFFC9A0.toInt(),
    0xFF9FE3D9.toInt(),
    0xFFE6E6E1.toInt()
)
const val StickyInk = 0xFF3A3326.toInt()

fun newSticky(
    x: Float,
    y: Float,
    width: Float = 0.40f,
    height: Float = 0.22f,
    color: Int = StickyColors.first()
) = InkBlock(
    kind = InkBlock.STICKY,
    x = x,
    y = y,
    width = width,
    height = height,
    fill = color,
    textSize = 16f,
    textColor = StickyInk
)

val StickerCategories: List<Pair<String, List<String>>> = listOf(
    "😀" to "😀😃😄😁😆😅😂🤣😊😇🙂😉😍🥰😘😋😎🤓🤔😴🥳😭😡🤯😱🤗🙄😬🤩".chunkedEmoji(),
    "🐶" to "🐶🐱🐭🐹🐰🦊🐻🐼🐨🐯🦁🐮🐷🐸🐵🐔🐧🐦🦉🦄🐝🦋🐢🐙🐬🐳🦒🐾".chunkedEmoji(),
    "🍎" to "🍎🍊🍋🍌🍉🍇🍓🍒🥑🍕🍔🍟🌮🍣🍦🍩🍪🎂☕🍵🥤🍷".chunkedEmoji(),
    "📚" to "📚📖✏️🖊️📝📎📌✂️📏🧮💡🔬🔭🧪🎒🎓🏆🥇⏰📅💻📱🎧🎨🎸🎯".chunkedEmoji(),
    "⭐" to "⭐🌟✨💫🔥💥💯✅❌❗❓💬💭🚀🌈☀️🌙⚡❄️🌸🌻🍀❤️🧡💛💚💙💜🖤👍👏🙌".chunkedEmoji()
)

private fun String.chunkedEmoji(): List<String> {
    val result = mutableListOf<String>()
    var i = 0
    while (i < length) {
        var end = i + Character.charCount(codePointAt(i))
        while (end < length && (codePointAt(end) == 0xFE0F || codePointAt(end) == 0x200D)) {
            end += Character.charCount(codePointAt(end))
        }
        result += substring(i, end)
        i = end
    }
    return result
}

enum class PenClickAction(val key: String, val label: String) {
    None("none", "None"),
    SwitchEraser("switch-eraser", "Switch Eraser"),
    PreviousTool("previous-tool", "Previous Tool"),
    Lasso("lasso", "Lasso"),
    Undo("undo", "Undo"),
    Redo("redo", "Redo"),
    PenPicker("pen-picker", "Pen / Brush");

    companion object {
        fun of(key: String?, default: PenClickAction) = entries.firstOrNull { it.key == key } ?: default
    }
}

enum class PenHoldAction(val key: String, val label: String) {
    None("none", "None"),
    Erase("erase", "Erase"),
    Lasso("lasso", "Lasso");

    companion object {
        fun of(key: String?, default: PenHoldAction) = entries.firstOrNull { it.key == key } ?: default
    }
}

data class PenButtonSettings(
    val primaryClick: PenClickAction = PenClickAction.SwitchEraser,
    val secondaryClick: PenClickAction = PenClickAction.None,
    val hold: PenHoldAction = PenHoldAction.Erase
) {
    fun save(preferences: SharedPreferences) {
        preferences.edit()
            .putString(PRIMARY, primaryClick.key)
            .putString(SECONDARY, secondaryClick.key)
            .putString(HOLD, hold.key)
            .apply()
    }

    companion object {
        private const val PRIMARY = "penButtonPrimary"
        private const val SECONDARY = "penButtonSecondary"
        private const val HOLD = "penButtonHold"
        const val CLICK_MS = 400L

        fun read(preferences: SharedPreferences): PenButtonSettings {
            val defaults = PenButtonSettings()
            return PenButtonSettings(
                primaryClick = PenClickAction.of(preferences.getString(PRIMARY, null), defaults.primaryClick),
                secondaryClick = PenClickAction.of(preferences.getString(SECONDARY, null), defaults.secondaryClick),
                hold = PenHoldAction.of(preferences.getString(HOLD, null), defaults.hold)
            )
        }
    }
}

class PenButtonTracker {
    private var buttons = 0
    private var pressedAt = 0L
    private var held = false

    fun update(event: MotionEvent, settings: PenButtonSettings): PenClickAction? {
        val now = event.buttonState and STYLUS_BUTTONS
        val pressed = now and buttons.inv()
        val released = buttons and now.inv()
        var click: PenClickAction? = null
        if (pressed != 0 && buttons == 0) {
            pressedAt = event.eventTime
            held = false
        }
        if (released != 0 && now == 0 && !held && event.eventTime - pressedAt < PenButtonSettings.CLICK_MS) {
            click = (if (released and MotionEvent.BUTTON_STYLUS_PRIMARY != 0) settings.primaryClick else settings.secondaryClick)
                .takeIf { it != PenClickAction.None }
        }
        buttons = now
        return click
    }

    fun holdAt(event: MotionEvent, settings: PenButtonSettings): PenHoldAction {
        if (event.buttonState and STYLUS_BUTTONS == 0 || settings.hold == PenHoldAction.None) return PenHoldAction.None
        held = true
        return settings.hold
    }

    private companion object {
        const val STYLUS_BUTTONS = MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_STYLUS_SECONDARY
    }
}
