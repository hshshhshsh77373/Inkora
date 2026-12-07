package com.example.annotation

import android.content.SharedPreferences
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

val defaultBrushes = listOf(
    BrushStyle("Pen", 2f, applyHardcodedInkRgb(Color.rgb(35, 41, 39))),
    BrushStyle("Pencil", 3f, applyHardcodedInkRgb(Color.rgb(75, 71, 66)), variant = "hb", texture = 0.72f),
    BrushStyle("Marker", 9f, applyHardcodedInkRgb(Color.argb(180, 52, 92, 145))),
    BrushStyle("Fountain pen", 4f, applyHardcodedInkRgb(Color.rgb(35, 41, 39)), angle = -35f),
    BrushStyle("Brush pen", 7f, applyHardcodedInkRgb(Color.rgb(35, 41, 39)), sensitivity = 0.65f),
    BrushStyle("Fineliner", 1.8f, applyHardcodedInkRgb(Color.rgb(35, 41, 39))),
    BrushStyle("Highlighter", 20f, applyHardcodedInkRgb(Color.argb(85, 234, 194, 67))),
    BrushStyle("Gel pen", 3.2f, applyHardcodedInkRgb(Color.rgb(0, 80, 160))),
    BrushStyle("Calligraphy", 8f, applyHardcodedInkRgb(Color.rgb(60, 40, 20)), angle = -35f),
    BrushStyle("Spray", 24f, applyHardcodedInkRgb(Color.argb(170, 52, 92, 145)), texture = 0.7f, grain = 0.7f),
    BrushStyle("Chalk", 14f, applyHardcodedInkRgb(Color.rgb(200, 200, 200)), texture = 0.85f, grain = 2f),
    BrushStyle("Paint brush", 10f, applyHardcodedInkRgb(Color.rgb(47, 93, 138)), texture = 0.15f, grain = 1f, sensitivity = 0.6f),
    BrushStyle("Eraser", 22f, Color.TRANSPARENT, eraser = true)
)

/**
 * Exact Folio BrushCatalog (all 12 brush types, 29 presets, width ranges, steps, pressure responsiveness, angle flags).
 * Preset alpha is retained while the active toolbar ink color supplies the rendered RGB.
 */
object BrushCatalog {
    const val DEFAULT_SPEED_STRENGTH = 0.8f

    val brushTypeOrder: List<String> = listOf(
        "Pen", "Pencil", "Marker", "Fountain pen", "Brush pen", "Fineliner",
        "Highlighter", "Gel pen", "Calligraphy", "Spray", "Chalk", "Paint brush"
    )

