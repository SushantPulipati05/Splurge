package dev.sushnt.splurge.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.ui.theme.G

/**
 * The soft corner glow from the Runway widget, used across the app.
 * Blue = spending, green = owed to you, coral = you owe / over budget.
 */
object Glow {
    val Spend = G.Accent
    val Owed = G.Positive
    val Owe = G.Negative
    val CardEdge = Color(0x0FFFFFFF) // white at 6%
}

/**
 * Draws an elliptical radial glow: [rx] wide, [ry] tall, centred on [center],
 * fading from [tint] at [alpha] to nothing at [stop] of the radius.
 */
private fun DrawScope.ellipseGlow(tint: Color, alpha: Float, center: Offset, rx: Float, ry: Float, stop: Float) {
    if (rx <= 0f || ry <= 0f || alpha <= 0f) return
    val brush = Brush.radialGradient(
        0f to tint.copy(alpha = alpha),
        stop to tint.copy(alpha = 0f),
        center = center,
        radius = rx,
    )
    // A circle squashed vertically gives the same shape as CSS's elliptical radial-gradient.
    scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
        drawCircle(brush, radius = rx, center = center)
    }
}

/**
 * Page glow at the top of a screen. [x] is where it sits across the top (0 = left, 1 = right).
 * Colour and position animate, so the Overview can slide from blue to coral when you go over budget.
 */
@Composable
fun Modifier.pageGlow(tint: Color, x: Float = 0.5f, alpha: Float = 0.20f): Modifier {
    val c by animateColorAsState(tint, tween(600), label = "glowTint")
    val cx by animateFloatAsState(x, tween(600), label = "glowX")
    return this.drawBehind {
        ellipseGlow(c, alpha, Offset(size.width * cx, 0f), rx = size.width * 1.1f, ry = 420.dp.toPx(), stop = 0.7f)
    }
}

/**
 * A card with a glow coming out of one top corner, a faint edge and the card colour underneath.
 * [fromRight] puts the glow in the top-right corner instead of the top-left.
 */
@Composable
fun Modifier.glowCard(tint: Color, shape: Shape, fromRight: Boolean = false, alpha: Float = 0.18f): Modifier {
    val c by animateColorAsState(tint, tween(400), label = "cardGlow")
    return this
        .clip(shape)
        .background(G.Card)
        .drawBehind {
            val origin = Offset(if (fromRight) size.width else 0f, 0f)
            ellipseGlow(c, alpha, origin, rx = size.width * 1.3f, ry = size.height * 1.1f, stop = 0.62f)
        }
        .border(1.dp, Glow.CardEdge, shape)
}
