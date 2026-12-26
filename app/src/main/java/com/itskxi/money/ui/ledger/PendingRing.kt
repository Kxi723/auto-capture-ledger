package com.itskxi.money.ui.ledger

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneyTheme

private val RingWidth = 1.6.dp

/** Wide, faint strokes under the ring, which together look like light falling off it. */
private val Glow = listOf(3.dp, 5.dp, 7.dp, 9.dp, 11.dp, 13.dp)
private const val GLOW_ALPHA = 0.07f

/** [colors] once around an oval of [size], so that they share a long, flat outline evenly. */
private class RingShader(colors: List<Color>, private val size: Size) {
    private val shader = SweepGradient(0f, 0f, (colors + colors.first()).map { it.toArgb() }.toIntArray(), null)
    private val matrix = Matrix()
    val brush = ShaderBrush(shader)

    fun turn(turns: Float) {
        matrix.setRotate(turns * 360f + START_DEGREES)
        matrix.postScale(size.width / 2f, size.height / 2f)
        matrix.postTranslate(size.width / 2f, size.height / 2f)
        shader.setLocalMatrix(matrix)
    }
}

private const val START_DEGREES = 200f

/**
 * The mark of an entry waiting for a look: a thin ring in four colours around this element.
 *
 * @param glow true to let the ring shine softly to both sides.
 * @param turn how far the ring has turned, 0..1; read only while drawing.
 */
@Composable
internal fun Modifier.pendingRing(radius: Dp, glow: Boolean = false, turn: () -> Float = { 0f }): Modifier {
    val colors = MoneyTheme.colors.pendingRing
    return drawWithCache {
        val ring = RingShader(colors, size)
        val inset = RingWidth.toPx() / 2f
        val corner = CornerRadius((radius.toPx() - inset).coerceAtMost(size.minDimension / 2f - inset))
        val area = Size(size.width - inset * 2f, size.height - inset * 2f)
        onDrawWithContent {
            ring.turn(turn())
            fun stroke(width: Dp, alpha: Float) =
                drawRoundRect(ring.brush, Offset(inset, inset), area, corner, alpha = alpha, style = Stroke(width.toPx()))
            drawContent()
            if (glow) Glow.forEach { width -> stroke(width, GLOW_ALPHA) }
            stroke(RingWidth, 1f)
        }
    }
}

/** A dot in the colours of [pendingRing]. */
@Composable
internal fun Modifier.pendingDot(): Modifier {
    val colors = MoneyTheme.colors.pendingRing
    return drawWithCache {
        val ring = RingShader(colors, size).apply { turn(0f) }
        onDrawBehind { drawCircle(ring.brush) }
    }
}
