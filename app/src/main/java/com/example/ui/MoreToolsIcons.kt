package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

private fun DrawScope.mpx(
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

private val MtOutline = Color(0xFF140B03)
private val MtGoldBright = Color(0xFFFFE7A8)
private val MtGoldMid = Color(0xFFF3BA42)
private val MtGoldDeep = Color(0xFFC8801C)
private val MtGoldDark = Color(0xFF7B4A0E)
private val MtAmberWarm = Color(0xFFF4A922)
private val MtCream = Color(0xFFFDF0CA)

/** Tiny 4-point golden pixel diamond flanking "More Tools" header title. */
@Composable
fun PixelDiamondSparkleIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 7f
        mpx(g, 3f, 0.5f, 1f, 6f, MtGoldMid)
        mpx(g, 0.5f, 3f, 6f, 1f, MtGoldMid)
        mpx(g, 2f, 2f, 3f, 3f, MtGoldBright)
        mpx(g, 3f, 3f, 1f, 1f, MtCream)
    }
}

/** Section 1 header icon: golden open pixel book. */
@Composable
fun PixelBookSectionIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 14f
        mpx(g, 1f, 2f, 12f, 10f, MtOutline)
        // Left page
        mpx(g, 2f, 3f, 4.5f, 8f, MtGoldMid)
        mpx(g, 2f, 3f, 4.5f, 1.5f, MtGoldBright)
        // Right page
        mpx(g, 7.5f, 3f, 4.5f, 8f, MtAmberWarm)
        mpx(g, 7.5f, 3f, 4.5f, 1.5f, MtGoldBright)
        // Center spine
        mpx(g, 6.5f, 3f, 1f, 8.5f, MtGoldDark)
    }
}

/** Section 2 header icon: golden pixel target crosshair. */
@Composable
fun PixelTargetSectionIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 14f
        // Circle ring
        mpx(g, 4.5f, 2.5f, 5f, 1.3f, MtGoldBright)
        mpx(g, 4.5f, 10.2f, 5f, 1.3f, MtGoldDeep)
        mpx(g, 2.5f, 4.5f, 1.3f, 5f, MtGoldBright)
        mpx(g, 10.2f, 4.5f, 1.3f, 5f, MtGoldMid)
        mpx(g, 3.3f, 3.3f, 1.4f, 1.4f, MtGoldBright)
        mpx(g, 9.3f, 3.3f, 1.4f, 1.4f, MtGoldMid)
        mpx(g, 3.3f, 9.3f, 1.4f, 1.4f, MtGoldMid)
        mpx(g, 9.3f, 9.3f, 1.4f, 1.4f, MtGoldDeep)
        // Crosshair ticks N/S/W/E
        mpx(g, 6.4f, 1f, 1.2f, 3f, MtGoldBright)
        mpx(g, 6.4f, 10f, 1.2f, 3f, MtGoldDeep)
        mpx(g, 1f, 6.4f, 3f, 1.2f, MtGoldBright)
        mpx(g, 10f, 6.4f, 3f, 1.2f, MtGoldMid)
        // Center dot
        mpx(g, 6f, 6f, 2f, 2f, MtGoldBright)
    }
}

@Composable
fun PixelClockSectionIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        mpx(g, 6f, 1f, 4f, 1.4f, MtGoldBright)
        mpx(g, 6f, 13.6f, 4f, 1.4f, MtGoldDeep)
        mpx(g, 1f, 6f, 1.4f, 4f, MtGoldBright)
        mpx(g, 13.6f, 6f, 1.4f, 4f, MtGoldDeep)
        mpx(g, 3f, 3f, 10f, 10f, MtOutline)
        mpx(g, 4f, 4f, 8f, 8f, MtGoldMid)
        mpx(g, 5f, 4.5f, 6f, 1f, MtGoldBright)
        mpx(g, 7.3f, 5.3f, 1.3f, 3.2f, MtCream)
        mpx(g, 8.2f, 7.4f, 2.8f, 1.3f, MtCream)
        mpx(g, 7.4f, 7.4f, 1.2f, 1.2f, MtOutline)
    }
}

