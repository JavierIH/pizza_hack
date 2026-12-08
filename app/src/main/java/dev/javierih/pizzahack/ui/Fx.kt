package dev.javierih.pizzahack.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset

/** CRT scanlines + vignette drawn over the content. */
fun Modifier.crt(): Modifier = drawWithContent {
    drawContent()
    val step = 3.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawRect(Color.Black.copy(alpha = 0.18f), Offset(0f, y), Size(size.width, step / 3f))
        y += step
    }
    drawRect(
        Brush.radialGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
            center = center, radius = size.maxDimension * 0.75f,
        )
    )
}

/** Faint synthwave grid behind content. */
fun Modifier.neonGrid(color: Color = Neon.Grid): Modifier = drawBehind {
    val step = 24.dp.toPx()
    var x = 0f
    while (x < size.width) { drawRect(color.copy(alpha = 0.35f), Offset(x, 0f), Size(1f, size.height)); x += step }
    var y = 0f
    while (y < size.height) { drawRect(color.copy(alpha = 0.35f), Offset(0f, y), Size(size.width, 1f)); y += step }
}

/** 8-bit style border: chunky lines with notched (stepped) corners and a hard drop shadow. */
fun Modifier.pixelBorder(color: Color, fill: Color = Neon.Panel, px: Dp = 3.dp, shadow: Color = Color.Black): Modifier =
    drawBehind {
        val p = px.toPx()
        val w = size.width
        val h = size.height
        // drop shadow
        drawRect(shadow, Offset(p * 2, p * 2), Size(w - p, h - p))
        // body
        drawRect(fill, Offset(p, p), Size(w - 2 * p, h - 2 * p))
        drawPixelFrame(color, p, w, h)
    }

private fun DrawScope.drawPixelFrame(color: Color, p: Float, w: Float, h: Float) {
    drawRect(color, Offset(p * 2, 0f), Size(w - p * 4, p))          // top
    drawRect(color, Offset(p * 2, h - p), Size(w - p * 4, p))       // bottom
    drawRect(color, Offset(0f, p * 2), Size(p, h - p * 4))          // left
    drawRect(color, Offset(w - p, p * 2), Size(p, h - p * 4))       // right
    // stepped corners
    drawRect(color, Offset(p, p), Size(p, p))
    drawRect(color, Offset(w - 2 * p, p), Size(p, p))
    drawRect(color, Offset(p, h - 2 * p), Size(p, p))
    drawRect(color, Offset(w - 2 * p, h - 2 * p), Size(p, p))
}

/** Chromatic-aberration text that jitters now and then. */
@Composable
fun GlitchText(text: String, style: TextStyle, color: Color = Neon.Text, animate: Boolean = true) {
    val t = if (animate) {
        val tr = rememberInfiniteTransition(label = "glitch")
        val v by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "g")
        v
    } else 0f
    // Glitch bursts during a short window of each cycle.
    val burst = t in 0.90f..0.96f
    val dx = if (burst) ((t * 1000).toInt() % 5 - 2).dp else 1.dp
    Box {
        Text(text, style = style, color = Neon.Cyan.copy(alpha = 0.85f), modifier = Modifier.offset(x = -dx, y = 0.dp))
        Text(text, style = style, color = Neon.Magenta.copy(alpha = 0.85f), modifier = Modifier.offset(x = dx, y = 1.dp))
        Text(text, style = style, color = color)
    }
}

@Composable
fun BlinkingCursor(style: TextStyle, color: Color = Neon.Acid, animate: Boolean = true) {
    val alpha = if (animate) {
        val tr = rememberInfiniteTransition(label = "cursor")
        val a by tr.animateFloat(1f, 0f, infiniteRepeatable(tween(530, easing = LinearEasing), RepeatMode.Reverse), label = "a")
        if (a > 0.5f) 1f else 0f
    } else 1f
    Text("█", style = style, color = color.copy(alpha = alpha))
}

private val PIZZA = listOf(
    "..............",
    "CCCCCCCCCCCCCC",
    "CYYYYYYYYYYYYC",
    ".CYYRRYYYYYYC.",
    ".CYRRRYYYPYYC.",
    "..CYRRYYYYYC..",
    "..CYYYYRRYYC..",
    "...CYYYRRRC...",
    "...CYPYYRRC...",
    "....CYYYYC....",
    "....CYYRRC....",
    ".....CYRC.....",
    ".....CYYC.....",
    "......CC......",
)

@Composable
fun PixelPizza(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val cell = this.size.width / PIZZA[0].length
        PIZZA.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                val c = when (ch) {
                    'C' -> Neon.Orange; 'Y' -> Neon.Yellow; 'R' -> Neon.Red; 'P' -> Neon.Acid
                    else -> null
                }
                if (c != null) drawRect(c, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