    val presets: List<BrushStyle> = listOf(
        BrushStyle("Pencil", 2f, applyHardcodedInkRgb(0xFF55514C.toInt()), label = "2H · Technical", variant = "2h", texture = 0.75f, sensitivity = 0.35f),
        BrushStyle("Pencil", 3f, applyHardcodedInkRgb(0xFF4B4742.toInt()), label = "HB · Everyday", variant = "hb", texture = 0.72f),
        BrushStyle("Pencil", 5f, applyHardcodedInkRgb(0xFF37332F.toInt()), label = "2B · Sketch", variant = "2b", texture = 0.58f, sensitivity = 0.6f),
        BrushStyle("Pencil", 9f, applyHardcodedInkRgb(0xFF292623.toInt()), label = "4B · Soft", variant = "4b", texture = 0.48f, grain = 1.2f, sensitivity = 0.65f),
        BrushStyle("Pencil", 16f, applyHardcodedInkRgb(0xFF25221F.toInt()), label = "6B · Shading", variant = "6b", texture = 0.4f, grain = 1.4f, sensitivity = 0.7f),
        BrushStyle("Pencil", 24f, applyHardcodedInkRgb(0xFF3C3732.toInt()), label = "Coarse graphite", variant = "coarse", texture = 0.9f, grain = 2.2f),
        BrushStyle("Pen", 2f, applyHardcodedInkRgb(0xFF232927.toInt()), label = "Ballpoint · Fine", variant = "ballpoint"),
        BrushStyle("Pen", 3.5f, applyHardcodedInkRgb(0xFF232927.toInt()), label = "Ballpoint · Medium", variant = "medium"),
        BrushStyle("Pen", 5f, applyHardcodedInkRgb(0xFF232927.toInt()), label = "Ballpoint · Bold", variant = "bold"),
        BrushStyle("Gel pen", 3f, applyHardcodedInkRgb(0xFF192A45.toInt()), label = "Gel · Smooth", variant = "gel"),
        BrushStyle("Gel pen", 4.5f, applyHardcodedInkRgb(0xFF192A45.toInt()), label = "Gel · Bold", variant = "bold"),
        BrushStyle("Fineliner", 1f, applyHardcodedInkRgb(0xFF252525.toInt()), label = "Fineliner · 1 px", variant = "fine"),
        BrushStyle("Fineliner", 2f, applyHardcodedInkRgb(0xFF252525.toInt()), label = "Fineliner · 2 px", variant = "medium"),
        BrushStyle("Fountain pen", 3f, applyHardcodedInkRgb(0xFF242629.toInt()), label = "Fountain · Fine", angle = -35f, variant = "fine"),
        BrushStyle("Fountain pen", 6f, applyHardcodedInkRgb(0xFF242629.toInt()), label = "Fountain · Broad", angle = -35f, variant = "broad"),
        BrushStyle("Calligraphy", 8f, applyHardcodedInkRgb(0xFF252525.toInt()), label = "Italic · 35°", angle = -35f, variant = "italic"),
        BrushStyle("Calligraphy", 14f, applyHardcodedInkRgb(0xFF252525.toInt()), label = "Broad edge · 45°", angle = -45f, variant = "broad"),
        BrushStyle("Brush pen", 8f, applyHardcodedInkRgb(0xFF252525.toInt()), label = "Brush · Lettering", variant = "lettering", sensitivity = 0.65f),
        BrushStyle("Brush pen", 12f, applyHardcodedInkRgb(0xFF252525.toInt()), label = "Brush · Bold", variant = "bold", sensitivity = 0.7f),
        BrushStyle("Marker", 10f, applyHardcodedInkRgb(0xCC345C91.toInt()), label = "Marker · Fine", variant = "fine"),
        BrushStyle("Marker", 22f, applyHardcodedInkRgb(0xAA345C91.toInt()), label = "Marker · Broad", variant = "broad"),
        BrushStyle("Highlighter", 20f, applyHardcodedInkRgb(0x55EAC243), label = "Highlighter · Text", variant = "text"),
        BrushStyle("Highlighter", 32f, applyHardcodedInkRgb(0x55EAC243), label = "Highlighter · Wide", variant = "wide"),
        BrushStyle("Chalk", 14f, applyHardcodedInkRgb(0xFF64605A.toInt()), label = "Chalk · Soft", texture = 0.85f, grain = 2f, variant = "soft"),
        BrushStyle("Chalk", 28f, applyHardcodedInkRgb(0xFF64605A.toInt()), label = "Chalk · Block", texture = 0.95f, grain = 3f, variant = "block"),
        BrushStyle("Paint brush", 10f, applyHardcodedInkRgb(0xFF2F5D8A.toInt()), label = "Round · Wet", texture = 0.15f, grain = 1f, variant = "round", sensitivity = 0.6f),
        BrushStyle("Paint brush", 18f, applyHardcodedInkRgb(0xFF8A4B2F.toInt()), label = "Dry brush", texture = 0.75f, grain = 1.6f, variant = "dry", sensitivity = 0.6f),
        BrushStyle("Spray", 24f, applyHardcodedInkRgb(0xAA345C91.toInt()), label = "Spray · Fine mist", texture = 0.7f, grain = 0.7f, variant = "mist"),
        BrushStyle("Spray", 36f, applyHardcodedInkRgb(0xAA345C91.toInt()), label = "Spray · Coarse", texture = 0.8f, grain = 1.7f, variant = "coarse")
    )

    fun widthRange(name: String): ClosedFloatingPointRange<Float> = when (name) {
        "Pen" -> 0.5f..6f
        "Gel pen" -> 1f..6f
        "Fineliner" -> 0.3f..4f
        "Fountain pen" -> 1f..10f
        "Calligraphy" -> 3f..24f
        "Brush pen" -> 2f..16f
        "Marker" -> 4f..30f
        "Highlighter" -> 10f..40f
        "Pencil" -> 1f..24f
        "Chalk" -> 6f..40f
        "Spray" -> 10f..48f
        "Paint brush" -> 3f..40f
        else -> 0.5f..64f
    }

    fun widthStep(name: String): Float = widthRange(name).let {
        if (it.endInclusive <= 10f) 0.1f else if (it.endInclusive <= 24f) 0.5f else 1f
    }

    fun pressureResponsive(name: String) = name !in setOf("Fineliner", "Marker", "Highlighter", "Gel pen")

    fun angled(name: String) = name in setOf("Calligraphy", "Fountain pen", "Pencil", "Chalk")

    fun clampWidth(style: BrushStyle) = style.copy(width = style.width.coerceIn(widthRange(style.name)))

    fun forType(name: String) = presets.filter { it.name == name }

    fun default(name: String): BrushStyle = forType(name).let { options ->
        if (name == "Pencil") options.first { it.variant == "hb" } else options.firstOrNull()
    } ?: defaultBrushes.first { it.name == name }

    fun reset(style: BrushStyle): BrushStyle =
        (presets.firstOrNull { it.name == style.name && it.variant == style.variant } ?: default(style.name))
            .copy(presetId = style.presetId)

    fun displayTypeTitle(name: String): String = when (name) {
        "Pen" -> "Pen"
        "Pencil" -> "Pencil"
        "Marker" -> "Marker"
        "Fountain pen" -> "Fountain\nPen"
        "Brush pen" -> "Brush\nPen"
        "Fineliner" -> "Fineliner"
        "Highlighter" -> "Highlighter"
        "Gel pen" -> "Gel Pen"
        "Calligraphy" -> "Calligraphy"
        "Spray" -> "Spray"
        "Chalk" -> "Chalk"
        "Paint brush" -> "Paint\nBrush"
        else -> name
    }
}