@Composable
fun PixelMtTimerIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        mpx(g, 6f, 1f, 4f, 1.5f, MtGoldBright)
        mpx(g, 7f, 2.2f, 2f, 1.5f, MtGoldMid)
        mpx(g, 3f, 4f, 10f, 10f, MtOutline)
        mpx(g, 4f, 5f, 8f, 8f, MtGoldMid)
        mpx(g, 5f, 5.6f, 6f, 1f, MtGoldBright)
        mpx(g, 7.3f, 6.4f, 1.4f, 2.8f, MtCream)
        mpx(g, 8.5f, 8f, 2.7f, 1.4f, MtCream)
        mpx(g, 7.3f, 8f, 1.4f, 1.4f, MtOutline)
    }
}

@Composable
fun PixelMtCountdownIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        mpx(g, 6f, 1f, 4f, 1.5f, MtGoldBright)
        mpx(g, 7f, 2.2f, 2f, 1.5f, MtGoldMid)
        mpx(g, 3f, 4f, 10f, 10f, MtOutline)
        mpx(g, 4f, 5f, 8f, 8f, MtGoldDeep)
        mpx(g, 5f, 5.6f, 6f, 1f, MtGoldBright)
        mpx(g, 7f, 6.7f, 2f, 2f, MtCream)
        mpx(g, 5.8f, 8.6f, 4.4f, 1f, MtCream)
        mpx(g, 6.8f, 10f, 2.4f, 1f, MtGoldBright)
        mpx(g, 4f, 12f, 2f, 2f, MtGoldDeep)
        mpx(g, 10f, 12f, 2f, 2f, MtGoldDeep)
    }
}

@Composable
fun PixelInkToolsSectionIcon(modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val g = 16f
            mpx(g, 2f, 3f, 12f, 10f, MtOutline)
            mpx(g, 3f, 4f, 10f, 8f, MtGoldDark)
            mpx(g, 4f, 9f, 2f, 2f, MtGoldBright)
            mpx(g, 7f, 7f, 2f, 4f, MtAmberWarm)
            mpx(g, 10f, 5f, 2f, 6f, MtGoldMid)
            mpx(g, 3f, 13f, 10f, 1f, MtGoldBright)
        }
    }

@Composable
fun PixelMtSpeedIcon(modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val g = 16f
            mpx(g, 2f, 3f, 5f, 2f, MtGoldDeep)
            mpx(g, 5f, 7f, 6f, 2f, MtGoldMid)
            mpx(g, 9f, 11f, 5f, 2f, MtGoldBright)
            mpx(g, 7f, 4f, 2f, 2f, MtCream)
            mpx(g, 10f, 8f, 2f, 2f, MtCream)
        }
    }

@Composable
fun PixelMtTaperIcon(modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val g = 16f
            mpx(g, 2f, 3f, 12f, 2f, MtGoldBright)
            mpx(g, 3f, 6f, 10f, 2f, MtGoldMid)
            mpx(g, 5f, 9f, 6f, 2f, MtAmberWarm)
            mpx(g, 7f, 12f, 2f, 2f, MtGoldDeep)
        }
    }

@Composable
fun PixelMtTapeIcon(modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val g = 16f
            mpx(g, 2f, 4f, 12f, 9f, MtOutline)
            mpx(g, 3f, 5f, 10f, 7f, MtGoldMid)
            mpx(g, 4f, 5f, 2f, 7f, MtGoldBright)
            mpx(g, 8f, 5f, 1f, 7f, MtGoldDeep)
            mpx(g, 11f, 5f, 1f, 7f, MtGoldBright)
            mpx(g, 3f, 12f, 10f, 2f, MtGoldDark)
        }
    }

/** Section 3 header icon: diagonal golden pixel wrench. */
@Composable
fun PixelWrenchSectionIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 14f
        // Wrench head top-right
        mpx(g, 7f, 1.5f, 4f, 1.5f, MtGoldBright)
        mpx(g, 6.5f, 3f, 2.5f, 3f, MtGoldMid)
        mpx(g, 9.5f, 4.5f, 2.5f, 2f, MtGoldDeep)
        mpx(g, 8.5f, 2.5f, 2f, 2f, Color(0xFF1A1207)) // jaw notch
        // Diagonal handle to bottom-left
        val handle = listOf(6 to 6, 5 to 7, 4 to 8, 3 to 9, 2 to 10)
        for ((x, y) in handle) {
            mpx(g, x.toFloat(), y.toFloat(), 2f, 2f, MtGoldMid)
            mpx(g, x.toFloat(), y.toFloat(), 1.1f, 1.1f, MtGoldBright)
        }
    }
}

