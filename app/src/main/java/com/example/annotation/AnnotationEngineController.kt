package com.example.annotation

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class AnnotationUiState(
    val activeTool: AnnotationTool = AnnotationTool.PEN,
    val openDialog: AnnotationToolDialogType? = null,
    val brushPresets: List<BrushStyle> = emptyList(),
    val selectedBrushId: String = "Pen",
    val tapeStyle: InkTapeStyle = InkTapeStyle(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasAnnotations: Boolean = false,
    val hasClipboard: Boolean = false,
    val selectedStrokeIds: Set<String> = emptySet(),
    val selectedTapeIds: Set<String> = emptySet(),
    val selectedTextId: String? = null,
    val selectedBlockId: String? = null,
    val selectedImageId: String? = null,
    val editingTextId: String? = null,
    val editingBlockId: String? = null,
    // Eraser
    val eraserMode: EraserMode = EraserMode.Stroke,
    val eraserWidth: Float = 22f,
    val eraserAutoDeselect: Boolean = false,
    // Laser
    val laserColor: Int = LaserColors.first(),
    val laserMode: LaserMode = LaserMode.Line,
    val laserFadeSeconds: Float = 1f,
    // Shapes
    val shapeKind: ShapeKind = ShapeKind.Rectangle,
    val shapeLineStyle: ShapeLineStyle = ShapeLineStyle.Solid,
    val shapeWidth: Float = 3f,
    val shapeFilled: Boolean = false,
    // Lasso
    val lassoKind: LassoKind = LassoKind.Freeform,
    val lassoAutoSwitch: Boolean = false,
    // Fill
    val fillOpacity: Float = 0.35f,
    val inkColor: Int = HARDCODED_INK_COLOR,
    val recentInkColors: List<Int> = DEFAULT_INK_COLOR_RECENTS,
    val screenColorPreview: Int? = null,
    // View & Assist
    val isRulerVisible: Boolean = false,
    val isFocusMode: Boolean = false,
    val isCalculatorActive: Boolean = false,
    val fingerInputBlocked: Boolean = false,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    // Pressure / Velocity / Tilt curves
    val pressureThreshold: Float = 0.08f,
    val pressureCurve: ResponseCurve = defaultPressureCurve,
    val pressureCurveEnabled: Boolean = true,
    val velocityCurve: ResponseCurve = defaultVelocityCurve,
    val velocityCurveEnabled: Boolean = false,
    val tiltCurve: ResponseCurve = defaultTiltCurve,
    val tiltCurveEnabled: Boolean = false,
    // Gestures & Pen Buttons
    val fingerDraws: Boolean = false,
    val holdToSnapShape: Boolean = false,
    val penButtonSettings: PenButtonSettings = PenButtonSettings()
) {
    val selectedBrush: BrushStyle
        get() = (brushPresets.firstOrNull { it.presetId == selectedBrushId }
            ?: brushPresets.firstOrNull()
            ?: BrushCatalog.default("Pen")).let { brush ->
            brush.copy(color = (brush.color and -0x1000000) or (inkColor and 0x00FFFFFF))
        }

    val hasSelection: Boolean
        get() = selectedStrokeIds.isNotEmpty() || selectedTapeIds.isNotEmpty() ||
            selectedTextId != null || selectedBlockId != null || selectedImageId != null

    val isMoreToolsHighlight: Boolean
        get() = openDialog == AnnotationToolDialogType.MORE_TOOLS ||
            activeTool in setOf(AnnotationTool.SPEED, AnnotationTool.TAPER, AnnotationTool.TAPE) ||
            activeTool == AnnotationTool.FILL ||
            activeTool == AnnotationTool.PAN ||
            isRulerVisible ||
            isFocusMode ||
            isCalculatorActive
}

/**
 * Central annotation state machine & document controller backing the native 120fps canvas view,
 * floating retro toolbar, and all Folio-ported tool dialogs.
 */
class AnnotationEngineController(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
    private val brushStore = BrushPresetStore(prefs)

    val ruler = Ruler()

    private var snapshot = AnnotationSnapshot()
    private var nextCreationOrder = 1L
    private var pendingStickyNote: InkBlock? = null
    private val undoStack = ArrayDeque<AnnotationSnapshot>()
    private val redoStack = ArrayDeque<AnnotationSnapshot>()

    private var clipboardStrokes: List<InkStroke> = emptyList()
    private var clipboardTapes: List<InkTape> = emptyList()
    private var clipboardText: InkText? = null
    private var clipboardBlock: InkBlock? = null
    private var clipboardImage: InkImage? = null

    private var previousTool: AnnotationTool = AnnotationTool.PEN

    var onCanvasInvalidated: (() -> Unit)? = null
    var onCanvasTouchabilityChanged: (() -> Unit)? = null

    private val _state: MutableStateFlow<AnnotationUiState>
    val state: StateFlow<AnnotationUiState>

    init {
        val loadedPresets = brushStore.load()
        val savedBrushId = prefs.getString(KEY_SELECTED_BRUSH_ID, null)
            ?.takeIf { id -> loadedPresets.any { it.presetId == id } }
            ?: loadedPresets.first().presetId
        val savedEraserMode = EraserMode.entries.firstOrNull {
            it.name == prefs.getString(KEY_ERASER_MODE, null)
        } ?: EraserMode.Stroke
        val savedShapeKind = ShapeKind.entries.firstOrNull {
            it.name == prefs.getString(KEY_SHAPE_KIND, null)
        } ?: ShapeKind.Rectangle
        val savedLineStyle = ShapeLineStyle.entries.firstOrNull {
            it.name == prefs.getString(KEY_SHAPE_LINE_STYLE, null)
        } ?: ShapeLineStyle.Solid
        val savedLassoKind = LassoKind.entries.firstOrNull {
            it.name == prefs.getString(KEY_LASSO_KIND, null)
        } ?: LassoKind.Freeform
        val savedTapeStyle = InkTapeStyle(
            mode = TapeMode.entries.firstOrNull { it.name == prefs.getString(KEY_TAPE_MODE, null) } ?: TapeMode.STRAIGHT,
            pattern = TapePattern.entries.firstOrNull { it.name == prefs.getString(KEY_TAPE_PATTERN, null) } ?: TapePattern.STRIPES,
            widthDp = prefs.getFloat(KEY_TAPE_WIDTH, 28f).coerceIn(8f, 120f),
            color = prefs.getInt(KEY_TAPE_COLOR, 0xFFFFD66B.toInt()) or (0xFF shl 24)
        )

        val pressureCurve = ResponseCurve.decode(
            prefs.getString(KEY_PRESSURE_CURVE_PRESET, null),
            prefs.getString(KEY_PRESSURE_CURVE_POINTS, null)
        ) ?: defaultPressureCurve
        val velocityCurve = ResponseCurve.decode(
            prefs.getString(KEY_VELOCITY_CURVE_PRESET, null),
            prefs.getString(KEY_VELOCITY_CURVE_POINTS, null)
        ) ?: defaultVelocityCurve
        val tiltCurve = ResponseCurve.decode(
            prefs.getString(KEY_TILT_CURVE_PRESET, null),
            prefs.getString(KEY_TILT_CURVE_POINTS, null)
        ) ?: defaultTiltCurve
        val savedLaserMode = prefs.getString(KEY_LASER_MODE, null)
            ?.let { saved -> LaserMode.entries.firstOrNull { it.name == saved } }
            ?: if (prefs.getBoolean(KEY_LASER_DOT, false)) LaserMode.Dot else LaserMode.Line

        _state = MutableStateFlow(
            AnnotationUiState(
                brushPresets = loadedPresets,
                selectedBrushId = savedBrushId,
                tapeStyle = savedTapeStyle,
                eraserMode = savedEraserMode,
                eraserWidth = prefs.getFloat(KEY_ERASER_WIDTH, 22f).coerceIn(4f, 80f),
                eraserAutoDeselect = prefs.getBoolean(KEY_ERASER_AUTO_DESELECT, false),
                laserColor = prefs.getInt(KEY_LASER_COLOR, LaserColors.first()),
                laserMode = savedLaserMode,
                laserFadeSeconds = prefs.getFloat(KEY_LASER_FADE, 1f).coerceIn(0.5f, 4f),
                shapeKind = savedShapeKind,
                shapeLineStyle = savedLineStyle,
                shapeWidth = prefs.getFloat(KEY_SHAPE_WIDTH, 3f).coerceIn(0.5f, 32f),
                shapeFilled = prefs.getBoolean(KEY_SHAPE_FILLED, false),
                lassoKind = savedLassoKind,
                lassoAutoSwitch = prefs.getBoolean(KEY_LASSO_AUTO_SWITCH, false),
                fillOpacity = prefs.getFloat(KEY_FILL_OPACITY, 0.35f).coerceIn(0.1f, 1f),
                inkColor = prefs.getInt(KEY_INK_COLOR, HARDCODED_INK_COLOR) or (0xFF shl 24),
                recentInkColors = prefs.getString(KEY_RECENT_INK_COLORS, null)
                    ?.split(',')
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.map { it or (0xFF shl 24) }
                    ?.distinct()
                    ?.take(8)
                    ?.takeIf { it.isNotEmpty() }
                    ?: DEFAULT_INK_COLOR_RECENTS,
                pressureThreshold = prefs.getFloat(KEY_PRESSURE_THRESHOLD, 0.08f).coerceIn(0f, 0.35f),
                pressureCurve = pressureCurve,
                pressureCurveEnabled = prefs.getBoolean(KEY_PRESSURE_CURVE_ENABLED, true),
                velocityCurve = velocityCurve,
                velocityCurveEnabled = prefs.getBoolean(KEY_VELOCITY_CURVE_ENABLED, false),
                tiltCurve = tiltCurve,
                tiltCurveEnabled = prefs.getBoolean(KEY_TILT_CURVE_ENABLED, false),
                fingerDraws = prefs.getBoolean(KEY_FINGER_DRAWS, false),
                holdToSnapShape = prefs.getBoolean(KEY_HOLD_TO_SNAP, false),
                penButtonSettings = PenButtonSettings.read(prefs)
            )
        )
        state = _state.asStateFlow()
    }

    val currentSnapshot: AnnotationSnapshot
        get() = snapshot

    val needsCanvasTouchWindow: Boolean
        get() = _state.value.fingerInputBlocked ||
            _state.value.fingerDraws ||
            _state.value.activeTool in setOf(AnnotationTool.PAN, AnnotationTool.TAPE) ||
            ruler.visible

    private fun pushHistory(before: AnnotationSnapshot) {
        undoStack.addLast(before)
        while (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
        redoStack.clear()
        syncDocumentFlags()
    }

    private fun syncDocumentFlags() {
        val hasAny = snapshot.strokes.isNotEmpty() ||
            snapshot.texts.isNotEmpty() ||
            snapshot.images.isNotEmpty() ||
            snapshot.blocks.isNotEmpty() ||
            snapshot.tapes.isNotEmpty()
        val hasClip = clipboardStrokes.isNotEmpty() ||
            clipboardTapes.isNotEmpty() ||
            clipboardText != null ||
            clipboardBlock != null ||
            clipboardImage != null
        _state.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasAnnotations = hasAny,
                hasClipboard = hasClip
            )
        }
        onCanvasInvalidated?.invoke()
    }

    // -------------------------------------------------------------------------
    // Tool & Dialog Selection
    // -------------------------------------------------------------------------

    fun onToolbarToolTapped(tool: AnnotationTool, associatedDialog: AnnotationToolDialogType?) {
        if (associatedDialog != AnnotationToolDialogType.STICKY_EDIT) discardPendingStickyNote()
        if (associatedDialog == AnnotationToolDialogType.CLEAR_ALL) {
            openDialog(AnnotationToolDialogType.CLEAR_ALL)
            return
        }
        val cur = _state.value
        if (cur.activeTool == tool) {
            if (associatedDialog != null) {
                val nextDialog = if (cur.openDialog == associatedDialog) null else associatedDialog
                _state.update { it.copy(openDialog = nextDialog) }
            }
        } else {
            if (cur.activeTool != AnnotationTool.ERASER && cur.activeTool != AnnotationTool.PAN) {
                previousTool = cur.activeTool
            }
            val clearedSelection = tool != AnnotationTool.LASSO
            _state.update {
                it.copy(
                    activeTool = tool,
                    openDialog = associatedDialog.takeIf {
                        tool == AnnotationTool.SHAPE || tool == AnnotationTool.LASER
                    },
                    selectedStrokeIds = if (clearedSelection) emptySet() else it.selectedStrokeIds,
                    selectedTapeIds = if (clearedSelection) emptySet() else it.selectedTapeIds,
                    selectedTextId = if (clearedSelection) null else it.selectedTextId,
                    selectedBlockId = if (clearedSelection) null else it.selectedBlockId,
                    selectedImageId = if (clearedSelection) null else it.selectedImageId
                )
            }
            onCanvasTouchabilityChanged?.invoke()
            onCanvasInvalidated?.invoke()
        }
    }

    fun selectTool(
        tool: AnnotationTool,
        closeDialog: Boolean = true,
        preserveSelection: Boolean = false
    ) {
        val cur = _state.value
        if (closeDialog || cur.activeTool != tool) discardPendingStickyNote()
        if (cur.activeTool != tool && cur.activeTool != AnnotationTool.ERASER && cur.activeTool != AnnotationTool.PAN) {
            previousTool = cur.activeTool
        }
        val clearedSelection = !preserveSelection && tool != AnnotationTool.LASSO
        _state.update {
            it.copy(
                activeTool = tool,
                openDialog = if (closeDialog) null else it.openDialog,
                selectedStrokeIds = if (clearedSelection) emptySet() else it.selectedStrokeIds,
                selectedTapeIds = if (clearedSelection) emptySet() else it.selectedTapeIds,
                selectedTextId = if (clearedSelection) null else it.selectedTextId,
                selectedBlockId = if (clearedSelection) null else it.selectedBlockId,
                selectedImageId = if (clearedSelection) null else it.selectedImageId
            )
        }
        onCanvasTouchabilityChanged?.invoke()
        onCanvasInvalidated?.invoke()
    }

    fun switchToPreviousTool(preserveSelection: Boolean = false) {
        val target = if (previousTool == _state.value.activeTool) AnnotationTool.PEN else previousTool
        selectTool(target, closeDialog = true, preserveSelection = preserveSelection)
    }

    fun openDialog(dialog: AnnotationToolDialogType?) {
        if (dialog != AnnotationToolDialogType.STICKY_EDIT) discardPendingStickyNote()
        _state.update { it.copy(openDialog = dialog) }
    }

    fun toggleDialog(dialog: AnnotationToolDialogType) {
        val nextDialog = if (_state.value.openDialog == dialog) null else dialog
        if (nextDialog != AnnotationToolDialogType.STICKY_EDIT) discardPendingStickyNote()
        _state.update { it.copy(openDialog = nextDialog) }
    }

    fun closeDialog() {
        discardPendingStickyNote()
        _state.update { it.copy(openDialog = null, editingTextId = null, editingBlockId = null) }
    }

    // -------------------------------------------------------------------------
    // Brush Catalog & Presets (preset opacity preserved with the active toolbar ink color)
    // -------------------------------------------------------------------------

    fun selectBrushType(typeName: String) {
        val cur = _state.value
        val existing = cur.brushPresets.firstOrNull { it.name == typeName }
        if (existing != null) {
            selectBrushPreset(existing.presetId)
        } else {
            val fresh = BrushCatalog.default(typeName).copy(presetId = UUID.randomUUID().toString())
            val next = cur.brushPresets + fresh
            brushStore.save(next)
            prefs.edit().putString(KEY_SELECTED_BRUSH_ID, fresh.presetId).apply()
            _state.update { it.copy(brushPresets = next, selectedBrushId = fresh.presetId, activeTool = AnnotationTool.PEN) }
            onCanvasTouchabilityChanged?.invoke()
        }
    }

    fun selectBrushVariant(template: BrushStyle) {
        val cur = _state.value
        val match = cur.brushPresets.firstOrNull { it.name == template.name && it.variant == template.variant }
        if (match != null) {
            selectBrushPreset(match.presetId)
        } else {
            // Apply variant properties onto the currently selected preset if same type, otherwise create
            val active = cur.selectedBrush
            if (active.name == template.name) {
                updateSelectedBrush {
                    template.copy(
                        presetId = active.presetId,
                        color = applyHardcodedInkRgb(template.color),
                        neon = if (template.name == "Pen") active.neon else false,
                        neonStrength = if (template.name == "Pen") active.neonStrength else template.neonStrength,
                        scale = if (template.name == "Pen") active.scale else template.scale
                    )
                }
            } else {
                val created = template.copy(
                    presetId = UUID.randomUUID().toString(),
                    color = applyHardcodedInkRgb(template.color)
                )
                val next = cur.brushPresets + created
                brushStore.save(next)
                prefs.edit().putString(KEY_SELECTED_BRUSH_ID, created.presetId).apply()
                _state.update { it.copy(brushPresets = next, selectedBrushId = created.presetId, activeTool = AnnotationTool.PEN) }
            }
        }
    }

    fun selectBrushPreset(presetId: String) {
        prefs.edit().putString(KEY_SELECTED_BRUSH_ID, presetId).apply()
        _state.update { it.copy(selectedBrushId = presetId, activeTool = AnnotationTool.PEN) }
        onCanvasTouchabilityChanged?.invoke()
    }

    fun updateSelectedBrush(transform: (BrushStyle) -> BrushStyle) {
        val cur = _state.value
        val active = cur.selectedBrush
        val updated = BrushCatalog.clampWidth(transform(active)).let {
            it.copy(color = applyHardcodedInkRgb(it.color))
        }
        val next = cur.brushPresets.map { preset ->
            when {
                preset.presetId == active.presetId -> updated
                active.name == "Pen" && preset.name == "Pen" -> preset.copy(
                    neon = updated.neon,
                    neonStrength = updated.neonStrength,
                    scale = updated.scale
                )
                else -> preset
            }
        }
        brushStore.save(next)
        _state.update { it.copy(brushPresets = next) }
    }

    fun applyBrushEffect(tool: AnnotationTool, style: BrushStyle) {
        require(tool == AnnotationTool.SPEED || tool == AnnotationTool.TAPER)
        updateSelectedBrush { current ->
            style.copy(
                name = current.name,
                presetId = current.presetId,
                label = current.label,
                color = current.color,
                texture = current.texture,
                grain = current.grain,
                angle = current.angle,
                variant = current.variant,
                neon = current.neon,
                neonStrength = current.neonStrength,
                scale = current.scale
            )
        }
        selectTool(tool, preserveSelection = true)
    }

    fun updateTapeStyle(style: InkTapeStyle) {
        val safe = style.copy(
            widthDp = style.widthDp.coerceIn(8f, 120f),
            color = style.color or (0xFF shl 24)
        )
        prefs.edit()
            .putString(KEY_TAPE_MODE, safe.mode.name)
            .putString(KEY_TAPE_PATTERN, safe.pattern.name)
            .putFloat(KEY_TAPE_WIDTH, safe.widthDp)
            .putInt(KEY_TAPE_COLOR, safe.color)
            .apply()
        _state.update { it.copy(tapeStyle = safe) }
    }

    fun addBrushPreset() {
        val cur = _state.value
        val active = cur.selectedBrush
        val sameTypeCount = cur.brushPresets.count { it.name == active.name }
        val baseTitle = active.label.substringBefore(" #").ifBlank { active.name }
        val created = active.copy(
            presetId = UUID.randomUUID().toString(),
            label = "$baseTitle #${sameTypeCount + 1}"
        )
        val next = cur.brushPresets + created
        brushStore.save(next)
        prefs.edit().putString(KEY_SELECTED_BRUSH_ID, created.presetId).apply()
        _state.update { it.copy(brushPresets = next, selectedBrushId = created.presetId) }
    }

    fun deleteSelectedBrushPreset() {
        val cur = _state.value
        val active = cur.selectedBrush
        val sameType = cur.brushPresets.filter { it.name == active.name }
        if (sameType.size <= 1) {
            resetSelectedBrushPreset()
            return
        }
        val next = cur.brushPresets.filterNot { it.presetId == active.presetId }
        val fallback = next.firstOrNull { it.name == active.name } ?: next.first()
        brushStore.save(next)
        prefs.edit().putString(KEY_SELECTED_BRUSH_ID, fallback.presetId).apply()
        _state.update { it.copy(brushPresets = next, selectedBrushId = fallback.presetId) }
    }

    fun resetSelectedBrushPreset() {
        updateSelectedBrush { BrushCatalog.reset(it) }
    }

    // -------------------------------------------------------------------------
    // Eraser / Laser / Shapes / Lasso / Fill / Zoom / Curves / Gestures Config
    // -------------------------------------------------------------------------

    fun setEraserMode(mode: EraserMode) {
        prefs.edit().putString(KEY_ERASER_MODE, mode.name).apply()
        _state.update { it.copy(eraserMode = mode, activeTool = AnnotationTool.ERASER) }
        onCanvasTouchabilityChanged?.invoke()
    }

    fun setEraserWidth(width: Float) {
        val clamped = width.coerceIn(4f, 80f)
        prefs.edit().putFloat(KEY_ERASER_WIDTH, clamped).apply()
        _state.update { it.copy(eraserWidth = clamped) }
    }

    fun setEraserAutoDeselect(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ERASER_AUTO_DESELECT, enabled).apply()
        _state.update { it.copy(eraserAutoDeselect = enabled) }
    }

    fun setLaserColor(color: Int) {
        prefs.edit().putInt(KEY_LASER_COLOR, color).apply()
        _state.update { it.copy(laserColor = color, activeTool = AnnotationTool.LASER) }
    }

    fun setLaserMode(mode: LaserMode) {
        prefs.edit()
            .putString(KEY_LASER_MODE, mode.name)
            .putBoolean(KEY_LASER_DOT, mode == LaserMode.Dot)
            .apply()
        _state.update { it.copy(laserMode = mode, activeTool = AnnotationTool.LASER) }
    }

    fun setLaserFadeSeconds(seconds: Float) {
        val clamped = seconds.coerceIn(0.5f, 4f)
        prefs.edit().putFloat(KEY_LASER_FADE, clamped).apply()
        _state.update { it.copy(laserFadeSeconds = clamped) }
    }

    fun setShapeKind(kind: ShapeKind) {
        prefs.edit().putString(KEY_SHAPE_KIND, kind.name).apply()
        _state.update { it.copy(shapeKind = kind, activeTool = AnnotationTool.SHAPE) }
    }

    fun setShapeLineStyle(style: ShapeLineStyle) {
        prefs.edit().putString(KEY_SHAPE_LINE_STYLE, style.name).apply()
        _state.update { it.copy(shapeLineStyle = style) }
    }

    fun setShapeWidth(width: Float) {
        val clamped = width.coerceIn(0.5f, 32f)
        prefs.edit().putFloat(KEY_SHAPE_WIDTH, clamped).apply()
        _state.update { it.copy(shapeWidth = clamped) }
    }

    fun setShapeFilled(filled: Boolean) {
        prefs.edit().putBoolean(KEY_SHAPE_FILLED, filled).apply()
        _state.update { it.copy(shapeFilled = filled) }
    }

    fun setLassoKind(kind: LassoKind) {
        prefs.edit().putString(KEY_LASSO_KIND, kind.name).apply()
        _state.update { it.copy(lassoKind = kind, activeTool = AnnotationTool.LASSO) }
    }

    fun setLassoAutoSwitch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LASSO_AUTO_SWITCH, enabled).apply()
        _state.update { it.copy(lassoAutoSwitch = enabled) }
    }

    fun setFillOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.1f, 1f)
        prefs.edit().putFloat(KEY_FILL_OPACITY, clamped).apply()
        _state.update { it.copy(fillOpacity = clamped) }
    }

    fun setInkColor(color: Int) {
        val opaqueColor = color or (0xFF shl 24)
        val current = _state.value
        val recentColors = (listOf(opaqueColor) + current.recentInkColors)
            .distinct()
            .take(8)
        val selectedStrokeIds = current.selectedStrokeIds
        val before = snapshot
        val recoloredStrokes = snapshot.strokes.map { stroke ->
            if (stroke.id !in selectedStrokeIds) stroke
            else stroke.copy(
                color = (stroke.color and -0x1000000) or (opaqueColor and 0x00FFFFFF),
                fillColor = stroke.fillColor?.let {
                    (it and -0x1000000) or (opaqueColor and 0x00FFFFFF)
                }
            )
        }
        val recoloredTexts = snapshot.texts.map { text ->
            if (text.id == current.selectedTextId) {
                text.copy(color = (text.color and -0x1000000) or (opaqueColor and 0x00FFFFFF))
            } else text
        }
        val recoloredBlocks = snapshot.blocks.map { block ->
            if (block.id == current.selectedBlockId) {
                block.copy(fill = (block.fill and -0x1000000) or (opaqueColor and 0x00FFFFFF))
            } else block
        }
        val recoloredTapes = snapshot.tapes.map { tape ->
            if (tape.id in current.selectedTapeIds) {
                tape.copy(style = tape.style.copy(color = opaqueColor))
            } else tape
        }
        val nextSnapshot = snapshot.copy(
            strokes = recoloredStrokes,
            texts = recoloredTexts,
            blocks = recoloredBlocks,
            tapes = recoloredTapes
        )
        if (nextSnapshot != before) {
            snapshot = nextSnapshot
            pushHistory(before)
        }
        prefs.edit()
            .putInt(KEY_INK_COLOR, opaqueColor)
            .putString(KEY_RECENT_INK_COLORS, recentColors.joinToString(","))
            .apply()
        _state.update {
            it.copy(
                inkColor = opaqueColor,
                recentInkColors = recentColors,
                screenColorPreview = null,
                openDialog = null
            )
        }
        onCanvasInvalidated?.invoke()
    }

    fun beginScreenColorPicking(initialColor: Int) {
        _state.update {
            it.copy(
                openDialog = null,
                screenColorPreview = initialColor or (0xFF shl 24)
            )
        }
    }

    fun previewScreenColor(color: Int) {
        _state.update { current ->
            if (current.screenColorPreview == null) current
            else current.copy(screenColorPreview = color or (0xFF shl 24))
        }
    }

    fun cancelScreenColorPicking(reopenPicker: Boolean = false) {
        _state.update {
            it.copy(
                screenColorPreview = null,
                openDialog = if (reopenPicker) AnnotationToolDialogType.COLOR_PICKER else null
            )
        }
    }

    fun setPressureThreshold(threshold: Float) {
        val clamped = threshold.coerceIn(0f, 0.35f)
        prefs.edit().putFloat(KEY_PRESSURE_THRESHOLD, clamped).apply()
        _state.update { it.copy(pressureThreshold = clamped) }
    }

    fun setCurve(channel: CurveChannel, curve: ResponseCurve) {
        val editor = prefs.edit()
        when (channel) {
            CurveChannel.Pressure -> {
                editor.putString(KEY_PRESSURE_CURVE_PRESET, curve.preset.name)
                editor.putString(KEY_PRESSURE_CURVE_POINTS, curve.encode())
                _state.update { it.copy(pressureCurve = curve) }
            }
            CurveChannel.Velocity -> {
                editor.putString(KEY_VELOCITY_CURVE_PRESET, curve.preset.name)
                editor.putString(KEY_VELOCITY_CURVE_POINTS, curve.encode())
                _state.update { it.copy(velocityCurve = curve) }
            }
            CurveChannel.Tilt -> {
                editor.putString(KEY_TILT_CURVE_PRESET, curve.preset.name)
                editor.putString(KEY_TILT_CURVE_POINTS, curve.encode())
                _state.update { it.copy(tiltCurve = curve) }
            }
        }
        editor.apply()
    }

    fun setCurveEnabled(channel: CurveChannel, enabled: Boolean) {
        val editor = prefs.edit()
        when (channel) {
            CurveChannel.Pressure -> {
                editor.putBoolean(KEY_PRESSURE_CURVE_ENABLED, enabled)
                _state.update { it.copy(pressureCurveEnabled = enabled) }
            }
            CurveChannel.Velocity -> {
                editor.putBoolean(KEY_VELOCITY_CURVE_ENABLED, enabled)
                _state.update { it.copy(velocityCurveEnabled = enabled) }
            }
            CurveChannel.Tilt -> {
                editor.putBoolean(KEY_TILT_CURVE_ENABLED, enabled)
                _state.update { it.copy(tiltCurveEnabled = enabled) }
            }
        }
        editor.apply()
    }

    fun setFingerDraws(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FINGER_DRAWS, enabled).apply()
        _state.update { it.copy(fingerDraws = enabled) }
        onCanvasTouchabilityChanged?.invoke()
    }

    fun setHoldToSnapShape(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HOLD_TO_SNAP, enabled).apply()
        _state.update { it.copy(holdToSnapShape = enabled) }
    }

    fun updatePenButtonSettings(transform: (PenButtonSettings) -> PenButtonSettings) {
        val next = transform(_state.value.penButtonSettings)
        next.save(prefs)
        _state.update { it.copy(penButtonSettings = next) }
    }

    fun toggleRuler() {
        val nextVisible = !ruler.visible
        ruler.visible = nextVisible
        _state.update { it.copy(isRulerVisible = nextVisible, openDialog = null) }
        onCanvasInvalidated?.invoke()
    }

    fun toggleFocusMode() {
        _state.update { it.copy(isFocusMode = !it.isFocusMode, openDialog = null) }
    }

    fun toggleCalculatorActive() {
        _state.update { it.copy(isCalculatorActive = !it.isCalculatorActive) }
    }

    fun toggleFingerInputBlocked() {
        _state.update { it.copy(fingerInputBlocked = !it.fingerInputBlocked) }
        onCanvasTouchabilityChanged?.invoke()
    }

    fun exitFocusMode() {
        _state.update { it.copy(isFocusMode = false) }
    }

    fun setZoom(zoom: Float) {
        val clamped = zoom.coerceIn(0.5f, 5f)
        _state.update {
            if (clamped <= 1.01f && clamped >= 0.99f) {
                it.copy(zoom = 1f, panX = 0f, panY = 0f)
            } else {
                it.copy(zoom = clamped)
            }
        }
        onCanvasInvalidated?.invoke()
    }

    fun zoomAround(scaleFactor: Float, focusX: Float, focusY: Float) {
        if (!scaleFactor.isFinite() || scaleFactor <= 0f) return
        _state.update { current ->
            val nextZoom = (current.zoom * scaleFactor).coerceIn(0.5f, 5f)
            val ratio = nextZoom / current.zoom
            current.copy(
                zoom = nextZoom,
                panX = focusX - (focusX - current.panX) * ratio,
                panY = focusY - (focusY - current.panY) * ratio
            )
        }
        onCanvasInvalidated?.invoke()
    }

    fun panBy(dx: Float, dy: Float) {
        _state.update { it.copy(panX = it.panX + dx, panY = it.panY + dy) }
        onCanvasInvalidated?.invoke()
    }

    fun resetZoom() {
        _state.update {
            it.copy(
                zoom = 1f,
                panX = 0f,
                panY = 0f,
                activeTool = if (it.activeTool == AnnotationTool.PAN) AnnotationTool.PEN else it.activeTool
            )
        }
        onCanvasTouchabilityChanged?.invoke()
        onCanvasInvalidated?.invoke()
    }

    // -------------------------------------------------------------------------
    // Document Mutations (Undo / Redo Tracked)
    // -------------------------------------------------------------------------

    fun addStroke(stroke: InkStroke) {
        val before = snapshot
        snapshot = snapshot.copy(strokes = snapshot.strokes + stroke.copy(creationOrder = nextCreationOrder++))
        pushHistory(before)
    }

    fun addTape(tape: InkTape) {
        val before = snapshot
        snapshot = snapshot.copy(tapes = snapshot.tapes + tape.copy(creationOrder = nextCreationOrder++))
        pushHistory(before)
        onCanvasInvalidated?.invoke()
    }

    fun toggleTapeAt(x: Float, y: Float, width: Float, height: Float, density: Float, zoom: Float): Boolean {
        val index = snapshot.tapes.indexOfLast { tape ->
            InkTapeGeometry.contains(tape, x, y, width, height, density, zoom, reachDp = 4f)
        }
        if (index < 0) return false
        val before = snapshot
        val tapes = snapshot.tapes.toMutableList()
        tapes[index] = tapes[index].copy(peeled = !tapes[index].peeled)
        snapshot = snapshot.copy(tapes = tapes)
        pushHistory(before)
        onCanvasInvalidated?.invoke()
        return true
    }

    fun setAllTapesPeeled(peeled: Boolean) {
        if (snapshot.tapes.none { it.peeled != peeled }) return
        val before = snapshot
        snapshot = snapshot.copy(tapes = snapshot.tapes.map { it.copy(peeled = peeled) })
        pushHistory(before)
        onCanvasInvalidated?.invoke()
    }

    private fun discardPendingStickyNote() {
        val pendingId = pendingStickyNote?.id ?: return
        pendingStickyNote = null
        _state.update {
            it.copy(
                selectedBlockId = if (it.selectedBlockId == pendingId) null else it.selectedBlockId,
                editingBlockId = if (it.editingBlockId == pendingId) null else it.editingBlockId
            )
        }
    }

    fun replaceStrokesWithHistory(beforeSnapshot: AnnotationSnapshot, newStrokes: List<InkStroke>) {
        if (newStrokes == beforeSnapshot.strokes) return
        snapshot = snapshot.copy(strokes = newStrokes)
        pushHistory(beforeSnapshot)
    }

    fun applyEraseSnapshot(beforeSnapshot: AnnotationSnapshot, afterSnapshot: AnnotationSnapshot) {
        if (afterSnapshot == beforeSnapshot) return
        snapshot = afterSnapshot
        clearSelectionInternal()
        pushHistory(beforeSnapshot)
    }

    fun setLiveErasedSnapshot(liveSnapshot: AnnotationSnapshot) {
        snapshot = liveSnapshot
        onCanvasInvalidated?.invoke()
    }

    fun toggleFillAt(normX: Float, normY: Float): Boolean {
        val pt = androidx.compose.ui.geometry.Offset(normX, normY)
        val idx = snapshot.strokes.indexOfLast { stroke ->
            stroke.points.size >= 3 &&
                InkGeometry.nearBounds(stroke, pt, 0.02f) &&
                InkGeometry.contains(pt, stroke.points.map { androidx.compose.ui.geometry.Offset(it.x, it.y) })
        }
        if (idx < 0) return false
        val before = snapshot
        val target = snapshot.strokes[idx]
        val nextFillColor = colorWithAlpha(_state.value.inkColor, _state.value.fillOpacity)
        val updated = if (target.filled) {
            target.copy(filled = false, fillColor = null)
        } else {
            target.copy(filled = true, fillColor = nextFillColor)
        }
        val nextList = snapshot.strokes.toMutableList().apply { set(idx, updated) }
        snapshot = snapshot.copy(strokes = nextList)
        pushHistory(before)
        return true
    }

    fun stickyNoteForEditing(blockId: String): InkBlock? =
        snapshot.blocks.firstOrNull { it.id == blockId }
            ?: pendingStickyNote?.takeIf { it.id == blockId }

    fun addStickyNote(color: Int = StickyColors.first()): InkBlock {
        discardPendingStickyNote()
        val count = snapshot.blocks.size
        val stagger = (count % 5) * 0.03f
        val block = newSticky(
            x = (0.24f + stagger).coerceIn(0.08f, 0.52f),
            y = (0.26f + stagger).coerceIn(0.10f, 0.58f),
            color = color
        )
        pendingStickyNote = block
        _state.update {
            it.copy(
                selectedStrokeIds = emptySet(),
                selectedTapeIds = emptySet(),
                selectedTextId = null,
                selectedImageId = null,
                selectedBlockId = block.id,
                editingBlockId = block.id,
                openDialog = AnnotationToolDialogType.STICKY_EDIT
            )
        }
        onCanvasInvalidated?.invoke()
        return block
    }

    fun openStickyEditor(blockId: String) {
        if (snapshot.blocks.none { it.id == blockId }) return
        _state.update {
            it.copy(
                selectedBlockId = blockId,
                editingBlockId = blockId,
                openDialog = AnnotationToolDialogType.STICKY_EDIT
            )
        }
    }

    fun updateStickyNote(blockId: String, text: String, fillColor: Int, textSize: Float) {
        val pending = pendingStickyNote
        if (pending?.id == blockId) {
            if (text.isBlank()) {
                closeDialog()
                return
            }
            val before = snapshot
            snapshot = snapshot.copy(
                blocks = snapshot.blocks + pending.copy(
                    text = text,
                    fill = fillColor,
                    textSize = textSize.coerceIn(11f, 32f)
                )
            )
            pendingStickyNote = null
            pushHistory(before)
            return
        }
        val idx = snapshot.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        val before = snapshot
        val current = snapshot.blocks[idx]
        val updated = current.copy(text = text, fill = fillColor, textSize = textSize.coerceIn(11f, 32f))
        if (updated == current) return
        val nextBlocks = snapshot.blocks.toMutableList().apply { set(idx, updated) }
        snapshot = snapshot.copy(blocks = nextBlocks)
        pushHistory(before)
    }

    fun deleteStickyNote(blockId: String) {
        if (pendingStickyNote?.id == blockId) {
            closeDialog()
            return
        }
        if (snapshot.blocks.none { it.id == blockId }) return
        val before = snapshot
        snapshot = snapshot.copy(blocks = snapshot.blocks.filterNot { it.id == blockId })
        _state.update {
            it.copy(
                selectedBlockId = if (it.selectedBlockId == blockId) null else it.selectedBlockId,
                editingBlockId = null,
                openDialog = null
            )
        }
        pushHistory(before)
    }

    fun openTextDialog(editTextId: String? = null) {
        _state.update {
            it.copy(
                editingTextId = editTextId,
                openDialog = AnnotationToolDialogType.TEXT
            )
        }
    }

    fun addOrUpdateText(
        existingId: String?,
        text: String,
        font: String,
        size: Float,
        bold: Boolean,
        italic: Boolean,
        underline: Boolean,
        alignment: String
    ) {
        val clean = text.trimEnd()
        if (clean.isBlank()) {
            if (existingId != null) deleteText(existingId)
            closeDialog()
            return
        }
        val before = snapshot
        if (existingId != null) {
            val idx = snapshot.texts.indexOfFirst { it.id == existingId }
            if (idx >= 0) {
                val updated = snapshot.texts[idx].copy(
                    text = clean,
                    font = font,
                    size = size.coerceIn(12f, 64f),
                    bold = bold,
                    italic = italic,
                    underline = underline,
                    alignment = alignment,
                    color = _state.value.inkColor
                )
                val next = snapshot.texts.toMutableList().apply { set(idx, updated) }
                snapshot = snapshot.copy(texts = next)
                pushHistory(before)
                closeDialog()
                return
            }
        }
        val count = snapshot.texts.size
        val stagger = (count % 5) * 0.03f
        val created = InkText(
            text = clean,
            x = (0.14f + stagger).coerceIn(0.08f, 0.55f),
            y = (0.30f + stagger).coerceIn(0.14f, 0.72f),
            size = size.coerceIn(12f, 64f),
            color = _state.value.inkColor,
            font = font,
            bold = bold,
            italic = italic,
            underline = underline,
            alignment = alignment
        )
        snapshot = snapshot.copy(texts = snapshot.texts + created)
        pushHistory(before)
        _state.update {
            it.copy(
                selectedStrokeIds = emptySet(),
                selectedTapeIds = emptySet(),
                selectedBlockId = null,
                selectedImageId = null,
                selectedTextId = created.id,
                editingTextId = null,
                openDialog = null
            )
        }
    }

    fun deleteText(textId: String) {
        if (snapshot.texts.none { it.id == textId }) return
        val before = snapshot
        snapshot = snapshot.copy(texts = snapshot.texts.filterNot { it.id == textId })
        _state.update {
            it.copy(
                selectedTextId = if (it.selectedTextId == textId) null else it.selectedTextId,
                editingTextId = null,
                openDialog = null
            )
        }
        pushHistory(before)
    }

    fun insertTimestamp(pattern: String = "EEE, dd MMM yyyy • HH:mm") {
        val formatted = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
        val count = snapshot.texts.size
        val stagger = (count % 4) * 0.035f
        val item = InkText(
            text = formatted,
            x = (0.14f + stagger).coerceIn(0.08f, 0.35f),
            y = (0.24f + stagger).coerceIn(0.12f, 0.76f),
            size = 20f,
            color = _state.value.inkColor,
            kind = "timestamp",
            boxWidth = 0.62f
        )
        val before = snapshot
        snapshot = snapshot.copy(texts = snapshot.texts + item)
        pushHistory(before)
        _state.update {
            it.copy(
                selectedTextId = item.id,
                selectedStrokeIds = emptySet(),
                selectedTapeIds = emptySet(),
                selectedBlockId = null,
                selectedImageId = null,
                openDialog = null
            )
        }
    }

    fun addSticker(emoji: String) {
        val count = snapshot.images.size
        val stagger = (count % 5) * 0.03f
        val item = InkImage(
            path = "sticker:$emoji",
            x = (0.36f + stagger).coerceIn(0.10f, 0.68f),
            y = (0.34f + stagger).coerceIn(0.14f, 0.68f),
            width = 0.22f,
            height = 0.14f,
            isSticker = true,
            stickerEmoji = emoji
        )
        val before = snapshot
        snapshot = snapshot.copy(images = snapshot.images + item)
        pushHistory(before)
        _state.update {
            it.copy(
                selectedImageId = item.id,
                selectedStrokeIds = emptySet(),
                selectedTapeIds = emptySet(),
                selectedBlockId = null,
                selectedTextId = null,
                openDialog = null
            )
        }
    }

    fun addImageFromUri(uri: Uri) {
        val count = snapshot.images.size
        val stagger = (count % 4) * 0.03f
        val item = InkImage(
            path = uri.toString(),
            x = (0.18f + stagger).coerceIn(0.06f, 0.44f),
            y = (0.24f + stagger).coerceIn(0.10f, 0.56f),
            width = 0.52f,
            height = 0.32f,
            isSticker = false
        )
        val before = snapshot
        snapshot = snapshot.copy(images = snapshot.images + item)
        pushHistory(before)
        _state.update {
            it.copy(
                selectedImageId = item.id,
                selectedStrokeIds = emptySet(),
                selectedTapeIds = emptySet(),
                selectedBlockId = null,
                selectedTextId = null,
                openDialog = null
            )
        }
    }

    // -------------------------------------------------------------------------
    // Selection, Move, Transform, Clipboard & Clear
    // -------------------------------------------------------------------------

    fun setSelection(
        strokeIds: Set<String> = emptySet(),
        tapeIds: Set<String> = emptySet(),
        textId: String? = null,
        blockId: String? = null,
        imageId: String? = null
    ) {
        _state.update {
            it.copy(
                selectedStrokeIds = strokeIds,
                selectedTapeIds = tapeIds,
                selectedTextId = textId,
                selectedBlockId = blockId,
                selectedImageId = imageId
            )
        }
        onCanvasInvalidated?.invoke()
    }

    fun selectAll() {
        val allStrokeIds = snapshot.strokes.map { it.id }.toSet()
        val allTapeIds = snapshot.tapes.map { it.id }.toSet()
        val firstBlock = snapshot.blocks.lastOrNull()?.id
        val firstText = if (firstBlock == null) snapshot.texts.lastOrNull()?.id else null
        val firstImage = if (firstBlock == null && firstText == null) snapshot.images.lastOrNull()?.id else null
        _state.update {
            it.copy(
                activeTool = AnnotationTool.LASSO,
                selectedStrokeIds = allStrokeIds,
                selectedTapeIds = allTapeIds,
                selectedBlockId = if (allStrokeIds.isEmpty()) firstBlock else null,
                selectedTextId = if (allStrokeIds.isEmpty()) firstText else null,
                selectedImageId = if (allStrokeIds.isEmpty()) firstImage else null,
                openDialog = null
            )
        }
        onCanvasInvalidated?.invoke()
    }

    fun clearSelection() {
        clearSelectionInternal()
        onCanvasInvalidated?.invoke()
    }

    private fun clearSelectionInternal() {
        _state.update {
            it.copy(
                selectedStrokeIds = emptySet(),
                selectedTapeIds = emptySet(),
                selectedTextId = null,
                selectedBlockId = null,
                selectedImageId = null
            )
        }
    }

    fun translateSelectionLive(dxNorm: Float, dyNorm: Float) {
        val cur = _state.value
        if (cur.selectedStrokeIds.isNotEmpty()) {
            val moved = snapshot.strokes.map { s ->
                if (s.id !in cur.selectedStrokeIds) s
                else s.copy(points = s.points.map { p -> p.copy(x = p.x + dxNorm, y = p.y + dyNorm) })
            }
            snapshot = snapshot.copy(strokes = moved)
        }
        if (cur.selectedTapeIds.isNotEmpty()) {
            snapshot = snapshot.copy(
                tapes = snapshot.tapes.map { tape ->
                    if (tape.id !in cur.selectedTapeIds) tape
                    else tape.copy(points = tape.points.map { point ->
                        point.copy(
                            x = (point.x + dxNorm).coerceIn(-0.2f, 1.2f),
                            y = (point.y + dyNorm).coerceIn(-0.2f, 1.2f)
                        )
                    })
                }
            )
        }
        cur.selectedBlockId?.let { id ->
            snapshot = snapshot.copy(
                blocks = snapshot.blocks.map { b ->
                    if (b.id != id) b else b.copy(x = (b.x + dxNorm).coerceIn(-0.2f, 0.92f), y = (b.y + dyNorm).coerceIn(-0.1f, 0.92f))
                }
            )
        }
        cur.selectedTextId?.let { id ->
            snapshot = snapshot.copy(
                texts = snapshot.texts.map { t ->
                    if (t.id != id) t else t.copy(x = (t.x + dxNorm).coerceIn(0.02f, 0.95f), y = (t.y + dyNorm).coerceIn(0.03f, 0.97f))
                }
            )
        }
        cur.selectedImageId?.let { id ->
            snapshot = snapshot.copy(
                images = snapshot.images.map { img ->
                    if (img.id != id) img else img.copy(x = (img.x + dxNorm).coerceIn(-0.2f, 0.92f), y = (img.y + dyNorm).coerceIn(-0.1f, 0.92f))
                }
            )
        }
        onCanvasInvalidated?.invoke()
    }

    fun transformSelectionLive(
        before: AnnotationSnapshot,
        pivotX: Float,
        pivotY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        scaleX: Float,
        scaleY: Float,
        rotation: Float
    ) {
        val cur = _state.value
        val safeScaleX = scaleX.coerceIn(0.05f, 20f)
        val safeScaleY = scaleY.coerceIn(0.05f, 20f)
        val pivotNormX = pivotX / viewportWidth
        val pivotNormY = pivotY / viewportHeight
        val angle = Math.toRadians(rotation.toDouble())
        val cosine = cos(angle).toFloat()
        val sine = sin(angle).toFloat()

        fun transformPoint(x: Float, y: Float, rotate: Boolean = true): Offset {
            val scaledX = (x - pivotNormX) * safeScaleX
            val scaledY = (y - pivotNormY) * safeScaleY
            return if (rotate) {
                Offset(
                    (pivotNormX + scaledX * cosine - scaledY * sine).coerceIn(0f, 1f),
                    (pivotNormY + scaledX * sine + scaledY * cosine).coerceIn(0f, 1f)
                )
            } else {
                Offset(
                    (pivotNormX + scaledX).coerceIn(0f, 1f),
                    (pivotNormY + scaledY).coerceIn(0f, 1f)
                )
            }
        }

        val strokes = before.strokes.map { stroke ->
            if (stroke.id !in cur.selectedStrokeIds) stroke
            else stroke.copy(points = stroke.points.map { point ->
                val transformed = transformPoint(point.x, point.y)
                point.copy(x = transformed.x, y = transformed.y)
            })
        }
        val blocks = before.blocks.map { block ->
            if (block.id != cur.selectedBlockId) block
            else {
                val width = (block.width * safeScaleX).coerceIn(0.02f, 0.98f)
                val height = (block.height * safeScaleY).coerceIn(0.02f, 0.98f)
                val topLeft = transformPoint(block.x, block.y, rotate = false)
                block.copy(
                    x = topLeft.x.coerceIn(0f, 1f - width),
                    y = topLeft.y.coerceIn(0f, 1f - height),
                    width = width,
                    height = height
                )
            }
        }
        val texts = before.texts.map { text ->
            if (text.id != cur.selectedTextId) text
            else {
                val position = transformPoint(text.x, text.y)
                text.copy(
                    x = position.x,
                    y = position.y,
                    size = (text.size * sqrt(safeScaleX * safeScaleY)).coerceIn(6f, 400f),
                    boxWidth = (text.boxWidth * safeScaleX).coerceIn(0.05f, 1f),
                    rotation = ((text.rotation + rotation) % 360f + 360f) % 360f
                )
            }
        }
        val images = before.images.map { image ->
            if (image.id != cur.selectedImageId) image
            else {
                val centerX = image.x + image.width / 2f
                val centerY = image.y + image.height / 2f
                val center = transformPoint(centerX, centerY)
                val width = (image.width * safeScaleX).coerceIn(0.02f, 0.98f)
                val height = (image.height * safeScaleY).coerceIn(0.02f, 0.98f)
                image.copy(
                    x = (center.x - width / 2f).coerceIn(0f, 1f - width),
                    y = (center.y - height / 2f).coerceIn(0f, 1f - height),
                    width = width,
                    height = height,
                    rotation = ((image.rotation + rotation) % 360f + 360f) % 360f
                )
            }
        }
        val tapes = before.tapes.map { tape ->
            if (tape.id !in cur.selectedTapeIds) tape
            else tape.copy(
                points = tape.points.map { point ->
                    val transformed = transformPoint(point.x, point.y)
                    point.copy(x = transformed.x, y = transformed.y)
                },
                style = tape.style.copy(widthDp = tape.style.widthDp * sqrt(safeScaleX * safeScaleY))
            )
        }
        snapshot = before.copy(strokes = strokes, blocks = blocks, texts = texts, images = images, tapes = tapes)
        onCanvasInvalidated?.invoke()
    }

    fun commitLiveTransform(beforeSnapshot: AnnotationSnapshot) {
        if (beforeSnapshot != snapshot) {
            pushHistory(beforeSnapshot)
        }
    }

    fun restoreLiveSnapshot(beforeSnapshot: AnnotationSnapshot) {
        snapshot = beforeSnapshot
        onCanvasInvalidated?.invoke()
    }

    fun transformSelection(scale: Float = 1f, rotation: Float = 0f, flipX: Boolean = false, flipY: Boolean = false) {
        val cur = _state.value
        if (!cur.hasSelection) return
        val before = snapshot
        if (cur.selectedStrokeIds.isNotEmpty()) {
            snapshot = snapshot.copy(
                strokes = InkSelection.transform(
                    strokes = snapshot.strokes,
                    ids = cur.selectedStrokeIds,
                    scale = scale,
                    rotation = rotation,
                    flipX = flipX,
                    flipY = flipY
                )
            )
        }
        cur.selectedBlockId?.let { id ->
            snapshot = snapshot.copy(
                blocks = snapshot.blocks.map { b ->
                    if (b.id != id) b else b.copy(
                        width = (b.width * scale).coerceIn(0.18f, 0.85f),
                        height = (b.height * scale).coerceIn(0.12f, 0.65f)
                    )
                }
            )
        }
        cur.selectedTextId?.let { id ->
            snapshot = snapshot.copy(
                texts = snapshot.texts.map { t ->
                    if (t.id != id) t else t.copy(
                        size = (t.size * scale).coerceIn(10f, 72f),
                        rotation = (t.rotation + rotation) % 360f,
                        flipX = if (flipX) !t.flipX else t.flipX,
                        flipY = if (flipY) !t.flipY else t.flipY
                    )
                }
            )
        }
        cur.selectedImageId?.let { id ->
            snapshot = snapshot.copy(
                images = snapshot.images.map { img ->
                    if (img.id != id) img else img.copy(
                        width = (img.width * scale).coerceIn(0.08f, 0.92f),
                        height = (img.height * scale).coerceIn(0.06f, 0.85f),
                        rotation = (img.rotation + rotation) % 360f,
                        flipX = if (flipX) !img.flipX else img.flipX,
                        flipY = if (flipY) !img.flipY else img.flipY
                    )
                }
            )
        }
        if (cur.selectedTapeIds.isNotEmpty()) {
            val selected = snapshot.tapes.filter { it.id in cur.selectedTapeIds }
            val points = selected.flatMap { it.points }
            if (points.isNotEmpty()) {
                val centerX = (points.minOf { it.x } + points.maxOf { it.x }) / 2f
                val centerY = (points.minOf { it.y } + points.maxOf { it.y }) / 2f
                val scaleX = if (flipX) -scale else scale
                val scaleY = if (flipY) -scale else scale
                val angle = Math.toRadians(rotation.toDouble())
                val cosine = cos(angle).toFloat()
                val sine = sin(angle).toFloat()
                snapshot = snapshot.copy(
                    tapes = snapshot.tapes.map { tape ->
                        if (tape.id !in cur.selectedTapeIds) tape
                        else tape.copy(
                            points = tape.points.map { point ->
                                val x = (point.x - centerX) * scaleX
                                val y = (point.y - centerY) * scaleY
                                point.copy(
                                    x = (centerX + x * cosine - y * sine).coerceIn(0f, 1f),
                                    y = (centerY + x * sine + y * cosine).coerceIn(0f, 1f)
                                )
                            },
                            style = tape.style.copy(widthDp = (tape.style.widthDp * scale).coerceIn(1f, 500f))
                        )
                    }
                )
            }
        }
        pushHistory(before)
    }

    fun copySelection() {
        val cur = _state.value
        if (!cur.hasSelection) return
        clipboardStrokes = snapshot.strokes.filter { it.id in cur.selectedStrokeIds }
        clipboardTapes = snapshot.tapes.filter { it.id in cur.selectedTapeIds }
        clipboardText = cur.selectedTextId?.let { id -> snapshot.texts.firstOrNull { it.id == id } }
        clipboardBlock = cur.selectedBlockId?.let { id -> snapshot.blocks.firstOrNull { it.id == id } }
        clipboardImage = cur.selectedImageId?.let { id -> snapshot.images.firstOrNull { it.id == id } }
        syncDocumentFlags()
    }

    fun duplicateSelection() {
        copySelection()
        pasteClipboard()
    }

    fun pasteClipboard() {
        val hasClip = clipboardStrokes.isNotEmpty() || clipboardTapes.isNotEmpty() ||
            clipboardText != null || clipboardBlock != null || clipboardImage != null
        if (!hasClip) return
        val before = snapshot
        val dx = 0.035f
        val dy = 0.03f
        val pastedStrokes = clipboardStrokes.map { s ->
            s.copy(
                id = UUID.randomUUID().toString(),
                points = s.points.map { p ->
                    p.copy(x = (p.x + dx).coerceIn(0f, 1f), y = (p.y + dy).coerceIn(0f, 1f))
                }
            )
        }
        val pastedTapes = clipboardTapes.map { tape ->
            tape.copy(
                id = UUID.randomUUID().toString(),
                points = tape.points.map { point ->
                    point.copy(x = (point.x + dx).coerceIn(0f, 1f), y = (point.y + dy).coerceIn(0f, 1f))
                },
                peeled = false
            )
        }
        val pastedText = clipboardText?.let {
            it.copy(id = UUID.randomUUID().toString(), x = (it.x + dx).coerceIn(0.05f, 0.85f), y = (it.y + dy).coerceIn(0.08f, 0.90f))
        }
        val pastedBlock = clipboardBlock?.let {
            it.copy(id = UUID.randomUUID().toString(), x = (it.x + dx).coerceIn(0.05f, 0.72f), y = (it.y + dy).coerceIn(0.08f, 0.76f))
        }
        val pastedImage = clipboardImage?.let {
            it.copy(id = UUID.randomUUID().toString(), x = (it.x + dx).coerceIn(0.05f, 0.75f), y = (it.y + dy).coerceIn(0.08f, 0.76f))
        }

        snapshot = snapshot.copy(
            strokes = snapshot.strokes + pastedStrokes,
            tapes = snapshot.tapes + pastedTapes,
            texts = snapshot.texts + listOfNotNull(pastedText),
            blocks = snapshot.blocks + listOfNotNull(pastedBlock),
            images = snapshot.images + listOfNotNull(pastedImage)
        )
        _state.update {
            it.copy(
                activeTool = AnnotationTool.LASSO,
                selectedStrokeIds = pastedStrokes.map { s -> s.id }.toSet(),
                selectedTapeIds = pastedTapes.map { tape -> tape.id }.toSet(),
                selectedTextId = pastedText?.id,
                selectedBlockId = pastedBlock?.id,
                selectedImageId = pastedImage?.id,
                openDialog = null
            )
        }
        pushHistory(before)
    }

    fun deleteSelection() {
        val cur = _state.value
        if (!cur.hasSelection) return
        val before = snapshot
        snapshot = snapshot.copy(
            strokes = snapshot.strokes.filterNot { it.id in cur.selectedStrokeIds },
            tapes = snapshot.tapes.filterNot { it.id in cur.selectedTapeIds },
            texts = snapshot.texts.filterNot { it.id == cur.selectedTextId },
            blocks = snapshot.blocks.filterNot { it.id == cur.selectedBlockId },
            images = snapshot.images.filterNot { it.id == cur.selectedImageId }
        )
        clearSelectionInternal()
        pushHistory(before)
    }

    fun editSelectedItem() {
        val cur = _state.value
        cur.selectedBlockId?.let { openStickyEditor(it); return }
        cur.selectedTextId?.let { openTextDialog(it); return }
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(snapshot)
        snapshot = previous
        clearSelectionInternal()
        syncDocumentFlags()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(snapshot)
        snapshot = next
        clearSelectionInternal()
        syncDocumentFlags()
    }

    fun clearAllAnnotations() {
        val hasAny = snapshot.strokes.isNotEmpty() || snapshot.texts.isNotEmpty() ||
            snapshot.images.isNotEmpty() || snapshot.blocks.isNotEmpty() || snapshot.tapes.isNotEmpty()
        if (!hasAny) {
            closeDialog()
            return
        }
        val before = snapshot
        snapshot = AnnotationSnapshot()
        clearSelectionInternal()
        closeDialog()
        pushHistory(before)
    }

    fun handlePenClickAction(action: PenClickAction) {
        when (action) {
            PenClickAction.None -> Unit
            PenClickAction.SwitchEraser -> {
                if (_state.value.activeTool == AnnotationTool.ERASER) switchToPreviousTool()
                else selectTool(AnnotationTool.ERASER)
            }
            PenClickAction.PreviousTool -> switchToPreviousTool()
            PenClickAction.Lasso -> selectTool(AnnotationTool.LASSO)
            PenClickAction.Undo -> undo()
            PenClickAction.Redo -> redo()
            PenClickAction.PenPicker -> toggleDialog(AnnotationToolDialogType.PEN_BRUSH)
        }
    }

    private companion object {
        const val MAX_UNDO_STEPS = 60
        const val KEY_SELECTED_BRUSH_ID = "selected_brush_id"
        const val KEY_TAPE_MODE = "tape_mode"
        const val KEY_TAPE_PATTERN = "tape_pattern"
        const val KEY_TAPE_WIDTH = "tape_width"
        const val KEY_TAPE_COLOR = "tape_color"
        const val KEY_ERASER_MODE = "eraser_mode"
        const val KEY_ERASER_WIDTH = "eraser_width"
        const val KEY_ERASER_AUTO_DESELECT = "eraser_auto_deselect"
        const val KEY_LASER_COLOR = "laser_color"
        const val KEY_LASER_DOT = "laser_dot"
        const val KEY_LASER_MODE = "laser_mode"
        const val KEY_LASER_FADE = "laser_fade"
        const val KEY_SHAPE_KIND = "shape_kind"
        const val KEY_SHAPE_LINE_STYLE = "shape_line_style"
        const val KEY_SHAPE_WIDTH = "shape_width"
        const val KEY_SHAPE_FILLED = "shape_filled"
        const val KEY_LASSO_KIND = "lasso_kind"
        const val KEY_LASSO_AUTO_SWITCH = "lasso_auto_switch"
        const val KEY_FILL_OPACITY = "fill_opacity"
        const val KEY_INK_COLOR = "ink_color"
        const val KEY_RECENT_INK_COLORS = "recent_ink_colors"
        const val KEY_PRESSURE_THRESHOLD = "pressure_threshold"
        const val KEY_PRESSURE_CURVE_PRESET = "pressure_curve_preset"
        const val KEY_PRESSURE_CURVE_POINTS = "pressure_curve_points"
        const val KEY_PRESSURE_CURVE_ENABLED = "pressure_curve_enabled"
        const val KEY_VELOCITY_CURVE_PRESET = "velocity_curve_preset"
        const val KEY_VELOCITY_CURVE_POINTS = "velocity_curve_points"
        const val KEY_VELOCITY_CURVE_ENABLED = "velocity_curve_enabled"
        const val KEY_TILT_CURVE_PRESET = "tilt_curve_preset"
        const val KEY_TILT_CURVE_POINTS = "tilt_curve_points"
        const val KEY_TILT_CURVE_ENABLED = "tilt_curve_enabled"
        const val KEY_FINGER_DRAWS = "finger_draws"
        const val KEY_HOLD_TO_SNAP = "hold_to_snap"
    }
}