class BrushPresetStore(private val prefs: SharedPreferences) {
    fun load(): List<BrushStyle> {
        val defaults = BrushCatalog.brushTypeOrder.map { BrushCatalog.default(it).copy(presetId = it) }
        return runCatching {
            val raw = prefs.getString("inkora-brush-presets-v1", null) ?: return@runCatching defaults
            val json = JSONArray(raw)
            val parsed = (0 until json.length()).mapNotNull { index ->
                val item = json.getJSONObject(index)
                val typeName = item.optString("type", "Pen")
                val base = defaultBrushes.firstOrNull { it.name == typeName && !it.eraser } ?: return@mapNotNull null
                base.copy(
                    width = item.optDouble("width", base.width.toDouble()).toFloat().coerceIn(BrushCatalog.widthRange(base.name)),
                    color = applyHardcodedInkRgb(item.optInt("color", base.color)),
                    sensitivity = item.optDouble("sensitivity", base.sensitivity.toDouble()).toFloat().coerceIn(0f, 1f),
                    presetId = item.optString("id", UUID.randomUUID().toString()),
                    label = item.optString("label", base.label),
                    texture = item.optDouble("texture", base.texture.toDouble()).toFloat(),
                    grain = item.optDouble("grain", base.grain.toDouble()).toFloat(),
                    angle = item.optDouble("angle", base.angle.toDouble()).toFloat(),
                    variant = item.optString("variant", base.variant),
                    neon = item.optBoolean("neon", base.neon),
                    neonStrength = item.optDouble("neonStrength", base.neonStrength.toDouble()).toFloat().coerceIn(0f, 1f),
                    scale = item.optBoolean("scale", base.scale),
                    speedStrength = item.optDouble("speedStrength", base.speedStrength.toDouble()).toFloat().coerceIn(0f, 0.92f),
                    speedConfigured = item.optBoolean(
                        "speedConfigured",
                        item.optDouble("speedStrength", 0.0) > 0.0
                    ),
                    speedSmoothing = item.optDouble("speedSmoothing", base.speedSmoothing.toDouble()).toFloat().coerceIn(0f, 100f),
                    speedTop = item.optDouble("speedTop", base.speedTop.toDouble()).toFloat().coerceIn(0.2f, 1.8f),
                    speedPressureEnabled = item.optBoolean("speedPressureEnabled", base.speedPressureEnabled),
                    speedPressureMinFactor = item.optDouble(
                        "speedPressureMinFactor",
                        base.speedPressureMinFactor.toDouble()
                    ).toFloat().coerceIn(0.1f, 1f),
                    taperPressureEnabled = item.optBoolean("taperPressureEnabled", base.taperPressureEnabled),
                    taperPressureMinFactor = item.optDouble(
                        "taperPressureMinFactor",
                        base.taperPressureMinFactor.toDouble()
                    ).toFloat().coerceIn(0.1f, 1f),
                    taperEnabled = item.optBoolean("taperEnabled", base.taperEnabled),
                    taperMinFactor = item.optDouble("taperMinFactor", base.taperMinFactor.toDouble()).toFloat().coerceIn(0f, 1f)
                )
            }.distinctBy { it.presetId }
            parsed.ifEmpty { defaults }
        }.getOrDefault(defaults)
    }

    fun save(presets: List<BrushStyle>) {
        val arr = JSONArray()
        presets.forEach { brush ->
            arr.put(JSONObject().apply {
                put("id", brush.presetId)
                put("type", brush.name)
                put("label", brush.label)
                put("width", brush.width)
                put("color", brush.color)
                put("sensitivity", brush.sensitivity)
                put("texture", brush.texture)
                put("grain", brush.grain)
                put("angle", brush.angle)
                put("variant", brush.variant)
                put("neon", brush.neon)
                put("neonStrength", brush.neonStrength.coerceIn(0f, 1f))
                put("scale", brush.scale)
                put("speedStrength", brush.speedStrength.coerceIn(0f, 0.92f))
                put("speedConfigured", brush.speedConfigured)
                put("speedSmoothing", brush.speedSmoothing.coerceIn(0f, 100f))
                put("speedTop", brush.speedTop.coerceIn(0.2f, 1.8f))
                put("speedPressureEnabled", brush.speedPressureEnabled)
                put("speedPressureMinFactor", brush.speedPressureMinFactor.coerceIn(0.1f, 1f))
                put("taperPressureEnabled", brush.taperPressureEnabled)
                put("taperPressureMinFactor", brush.taperPressureMinFactor.coerceIn(0.1f, 1f))
                put("taperEnabled", brush.taperEnabled)
                put("taperMinFactor", brush.taperMinFactor.coerceIn(0f, 1f))
            })
        }
        prefs.edit().putString("inkora-brush-presets-v1", arr.toString()).apply()
    }
}