/** 1. Text: Pixel capital 'T' inside 4 corner selection brackets. */
@Composable
fun PixelMtTextIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // 4 corner brackets
        mpx(g, 1.5f, 1.5f, 3f, 1.2f, MtGoldBright)
        mpx(g, 1.5f, 1.5f, 1.2f, 3f, MtGoldBright)
        mpx(g, 11.5f, 1.5f, 3f, 1.2f, MtGoldBright)
        mpx(g, 13.3f, 1.5f, 1.2f, 3f, MtGoldBright)
        mpx(g, 1.5f, 13.3f, 3f, 1.2f, MtGoldMid)
        mpx(g, 1.5f, 11.5f, 1.2f, 3f, MtGoldMid)
        mpx(g, 11.5f, 13.3f, 3f, 1.2f, MtGoldMid)
        mpx(g, 13.3f, 11.5f, 1.2f, 3f, MtGoldMid)
        // Bold serif pixel 'T'
        mpx(g, 4.2f, 4f, 7.6f, 1.6f, MtGoldBright)
        mpx(g, 4.2f, 5.2f, 1.3f, 1.1f, MtGoldMid)
        mpx(g, 10.5f, 5.2f, 1.3f, 1.1f, MtGoldMid)
        mpx(g, 7.1f, 5.2f, 1.8f, 6.4f, MtGoldMid)
        mpx(g, 5.8f, 10.8f, 4.4f, 1.3f, MtGoldDeep)
    }
}

/** 2. Insert: Pixel photo frame with green mountains, golden sun, and bottom-right '+' badge. */
@Composable
fun PixelMtInsertIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Outer golden photo frame
        mpx(g, 1.5f, 2f, 11.5f, 9.5f, MtGoldBright)
        mpx(g, 2.6f, 3.1f, 9.3f, 7.3f, Color(0xFF1F2B10))
        // Mountains (olive-green pixel triangles)
        mpx(g, 3f, 8.6f, 8.5f, 1.8f, Color(0xFF6B8E23))
        mpx(g, 4f, 7.4f, 3.4f, 1.4f, Color(0xFF8AB42A))
        mpx(g, 5f, 6.2f, 1.6f, 1.3f, Color(0xFFA2CC38))
        mpx(g, 8.2f, 7.6f, 2.8f, 1.2f, Color(0xFF7CA424))
        // Golden sun top-right
        mpx(g, 9.2f, 4.2f, 1.8f, 1.8f, Color(0xFFFFD84A))
        // Bottom-right golden '+' overlay badge
        mpx(g, 10.2f, 9f, 4.8f, 4.8f, MtOutline)
        mpx(g, 11.9f, 9.4f, 1.5f, 4.1f, MtGoldBright)
        mpx(g, 10.6f, 10.7f, 4.1f, 1.5f, MtGoldBright)
    }
}

/** 3. Stickers: Bright pixel golden smiley face with dark outline. */
@Composable
fun PixelMtStickersIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Dark circular outline
        mpx(g, 5f, 2f, 6f, 12f, MtOutline)
        mpx(g, 3f, 3f, 10f, 10f, MtOutline)
        mpx(g, 2f, 5f, 12f, 6f, MtOutline)
        // Golden face fill
        mpx(g, 5f, 3f, 6f, 10f, MtGoldMid)
        mpx(g, 3.5f, 4f, 9f, 8f, MtGoldMid)
        mpx(g, 3f, 5f, 10f, 6f, MtAmberWarm)
        // Top highlight crescent
        mpx(g, 5f, 3.2f, 6f, 1.2f, MtGoldBright)
        // Vertical pixel eyes
        mpx(g, 5.4f, 5.4f, 1.3f, 2.4f, MtOutline)
        mpx(g, 9.3f, 5.4f, 1.3f, 2.4f, MtOutline)
        // Pixel smile arc
        mpx(g, 4.8f, 9f, 1.2f, 1.2f, MtOutline)
        mpx(g, 10f, 9f, 1.2f, 1.2f, MtOutline)
        mpx(g, 5.8f, 10f, 4.4f, 1.2f, MtOutline)
    }
}

