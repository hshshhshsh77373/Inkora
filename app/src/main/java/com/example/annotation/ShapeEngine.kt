package com.example.annotation

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

/**
 * Exact Folio 3D Solid encoding (visible edges, dashed hidden edges, pen lifts, silhouette fill).
 */
object SolidPen {
    const val EDGE = 1f
    const val HIDDEN = 0.5f
    const val SILHOUETTE = 0.25f
    const val FILLED = 0.125f
    const val LIFT = 0f

    val kinds = setOf(
        ShapeKind.Cube, ShapeKind.Cuboid, ShapeKind.Pyramid, ShapeKind.Cone, ShapeKind.Cylinder,
        ShapeKind.Sphere, ShapeKind.Hemisphere, ShapeKind.TriPrism, ShapeKind.Frustum,
        ShapeKind.Tetrahedron, ShapeKind.HexagonalPrism
    )

    fun isCoded(stroke: InkStroke) = stroke.engine == "shape-v1" && stroke.points.any { it.pressure < EDGE }
    fun silhouette(points: List<InkPoint>) = points.filter { it.pressure == SILHOUETTE }
    fun silhouetteContours(points: List<InkPoint>, code: Float): List<List<InkPoint>> =
        codedContours(points, code)

    private fun codedContours(points: List<InkPoint>, code: Float): List<List<InkPoint>> = buildList {
        var contour = mutableListOf<InkPoint>()
        points.forEach { point ->
            if (point.pressure == code) {
                contour += point
            } else if (contour.isNotEmpty()) {
                add(contour)
                contour = mutableListOf()
            }
        }
        if (contour.isNotEmpty()) add(contour)
    }

    fun points(kind: ShapeKind, a: Offset, b: Offset): List<Pair<Offset, Float>>? {
        if (kind !in kinds) return null
        val out = mutableListOf<Pair<Offset, Float>>()
        fun p(x: Float, y: Float) = Offset(a.x + (b.x - a.x) * x, a.y + (b.y - a.y) * y)
        fun ps(vararg v: Pair<Float, Float>) = v.map { p(it.first, it.second) }
        fun arc(cx: Float, cy: Float, rx: Float, ry: Float, from: Double, to: Double, steps: Int = 32) =
            (0..steps).map { i -> val t = from + (to - from) * i / steps; p(cx + rx * cos(t).toFloat(), cy + ry * sin(t).toFloat()) }
        fun line(code: Float, path: List<Offset>) {
            out += path.first() to LIFT
            path.drop(1).forEach { out += it to code }
        }
        fun edge(path: List<Offset>) = line(EDGE, path)
        fun hidden(path: List<Offset>) = line(HIDDEN, path)
        fun silhouette(path: List<Offset>) { path.forEach { out += it to SILHOUETTE } }

        when (kind) {
            ShapeKind.Cube, ShapeKind.Cuboid -> {
                edge(ps(0f to 0.25f, 0.7f to 0.25f, 0.7f to 1f, 0f to 1f, 0f to 0.25f, 0.3f to 0f, 1f to 0f, 0.7f to 0.25f))
                edge(ps(1f to 0f, 1f to 0.75f, 0.7f to 1f))
                hidden(ps(0.3f to 0f, 0.3f to 0.75f, 1f to 0.75f))
                hidden(ps(0.3f to 0.75f, 0f to 1f))
                silhouette(ps(0f to 0.25f, 0.3f to 0f, 1f to 0f, 1f to 0.75f, 0.7f to 1f, 0f to 1f))
            }
            ShapeKind.Pyramid -> {
                edge(ps(0.5f to 0f, 0f to 0.72f, 0.52f to 1f, 1f to 0.72f, 0.5f to 0f))
                edge(ps(0.5f to 0f, 0.52f to 1f))
                hidden(ps(0f to 0.72f, 0.5f to 0.48f, 1f to 0.72f))
                hidden(ps(0.5f to 0f, 0.5f to 0.48f))
                silhouette(ps(0.5f to 0f, 0f to 0.72f, 0.52f to 1f, 1f to 0.72f))
            }
            ShapeKind.TriPrism -> {
                edge(ps(0f to 1f, 0.7f to 1f, 0.35f to 0.4f, 0f to 1f))
                edge(ps(0.7f to 1f, 1f to 0.6f, 0.65f to 0f, 0.35f to 0.4f))
                hidden(ps(0f to 1f, 0.3f to 0.6f, 1f to 0.6f))
                hidden(ps(0.3f to 0.6f, 0.65f to 0f))
                silhouette(ps(0f to 1f, 0.7f to 1f, 1f to 0.6f, 0.65f to 0f, 0.35f to 0.4f))
            }
            ShapeKind.Cone -> {
                val front = arc(0.5f, 0.86f, 0.5f, 0.14f, 0.0, PI)
                edge(listOf(p(0.5f, 0f)) + front + p(0.5f, 0f))
                hidden(arc(0.5f, 0.86f, 0.5f, 0.14f, PI, 2 * PI))
                silhouette(listOf(p(0.5f, 0f)) + front)
            }
            ShapeKind.Cylinder, ShapeKind.Frustum -> {
                val top = if (kind == ShapeKind.Cylinder) 0.5f else 0.3f
                val topRy = if (kind == ShapeKind.Cylinder) 0.14f else 0.1f
                val front = arc(0.5f, 0.86f, 0.5f, 0.14f, 0.0, PI)
                edge(listOf(p(0.5f + top, 0.14f)) + front + p(0.5f - top, 0.14f))
                edge(arc(0.5f, 0.14f, top, topRy, 0.0, 2 * PI, 48))
                hidden(arc(0.5f, 0.86f, 0.5f, 0.14f, PI, 2 * PI))
                silhouette(arc(0.5f, 0.14f, top, topRy, PI, 2 * PI) + front)
            }
            ShapeKind.Sphere -> {
                val outline = arc(0.5f, 0.5f, 0.5f, 0.5f, 0.0, 2 * PI, 64)
                edge(outline)
                edge(arc(0.5f, 0.5f, 0.5f, 0.13f, 0.0, PI))
                hidden(arc(0.5f, 0.5f, 0.5f, 0.13f, PI, 2 * PI))
                silhouette(outline)
            }
            ShapeKind.Hemisphere -> {
                val dome = arc(0.5f, 0.7f, 0.5f, 0.7f, PI, 2 * PI)
                val front = arc(0.5f, 0.7f, 0.5f, 0.14f, 0.0, PI)
                edge(dome + front.drop(1))
                hidden(arc(0.5f, 0.7f, 0.5f, 0.14f, PI, 2 * PI))
                silhouette(dome + front)
            }
            ShapeKind.Tetrahedron -> {
                edge(ps(0.5f to 0f, 0f to 0.78f, 0.52f to 1f, 1f to 0.78f, 0.5f to 0f))
                edge(ps(0.5f to 0f, 0.52f to 1f))
                hidden(ps(0f to 0.78f, 0.5f to 0.52f, 1f to 0.78f))
                silhouette(ps(0.5f to 0f, 0f to 0.78f, 0.52f to 1f, 1f to 0.78f))
            }
            ShapeKind.HexagonalPrism -> {
                val front = (0..6).map { i ->
                    val angle = -PI / 6 + i * PI / 3
                    p(0.24f + 0.24f * cos(angle).toFloat(), 0.5f + 0.42f * sin(angle).toFloat())
                }
                val back = (0..6).map { i ->
                    val angle = -PI / 6 + i * PI / 3
                    p(0.76f + 0.24f * cos(angle).toFloat(), 0.5f + 0.42f * sin(angle).toFloat())
                }
                edge(front)
                edge(back)
                edge(listOf(front[0], back[0]))
                edge(listOf(front[1], back[1]))
                edge(listOf(front[5], back[5]))
                hidden(listOf(front[3], back[3]))
                hidden(listOf(front[4], back[4]))
                silhouette(front.dropLast(1) + back.dropLast(1).reversed())
            }
            else -> return null
        }
        return out
    }
}

