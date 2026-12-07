package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate

/**
 * Helper to draw a crisp block on an N x N virtual pixel art grid so every toolbar icon
 * has authentic retro pixel-art edges matching the Inkora toolbar design.
 */
private fun DrawScope.px(
    grid: Float,
    gx: Float,
    gy: Float,
    gw: Float = 1f,
    gh: Float = 1f,
    color: Color
) {
    val u = minOf(size.width, size.height) / grid
    val ox = (size.width - u * grid) * 0.5f
    val oy = (size.height - u * grid) * 0.5f
    drawRect(
        color = color,
        topLeft = Offset(ox + gx * u, oy + gy * u),
        size = Size(gw * u + 0.35f, gh * u + 0.35f)
    )
}

private val PxOutline = Color(0xFF140B03)
private val PxGoldBright = Color(0xFFFFE7A8)
private val PxGoldMid = Color(0xFFF0BE4A)
private val PxGoldDeep = Color(0xFFC28220)
private val PxGoldDark = Color(0xFF7D4E10)
private val PxBrownBarrel = Color(0xFF8C4626)
private val PxBrownDark = Color(0xFF562511)
private val PxCreamLight = Color(0xFFFFF2CE)

/**
 * 3x3 pixel drag grip handle dots on the left (horizontal) or top (vertical) of the toolbar.
 */
@Composable
fun PixelDragGripIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 11f
        val coords = listOf(1f, 4.5f, 8f)
        for (cy in coords) {
            for (cx in coords) {
                px(g, cx + 0.35f, cy + 0.35f, 2f, 2f, Color(0xFF0C0702))
                px(g, cx, cy, 2f, 2f, PxGoldDeep)
                px(g, cx, cy, 1.3f, 1.3f, PxGoldBright)
            }
        }
    }
}

/**
 * Diagonal pixel-art fountain pen (gold nib, brown barrel, dark pixel outline) matching PEN tile.
 */
@Composable
fun PixelPenIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Dark pixel outline silhouette from nib (bottom-left) to cap (top-right)
        val outline = listOf(
            // Nib tip outline
            1 to 14, 2 to 14, 3 to 14, 4 to 13, 5 to 12, 6 to 11,
            1 to 13, 1 to 12, 2 to 11, 3 to 10, 4 to 9, 5 to 8,
            // Collar & barrel outline
            6 to 7, 7 to 6, 8 to 5, 9 to 4, 10 to 3, 11 to 2, 12 to 2, 13 to 2,
            14 to 3, 14 to 4, 14 to 5, 13 to 6, 12 to 7, 11 to 8, 10 to 9, 9 to 10, 8 to 11, 7 to 11
        )
        for ((x, y) in outline) {
            px(g, x.toFloat(), y.toFloat(), 1f, 1f, PxOutline)
        }
        // Extra outer diagonal contour padding
        val extraOut = listOf(
            2 to 13, 3 to 13, 5 to 11, 6 to 10, 7 to 10, 8 to 10,
            6 to 8, 7 to 7, 8 to 6, 9 to 5, 10 to 4, 11 to 3, 12 to 3, 13 to 3,
            13 to 4, 13 to 5, 12 to 6, 11 to 7, 10 to 8, 9 to 9
        )
        for ((x, y) in extraOut) {
            px(g, x.toFloat(), y.toFloat(), 1f, 1f, PxOutline)
        }

        // Golden nib body
        val nibBright = listOf(2 to 12, 3 to 11, 4 to 10, 3 to 12, 4 to 11)
        for ((x, y) in nibBright) px(g, x.toFloat(), y.toFloat(), 1f, 1f, PxGoldBright)
        val nibMid = listOf(4 to 12, 5 to 11, 5 to 10, 5 to 9)
        for ((x, y) in nibMid) px(g, x.toFloat(), y.toFloat(), 1f, 1f, PxGoldMid)
        // Nib slit & breather dot
        px(g, 2f, 13f, 1f, 1f, PxGoldMid)
        px(g, 4f, 11f, 1f, 1f, PxOutline)

        // Gold collar band between nib and barrel
        px(g, 6f, 8f, 1f, 1f, PxGoldBright)
        px(g, 6f, 9f, 1f, 1f, PxGoldMid)
        px(g, 7f, 9f, 1f, 1f, PxGoldDeep)
        px(g, 7f, 10f, 1f, 1f, PxGoldDeep)

        // Brown wooden/lacquer barrel
        val barrelHi = listOf(7 to 7, 8 to 6, 9 to 5, 10 to 4)
        for ((x, y) in barrelHi) px(g, x.toFloat(), y.toFloat(), 1f, 1f, Color(0xFFB36339))
        val barrelMid = listOf(8 to 7, 9 to 6, 10 to 5, 11 to 4, 8 to 8, 9 to 7, 10 to 6, 11 to 5)
        for ((x, y) in barrelMid) px(g, x.toFloat(), y.toFloat(), 1f, 1f, PxBrownBarrel)
        val barrelShadow = listOf(9 to 8, 10 to 7, 11 to 6, 12 to 5)
        for ((x, y) in barrelShadow) px(g, x.toFloat(), y.toFloat(), 1f, 1f, PxBrownDark)

        // Top gold cap accent
        px(g, 11f, 3f, 1f, 1f, PxGoldBright)
        px(g, 12f, 3f, 1f, 1f, PxGoldBright)
        px(g, 12f, 4f, 1f, 1f, PxGoldMid)
        px(g, 13f, 4f, 1f, 1f, PxGoldDeep)
    }
}