/** 4. Fill: Tilted cream-gold paint bucket pouring a golden paint drop on the left. */
@Composable
fun PixelMtFillIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Bucket handle arc at top
        mpx(g, 6.2f, 2f, 3f, 1.2f, MtGoldBright)
        mpx(g, 5.2f, 3f, 1.2f, 2.4f, MtGoldMid)
        mpx(g, 8.8f, 3f, 1.2f, 2f, MtGoldMid)
        // Tilted bucket body (cream-tan with golden shade)
        val body = listOf(
            6 to 5, 7 to 5, 8 to 5, 9 to 5,
            5 to 6, 6 to 6, 7 to 6, 8 to 6, 9 to 6, 10 to 6,
            6 to 7, 7 to 7, 8 to 7, 9 to 7, 10 to 7, 11 to 7,
            7 to 8, 8 to 8, 9 to 8, 10 to 8, 11 to 8, 12 to 8,
            8 to 9, 9 to 9, 10 to 9, 11 to 9,
            9 to 10, 10 to 10
        )
        for ((x, y) in body) {
            mpx(g, x - 0.3f, y - 0.3f, 1.6f, 1.6f, MtOutline)
        }
        for ((x, y) in body) {
            val col = when {
                y <= 6 -> MtCream
                y <= 8 -> Color(0xFFE2C78E)
                else -> Color(0xFFC29B56)
            }
            mpx(g, x.toFloat(), y.toFloat(), 1.15f, 1.15f, col)
        }
        // Pouring golden paint stream & drop on bottom-left
        mpx(g, 4f, 7.5f, 1.4f, 2f, MtGoldMid)
        mpx(g, 3.2f, 9.8f, 2.2f, 2.4f, MtAmberWarm)
        mpx(g, 3.6f, 10.2f, 1f, 1f, MtGoldBright)
    }
}

/** 5. Ruler: Diagonal golden-amber ruler with dark brown tick marks. */
@Composable
fun PixelMtRulerIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Diagonal golden ruler bar from bottom-left (2,11) to top-right (11,2)
        for (i in 0..8) {
            val bx = 2.5f + i * 1f
            val by = 10.5f - i * 1f
            mpx(g, bx - 0.4f, by - 0.4f, 3.4f, 3.4f, MtOutline)
        }
        for (i in 0..8) {
            val bx = 2.5f + i * 1f
            val by = 10.5f - i * 1f
            mpx(g, bx, by, 2.6f, 2.6f, MtAmberWarm)
            mpx(g, bx, by, 1.3f, 1.3f, MtGoldBright)
        }
        // Dark brown millimeter tick marks along top-left edge
        for (i in listOf(1, 3, 5, 7)) {
            val bx = 2.8f + i * 1f
            val by = 10.6f - i * 1f
            mpx(g, bx, by, 1.1f, 1.1f, MtGoldDark)
        }
    }
}

/** 6. Zoom: Pixel cream-gold magnifying glass with '+' inside the lens. */
@Composable
fun PixelMtZoomIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Lens outer ring (centered ~6.5, 6.5)
        mpx(g, 4.5f, 2f, 4.5f, 1.4f, MtGoldBright)
        mpx(g, 4.5f, 9.6f, 4.5f, 1.4f, MtGoldDeep)
        mpx(g, 2f, 4.5f, 1.4f, 4.5f, MtGoldBright)
        mpx(g, 9.6f, 4.5f, 1.4f, 4.5f, MtGoldMid)
        mpx(g, 3f, 3f, 1.6f, 1.6f, MtGoldBright)
        mpx(g, 8.6f, 3f, 1.6f, 1.6f, MtGoldBright)
        mpx(g, 3f, 8.6f, 1.6f, 1.6f, MtGoldMid)
        mpx(g, 8.6f, 8.6f, 1.6f, 1.6f, MtGoldDeep)
        // Dark lens center + crisp '+'
        mpx(g, 3.8f, 3.8f, 5.4f, 5.4f, Color(0xFF1A1207))
        mpx(g, 6f, 4.6f, 1.2f, 3.8f, MtCream)
        mpx(g, 4.6f, 6f, 3.8f, 1.2f, MtCream)
        // Diagonal handle bottom-right
        mpx(g, 9.8f, 9.8f, 1.8f, 1.8f, MtGoldMid)
        mpx(g, 11f, 11f, 1.8f, 1.8f, MtGoldMid)
        mpx(g, 12.2f, 12.2f, 1.8f, 1.8f, MtGoldDeep)
    }
}