object ShapeGeometry {
    fun coded(
        kind: ShapeKind,
        start: Offset,
        end: Offset,
        width: Float,
        height: Float,
        arrowHeadSize: Float = 24f * width / 600f,
        unbounded: Boolean = false
    ): List<Pair<Offset, Float>> {
        val (a, b) = box(kind, start, end, width, height)
        return SolidPen.points(kind, a, b)
            ?: ShapeLibrary.codedPoints(kind, a, b, start, end, width, height, arrowHeadSize)
            ?: points(kind, start, end, width, height, arrowHeadSize, unbounded).map { it to SolidPen.EDGE }
    }

    private fun box(kind: ShapeKind, start: Offset, end: Offset, width: Float, height: Float): Pair<Offset, Offset> {
        var finish = end
        if (kind == ShapeKind.Circle || kind == ShapeKind.Square || kind == ShapeKind.Cube) {
            val side = min(abs(end.x - start.x) * width, abs(end.y - start.y) * height)
            finish = Offset(
                start.x + side / width * if (end.x >= start.x) 1f else -1f,
                start.y + side / height * if (end.y >= start.y) 1f else -1f
            )
        }
        return Offset(min(start.x, finish.x), min(start.y, finish.y)) to
            Offset(maxOf(start.x, finish.x), maxOf(start.y, finish.y))
    }

    private fun points(
        kind: ShapeKind,
        start: Offset,
        end: Offset,
        width: Float,
        height: Float,
        arrowHeadSize: Float = 24f * width / 600f,
        unbounded: Boolean = false
    ): List<Offset> {
        val (a, b) = box(kind, start, end, width, height)
        val finish = if (kind == ShapeKind.Circle || kind == ShapeKind.Square) {
            Offset(if (end.x >= start.x) b.x else a.x, if (end.y >= start.y) b.y else a.y)
        } else end
        val center = (a + b) / 2f
        return when (kind) {
            ShapeKind.Line -> listOf(start, finish)
            ShapeKind.WavyLine, ShapeKind.Curve -> {
                val dx = (finish.x - start.x) * width
                val dy = (finish.y - start.y) * height
                val length = hypot(dx, dy).coerceAtLeast(1f)
                (0..32).map { i ->
                    val t = i / 32f
                    val bend = if (kind == ShapeKind.WavyLine) sin(t * Math.PI * 4).toFloat() * 0.06f
                    else sin(t * Math.PI).toFloat() * 0.18f
                    Offset(
                        start.x + (finish.x - start.x) * t - dy / length * bend,
                        start.y + (finish.y - start.y) * t + dx / length * bend
                    )
                }
            }
            ShapeKind.Arrow, ShapeKind.DoubleArrow -> {
                val delta = Offset((finish.x - start.x) * width, (finish.y - start.y) * height)
                val length = delta.getDistance()
                if (length < 1f) return listOf(start, finish)
                val direction = delta / length
                val head = min(arrowHeadSize, length * 0.3f)
                fun wing(tip: Offset, sign: Float, side: Float): Offset {
                    val x = tip.x + (direction.x * sign - direction.y * side * 0.5f) * head / width
                    val y = tip.y + (direction.y * sign + direction.x * side * 0.5f) * head / height
                    return Offset(if (unbounded) x else x.coerceIn(0f, 1f), if (unbounded) y else y.coerceIn(0f, 1f))
                }
                buildList {
                    add(start); add(finish); add(wing(finish, -1f, 1f)); add(finish); add(wing(finish, -1f, -1f)); add(finish)
                    if (kind == ShapeKind.DoubleArrow) {
                        add(start); add(wing(start, 1f, 1f)); add(start); add(wing(start, 1f, -1f))
                    }
                }
            }
            ShapeKind.Rectangle, ShapeKind.Square -> listOf(a, Offset(b.x, a.y), b, Offset(a.x, b.y), a)
            ShapeKind.RoundedRectangle -> {
                val rx = (b.x - a.x) * 0.14f
                val ry = (b.y - a.y) * 0.14f
                buildList {
                    val corners = listOf(
                        Offset(b.x - rx, a.y + ry) to -90.0,
                        Offset(b.x - rx, b.y - ry) to 0.0,
                        Offset(a.x + rx, b.y - ry) to 90.0,
                        Offset(a.x + rx, a.y + ry) to 180.0
                    )
                    corners.forEach { (c, startAngle) ->
                        for (i in 0..8) {
                            val angle = Math.toRadians(startAngle + i * 90.0 / 8)
                            add(Offset(c.x + rx * cos(angle).toFloat(), c.y + ry * sin(angle).toFloat()))
                        }
                    }
                    add(first())
                }
            }
            ShapeKind.Parallelogram -> listOf(
                Offset(a.x + (b.x - a.x) * 0.22f, a.y), Offset(b.x, a.y),
                Offset(b.x - (b.x - a.x) * 0.22f, b.y), Offset(a.x, b.y),
                Offset(a.x + (b.x - a.x) * 0.22f, a.y)
            )
            ShapeKind.Trapezoid -> listOf(
                Offset(a.x + (b.x - a.x) * 0.2f, a.y), Offset(b.x - (b.x - a.x) * 0.2f, a.y),
                b, Offset(a.x, b.y), Offset(a.x + (b.x - a.x) * 0.2f, a.y)
            )
            ShapeKind.Triangle -> listOf(Offset(center.x, a.y), b, Offset(a.x, b.y), Offset(center.x, a.y))
            ShapeKind.RightTriangle -> listOf(a, Offset(b.x, b.y), Offset(a.x, b.y), a)
            ShapeKind.Diamond -> listOf(
                Offset(center.x, a.y), Offset(b.x, center.y),
                Offset(center.x, b.y), Offset(a.x, center.y), Offset(center.x, a.y)
            )
            ShapeKind.Pentagon, ShapeKind.Hexagon -> {
                val sides = if (kind == ShapeKind.Pentagon) 5 else 6
                (0..sides).map { index ->
                    val angle = -Math.PI / 2 + index * Math.PI * 2 / sides
                    Offset(
                        center.x + (b.x - a.x) / 2 * cos(angle).toFloat(),
                        center.y + (b.y - a.y) / 2 * sin(angle).toFloat()
                    )
                }
            }
            ShapeKind.Cross -> listOf(
                Offset(center.x - (b.x - a.x) * 0.16f, a.y), Offset(center.x + (b.x - a.x) * 0.16f, a.y),
                Offset(center.x + (b.x - a.x) * 0.16f, center.y - (b.y - a.y) * 0.16f), Offset(b.x, center.y - (b.y - a.y) * 0.16f),
                Offset(b.x, center.y + (b.y - a.y) * 0.16f), Offset(center.x + (b.x - a.x) * 0.16f, center.y + (b.y - a.y) * 0.16f),
                Offset(center.x + (b.x - a.x) * 0.16f, b.y), Offset(center.x - (b.x - a.x) * 0.16f, b.y),
                Offset(center.x - (b.x - a.x) * 0.16f, center.y + (b.y - a.y) * 0.16f), Offset(a.x, center.y + (b.y - a.y) * 0.16f),
                Offset(a.x, center.y - (b.y - a.y) * 0.16f), Offset(center.x - (b.x - a.x) * 0.16f, center.y - (b.y - a.y) * 0.16f),
                Offset(center.x - (b.x - a.x) * 0.16f, a.y)
            )
            ShapeKind.Star -> (0..10).map { index ->
                val angle = -Math.PI / 2 + index * Math.PI / 5
                val radius = if (index % 2 == 0) 1f else 0.42f
                Offset(
                    center.x + (b.x - a.x) / 2 * radius * cos(angle).toFloat(),
                    center.y + (b.y - a.y) / 2 * radius * sin(angle).toFloat()
                )
            }
            ShapeKind.Ellipse, ShapeKind.Circle -> (0..96).map { index ->
                val angle = index * Math.PI * 2 / 96
                Offset(
                    center.x + (b.x - a.x) / 2 * cos(angle).toFloat(),
                    center.y + (b.y - a.y) / 2 * sin(angle).toFloat()
                )
            }
            else -> ShapeLibrary.points(kind, a, b, start, finish, width, height, arrowHeadSize, unbounded)
        }
    }
}