/**
 * Tiny golden downward dropdown triangle beside the PEN icon.
 */
@Composable
fun PixelDropdownCaretIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 7f
        px(g, 1f, 2f, 5f, 1f, PxGoldBright)
        px(g, 2f, 3f, 3f, 1f, PxGoldMid)
        px(g, 3f, 4f, 1f, 1f, PxGoldDeep)
    }
}

/**
 * Tilted pixel-art pink & gray rectangular eraser block with crisp dark outline.
 */
@Composable
fun PixelEraseIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        val pinkHi = Color(0xFFF6B4B4)
        val pinkMid = Color(0xFFE48484)
        val pinkDark = Color(0xFFC05E62)
        val grayHi = Color(0xFFDAD0C8)
        val grayMid = Color(0xFFAEA198)
        val grayDark = Color(0xFF7D7068)

        // Outer dark pixel border
        val border = listOf(
            8 to 2, 9 to 2, 10 to 2,
            7 to 3, 11 to 3,
            6 to 4, 12 to 4,
            5 to 5, 13 to 5,
            4 to 6, 14 to 6,
            3 to 7, 14 to 7,
            2 to 8, 13 to 8,
            2 to 9, 12 to 9,
            2 to 10, 11 to 10,
            3 to 11, 10 to 11,
            4 to 12, 9 to 12,
            5 to 13, 6 to 13, 7 to 13, 8 to 13
        )
        for ((x, y) in border) px(g, x.toFloat(), y.toFloat(), 1f, 1f, PxOutline)

        // Pink upper half
        val pinkTopPixels = listOf(
            8 to 3, 9 to 3, 10 to 3,
            7 to 4, 8 to 4, 9 to 4, 10 to 4,
            6 to 5, 7 to 5, 8 to 5, 9 to 5
        )
        for ((x, y) in pinkTopPixels) px(g, x.toFloat(), y.toFloat(), 1f, 1f, pinkHi)

        val pinkMidPixels = listOf(
            11 to 4,
            10 to 5, 11 to 5, 12 to 5,
            6 to 6, 7 to 6, 8 to 6, 9 to 6, 10 to 6, 11 to 6, 12 to 6,
            7 to 7, 8 to 7, 9 to 7, 10 to 7, 11 to 7,
            8 to 8, 9 to 8, 10 to 8
        )
        for ((x, y) in pinkMidPixels) px(g, x.toFloat(), y.toFloat(), 1f, 1f, pinkMid)

        val pinkSidePixels = listOf(13 to 6, 12 to 7, 13 to 7, 11 to 8, 12 to 8, 10 to 9, 11 to 9, 9 to 10, 10 to 10)
        for ((x, y) in pinkSidePixels) px(g, x.toFloat(), y.toFloat(), 1f, 1f, pinkDark)

        // Gray/silver lower sleeve half
        val grayTopPixels = listOf(
            5 to 6,
            4 to 7, 5 to 7, 6 to 7,
            3 to 8, 4 to 8, 5 to 8, 6 to 8, 7 to 8,
            4 to 9, 5 to 9, 6 to 9, 7 to 9, 8 to 9
        )
        for ((x, y) in grayTopPixels) px(g, x.toFloat(), y.toFloat(), 1f, 1f, grayHi)

        val grayMidPixels = listOf(
            3 to 9, 3 to 10, 4 to 10, 5 to 10, 6 to 10, 7 to 10, 8 to 10,
            4 to 11, 5 to 11, 6 to 11, 7 to 11, 8 to 11, 9 to 11
        )
        for ((x, y) in grayMidPixels) px(g, x.toFloat(), y.toFloat(), 1f, 1f, grayMid)

        val grayBottomPixels = listOf(5 to 12, 6 to 12, 7 to 12, 8 to 12)
        for ((x, y) in grayBottomPixels) px(g, x.toFloat(), y.toFloat(), 1f, 1f, grayDark)
    }
}