/** 7. Pressure: Tilted golden stylus pen with curved pressure swoosh lines below tip. */
@Composable
fun PixelMtPressureIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Tilted stylus pen
        val pen = listOf(3 to 10, 4 to 9, 5 to 8, 6 to 7, 7 to 6, 8 to 5, 9 to 4, 10 to 3)
        for ((x, y) in pen) {
            mpx(g, x - 0.3f, y - 0.3f, 2.2f, 2.2f, MtOutline)
        }
        for ((x, y) in pen) {
            mpx(g, x.toFloat(), y.toFloat(), 1.6f, 1.6f, MtAmberWarm)
            mpx(g, x.toFloat(), y.toFloat(), 0.9f, 0.9f, MtGoldBright)
        }
        mpx(g, 2f, 11.2f, 1.4f, 1.4f, MtGoldBright) // nib tip
        // Curved pressure motion swoosh arc under the pen
        mpx(g, 5.5f, 12.4f, 4.5f, 1.1f, MtGoldMid)
        mpx(g, 9.6f, 11.4f, 2f, 1.2f, MtGoldMid)
        mpx(g, 11.2f, 9.6f, 1.3f, 2.2f, MtGoldDeep)
        mpx(g, 11.8f, 7.6f, 1.1f, 2.2f, Color(0xFF9C7638))
    }
}

/** 8. Gestures: Pixel peach hand with green-gold gesture motion sparkles top-left. */
@Composable
fun PixelMtGesturesIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        val skinHi = Color(0xFFFAD0A4)
        val skinMid = Color(0xFFEBA872)
        val skinDark = Color(0xFFC47A48)
        val sparkGreen = Color(0xFF96C442)

        // Motion sparkle accents top-left
        mpx(g, 2.4f, 3.2f, 1.4f, 1.4f, sparkGreen)
        mpx(g, 4f, 4.6f, 1.4f, 1.4f, MtGoldBright)
        mpx(g, 2.8f, 5.8f, 1.2f, 1.2f, sparkGreen)

        // Palm + fingers pixel silhouette
        mpx(g, 6f, 7.2f, 6.6f, 5.4f, MtOutline)
        // 4 fingers rising vertically
        mpx(g, 6.2f, 3.2f, 1.5f, 4.8f, skinHi)
        mpx(g, 8.1f, 2.4f, 1.5f, 5.6f, skinHi)
        mpx(g, 10f, 3f, 1.5f, 5f, skinMid)
        mpx(g, 11.7f, 4.4f, 1.4f, 4.4f, skinMid)
        // Thumb on left
        mpx(g, 4.6f, 7.4f, 2f, 2.4f, skinHi)
        // Palm fill
        mpx(g, 6.4f, 7.4f, 6.2f, 4.8f, skinMid)
        mpx(g, 6.8f, 11.2f, 5.2f, 1.2f, skinDark)
    }
}

/** 9. Focus: 4 clean cream-gold corner viewfinder brackets (empty center). */
@Composable
fun PixelMtFocusIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Top-left
        mpx(g, 2.5f, 2.5f, 3.5f, 1.4f, MtGoldBright)
        mpx(g, 2.5f, 2.5f, 1.4f, 3.5f, MtGoldBright)
        // Top-right
        mpx(g, 10f, 2.5f, 3.5f, 1.4f, MtGoldBright)
        mpx(g, 12.1f, 2.5f, 1.4f, 3.5f, MtGoldBright)
        // Bottom-left
        mpx(g, 2.5f, 12.1f, 3.5f, 1.4f, MtGoldMid)
        mpx(g, 2.5f, 10f, 1.4f, 3.5f, MtGoldMid)
        // Bottom-right
        mpx(g, 10f, 12.1f, 3.5f, 1.4f, MtGoldMid)
        mpx(g, 12.1f, 10f, 1.4f, 3.5f, MtGoldMid)
    }
}