object ShapeLibrary {
    private val codedKinds = setOf(
        ShapeKind.Ring, ShapeKind.FreePolygon, ShapeKind.FlowPreparation, ShapeKind.MultiDocument,
        ShapeKind.FlowDatabase, ShapeKind.DirectAccessStorage, ShapeKind.StoredData, ShapeKind.FlowSort,
        ShapeKind.BentArrow, ShapeKind.UTurnArrow, ShapeKind.NotchedRightArrow, ShapeKind.CurvedRightArrow,
        ShapeKind.CurvedLeftArrow, ShapeKind.CircularArrow, ShapeKind.StripedRightArrow, ShapeKind.BentUpArrow,
        ShapeKind.LeftUpArrow, ShapeKind.ThoughtBubble, ShapeKind.LineCallout, ShapeKind.NumberLine,
        ShapeKind.RoundedConnector, ShapeKind.RoundedArrowConnector, ShapeKind.RoundedDoubleArrowConnector,
        ShapeKind.Realization, ShapeKind.Dependency, ShapeKind.UmlAssociationElbow, ShapeKind.UmlInheritanceElbow,
        ShapeKind.UmlRealizationElbow, ShapeKind.UmlDependencyElbow, ShapeKind.UmlAggregationElbow,
        ShapeKind.UmlCompositionElbow
    )

    val groups: List<Pair<String, List<ShapeKind>>> = listOf(
        "Basic" to listOf(
            ShapeKind.Line, ShapeKind.Arrow, ShapeKind.Rectangle, ShapeKind.RoundedRectangle, ShapeKind.Square, ShapeKind.Capsule,
            ShapeKind.Ellipse, ShapeKind.Circle, ShapeKind.Triangle, ShapeKind.RightTriangle, ShapeKind.Diamond, ShapeKind.Parallelogram,
            ShapeKind.Trapezoid, ShapeKind.Pentagon, ShapeKind.Hexagon, ShapeKind.Octagon, ShapeKind.Star, ShapeKind.Cross,
            ShapeKind.Heart, ShapeKind.Cloud, ShapeKind.Pie, ShapeKind.Crescent, ShapeKind.Ring, ShapeKind.FreePolygon,
            ShapeKind.Arc, ShapeKind.WavyLine, ShapeKind.Curve
        ),
        "Flowchart" to listOf(
            ShapeKind.Rectangle, ShapeKind.RoundedRectangle, ShapeKind.Diamond, ShapeKind.Parallelogram, ShapeKind.Capsule, ShapeKind.Hexagon,
            ShapeKind.PredefinedProcess, ShapeKind.InternalStorage, ShapeKind.Document, ShapeKind.ManualInput, ShapeKind.ManualOperation, ShapeKind.OffPage,
            ShapeKind.Delay, ShapeKind.Display, ShapeKind.Cylinder, ShapeKind.Circle, ShapeKind.SummingJunction, ShapeKind.OrJunction,
            ShapeKind.Merge, ShapeKind.FlowPreparation, ShapeKind.MultiDocument, ShapeKind.DirectAccessStorage, ShapeKind.StoredData,
            ShapeKind.FlowSort, ShapeKind.FlowDatabase, ShapeKind.Triangle
        ),
        "Arrows & callouts" to listOf(
            ShapeKind.BlockRight, ShapeKind.BlockLeft, ShapeKind.BlockUp, ShapeKind.BlockDown, ShapeKind.BlockLeftRight, ShapeKind.BlockUpDown,
            ShapeKind.BlockFourWay, ShapeKind.Chevron, ShapeKind.HomePlate, ShapeKind.CalloutRect, ShapeKind.CalloutRounded, ShapeKind.CalloutOval,
            ShapeKind.Starburst, ShapeKind.BentArrow, ShapeKind.UTurnArrow, ShapeKind.NotchedRightArrow, ShapeKind.CurvedRightArrow,
            ShapeKind.CurvedLeftArrow, ShapeKind.CircularArrow, ShapeKind.StripedRightArrow, ShapeKind.BentUpArrow,
            ShapeKind.LeftUpArrow, ShapeKind.ThoughtBubble, ShapeKind.LineCallout
        ),
        "3D & math" to listOf(
            ShapeKind.Cube, ShapeKind.Cuboid, ShapeKind.Pyramid, ShapeKind.Cone, ShapeKind.Cylinder, ShapeKind.Sphere,
            ShapeKind.Hemisphere, ShapeKind.TriPrism, ShapeKind.Frustum, ShapeKind.Axes2D, ShapeKind.Axes3D, ShapeKind.DoubleArrow,
            ShapeKind.NumberGrid, ShapeKind.Angle, ShapeKind.RightAngle, ShapeKind.Brace, ShapeKind.Bracket, ShapeKind.Paren,
            ShapeKind.Tetrahedron, ShapeKind.HexagonalPrism, ShapeKind.NumberLine
        ),
        "Connectors" to listOf(
            ShapeKind.Line, ShapeKind.Arrow, ShapeKind.DoubleArrow, ShapeKind.ElbowLine, ShapeKind.ElbowArrow, ShapeKind.ElbowDouble,
            ShapeKind.SCurve, ShapeKind.SCurveArrow, ShapeKind.SCurveDouble, ShapeKind.RoundedConnector,
            ShapeKind.RoundedArrowConnector, ShapeKind.RoundedDoubleArrowConnector
        ),
        "UML" to listOf(
            ShapeKind.Arrow, ShapeKind.Inheritance, ShapeKind.Realization, ShapeKind.Dependency, ShapeKind.Aggregation, ShapeKind.Composition,
            ShapeKind.UmlAssociationElbow, ShapeKind.UmlInheritanceElbow, ShapeKind.UmlRealizationElbow,
            ShapeKind.UmlDependencyElbow, ShapeKind.UmlAggregationElbow, ShapeKind.UmlCompositionElbow
        )
    )