/**
 * Pixel-art red-orange laser starburst (glowing orb core + 8 radiating dotted rays).
 */
@Composable
fun PixelLaserIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 15f
        val coreHot = Color(0xFFFFC95C)
        val coreRed = Color(0xFFFF5A26)
        val rayBright = Color(0xFFFF7A2E)
        val rayDim = Color(0xFFC93D18)

        // Soft center glow
        px(g, 5f, 5f, 5f, 5f, Color(0x45FF4D1C))
        // Glowing red-orange circle core
        px(g, 6f, 5f, 3f, 5f, coreRed)
        px(g, 5f, 6f, 5f, 3f, coreRed)
        px(g, 6f, 6f, 3f, 3f, rayBright)
        px(g, 6.6f, 6.6f, 1.8f, 1.8f, coreHot)

        // Cardinal rays (N, S, W, E)
        px(g, 7f, 1f, 1f, 1f, rayDim)
        px(g, 7f, 3f, 1f, 1f, rayBright)
        px(g, 7f, 11f, 1f, 1f, rayBright)
        px(g, 7f, 13f, 1f, 1f, rayDim)
        px(g, 1f, 7f, 1f, 1f, rayDim)
        px(g, 3f, 7f, 1f, 1f, rayBright)
        px(g, 11f, 7f, 1f, 1f, rayBright)
        px(g, 13f, 7f, 1f, 1f, rayDim)

        // Diagonal rays (NW, NE, SW, SE)
        px(g, 2f, 2f, 1f, 1f, rayDim)
        px(g, 4f, 4f, 1f, 1f, rayBright)
        px(g, 12f, 2f, 1f, 1f, rayDim)
        px(g, 10f, 4f, 1f, 1f, rayBright)
        px(g, 2f, 12f, 1f, 1f, rayDim)
        px(g, 4f, 10f, 1f, 1f, rayBright)
        px(g, 12f, 12f, 1f, 1f, rayDim)
        px(g, 10f, 10f, 1f, 1f, rayBright)
    }
}

/**
 * Pixel-art gold square (top-left) + overlapping gold triangle (bottom-right).
 */
