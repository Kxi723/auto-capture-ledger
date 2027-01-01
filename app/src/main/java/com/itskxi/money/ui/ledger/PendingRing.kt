package com.itskxi.money.ui.ledger

import android.graphics.BlurMaskFilter
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Shader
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneyTheme

private val RingWidth = 1.6.dp

/** Wide, faint strokes under the ring, which together look like light falling off it. */
private val Glow = listOf(3.dp, 5.dp, 7.dp, 9.dp, 11.dp, 13.dp)
private const val GLOW_ALPHA = 0.07f

/** On white the same light looks stronger. */
private const val LIGHT_GLOW_ALPHA = 0.04f

/** How far the light of a waiting entry shines out from under its plate. */
private val LightOut = 4.dp
private val LightBlur = 8.dp
private const val LIGHT_ALPHA = 0.66f

/** [colors] once around an oval of [size], so that they share a long, flat outline evenly. */
private fun ringBrush(colors: List<Color>, size: Size): ShaderBrush {
    val shader = SweepGradient(0f, 0f, (colors + colors.first()).map { it.toArgb() }.toIntArray(), null)
    shader.setLocalMatrix(
        Matrix().apply {
            setRotate(START_DEGREES)
            postScale(size.width / 2f, size.height / 2f)
            postTranslate(size.width / 2f, size.height / 2f)
        },
    )
    return ShaderBrush(shader)
}

private const val START_DEGREES = 200f

/**
 * The light under the plate of an entry that waits for a look: red and blue along the top, yellow and teal along the
 * bottom, running into each other down the sides. It is one shape, so nothing breaks it where the colours meet. The
 * plate itself, with corners of [radius], is drawn over it.
 */
@Composable
internal fun Modifier.pendingLight(radius: Dp): Modifier {
    val colors = MoneyTheme.colors
    val (red, blue, teal, yellow) = colors.pendingRing
    val strength = if (colors.isDark) 1f else LIGHT_ALPHA
    return drawWithCache {
        val out = LightOut.toPx()
        val corner = radius.toPx() + out
        fun across(left: Color, right: Color) =
            LinearGradient(0f, 0f, size.width, 0f, intArrayOf(left.toArgb(), right.toArgb()), floatArrayOf(0.12f, 0.88f), Shader.TileMode.CLAMP)
        val fade = LinearGradient(0f, 0f, 0f, size.height, intArrayOf(Color.Black.toArgb(), Color.Transparent.toArgb()), floatArrayOf(0.15f, 0.85f), Shader.TileMode.CLAMP)
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = ComposeShader(across(yellow, teal), ComposeShader(across(red, blue), fade, PorterDuff.Mode.DST_IN), PorterDuff.Mode.SRC_OVER)
            maskFilter = BlurMaskFilter(LightBlur.toPx(), BlurMaskFilter.Blur.NORMAL)
            alpha = (strength * 255).toInt()
        }
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.shade.copy(alpha = if (colors.isDark) 0.5f else 0.16f).toArgb()
            maskFilter = BlurMaskFilter(12.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        onDrawBehind {
            drawIntoCanvas {
                val canvas = it.nativeCanvas
                // The shadow lies below the light and not on it, or the sides and the bottom would stay dark.
                canvas.drawRoundRect(0f, 8.dp.toPx(), size.width, size.height + 6.dp.toPx(), corner, corner, shade)
                canvas.drawRoundRect(-out, -out, size.width + out, size.height + out, corner, corner, light)
            }
        }
    }
}

/**
 * The mark of an entry waiting for a look: a thin ring in four colours around this element.
 *
 * @param glow true to let the ring shine softly to both sides.
 */
@Composable
internal fun Modifier.pendingRing(radius: Dp, glow: Boolean = false): Modifier {
    val colors = MoneyTheme.colors.pendingRing
    val glowAlpha = if (MoneyTheme.colors.isDark) GLOW_ALPHA else LIGHT_GLOW_ALPHA
    return drawWithCache {
        val ring = ringBrush(colors, size)
        val inset = RingWidth.toPx() / 2f
        val corner = CornerRadius((radius.toPx() - inset).coerceAtMost(size.minDimension / 2f - inset))
        val area = Size(size.width - inset * 2f, size.height - inset * 2f)
        onDrawWithContent {
            fun stroke(width: Dp, alpha: Float) =
                drawRoundRect(ring, Offset(inset, inset), area, corner, alpha = alpha, style = Stroke(width.toPx()))
            drawContent()
            if (glow) Glow.forEach { width -> stroke(width, glowAlpha) }
            stroke(RingWidth, 1f)
        }
    }
}

/** A dot in the colours of [pendingRing]. */
@Composable
internal fun Modifier.pendingDot(): Modifier {
    val colors = MoneyTheme.colors.pendingRing
    return drawWithCache {
        val ring = ringBrush(colors, size)
        onDrawBehind { drawCircle(ring) }
    }
}
