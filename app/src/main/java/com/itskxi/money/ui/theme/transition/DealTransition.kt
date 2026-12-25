package com.itskxi.money.ui.theme.transition

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Deep slate shadow cast beneath the outgoing card when revealing the dark theme. */
private val CARD_SHADOW_TO_DARK = Color(0xFF060A10)

/** Dusty navy shadow cast beneath the outgoing card when revealing the light theme. */
private val CARD_SHADOW_TO_LIGHT = Color(0xFF1C2636)

/** Subtle cool-blue hairline rim around the shrinking light card over the dark surface. */
private val CARD_RIM_TO_DARK = Color(0xFF8FAAD4)

/** Subtle dusty-blue hairline rim around the shrinking dark card over the light surface. */
private val CARD_RIM_TO_LIGHT = Color(0xFF4E6FA3)

/** Final scale of the outgoing old screen once it lifts into card form. */
private const val CARD_END_SCALE = 0.85f

/** Starting scale of the incoming new screen beneath the card. */
private const val NEW_START_SCALE = 0.94f

/** Starting opacity of the incoming new screen so it brightens into focus as it settles. */
private const val NEW_START_ALPHA = 0.86f

/** Subtle horizontal parallax counter-drift (in dp) for the incoming screen. */
private const val NEW_DRIFT_DP = 8f

/** Maximum tilt angle (in degrees) as the card is dealt off-screen. */
private const val MAX_ROTATION_DEG = 11f

/** Slight upward flick (in dp) accompanying the horizontal card deal. */
private const val UPWARD_FLICK_DP = 28f

/** Normalized progress by which the old screen finishes lifting and rounding into a card. */
private const val LIFT_PHASE_END = 0.42f

/** Accelerating fling curve so the card glides briskly off the edge once lifted. */
private val DealSlideEasing = CubicBezierEasing(0.42f, 0.0f, 0.78f, 0.55f)

/** Smooth settle curve for the incoming screen scaling up from 0.94x to 1.00x. */
private val NewSettleEasing = CubicBezierEasing(0.24f, 0.0f, 0.16f, 1.0f)

/** Reusable immutable default paint for offscreen rounded-card masking. */
private val LayerPaint = Paint()

/**
 * Card-dealing theme transition echoing the accounts card deck. The old screen lifts and
 * shrinks into a rounded card, tilts slightly, and slides cleanly off-screen (left when
 * switching to dark, right when switching to light) while the new theme rises from 0.94x
 * to full size underneath via [placeNew].
 */
object DealTransition : ThemeTransition {
    override val durationMillis = 520