@Composable
fun PixelShapesIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Square outline top-left (x=2..8, y=2..8)
        px(g, 2f, 2f, 7f, 1.3f, PxGoldBright)
        px(g, 2f, 2f, 1.3f, 7f, PxGoldBright)
        px(g, 7.7f, 2f, 1.3f, 7f, PxGoldMid)
        px(g, 2f, 7.7f, 7f, 1.3f, PxGoldDeep)

        // Triangle outline bottom-right (apex=(10.5, 5), base y=13, x=6..14)
        // Base
        px(g, 6f, 12.7f, 8.5f, 1.3f, PxGoldDeep)
        // Left sloped edge
        val leftEdge = listOf(10 to 5, 9 to 6, 9 to 7, 8 to 8, 8 to 9, 7 to 10, 7 to 11, 6 to 12)
        for ((x, y) in leftEdge) {
            px(g, x.toFloat(), y.toFloat(), 1.2f, 1.2f, PxGoldBright)
        }
        // Right sloped edge
        val rightEdge = listOf(10 to 5, 11 to 6, 11 to 7, 12 to 8, 12 to 9, 13 to 10, 13 to 11, 13.5f.toInt() to 12)
        for ((x, y) in rightEdge) {
            px(g, x.toFloat(), y.toFloat(), 1.2f, 1.2f, PxGoldMid)
        }
        px(g, 13.3f, 12f, 1.2f, 1.2f, PxGoldMid)
    }
}

/**
 * Pixel-art beaded/dashed golden lasso loop with bottom-left knotted tail.
 */
@Composable
fun PixelLassoIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        val dots = listOf(
            5 to 2, 7 to 2, 9 to 2, 11 to 2,
            3 to 3, 13 to 3,
            2 to 5, 14 to 5,
            2 to 7, 14 to 7,
            3 to 9, 13 to 9,
            5 to 10, 7 to 10, 9 to 10, 11 to 10
        )
        for ((x, y) in dots) {
            px(g, x.toFloat(), y.toFloat(), 1.25f, 1.25f, PxGoldBright)
        }
        // Knot and hanging tail bottom-left
        px(g, 3.5f, 10.5f, 1.5f, 1.5f, PxGoldMid)
        px(g, 2.5f, 12f, 1.3f, 1.3f, PxGoldMid)
        px(g, 2f, 13.5f, 1.3f, 1.3f, PxGoldDeep)
    }
}

/**
 * Pixel-art golden sticky note with horizontal brown text lines and folded bottom-right corner.
 */
@Composable
fun PixelStickyIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Dark border
        px(g, 2f, 2f, 12f, 12f, PxOutline)
        // Bright yellow-gold body
        px(g, 3f, 3f, 10f, 10f, Color(0xFFF3C63E))
        px(g, 3f, 3f, 10f, 1.2f, PxGoldBright)
        px(g, 3f, 11.8f, 8f, 1.2f, PxGoldDeep)
        // Text lines
        px(g, 4.5f, 5f, 7f, 1f, PxBrownDark)
        px(g, 4.5f, 7.2f, 7f, 1f, PxBrownDark)
        px(g, 4.5f, 9.4f, 5f, 1f, PxBrownDark)
        // Folded bottom-right corner cutout
        px(g, 11f, 11f, 3f, 3f, PxOutline)
        px(g, 10.5f, 10.5f, 2f, 2f, PxGoldDeep)
        px(g, 11.5f, 11.5f, 1.5f, 1.5f, Color(0xFF1A1207))
    }
}

/**
 * Pixel-art 4 golden corner viewfinder brackets with a pixel camera in the center.
 */
@Composable
fun PixelSaveIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // 4 corner viewfinder brackets
        // Top-left
        px(g, 2f, 2f, 3.2f, 1.2f, PxGoldBright)
        px(g, 2f, 2f, 1.2f, 3.2f, PxGoldBright)
        // Top-right
        px(g, 10.8f, 2f, 3.2f, 1.2f, PxGoldBright)
        px(g, 12.8f, 2f, 1.2f, 3.2f, PxGoldBright)
        // Bottom-left
        px(g, 2f, 12.8f, 3.2f, 1.2f, PxGoldMid)
        px(g, 2f, 10.8f, 1.2f, 3.2f, PxGoldMid)
        // Bottom-right
        px(g, 10.8f, 12.8f, 3.2f, 1.2f, PxGoldMid)
        px(g, 12.8f, 10.8f, 1.2f, 3.2f, PxGoldMid)

        // Center pixel camera
        px(g, 6f, 5f, 4f, 1.2f, PxGoldBright) // top hump
        px(g, 4.5f, 6f, 7f, 5f, PxGoldMid) // body
        px(g, 4.5f, 6f, 7f, 1f, PxGoldBright)
        px(g, 6.5f, 7.2f, 3f, 2.6f, PxOutline) // dark lens ring
        px(g, 7.4f, 8f, 1.2f, 1.2f, PxGoldBright) // lens glint
    }
}

