package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.provider.DocumentsContract
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.example.data.SafStorageHelper
import com.example.service.cropTopInset
import com.example.annotation.AnnotationEngineController
import com.example.annotation.AnnotationTool
import com.example.annotation.AnnotationToolDialogType
import com.example.annotation.AnnotationUiState
import com.example.annotation.BrushStyle
import com.example.annotation.BrushCatalog
import com.example.annotation.EraserMode
import com.example.annotation.InkPoint
import com.example.annotation.InkStroke
import com.example.annotation.InkTape
import com.example.annotation.InkTapeGeometry
import com.example.annotation.InkTapeStyle
import com.example.annotation.Ruler
import com.example.annotation.ShapeGeometry
import com.example.annotation.ShapeKind
import com.example.annotation.ShapeLibrary
import com.example.annotation.SolidPen
import com.example.annotation.TapeMode
import com.example.annotation.TapePattern
import com.example.annotation.VariableWidthInk
import com.example.annotation.laserAlphaForIdleTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `cropping the status bar removes only the top capture rows`() {
        val source = Bitmap.createBitmap(2, 4, Bitmap.Config.ARGB_8888)
        source.setPixel(0, 0, android.graphics.Color.RED)
        source.setPixel(0, 1, android.graphics.Color.GREEN)
        source.setPixel(0, 2, android.graphics.Color.BLUE)
        source.setPixel(0, 3, android.graphics.Color.WHITE)

        val cropped = cropTopInset(source, 1)

        assertEquals(3, cropped.height)
        assertEquals(android.graphics.Color.GREEN, cropped.getPixel(0, 0))
        assertEquals(android.graphics.Color.BLUE, cropped.getPixel(0, 1))
        assertEquals(4, source.height)
        cropped.recycle()
        source.recycle()
    }

    @Test
    fun `shape library groups and ordering match reference presets`() {
        val expected = listOf(
            "Basic" to "Line Arrow Rectangle RoundedRectangle Square Capsule Ellipse Circle Triangle RightTriangle Diamond Parallelogram Trapezoid Pentagon Hexagon Octagon Star Cross Heart Cloud Pie Crescent Ring FreePolygon Arc WavyLine Curve",
            "Flowchart" to "Rectangle RoundedRectangle Diamond Parallelogram Capsule Hexagon PredefinedProcess InternalStorage Document ManualInput ManualOperation OffPage Delay Display Cylinder Circle SummingJunction OrJunction Merge FlowPreparation MultiDocument DirectAccessStorage StoredData FlowSort FlowDatabase Triangle",
            "Arrows & callouts" to "BlockRight BlockLeft BlockUp BlockDown BlockLeftRight BlockUpDown BlockFourWay Chevron HomePlate CalloutRect CalloutRounded CalloutOval Starburst BentArrow UTurnArrow NotchedRightArrow CurvedRightArrow CurvedLeftArrow CircularArrow StripedRightArrow BentUpArrow LeftUpArrow ThoughtBubble LineCallout",
            "3D & math" to "Cube Cuboid Pyramid Cone Cylinder Sphere Hemisphere TriPrism Frustum Axes2D Axes3D DoubleArrow NumberGrid Angle RightAngle Brace Bracket Paren Tetrahedron HexagonalPrism NumberLine",
            "Connectors" to "Line Arrow DoubleArrow ElbowLine ElbowArrow ElbowDouble SCurve SCurveArrow SCurveDouble RoundedConnector RoundedArrowConnector RoundedDoubleArrowConnector",
            "UML" to "Arrow Inheritance Realization Dependency Aggregation Composition UmlAssociationElbow UmlInheritanceElbow UmlRealizationElbow UmlDependencyElbow UmlAggregationElbow UmlCompositionElbow"
        ).map { (group, kinds) -> group to kinds.split(' ') }

        assertEquals(
            expected,
            ShapeLibrary.groups.map { (group, kinds) -> group to kinds.map { it.name } }
        )
    }

    @Test
    fun `every shape kind produces finite geometry`() {
        ShapeKind.entries.forEach { kind ->
            val points = ShapeGeometry.coded(
                kind = kind,
                start = Offset(0.1f, 0.1f),
                end = Offset(0.9f, 0.9f),
                width = 400f,
                height = 700f
            )

            assertTrue("$kind should have geometry", points.isNotEmpty())
            assertTrue(
                "$kind should contain only finite points",
                points.all { (point, _) -> point.x.isFinite() && point.y.isFinite() }
            )
        }
    }

    @Test
    fun `compound presets keep fill holes and dashed UML edges distinct`() {
        fun coded(kind: ShapeKind) = ShapeGeometry.coded(
            kind = kind,
            start = Offset(0.1f, 0.1f),
            end = Offset(0.9f, 0.9f),
            width = 400f,
            height = 700f
        )

        val ring = coded(ShapeKind.Ring).mapIndexed { index, (point, pressure) ->
            InkPoint(point.x, point.y, pressure = pressure, elapsedMillis = index.toLong())
        }
        assertEquals(2, SolidPen.silhouetteContours(ring, SolidPen.SILHOUETTE).size)
        assertTrue(coded(ShapeKind.Realization).any { it.second == SolidPen.HIDDEN })
        assertTrue(coded(ShapeKind.UmlRealizationElbow).any { it.second == SolidPen.HIDDEN })
        assertTrue(coded(ShapeKind.MultiDocument).count { it.second == SolidPen.LIFT } >= 3)
        assertFalse(ShapeKind.NumberLine.closed)
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Inkora", appName)
    }

    @Test
    fun `shape toolbar tap opens its options and Folio default eraser settings are used`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        controller.onToolbarToolTapped(AnnotationTool.SHAPE, AnnotationToolDialogType.SHAPES)

        assertEquals(AnnotationTool.SHAPE, controller.state.value.activeTool)
        assertEquals(AnnotationToolDialogType.SHAPES, controller.state.value.openDialog)
        assertEquals(EraserMode.Stroke, controller.state.value.eraserMode)
        assertEquals(22f, controller.state.value.eraserWidth)
        assertEquals(3f, controller.state.value.shapeWidth)

        controller.onToolbarToolTapped(AnnotationTool.LASER, AnnotationToolDialogType.LASER)
        assertEquals(AnnotationToolDialogType.LASER, controller.state.value.openDialog)

        controller.onToolbarToolTapped(AnnotationTool.LASSO, AnnotationToolDialogType.LASSO)
        controller.setSelection(strokeIds = setOf("stroke"))
        controller.selectTool(AnnotationTool.PEN, preserveSelection = true)
        assertEquals(setOf("stroke"), controller.state.value.selectedStrokeIds)
    }

    @Test
    fun `selected ink color persists and tints brushes without changing their opacity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        controller.onToolbarToolTapped(AnnotationTool.PEN, AnnotationToolDialogType.COLOR_PICKER)
        assertEquals(AnnotationToolDialogType.COLOR_PICKER, controller.state.value.openDialog)
        controller.setInkColor(0x0012AB34)

        assertEquals(null, controller.state.value.openDialog)
        assertEquals(0xFF12AB34.toInt(), controller.state.value.inkColor)
        assertEquals(0xFF12AB34.toInt(), controller.state.value.recentInkColors.first())
        assertEquals(0xFF12AB34.toInt(), AnnotationEngineController(context).state.value.inkColor)

        val state = AnnotationUiState(
            brushPresets = listOf(
                BrushStyle(name = "Pen", width = 2f, color = 0x55112233, presetId = "Pen")
            ),
            selectedBrushId = "Pen",
            inkColor = 0xFF12AB34.toInt()
        )
        assertEquals(0x5512AB34, state.selectedBrush.color)
    }

    @Test
    fun `pen neon and scale settings persist across Pen variants only`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        controller.updateSelectedBrush {
            it.copy(
                neon = true,
                neonStrength = 0.82f,
                scale = false,
                speedStrength = 0.72f,
                speedConfigured = true,
                speedSmoothing = 37f,
                speedTop = 0.8f,
                speedPressureEnabled = false,
                speedPressureMinFactor = 0.22f,
                taperPressureEnabled = true,
                taperPressureMinFactor = 0.48f,
                taperEnabled = true,
                taperMinFactor = 0.18f
            )
        }

        val reopened = AnnotationEngineController(context)
        assertTrue(reopened.state.value.selectedBrush.neon)
        assertEquals(0.82f, reopened.state.value.selectedBrush.neonStrength, 0.001f)
        assertFalse(reopened.state.value.selectedBrush.scale)
        assertEquals(0.72f, reopened.state.value.selectedBrush.speedStrength, 0.001f)
        assertTrue(reopened.state.value.selectedBrush.speedConfigured)
        assertEquals(37f, reopened.state.value.selectedBrush.speedSmoothing, 0.001f)
        assertEquals(0.8f, reopened.state.value.selectedBrush.speedTop, 0.001f)
        assertFalse(reopened.state.value.selectedBrush.speedPressureEnabled)
        assertEquals(0.22f, reopened.state.value.selectedBrush.speedPressureMinFactor, 0.001f)
        assertTrue(reopened.state.value.selectedBrush.taperPressureEnabled)
        assertEquals(0.48f, reopened.state.value.selectedBrush.taperPressureMinFactor, 0.001f)
        assertTrue(reopened.state.value.selectedBrush.taperEnabled)
        assertEquals(0.18f, reopened.state.value.selectedBrush.taperMinFactor, 0.001f)
        assertEquals(1f, reopened.state.value.selectedBrush.widthAtZoom(2f), 0.001f)

        reopened.selectBrushVariant(BrushCatalog.forType("Pen").last())
        assertTrue(reopened.state.value.selectedBrush.neon)
        assertFalse(reopened.state.value.selectedBrush.scale)

        reopened.selectBrushType("Pencil")
        assertFalse(reopened.state.value.selectedBrush.neon)
        assertTrue(reopened.state.value.selectedBrush.scale)
        assertEquals(3f, reopened.state.value.selectedBrush.widthAtZoom(2f), 0.001f)
    }

    @Test
    fun `speed and taper width profiles respond to stroke timing and length`() {
        fun stroke(times: List<Long>) = InkStroke(
            brush = "Pen",
            width = 5f,
            color = 0xFF112233.toInt(),
            points = listOf(0.1f, 0.2f, 0.3f).mapIndexed { index, x ->
                InkPoint(x, 0.5f, pressure = 0.8f, elapsedMillis = times[index])
            },
            speedStrength = 0.8f,
            speedSmoothing = 0f,
            speedTop = 0.6f
        )

        val slow = VariableWidthInk.widthFactors(stroke(listOf(0L, 500L, 1_000L)), 600f, 600f, 1f)
        val fast = VariableWidthInk.widthFactors(stroke(listOf(0L, 10L, 20L)), 600f, 600f, 1f)
        assertTrue(fast.average() < slow.average())

        val taper = stroke(listOf(0L, 500L, 1_000L)).copy(
            speedStrength = 0f,
            taperEnabled = true,
            taperMinFactor = 0.2f
        )
        val taperedWidths = VariableWidthInk.widthFactors(taper, 600f, 600f, 1f)
        assertTrue(taperedWidths.first() > taperedWidths.last())

        val shortTaper = taper.copy(
            points = listOf(
                InkPoint(0.1f, 0.5f, pressure = 0.8f),
                InkPoint(0.105f, 0.5f, pressure = 0.8f)
            )
        )
        val shortWidths = VariableWidthInk.widthFactors(shortTaper, 600f, 600f, 1f)
        assertEquals(shortWidths.first(), shortWidths.last(), 0.001f)

        val zoomSensitiveTaper = taper.copy(
            points = listOf(
                InkPoint(0.1f, 0.5f, pressure = 0.8f),
                InkPoint(0.11f, 0.5f, pressure = 0.8f)
            )
        )
        val zoomedOut = VariableWidthInk.widthFactors(zoomSensitiveTaper, 600f, 600f, 1f, 0.5f)
        val zoomedIn = VariableWidthInk.widthFactors(zoomSensitiveTaper, 600f, 600f, 1f, 2f)
        assertEquals(zoomedOut.first(), zoomedOut.last(), 0.001f)
        assertTrue(zoomedIn.first() > zoomedIn.last())

        val pressureStroke = stroke(listOf(0L, 500L, 1_000L)).copy(
            speedStrength = 0f,
            points = listOf(
                InkPoint(0.1f, 0.5f, pressure = 0f),
                InkPoint(0.5f, 0.5f, pressure = 1f)
            ),
            pressureEnabled = true,
            pressureMinFactor = 0.2f
        )
        val pressureWidths = VariableWidthInk.widthFactors(pressureStroke, 600f, 600f, 1f)
        val fixedWidths = VariableWidthInk.widthFactors(
            pressureStroke.copy(pressureEnabled = false),
            600f,
            600f,
            1f
        )
        assertTrue(pressureWidths.first() < pressureWidths.last())
        assertEquals(fixedWidths.first(), fixedWidths.last(), 0.001f)
    }

    @Test
    fun `speed and taper activation preserve lasso selection for selection actions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        controller.setSelection(strokeIds = setOf("selected-stroke"))
        controller.applyBrushEffect(AnnotationTool.SPEED, controller.state.value.selectedBrush)

        assertEquals(AnnotationTool.SPEED, controller.state.value.activeTool)
        assertEquals(setOf("selected-stroke"), controller.state.value.selectedStrokeIds)
        assertTrue(controller.state.value.hasSelection)

        controller.applyBrushEffect(AnnotationTool.TAPER, controller.state.value.selectedBrush)

        assertEquals(AnnotationTool.TAPER, controller.state.value.activeTool)
        assertEquals(setOf("selected-stroke"), controller.state.value.selectedStrokeIds)
        assertTrue(controller.state.value.hasSelection)
    }

    @Test
    fun `tape activation and shortcut deactivation preserve lasso selection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        controller.selectTool(AnnotationTool.LASSO)
        controller.setSelection(strokeIds = setOf("selected-stroke"))
        controller.selectTool(AnnotationTool.TAPE, preserveSelection = true)

        assertEquals(AnnotationTool.TAPE, controller.state.value.activeTool)
        assertTrue(controller.state.value.hasSelection)

        controller.switchToPreviousTool(preserveSelection = true)

        assertEquals(AnnotationTool.LASSO, controller.state.value.activeTool)
        assertEquals(setOf("selected-stroke"), controller.state.value.selectedStrokeIds)
    }

    @Test
    fun `eye double tap toggle blocks and restores finger passthrough`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        assertFalse(controller.state.value.fingerInputBlocked)
        assertFalse(controller.needsCanvasTouchWindow)

        controller.toggleFingerInputBlocked()
        assertTrue(controller.state.value.fingerInputBlocked)
        assertTrue(controller.needsCanvasTouchWindow)

        controller.toggleFingerInputBlocked()
        assertFalse(controller.state.value.fingerInputBlocked)
        assertFalse(controller.needsCanvasTouchWindow)
    }

    @Test
    fun `tape style persists and tape peeling participates in undo history`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        val tapeStyle = InkTapeStyle(
            mode = TapeMode.FREEHAND,
            pattern = TapePattern.DOTS,
            widthDp = 36f,
            color = 0xFF71DCC8.toInt()
        )
        controller.updateTapeStyle(tapeStyle)
        controller.selectTool(AnnotationTool.TAPE)
        assertTrue(controller.needsCanvasTouchWindow)
        assertEquals(tapeStyle, AnnotationEngineController(context).state.value.tapeStyle)

        controller.addTape(
            InkTape(
                points = listOf(InkPoint(0.1f, 0.5f), InkPoint(0.5f, 0.5f)),
                style = tapeStyle
            )
        )
        assertTrue(controller.state.value.hasAnnotations)
        assertTrue(controller.toggleTapeAt(0.3f, 0.5f, 600f, 600f, 1f, 1f))
        assertTrue(controller.currentSnapshot.tapes.single().peeled)

        controller.undo()
        assertFalse(controller.currentSnapshot.tapes.single().peeled)
        controller.undo()
        assertTrue(controller.currentSnapshot.tapes.isEmpty())
        controller.redo()
        assertEquals(1, controller.currentSnapshot.tapes.size)

        controller.setAllTapesPeeled(true)
        assertTrue(controller.currentSnapshot.tapes.single().peeled)
        controller.setAllTapesPeeled(false)
        assertFalse(controller.currentSnapshot.tapes.single().peeled)
    }

    @Test
    fun `lasso-selected tape supports bounds move color duplicate and delete`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        val tape = InkTape(
            points = listOf(InkPoint(0.1f, 0.5f), InkPoint(0.5f, 0.5f)),
            style = InkTapeStyle(mode = TapeMode.FREEHAND)
        )
        controller.addTape(tape)
        val polygon = listOf(
            androidx.compose.ui.geometry.Offset(0.2f, 0.45f),
            androidx.compose.ui.geometry.Offset(0.4f, 0.45f),
            androidx.compose.ui.geometry.Offset(0.4f, 0.55f),
            androidx.compose.ui.geometry.Offset(0.2f, 0.55f)
        )

        assertTrue(InkTapeGeometry.intersectsPolygon(tape, polygon, 1000f, 1000f, 1f, 1f))
        assertTrue(InkTapeGeometry.selectionBounds(tape, 1000f, 1000f, 1f, 1f) != null)

        controller.setSelection(tapeIds = setOf(tape.id))
        assertTrue(controller.state.value.hasSelection)
        val beforeMove = controller.currentSnapshot
        controller.translateSelectionLive(0.1f, 0f)
        controller.commitLiveTransform(beforeMove)
        assertEquals(0.2f, controller.currentSnapshot.tapes.single().points.first().x, 0.001f)

        controller.setInkColor(0xFFAABBCC.toInt())
        assertEquals(0xFFAABBCC.toInt(), controller.currentSnapshot.tapes.single().style.color)
        controller.duplicateSelection()
        assertEquals(2, controller.currentSnapshot.tapes.size)
        assertEquals(1, controller.state.value.selectedTapeIds.size)
        controller.deleteSelection()
        assertEquals(1, controller.currentSnapshot.tapes.size)
        assertFalse(controller.state.value.hasSelection)
    }

    @Test
    fun `screen color preview can cancel and selection recoloring is undoable`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        val stroke = InkStroke(
            id = "selected-stroke",
            brush = "Pen",
            width = 3f,
            color = 0xFF112233.toInt(),
            points = listOf(InkPoint(0.1f, 0.2f)),
            filled = true,
            fillColor = 0x66112233
        )
        controller.addStroke(stroke)
        controller.setSelection(strokeIds = setOf(stroke.id))

        controller.beginScreenColorPicking(0xFF445566.toInt())
        controller.previewScreenColor(0xFF778899.toInt())
        controller.cancelScreenColorPicking(reopenPicker = true)

        assertEquals(0xFF112233.toInt(), controller.currentSnapshot.strokes.single().color)
        assertEquals(AnnotationToolDialogType.COLOR_PICKER, controller.state.value.openDialog)
        assertEquals(null, controller.state.value.screenColorPreview)

        controller.setInkColor(0xFFAABBCC.toInt())
        assertEquals(0xFFAABBCC.toInt(), controller.currentSnapshot.strokes.single().color)
        assertEquals(0x66AABBCC, controller.currentSnapshot.strokes.single().fillColor)
        controller.undo()
        assertEquals(0xFF112233.toInt(), controller.currentSnapshot.strokes.single().color)
        assertEquals(0x66112233, controller.currentSnapshot.strokes.single().fillColor)
    }

    @Test
    fun `blank sticky drafts are discarded and only text saves create notes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        val blankDraft = controller.addStickyNote()
        assertTrue(controller.currentSnapshot.blocks.isEmpty())
        assertEquals(blankDraft, controller.stickyNoteForEditing(blankDraft.id))

        controller.updateStickyNote(blankDraft.id, " \n\t", blankDraft.fill, blankDraft.textSize)
        assertTrue(controller.currentSnapshot.blocks.isEmpty())

        val draft = controller.addStickyNote()
        controller.updateStickyNote(draft.id, "A note", draft.fill, draft.textSize)
        assertEquals("A note", controller.currentSnapshot.blocks.single().text)
    }

    @Test
    fun `dismissing a blank sticky draft does not add a note`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        controller.addStickyNote()
        controller.closeDialog()

        assertTrue(controller.currentSnapshot.blocks.isEmpty())
    }

    @Test
    fun `pinch zoom preserves its focal point and clamps the zoom range`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        controller.zoomAround(2f, 100f, 50f)

        assertEquals(2f, controller.state.value.zoom)
        assertEquals(-100f, controller.state.value.panX)
        assertEquals(-50f, controller.state.value.panY)

        controller.zoomAround(10f, 100f, 50f)

        assertEquals(5f, controller.state.value.zoom)
        assertEquals(-300f, controller.state.value.panX)
        assertEquals(-150f, controller.state.value.panY)
    }

    @Test
    fun `visible ruler enables finger input for ruler gestures`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("inkora_annotation_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = AnnotationEngineController(context)
        assertFalse(controller.needsCanvasTouchWindow)

        controller.toggleRuler()

        assertTrue(controller.needsCanvasTouchWindow)
        controller.toggleRuler()
        assertFalse(controller.needsCanvasTouchWindow)
    }

    @Test
    fun `ruler projects writing onto its selected edge`() {
        val ruler = Ruler().apply { placeDefault(1080, 1920, 2f) }
        val edgePoint = ruler.projectToEdge(ruler.cx + 80f, ruler.cy + 110f, 1)

        assertEquals(ruler.thickness / 2f, ruler.across(edgePoint.x, edgePoint.y), 0.001f)
        assertEquals(192f, ruler.thickness, 0f)
    }

    @Test
    fun `ruler snaps starts on its face and just outside either edge`() {
        val ruler = Ruler().apply { placeDefault(1080, 1920, 2f) }
        val half = ruler.thickness / 2f
        val tolerance = 24f * 2f

        assertEquals(1, ruler.snapSideAt(ruler.cx, ruler.cy, tolerance))
        assertEquals(1, ruler.snapSideAt(ruler.cx, ruler.cy + half + tolerance, tolerance))
        assertEquals(-1, ruler.snapSideAt(ruler.cx, ruler.cy - half - tolerance, tolerance))
        assertTrue(ruler.snapSideAt(ruler.cx, ruler.cy + half + tolerance + 1f, tolerance) == null)
    }

    @Test
    fun `laser stays solid through activity then fades only after the shared idle delay`() {
        assertEquals(1f, laserAlphaForIdleTime(5_000L, 1_000L, 350L, active = true), 0f)
        assertEquals(1f, laserAlphaForIdleTime(999L, 1_000L, 350L, active = false), 0f)
        assertEquals(0.5f, laserAlphaForIdleTime(1_175L, 1_000L, 350L, active = false), 0.001f)
        assertEquals(0f, laserAlphaForIdleTime(1_350L, 1_000L, 350L, active = false), 0f)
    }

    @Test
    fun `sanitize session name strips invalid filename characters`() {
        assertEquals("Lecture_04", SafStorageHelper.sanitizeSessionName("  Lecture/04  "))
        assertEquals("Physics_Notes", SafStorageHelper.sanitizeSessionName("Physics:Notes"))
        assertEquals("Default", SafStorageHelper.sanitizeSessionName("   ...  "))
    }

    @Test
    fun `format tree uri display path extracts readable path`() {
        val treeUri = DocumentsContract.buildTreeDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Documents/StudyNotes"
        )
        assertEquals("Internal / Documents / StudyNotes", SafStorageHelper.formatTreeUriDisplayPath(treeUri))
    }

    @Test
    fun `app is non-launcher with no launcher activities`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(context.packageName)
        }
        val activities = context.packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        assertTrue("Expected no launcher activities for non-launcher app", activities.isEmpty())
    }

    @Test
    fun `quick settings tile service is declared`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tileIntent = Intent("android.service.quicksettings.action.QS_TILE").apply {
            setPackage(context.packageName)
        }
        val services = context.packageManager.queryIntentServices(tileIntent, 0)
        assertFalse("Expected ScreenshotTileService to be registered", services.isEmpty())
    }

    @Test
    fun `accessibility service is declared and adb setup command targets correct component`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val a11yIntent = Intent("android.accessibilityservice.AccessibilityService").apply {
            setPackage(context.packageName)
        }
        val services = context.packageManager.queryIntentServices(a11yIntent, 0)
        assertFalse("Expected SnapEdgeAccessibilityService to be registered", services.isEmpty())

        val cmd = com.example.service.SnapEdgeAccessibilityService.buildAdbOneTimeCommand(context)
        assertTrue(cmd.contains(context.packageName))
        assertTrue(cmd.contains("SnapEdgeAccessibilityService"))
        assertTrue(cmd.contains("ACCESS_RESTRICTED_SETTINGS allow"))
    }

    @Test
    fun `sequential filename formats padded count and chosen format extension`() {
        assertEquals(
            "Physics_Notes_001.png",
            SafStorageHelper.buildSequentialFileName("Physics Notes", 1, com.example.data.CaptureFormat.PNG)
        )
        assertEquals(
            "Lecture_04_012.webp",
            SafStorageHelper.buildSequentialFileName("Lecture/04", 12, com.example.data.CaptureFormat.WEBP)
        )
        assertEquals(
            "Default_105.jpg",
            SafStorageHelper.buildSequentialFileName("   ", 105, com.example.data.CaptureFormat.JPG)
        )
    }

    @Test
    fun `screen lock observer hides on screen off or locked screen on and restores on unlock`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        val shadowKeyguard = org.robolectric.Shadows.shadowOf(keyguardManager)

        val states = mutableListOf<Boolean>()
        val observer = com.example.service.ScreenLockObserver(context) { isLocked ->
            states.add(isLocked)
        }
        observer.register()
        try {
            shadowKeyguard.setKeyguardLocked(true)
            context.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            context.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            shadowKeyguard.setKeyguardLocked(false)
            context.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals(listOf(true, true, false), states)
        } finally {
            observer.unregister()
        }
    }

    @Test
    fun `gallery image item aspect ratio preserves original proportions and guards extremes`() {
        val dummyUri = android.net.Uri.parse("content://com.example/test.png")
        val portrait = com.example.data.GalleryImageItem(dummyUri, "p.png", 1080, 2400, 1L)
        val landscape = com.example.data.GalleryImageItem(dummyUri, "l.png", 1920, 1080, 1L)
        val zeroDims = com.example.data.GalleryImageItem(dummyUri, "z.png", 0, 0, 1L)
        val extremeWide = com.example.data.GalleryImageItem(dummyUri, "w.png", 5000, 100, 1L)

        assertEquals(1080f / 2400f, portrait.aspectRatio, 0.001f)
        assertEquals(1920f / 1080f, landscape.aspectRatio, 0.001f)
        assertEquals(0.5625f, zeroDims.aspectRatio, 0.001f)
        assertEquals(4.5f, extremeWide.aspectRatio, 0.001f)
    }
}