    fun codedPoints(
        kind: ShapeKind,
        a: Offset,
        b: Offset,
        start: Offset,
        finish: Offset,
        width: Float,
        height: Float,
        headSize: Float
    ): List<Pair<Offset, Float>>? {
        if (kind !in codedKinds) return null

        val out = mutableListOf<Pair<Offset, Float>>()
        fun p(x: Float, y: Float) = Offset(a.x + (b.x - a.x) * x, a.y + (b.y - a.y) * y)
        fun stroke(path: List<Offset>, code: Float = SolidPen.EDGE) {
            if (path.size < 2) return
            out += path.first() to SolidPen.LIFT
            path.drop(1).forEach { out += it to code }
        }
        fun contour(path: List<Offset>, fill: Float? = SolidPen.SILHOUETTE) {
            if (path.size < 3) return
            val closed = if (path.first() == path.last()) path else path + path.first()
            stroke(closed)
            if (fill != null) {
                out += closed.first() to SolidPen.LIFT
                closed.forEach { out += it to fill }
            }
        }
        fun poly(vararg coords: Pair<Float, Float>) = coords.map { p(it.first, it.second) }
        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, steps: Int = 48) =
            (0..steps).map { i ->
                val angle = i * 2.0 * PI / steps
                p(cx + rx * cos(angle).toFloat(), cy + ry * sin(angle).toFloat())
            }
        fun arrowHead(tip: Offset, from: Offset, hollowTriangle: Boolean = false) {
            val dx = (tip.x - from.x) * width
            val dy = (tip.y - from.y) * height
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val ux = dx / len
            val uy = dy / len
            val depth = min(headSize, len * 0.35f)
            fun at(back: Float, side: Float) = Offset(
                tip.x - (ux * back - uy * side) / width,
                tip.y - (uy * back + ux * side) / height
            )
            val left = at(depth, depth * 0.55f)
            val right = at(depth, -depth * 0.55f)
            if (hollowTriangle) contour(listOf(tip, left, right), fill = null)
            else stroke(listOf(left, tip, right))
        }
        fun roundedRoute(points: List<Offset>): List<Offset> {
            if (points.size < 3) return points
            val radius = 0.1f
            val result = mutableListOf(points.first())
            points.drop(1).dropLast(1).forEachIndexed { index, corner ->
                val prev = points[index]
                val next = points[index + 2]
                fun toward(to: Offset): Offset {
                    val dx = to.x - corner.x
                    val dy = to.y - corner.y
                    val distance = hypot(dx * width, dy * height).coerceAtLeast(1f)
                    val amount = min(radius * min(width, height), distance / 2f) / distance
                    return Offset(corner.x + dx * amount, corner.y + dy * amount)
                }
                val enter = toward(prev)
                val leave = toward(next)
                result += enter
                for (step in 1..8) {
                    val t = step / 8f
                    val u = 1f - t
                    result += Offset(
                        u * u * enter.x + 2f * u * t * corner.x + t * t * leave.x,
                        u * u * enter.y + 2f * u * t * corner.y + t * t * leave.y
                    )
                }
            }
            result += points.last()
            return result
        }
        fun route(kind: ShapeKind) {
            val midX = (start.x + finish.x) / 2f
            val base = if (kotlin.math.abs(start.y - finish.y) < 1e-5f ||
                kotlin.math.abs(start.x - finish.x) < 1e-5f
            ) {
                listOf(start, finish)
            } else {
                listOf(start, Offset(midX, start.y), Offset(midX, finish.y), finish)
            }
            val line = if (kind == ShapeKind.RoundedConnector || kind == ShapeKind.RoundedArrowConnector ||
                kind == ShapeKind.RoundedDoubleArrowConnector
            ) roundedRoute(base) else base
            val dashed = kind == ShapeKind.Realization || kind == ShapeKind.Dependency ||
                kind == ShapeKind.UmlRealizationElbow || kind == ShapeKind.UmlDependencyElbow
            stroke(line, if (dashed) SolidPen.HIDDEN else SolidPen.EDGE)
            val firstHead = kind == ShapeKind.RoundedDoubleArrowConnector || kind == ShapeKind.UmlAggregationElbow ||
                kind == ShapeKind.UmlCompositionElbow
            val lastHead = kind != ShapeKind.RoundedConnector
            when (kind) {
                ShapeKind.UmlInheritanceElbow, ShapeKind.UmlRealizationElbow -> arrowHead(line.last(), line[line.lastIndex - 1], hollowTriangle = true)
                ShapeKind.UmlAggregationElbow, ShapeKind.UmlCompositionElbow -> {
                    val tip = line.first()
                    val from = line[1]
                    val dx = (tip.x - from.x) * width
                    val dy = (tip.y - from.y) * height
                    val length = hypot(dx, dy).coerceAtLeast(1f)
                    val ux = dx / length
                    val uy = dy / length
                    val depth = headSize * 1.4f
                    fun at(back: Float, side: Float) = Offset(
                        tip.x - (ux * back - uy * side) / width,
                        tip.y - (uy * back + ux * side) / height
                    )
                    val diamond = listOf(tip, at(depth / 2f, depth * 0.35f), at(depth, 0f), at(depth / 2f, -depth * 0.35f))
                    contour(diamond, if (kind == ShapeKind.UmlCompositionElbow) SolidPen.FILLED else null)
                }
                else -> {
                    if (lastHead) arrowHead(line.last(), line[line.lastIndex - 1])
                    if (firstHead) arrowHead(line.first(), line[1])
                }
            }
        }