/** 10. Calculator: Pixel cream-gold calculator with dark LCD screen & 3x3 dark button grid. */
@Composable
fun PixelMtCalculatorIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        mpx(g, 3f, 1.5f, 10f, 13f, MtOutline)
        mpx(g, 3.8f, 2.2f, 8.4f, 11.6f, MtGoldMid)
        mpx(g, 3.8f, 2.2f, 8.4f, 1.2f, MtGoldBright)
        // Dark top LCD screen
        mpx(g, 4.9f, 3.4f, 6.2f, 2.4f, Color(0xFF211708))
        // 3x3 keypad buttons
        val cols = listOf(5.0f, 7.3f, 9.6f)
        val rows = listOf(7.0f, 9.2f, 11.4f)
        for (r in rows) {
            for (c in cols) {
                mpx(g, c, r, 1.4f, 1.3f, MtOutline)
            }
        }
    }
}

/** 11. Paste: Pixel golden clipboard with top clip and 2 horizontal brown lines. */
@Composable
fun PixelMtPasteIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Outer clipboard body
        mpx(g, 3f, 2.8f, 10f, 11.5f, MtOutline)
        mpx(g, 3.8f, 3.6f, 8.4f, 9.9f, MtAmberWarm)
        mpx(g, 4.8f, 4.6f, 6.4f, 7.9f, MtGoldBright)
        // Top metal clip
        mpx(g, 5.6f, 1.8f, 4.8f, 2.6f, MtOutline)
        mpx(g, 6.4f, 2.4f, 3.2f, 1.5f, MtCream)
        // Document lines
        mpx(g, 5.8f, 7.2f, 4.4f, 1.2f, MtGoldDark)
        mpx(g, 5.8f, 9.6f, 4.4f, 1.2f, MtGoldDark)
    }
}

/** 12. Clear All: Pixel orange-red trash can with lid handle and 2 dark vertical ribs. */
@Composable
fun PixelMtClearAllIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        val redBright = Color(0xFFF57435)
        val redMid = Color(0xFFE04F1B)
        val redDark = Color(0xFFA4300C)

        // Handle & lid
        mpx(g, 5.8f, 1.8f, 4.4f, 1.6f, MtOutline)
        mpx(g, 6.4f, 2.3f, 3.2f, 1.1f, redBright)
        mpx(g, 3f, 3.6f, 10f, 2f, MtOutline)
        mpx(g, 3.6f, 4.1f, 8.8f, 1.1f, redBright)
        // Can body
        mpx(g, 4f, 5.8f, 8f, 8.4f, MtOutline)
        mpx(g, 4.7f, 6.3f, 6.6f, 7.2f, redMid)
        mpx(g, 4.7f, 12.3f, 6.6f, 1.2f, redDark)
        // Two vertical recessed dark ribs
        mpx(g, 6.3f, 7.5f, 1.1f, 4.6f, MtOutline)
        mpx(g, 8.6f, 7.5f, 1.1f, 4.6f, MtOutline)
    }
}

/** 13. Settings: Pixel golden 8-tooth gear cog with dark center hole. */
@Composable
fun PixelMtSettingsIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val g = 16f
        // Cardinal teeth (N, S, W, E)
        mpx(g, 6.6f, 1.6f, 2.8f, 2.2f, MtGoldBright)
        mpx(g, 6.6f, 12.2f, 2.8f, 2.2f, MtGoldDeep)
        mpx(g, 1.6f, 6.6f, 2.2f, 2.8f, MtGoldBright)
        mpx(g, 12.2f, 6.6f, 2.2f, 2.8f, MtGoldDeep)
        // Diagonal teeth (NW, NE, SW, SE)
        mpx(g, 3f, 3f, 2.2f, 2.2f, MtGoldBright)
        mpx(g, 10.8f, 3f, 2.2f, 2.2f, MtGoldMid)
        mpx(g, 3f, 10.8f, 2.2f, 2.2f, MtGoldMid)
        mpx(g, 10.8f, 10.8f, 2.2f, 2.2f, MtGoldDeep)
        // Main gear ring
        mpx(g, 4.4f, 3.6f, 7.2f, 8.8f, MtGoldMid)
        mpx(g, 3.6f, 4.4f, 8.8f, 7.2f, MtGoldMid)
        mpx(g, 4.6f, 4.4f, 6.8f, 2f, MtGoldBright)
        // Dark center axle hole
        mpx(g, 6.2f, 6.2f, 3.6f, 3.6f, MtOutline)
        mpx(g, 6.8f, 6.8f, 2.4f, 2.4f, Color(0xFF1B1307))
    }
}