/**
 * Pixel-art wooden-gold artist palette with thumb hole and 4 vivid paint dots.
 */
@Composable
fun PixelColorIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Palette silhouette
        px(g, 5f, 2f, 6f, 1f, PxGoldBright)
        px(g, 3f, 3f, 10f, 2f, PxGoldMid)
        px(g, 2f, 5f, 12f, 4f, PxGoldMid)
        px(g, 3f, 9f, 9f, 3f, PxGoldDeep)
        px(g, 5f, 12f, 6f, 1.5f, PxGoldDeep)
        // Top highlight rim
        px(g, 4f, 3f, 7f, 1f, PxGoldBright)
        // Thumb hole cutout bottom-right
        px(g, 9.5f, 9.5f, 2.2f, 2f, Color(0xFF171006))

        // 4 colorful paint dabs (red, blue, green, dark indigo)
        px(g, 4f, 6.2f, 1.8f, 1.8f, Color(0xFFE03D2B))
        px(g, 6.5f, 4.2f, 1.8f, 1.8f, Color(0xFF3998D8))
        px(g, 9.8f, 4.5f, 1.8f, 1.8f, Color(0xFF59B847))
        px(g, 11.2f, 7f, 1.6f, 1.6f, Color(0xFF28272B))
        px(g, 5.5f, 9.5f, 1.7f, 1.6f, Color(0xFFF3C63E))
    }
}

/**
 * Pixel-art 2 rows x 3 columns golden dot grid matching the MORE icon.
 */
@Composable
fun PixelMoreIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 15f
        val xs = listOf(2.5f, 6.5f, 10.5f)
        val ys = listOf(4.2f, 8.8f)
        for (y in ys) {
            for (x in xs) {
                px(g, x + 0.3f, y + 0.3f, 2.1f, 2.1f, PxOutline)
                px(g, x, y, 2.1f, 2.1f, PxGoldMid)
                px(g, x, y, 1.4f, 1.4f, PxGoldBright)
            }
        }
    }
}

/**
 * Pixel-art curved left-pointing golden arrow (UNDO).
 */
@Composable
fun PixelUndoIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Arrowhead pointing left
        px(g, 3f, 5.5f, 1.2f, 1.2f, PxGoldBright)
        px(g, 4f, 4.3f, 1.3f, 3.6f, PxGoldBright)
        px(g, 5.2f, 3.2f, 1.3f, 5.8f, PxGoldBright)
        // Curved shaft going right then down-left
        px(g, 6.5f, 5.2f, 4.8f, 1.5f, PxGoldBright)
        px(g, 10.5f, 6.5f, 1.6f, 1.4f, PxGoldMid)
        px(g, 11.4f, 7.6f, 1.6f, 2.4f, PxGoldMid)
        px(g, 10.2f, 9.8f, 1.8f, 1.5f, PxGoldDeep)
        px(g, 8.2f, 10.8f, 2.4f, 1.5f, PxGoldDeep)
    }
}

/**
 * Pixel-art curved right-pointing golden arrow (REDO).
 */
@Composable
fun PixelRedoIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Arrowhead pointing right
        px(g, 11.8f, 5.5f, 1.2f, 1.2f, PxGoldBright)
        px(g, 10.7f, 4.3f, 1.3f, 3.6f, PxGoldBright)
        px(g, 9.5f, 3.2f, 1.3f, 5.8f, PxGoldBright)
        // Curved shaft going left then down-right
        px(g, 4.7f, 5.2f, 4.8f, 1.5f, PxGoldBright)
        px(g, 3.9f, 6.5f, 1.6f, 1.4f, PxGoldMid)
        px(g, 3.0f, 7.6f, 1.6f, 2.4f, PxGoldMid)
        px(g, 4.0f, 9.8f, 1.8f, 1.5f, PxGoldDeep)
        px(g, 5.4f, 10.8f, 2.4f, 1.5f, PxGoldDeep)
    }
}