        when (kind) {
            ShapeKind.Ring -> {
                contour(ellipse(0.5f, 0.5f, 0.48f, 0.48f))
                contour(ellipse(0.5f, 0.5f, 0.24f, 0.24f))
            }
            ShapeKind.FreePolygon -> contour(poly(
                0.5f to 0.03f, 0.82f to 0.18f, 0.96f to 0.55f, 0.72f to 0.9f,
                0.32f to 0.83f, 0.08f to 0.52f, 0.2f to 0.22f
            ))
            ShapeKind.FlowPreparation -> contour(poly(
                0.2f to 0f, 0.8f to 0f, 1f to 0.5f, 0.8f to 1f, 0.2f to 1f, 0f to 0.5f
            ))
            ShapeKind.MultiDocument -> {
                val back = poly(0.28f to 0.04f, 0.94f to 0.04f, 0.94f to 0.72f, 0.78f to 0.84f, 0.28f to 0.84f)
                stroke(back + p(0.28f, 0.04f))
                stroke(poly(0.16f to 0.15f, 0.84f to 0.15f, 0.84f to 0.82f, 0.68f to 0.94f, 0.16f to 0.94f) + p(0.16f, 0.15f))
                val front = poly(0.06f to 0.25f, 0.74f to 0.25f, 0.74f to 0.78f) +
                    (0..20).map { i -> val x = 0.74f - i / 20f * 0.68f; p(x, 0.78f + 0.08f * sin((i / 20f) * PI).toFloat()) }
                contour(front)
            }
            ShapeKind.FlowDatabase -> {
                val body = poly(0.04f to 0.2f, 0.04f to 0.78f) +
                    (0..24).map { i ->
                        val angle = PI + i * PI / 24
                        p(0.5f + 0.46f * cos(angle).toFloat(), 0.78f + 0.15f * sin(angle).toFloat())
                    } + poly(0.96f to 0.2f) +
                    (0..24).map { i ->
                        val angle = -i * PI / 24
                        p(0.5f + 0.46f * cos(angle).toFloat(), 0.2f + 0.15f * sin(angle).toFloat())
                    }
                contour(body)
                stroke((0..32).map { i ->
                    val angle = i * 2.0 * PI / 32
                    p(0.5f + 0.46f * cos(angle).toFloat(), 0.2f + 0.15f * sin(angle).toFloat())
                })
            }
            ShapeKind.DirectAccessStorage -> {
                val drum = poly(0.18f to 0.05f, 0.82f to 0.05f) +
                    (0..24).map { i -> val t = -PI / 2 + i * PI / 24; p(0.82f + 0.18f * cos(t).toFloat(), 0.5f + 0.45f * sin(t).toFloat()) } +
                    poly(0.18f to 0.95f) +
                    (0..24).map { i -> val t = PI / 2 + i * PI / 24; p(0.18f + 0.18f * cos(t).toFloat(), 0.5f + 0.45f * sin(t).toFloat()) }
                contour(drum)
                stroke((0..24).map { i -> val t = -PI / 2 - i * PI / 24; p(0.82f + 0.18f * cos(t).toFloat(), 0.5f + 0.45f * sin(t).toFloat()) })
            }
            ShapeKind.StoredData -> {
                val body = poly(0.16f to 0.05f, 0.84f to 0.05f) +
                    (0..20).map { i -> val t = -PI / 2 - i * PI / 20; p(0.84f + 0.12f * cos(t).toFloat(), 0.5f + 0.45f * sin(t).toFloat()) } +
                    poly(0.16f to 0.95f) +
                    (0..20).map { i -> val t = PI / 2 - i * PI / 20; p(0.16f + 0.12f * cos(t).toFloat(), 0.5f + 0.45f * sin(t).toFloat()) }
                contour(body)
            }
            ShapeKind.FlowSort -> {
                contour(poly(0.5f to 0.02f, 0.98f to 0.5f, 0.5f to 0.98f, 0.02f to 0.5f))
                stroke(listOf(p(0.02f, 0.5f), p(0.98f, 0.5f)))
            }
            ShapeKind.BentArrow -> contour(poly(
                0.02f to 0.62f, 0.56f to 0.62f, 0.56f to 0.27f, 0.39f to 0.27f,
                0.68f to 0.03f, 0.97f to 0.27f, 0.8f to 0.27f, 0.8f to 0.84f, 0.02f to 0.84f
            ))
            ShapeKind.UTurnArrow -> contour(poly(
                0.12f to 0.88f, 0.12f to 0.45f, 0.25f to 0.22f, 0.5f to 0.12f, 0.75f to 0.22f,
                0.88f to 0.45f, 0.88f to 0.72f, 0.98f to 0.72f, 0.78f to 0.98f, 0.58f to 0.72f,
                0.68f to 0.72f, 0.68f to 0.5f, 0.6f to 0.38f, 0.5f to 0.34f, 0.4f to 0.38f,
                0.32f to 0.5f, 0.32f to 0.88f
            ))
            ShapeKind.NotchedRightArrow -> contour(poly(
                0f to 0.3f, 0.57f to 0.3f, 0.57f to 0.05f, 1f to 0.5f, 0.57f to 0.95f,
                0.57f to 0.7f, 0f to 0.7f, 0.15f to 0.5f
            ))
            ShapeKind.CurvedRightArrow, ShapeKind.CurvedLeftArrow -> {
                val mirror = if (kind == ShapeKind.CurvedLeftArrow) -1f else 1f
                fun mirror(x: Float, y: Float) = p(if (mirror > 0) x else 1f - x, y)
                val curve = (0..24).map { i ->
                    val t = i / 24f
                    val u = 1f - t
                    mirror(u * u * 0.1f + 2f * u * t * 0.08f + t * t * 0.72f,
                        u * u * 0.82f + 2f * u * t * 0.1f + t * t * 0.18f)
                }
                val outer = curve.mapIndexed { i, point ->
                    val before = curve[(i - 1).coerceAtLeast(0)]
                    val after = curve[(i + 1).coerceAtMost(curve.lastIndex)]
                    val dx = (after.x - before.x) * width
                    val dy = (after.y - before.y) * height
                    val len = hypot(dx, dy).coerceAtLeast(1f)
                    Offset(point.x - dy / len * 0.07f, point.y + dx / len * 0.07f)
                }
                val tip = mirror(0.95f, 0.13f)
                val base = outer.last()
                val direction = (tip - base).getDistance().coerceAtLeast(1e-4f)
                val ex = (tip.x - base.x) / direction
                val ey = (tip.y - base.y) / direction
                val wings = listOf(
                    Offset(tip.x - ex * 0.28f - ey * 0.13f, tip.y - ey * 0.28f + ex * 0.13f),
                    tip,
                    Offset(tip.x - ex * 0.28f + ey * 0.13f, tip.y - ey * 0.28f - ex * 0.13f)
                )
                val inner = curve.mapIndexed { i, point ->
                    val before = curve[(i - 1).coerceAtLeast(0)]
                    val after = curve[(i + 1).coerceAtMost(curve.lastIndex)]
                    val dx = (after.x - before.x) * width
                    val dy = (after.y - before.y) * height
                    val len = hypot(dx, dy).coerceAtLeast(1f)
                    Offset(point.x + dy / len * 0.07f, point.y - dx / len * 0.07f)
                }
                contour(outer + wings + inner.reversed())
            }
            ShapeKind.CircularArrow -> {
                val outer = (0..40).map { i ->
                    val angle = Math.toRadians(45.0 + i * 270.0 / 40)
                    p(0.5f + 0.44f * cos(angle).toFloat(), 0.52f + 0.44f * sin(angle).toFloat())
                }
                val inner = (40 downTo 0).map { i ->
                    val angle = Math.toRadians(45.0 + i * 270.0 / 40)
                    p(0.5f + 0.24f * cos(angle).toFloat(), 0.52f + 0.24f * sin(angle).toFloat())
                }
                contour(outer + poly(0.84f to 0.02f, 0.98f to 0.32f) + inner)
            }
            ShapeKind.StripedRightArrow -> {
                contour(poly(0f to 0.3f, 0.62f to 0.3f, 0.62f to 0.04f, 1f to 0.5f, 0.62f to 0.96f, 0.62f to 0.7f, 0f to 0.7f))
                stroke(listOf(p(0.2f, 0.31f), p(0.2f, 0.69f)))
                stroke(listOf(p(0.36f, 0.31f), p(0.36f, 0.69f)))
                stroke(listOf(p(0.52f, 0.31f), p(0.52f, 0.69f)))
            }
            ShapeKind.BentUpArrow -> contour(poly(
                0.16f to 0.98f, 0.16f to 0.64f, 0.56f to 0.64f, 0.56f to 0.35f,
                0.36f to 0.35f, 0.66f to 0.03f, 0.96f to 0.35f, 0.76f to 0.35f,
                0.76f to 0.84f, 0.16f to 0.84f
            ))
            ShapeKind.LeftUpArrow -> contour(poly(
                0.92f to 0.88f, 0.46f to 0.88f, 0.46f to 0.42f, 0.68f to 0.42f,
                0.36f to 0.06f, 0.04f to 0.42f, 0.25f to 0.42f, 0.25f to 0.68f,
                0.92f to 0.68f
            ))
            ShapeKind.ThoughtBubble -> {
                contour((0..64).map { i ->
                    val angle = i * 2.0 * PI / 64
                    val radius = 0.42f + 0.035f * sin((angle * 8).toFloat())
                    p(0.54f + radius * cos(angle).toFloat(), 0.43f + radius * sin(angle).toFloat())
                })
                contour(ellipse(0.34f, 0.84f, 0.07f, 0.07f, 24))
                contour(ellipse(0.22f, 0.96f, 0.035f, 0.035f, 20))
            }
            ShapeKind.LineCallout -> {
                contour(poly(0.06f to 0.08f, 0.94f to 0.08f, 0.94f to 0.62f, 0.06f to 0.62f))
                stroke(poly(0.26f to 0.62f, 0.16f to 0.96f, 0.48f to 0.62f))
            }
            ShapeKind.NumberLine -> {
                stroke(listOf(p(0.08f, 0.55f), p(0.92f, 0.55f)))
                arrowHead(p(0.08f, 0.55f), p(0.18f, 0.55f))
                arrowHead(p(0.92f, 0.55f), p(0.82f, 0.55f))
                for (i in 0..8) {
                    val x = 0.16f + i * 0.085f
                    stroke(listOf(p(x, 0.45f), p(x, 0.65f)))
                }
            }
            ShapeKind.RoundedConnector, ShapeKind.RoundedArrowConnector, ShapeKind.RoundedDoubleArrowConnector,
            ShapeKind.UmlAssociationElbow, ShapeKind.UmlInheritanceElbow, ShapeKind.UmlRealizationElbow,
            ShapeKind.UmlDependencyElbow, ShapeKind.UmlAggregationElbow, ShapeKind.UmlCompositionElbow ->
                route(kind)
            ShapeKind.Realization, ShapeKind.Dependency -> {
                stroke(listOf(start, finish), SolidPen.HIDDEN)
                if (kind == ShapeKind.Realization) arrowHead(finish, start, hollowTriangle = true) else arrowHead(finish, start)
            }
            else -> error("Unhandled coded shape: $kind")
        }
        return out
    }

    fun points(
        kind: ShapeKind,
        a: Offset,
        b: Offset,
        start: Offset,
        finish: Offset,
        width: Float,
        height: Float,
        headSize: Float,
        unbounded: Boolean
    ): List<Offset> {
        fun p(x: Float, y: Float) = Offset(a.x + (b.x - a.x) * x, a.y + (b.y - a.y) * y)
        fun poly(vararg v: Pair<Float, Float>) = v.map { p(it.first, it.second) }
        fun clamp(o: Offset) = if (unbounded) o else Offset(o.x.coerceIn(0f, 1f), o.y.coerceIn(0f, 1f))
        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, from: Double, to: Double, steps: Int = 48) =
            (0..steps).map { i -> val t = from + (to - from) * i / steps; p(cx + rx * cos(t).toFloat(), cy + ry * sin(t).toFloat()) }
        fun quad(p0: Pair<Float, Float>, c: Pair<Float, Float>, p1: Pair<Float, Float>, steps: Int = 10) = (1..steps).map { i ->
            val t = i / steps.toFloat()
            val u = 1 - t
            p(
                u * u * p0.first + 2 * u * t * c.first + t * t * p1.first,
                u * u * p0.second + 2 * u * t * c.second + t * t * p1.second
            )
        }
        fun rounded(v: List<Pair<Float, Float>>, r: Float): List<Offset> = buildList {
            v.forEachIndexed { i, cur ->
                val prev = v[(i + v.size - 1) % v.size]
                val next = v[(i + 1) % v.size]
                fun toward(o: Pair<Float, Float>): Pair<Float, Float> {
                    val dx = o.first - cur.first
                    val dy = o.second - cur.second
                    val len = hypot(dx, dy).coerceAtLeast(1e-4f)
                    val d = minOf(r, len / 2f)
                    return cur.first + dx / len * d to cur.second + dy / len * d
                }
                val s = toward(prev)
                val e = toward(next)
                if (isEmpty()) add(p(s.first, s.second))
                addAll(quad(s, cur, e))
            }
            add(first())
        }
        fun head(tip: Offset, dx: Float, dy: Float): List<Offset> {
            val len = hypot(dx, dy).coerceAtLeast(1e-4f)
            val ux = dx / len
            val uy = dy / len
            fun wing(side: Float) = clamp(
                Offset(
                    tip.x + (-ux - uy * side * 0.5f) * headSize / width,
                    tip.y + (-uy + ux * side * 0.5f) * headSize / height
                )
            )
            return listOf(wing(1f), tip, wing(-1f), tip)
        }
        val connectorDirX = sign(finish.x - (start.x + finish.x) / 2f).let { if (it == 0f) 1f else it }
        val midX = (start.x + finish.x) / 2f
        fun elbow() = listOf(start, Offset(midX, start.y), Offset(midX, finish.y), finish)
        fun scurve() = (0..32).map { i ->
            val t = i / 32f
            val u = 1 - t
            Offset(
                u * u * u * start.x + 3 * u * u * t * midX + 3 * u * t * t * midX + t * t * t * finish.x,
                u * u * u * start.y + 3 * u * u * t * start.y + 3 * u * t * t * finish.y + t * t * t * finish.y
            )
        }
        fun withHeads(line: List<Offset>, atEnd: Boolean, atStart: Boolean) = buildList {
            addAll(line)
            if (atEnd) addAll(head(finish, connectorDirX, 0f))
            if (atStart) {
                addAll(line.reversed())
                addAll(head(start, -connectorDirX, 0f))
            }
        }
        val dx = (finish.x - start.x) * width
        val dy = (finish.y - start.y) * height
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / len
        val uy = dy / len
        fun along(distance: Float, side: Float = 0f) = Offset(
            finish.x - (ux * distance - uy * side) / width,
            finish.y - (uy * distance + ux * side) / height
        )
        val diamond = (headSize * 1.6f).coerceAtMost(len * 0.6f)

        return when (kind) {
            ShapeKind.Capsule -> {
                val ry = (b.y - a.y) / 2f
                val rx = minOf(ry * height / width, (b.x - a.x) / 2f)
                val c = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                buildList {
                    for (i in 0..16) {
                        val t = -PI / 2 + PI * i / 16
                        add(Offset(b.x - rx + rx * cos(t).toFloat(), c.y + ry * sin(t).toFloat()))
                    }
                    for (i in 0..16) {
                        val t = PI / 2 + PI * i / 16
                        add(Offset(a.x + rx + rx * cos(t).toFloat(), c.y + ry * sin(t).toFloat()))
                    }
                    add(first())
                }
            }
            ShapeKind.Octagon -> (0..8).map { i -> val t = PI / 8 + i * PI / 4; p(0.5f + 0.5f * cos(t).toFloat(), 0.5f + 0.5f * sin(t).toFloat()) }
            ShapeKind.Heart -> (0..64).map { i ->
                val t = i * 2 * PI / 64
                val x = 16 * sin(t).pow3()
                val y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
                p(0.5f + x.toFloat() / 34f, 0.45f - y.toFloat() / 34f)
            }
            ShapeKind.Cloud -> (0..96).map { i ->
                val t = i * 2 * PI / 96
                val r = 0.8f + 0.2f * abs(sin(t * 4)).toFloat()
                p(0.5f + 0.5f * r * cos(t).toFloat(), 0.5f + 0.5f * r * sin(t).toFloat())
            }
            ShapeKind.Pie -> listOf(p(0.5f, 0.5f)) + ellipse(0.5f, 0.5f, 0.5f, 0.5f, 0.0, 1.5 * PI, 36) + listOf(p(0.5f, 0.5f))
            ShapeKind.Crescent -> ellipse(0.5f, 0.5f, 0.5f, 0.5f, 70 * PI / 180, 290 * PI / 180, 36) +
                ellipse(0.5f + 0.225f, 0.5f, 0.473f, 0.473f, 263.4 * PI / 180, 96.6 * PI / 180, 36) +
                listOf(p(0.5f + 0.5f * cos(70 * PI / 180).toFloat(), 0.5f + 0.5f * sin(70 * PI / 180).toFloat()))
            ShapeKind.Arc -> ellipse(0.5f, 0.9f, 0.5f, 0.8f, PI, 2 * PI, 32)
            ShapeKind.PredefinedProcess -> poly(0f to 0f, 0.12f to 0f, 0.12f to 1f, 0.12f to 0f, 0.88f to 0f, 0.88f to 1f, 0.88f to 0f, 1f to 0f, 1f to 1f, 0f to 1f, 0f to 0f)
            ShapeKind.InternalStorage -> poly(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f, 0f to 0.15f, 1f to 0.15f, 0.15f to 0.15f, 0.15f to 1f)
            ShapeKind.Document -> poly(0f to 0f, 1f to 0f, 1f to 0.82f) + (0..24).map { i -> val x = 1f - i / 24f; p(x, 0.82f + 0.1f * sin((1f - x) * 2 * PI).toFloat()) } + poly(0f to 0f)
            ShapeKind.ManualInput -> poly(0f to 0.2f, 1f to 0f, 1f to 1f, 0f to 1f, 0f to 0.2f)
            ShapeKind.ManualOperation -> poly(0f to 0f, 1f to 0f, 0.8f to 1f, 0.2f to 1f, 0f to 0f)
            ShapeKind.OffPage -> poly(0f to 0f, 1f to 0f, 1f to 0.65f, 0.5f to 1f, 0f to 0.65f, 0f to 0f)
            ShapeKind.Delay -> poly(0f to 0f, 0.5f to 0f) + ellipse(0.5f, 0.5f, 0.5f, 0.5f, -PI / 2, PI / 2, 24) + poly(0f to 1f, 0f to 0f)
            ShapeKind.Display -> poly(0f to 0.5f, 0.2f to 0f, 0.8f to 0f) + ellipse(0.8f, 0.5f, 0.2f, 0.5f, -PI / 2, PI / 2, 24) + poly(0.2f to 1f, 0f to 0.5f)
            ShapeKind.SummingJunction -> ellipse(0.5f, 0.5f, 0.5f, 0.5f, PI / 4, PI / 4 + 2 * PI, 48) +
                ellipse(0.5f, 0.5f, 0.5f, 0.5f, 5 * PI / 4, 3 * PI / 4, 12).let { arc ->
                    listOf(arc.first()) + arc + listOf(p(0.5f + 0.5f * cos(7 * PI / 4).toFloat(), 0.5f + 0.5f * sin(7 * PI / 4).toFloat()))
                }
            ShapeKind.OrJunction -> ellipse(0.5f, 0.5f, 0.5f, 0.5f, 0.0, 2 * PI, 48) + ellipse(0.5f, 0.5f, 0.5f, 0.5f, PI, PI / 2, 12) + listOf(p(0.5f, 0f))
            ShapeKind.Merge -> poly(0f to 0f, 1f to 0f, 0.5f to 1f, 0f to 0f)
            ShapeKind.BlockRight -> poly(0f to 0.3f, 0.6f to 0.3f, 0.6f to 0f, 1f to 0.5f, 0.6f to 1f, 0.6f to 0.7f, 0f to 0.7f, 0f to 0.3f)
            ShapeKind.BlockLeft -> poly(1f to 0.3f, 0.4f to 0.3f, 0.4f to 0f, 0f to 0.5f, 0.4f to 1f, 0.4f to 0.7f, 1f to 0.7f, 1f to 0.3f)
            ShapeKind.BlockUp -> poly(0.3f to 1f, 0.3f to 0.4f, 0f to 0.4f, 0.5f to 0f, 1f to 0.4f, 0.7f to 0.4f, 0.7f to 1f, 0.3f to 1f)
            ShapeKind.BlockDown -> poly(0.3f to 0f, 0.3f to 0.6f, 0f to 0.6f, 0.5f to 1f, 1f to 0.6f, 0.7f to 0.6f, 0.7f to 0f, 0.3f to 0f)
            ShapeKind.BlockLeftRight -> poly(0f to 0.5f, 0.22f to 0f, 0.22f to 0.3f, 0.78f to 0.3f, 0.78f to 0f, 1f to 0.5f, 0.78f to 1f, 0.78f to 0.7f, 0.22f to 0.7f, 0.22f to 1f, 0f to 0.5f)
            ShapeKind.BlockUpDown -> poly(0.5f to 0f, 1f to 0.22f, 0.7f to 0.22f, 0.7f to 0.78f, 1f to 0.78f, 0.5f to 1f, 0f to 0.78f, 0.3f to 0.78f, 0.3f to 0.22f, 0f to 0.22f, 0.5f to 0f)
            ShapeKind.BlockFourWay -> poly(
                0.5f to 0f, 0.66f to 0.18f, 0.56f to 0.18f, 0.56f to 0.44f, 0.82f to 0.44f, 0.82f to 0.34f,
                1f to 0.5f, 0.82f to 0.66f, 0.82f to 0.56f, 0.56f to 0.56f, 0.56f to 0.82f, 0.66f to 0.82f,
                0.5f to 1f, 0.34f to 0.82f, 0.44f to 0.82f, 0.44f to 0.56f, 0.18f to 0.56f, 0.18f to 0.66f,
                0f to 0.5f, 0.18f to 0.34f, 0.18f to 0.44f, 0.44f to 0.44f, 0.44f to 0.18f, 0.34f to 0.18f, 0.5f to 0f
            )
            ShapeKind.Chevron -> poly(0f to 0f, 0.6f to 0f, 1f to 0.5f, 0.6f to 1f, 0f to 1f, 0.4f to 0.5f, 0f to 0f)
            ShapeKind.HomePlate -> poly(0f to 0f, 0.7f to 0f, 1f to 0.5f, 0.7f to 1f, 0f to 1f, 0f to 0f)
            ShapeKind.CalloutRect -> poly(0f to 0f, 1f to 0f, 1f to 0.75f, 0.45f to 0.75f, 0.25f to 1f, 0.25f to 0.75f, 0f to 0.75f, 0f to 0f)
            ShapeKind.CalloutRounded -> rounded(listOf(0f to 0f, 1f to 0f, 1f to 0.75f, 0.45f to 0.75f, 0.25f to 1f, 0.25f to 0.75f, 0f to 0.75f), 0.12f)
            ShapeKind.CalloutOval -> buildList {
                val tail = 100.0 to 128.0
                for (i in 0..72) {
                    val deg = i * 5.0
                    if (deg > tail.first && deg < tail.second) {
                        if (deg < tail.first + 5.0) add(p(0.2f, 1f))
                        continue
                    }
                    val t = deg * PI / 180
                    add(p(0.5f + 0.5f * cos(t).toFloat(), 0.4f + 0.4f * sin(t).toFloat()))
                }
            }
            ShapeKind.Starburst -> (0..24).map { i ->
                val t = -PI / 2 + i * PI / 12
                val r = if (i % 2 == 0) 1f else 0.62f
                p(0.5f + 0.5f * r * cos(t).toFloat(), 0.5f + 0.5f * r * sin(t).toFloat())
            }
            ShapeKind.Axes2D -> listOf(p(0.1f, 0.9f), p(0.1f, 0f)) + head(p(0.1f, 0f), 0f, -1f) + listOf(p(0.1f, 0.9f), p(1f, 0.9f)) + head(p(1f, 0.9f), 1f, 0f)
            ShapeKind.Axes3D -> listOf(p(0.35f, 0.65f), p(0.35f, 0f)) + head(p(0.35f, 0f), 0f, -1f) +
                listOf(p(0.35f, 0.65f), p(1f, 0.65f)) + head(p(1f, 0.65f), 1f, 0f) +
                listOf(p(0.35f, 0.65f), p(0f, 1f)) + head(p(0f, 1f), -1f, 1f)
            ShapeKind.NumberGrid -> poly(
                0f to 0f, 1f to 0f, 1f to 0.25f, 0f to 0.25f, 0f to 0.5f, 1f to 0.5f, 1f to 0.75f, 0f to 0.75f, 0f to 1f, 1f to 1f,
                1f to 0f, 0.75f to 0f, 0.75f to 1f, 0.5f to 1f, 0.5f to 0f, 0.25f to 0f, 0.25f to 1f, 0f to 1f, 0f to 0f
            )
            ShapeKind.Angle -> poly(0.8f to 0.25f, 0f to 1f, 1f to 1f, 0.3f to 1f) + ellipse(0f, 1f, 0.3f, 0.3f, 0.0, -43 * PI / 180, 10)
            ShapeKind.RightAngle -> poly(0f to 0f, 0f to 1f, 1f to 1f, 0.22f to 1f, 0.22f to 0.78f, 0f to 0.78f)
            ShapeKind.Brace -> listOf(p(1f, 0f)) + quad(1f to 0f, 0.5f to 0f, 0.5f to 0.2f) + listOf(p(0.5f, 0.3f)) +
                quad(0.5f to 0.3f, 0.5f to 0.5f, 0f to 0.5f) + quad(0f to 0.5f, 0.5f to 0.5f, 0.5f to 0.7f) +
                listOf(p(0.5f, 0.8f)) + quad(0.5f to 0.8f, 0.5f to 1f, 1f to 1f)
            ShapeKind.Bracket -> poly(1f to 0f, 0f to 0f, 0f to 1f, 1f to 1f)
            ShapeKind.Paren -> listOf(p(0.8f, 0f)) + quad(0.8f to 0f, 0f to 0.5f, 0.8f to 1f, 20)
            ShapeKind.ElbowLine -> elbow()
            ShapeKind.ElbowArrow -> withHeads(elbow(), atEnd = true, atStart = false)
            ShapeKind.ElbowDouble -> withHeads(elbow(), atEnd = true, atStart = true)
            ShapeKind.SCurve -> scurve()
            ShapeKind.SCurveArrow -> withHeads(scurve(), atEnd = true, atStart = false)
            ShapeKind.SCurveDouble -> withHeads(scurve(), atEnd = true, atStart = true)
            ShapeKind.Inheritance -> {
                val tipBase = along(headSize * 1.4f)
                listOf(start, tipBase, along(headSize * 1.4f, headSize * 0.55f), finish, along(headSize * 1.4f, -headSize * 0.55f), along(headSize * 1.4f, headSize * 0.55f))
            }
            ShapeKind.Aggregation, ShapeKind.Composition -> {
                val far = along(diamond)
                val s1 = along(diamond / 2f, diamond * 0.3f)
                val s2 = along(diamond / 2f, -diamond * 0.3f)
                if (kind == ShapeKind.Aggregation) listOf(start, far, s1, finish, s2, far)
                else listOf(start, far, s1, finish, s2, far, finish, s1, s2)
            }
            else -> listOf(start, finish)
        }
    }

    private fun Double.pow3() = this * this * this
}