    override fun DrawScope.drawOld(
        old: ImageBitmap,
        toDark: Boolean,
        progress: Float,
        origin: Offset,
    ) {
        if (size.width <= 0f || size.height <= 0f) return
        val p = progress.coerceIn(0f, 1f)
        if (p >= 1f) return
        if (p <= 0f) {
            drawOldFull(old)
            return
        }

        val dir = if (toDark) -1f else 1f
        val liftT = MoneyMotion.Standard.transform((p / LIFT_PHASE_END).coerceIn(0f, 1f))
        val slideT = DealSlideEasing.transform(p).coerceIn(0f, 1f)
        val rotT = (0.35f * liftT + 0.65f * slideT).coerceIn(0f, 1f)

        val cardScale = 1f + (CARD_END_SCALE - 1f) * liftT
        val cornerPx = MoneyRadius.Hero.toPx() * liftT
        val rotationDeg = dir * MAX_ROTATION_DEG * rotT

        // Compute horizontal travel so the fully tilted card and its shadow clear the screen edge.
        val maxRad = MAX_ROTATION_DEG * PI / 180.0
        val halfBoundX = 0.5f * (
            size.width * CARD_END_SCALE * cos(maxRad).toFloat() +
                size.height * CARD_END_SCALE * sin(maxRad).toFloat()
            )
        val maxTravelX = size.width * 0.5f + halfBoundX + 24.dp.toPx()
        val tx = dir * maxTravelX * slideT
        val ty = -UPWARD_FLICK_DP.dp.toPx() * slideT

        // Softly taper opacity only in the final 15% as the card exits, preventing any pop at 1.
        val cardAlpha = if (p <= 0.85f) 1f else 1f - smoothstep((p - 0.85f) / 0.15f)
        if (cardAlpha <= 0.002f) return

        val pivot = Offset(size.width * 0.5f, size.height * 0.5f)
        withTransform({
            translate(left = tx, top = ty)
            rotate(degrees = rotationDeg, pivot = pivot)
            scale(scaleX = cardScale, scaleY = cardScale, pivot = pivot)
        }) {
            val shadowStrength = liftT * cardAlpha
            if (shadowStrength > 0.002f) {
                val shadowColor = if (toDark) CARD_SHADOW_TO_DARK else CARD_SHADOW_TO_LIGHT
                val yShift = 6.dp.toPx() * liftT
                drawShadowRing(shadowColor, 0.12f * shadowStrength, 4.dp.toPx(), yShift, cornerPx)
                drawShadowRing(shadowColor, 0.07f * shadowStrength, 11.dp.toPx(), yShift * 1.4f, cornerPx)
                drawShadowRing(shadowColor, 0.035f * shadowStrength, 20.dp.toPx(), yShift * 1.8f, cornerPx)
            }

            // Mask the old screenshot into a smooth rounded card via Porter-Duff SrcIn without Path.
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, size), LayerPaint)
                try {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = cardAlpha),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    )
                    drawOldFull(old, blendMode = BlendMode.SrcIn)
                } finally {
                    canvas.restore()
                }
            }

            // Crisp hairline rim separates the lifted card cleanly from the incoming theme.
            val rimAlpha = 0.34f * liftT * cardAlpha
            if (rimAlpha > 0.002f) {
                val rimColor = if (toDark) CARD_RIM_TO_DARK else CARD_RIM_TO_LIGHT
                val strokePx = 1.dp.toPx()
                drawRoundRect(
                    color = rimColor.copy(alpha = rimAlpha),
                    topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                    size = Size(
                        (size.width - strokePx).coerceAtLeast(0f),
                        (size.height - strokePx).coerceAtLeast(0f),
                    ),
                    cornerRadius = CornerRadius(
                        (cornerPx - strokePx * 0.5f).coerceAtLeast(0f),
                        (cornerPx - strokePx * 0.5f).coerceAtLeast(0f),
                    ),
                    style = Stroke(width = strokePx),
                )
            }
        }
    }

    override fun GraphicsLayerScope.placeNew(toDark: Boolean, progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        if (p >= 1f) {
            scaleX = 1f
            scaleY = 1f
            translationX = 0f
            translationY = 0f
            alpha = 1f
            return
        }
        val eased = NewSettleEasing.transform(p).coerceIn(0f, 1f)
        val scale = NEW_START_SCALE + (1f - NEW_START_SCALE) * eased
        val dir = if (toDark) -1f else 1f
        scaleX = scale
        scaleY = scale
        translationX = -dir * NEW_DRIFT_DP.dp.toPx() * (1f - eased)
        translationY = 0f
        alpha = NEW_START_ALPHA + (1f - NEW_START_ALPHA) * eased
    }
}

private fun DrawScope.drawShadowRing(
    color: Color,
    alpha: Float,
    outset: Float,
    yOffset: Float,
    cornerRadius: Float,
) {
    drawRoundRect(
        color = color.copy(alpha = alpha),
        topLeft = Offset(-outset, -outset + yOffset),
        size = Size(size.width + outset * 2f, size.height + outset * 2f),
        cornerRadius = CornerRadius(cornerRadius + outset, cornerRadius + outset),
    )
}

private fun DrawScope.drawOldFull(
    old: ImageBitmap,
    blendMode: BlendMode = DrawScope.DefaultBlendMode,
) {
    val targetW = size.width.roundToInt()
    val targetH = size.height.roundToInt()
    if (old.width == targetW && old.height == targetH) {
        drawImage(image = old, topLeft = Offset.Zero, blendMode = blendMode)
    } else {
        drawImage(image = old, dstSize = IntSize(targetW, targetH), blendMode = blendMode)
    }
}

private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