/**
 * Pixel-art almond-shaped olive/cream eye with dark pupil & specular glint (EYE).
 */
@Composable
fun PixelEyeIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        val lidOuter = Color(0xFF4F5D24)
        val sclera = Color(0xFFE6EDC8)
        val scleraShade = Color(0xFFB5C484)
        val iris = Color(0xFF5A6828)

        // Almond outline
        px(g, 5f, 3.8f, 6f, 1.2f, lidOuter)
        px(g, 3f, 5f, 10f, 1.2f, lidOuter)
        px(g, 1.8f, 6.2f, 12.4f, 3.6f, lidOuter)
        px(g, 3f, 9.8f, 10f, 1.2f, lidOuter)
        px(g, 5f, 11f, 6f, 1.2f, lidOuter)

        // Cream-green sclera
        px(g, 5f, 5f, 6f, 6f, sclera)
        px(g, 3.4f, 6.2f, 9.2f, 3.6f, sclera)
        px(g, 4.5f, 9.8f, 7f, 1f, scleraShade)

        // Olive iris & dark pupil
        px(g, 6f, 5.6f, 4f, 4.8f, iris)
        px(g, 5.5f, 6.4f, 5f, 3.2f, iris)
        px(g, 6.8f, 6.8f, 2.4f, 2.4f, PxOutline)
        // Bright specular catchlight pixel
        px(g, 6.4f, 6.3f, 1.1f, 1.1f, Color(0xFFFFFCE8))
    }
}

/**
 * Tilted pixel stylus pen icon inside the olive-green STYLUS READY pill.
 */
@Composable
fun PixelStylusIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 14f
        val outline = Color(0xFF1F270B)
        // Diagonal outline
        val body = listOf(
            2 to 11, 3 to 10, 4 to 9, 5 to 8, 6 to 7, 7 to 6, 8 to 5, 9 to 4, 10 to 3,
            3 to 11, 4 to 10, 5 to 9, 6 to 8, 7 to 7, 8 to 6, 9 to 5, 10 to 4, 11 to 3
        )
        for ((x, y) in body) {
            px(g, x - 0.5f, y - 0.5f, 2f, 2f, outline)
        }
        // Cream-gold stylus barrel
        val fill = listOf(
            3 to 10, 4 to 9, 5 to 8, 6 to 7, 7 to 6, 8 to 5, 9 to 4, 10 to 3
        )
        for ((x, y) in fill) {
            px(g, x.toFloat(), y.toFloat(), 1.35f, 1.35f, PxCreamLight)
        }
        // Tip & side clip detail
        px(g, 2f, 11f, 1.2f, 1.2f, PxGoldBright)
        px(g, 6.8f, 6.8f, 1.2f, 1.2f, Color(0xFF9EB352))
    }
}

/**
 * Pixel double-chevron icon (>>) for the Hide / Collapse button.
 * Smoothly rotates when the toolbar flips between horizontal and vertical.
 */
@Composable
fun PixelHideChevronsIcon(
    rotationDegrees: Float = 0f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        rotate(degrees = rotationDegrees, pivot = center) {
            val g = 14f
            // Left chevron >
            val c1 = listOf(3 to 3, 4 to 4, 5 to 5, 6 to 6, 5 to 7, 4 to 8, 3 to 9)
            // Right chevron >
            val c2 = listOf(7 to 3, 8 to 4, 9 to 5, 10 to 6, 9 to 7, 8 to 8, 7 to 9)
            for ((x, y) in c1 + c2) {
                px(g, x + 0.4f, y + 0.4f, 1.5f, 1.5f, PxGoldDark)
                px(g, x.toFloat(), y.toFloat(), 1.5f, 1.5f, PxCreamLight)
            }
        }
    }
}
