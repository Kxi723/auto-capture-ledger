package com.itskxi.money.ui.theme.transition

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Twilight blue atmospheric sheen along the descending dusk horizon. */
private val HORIZON_GLOW_TO_DARK = Color(0xFF4A6A9B)

/** Soft morning-sky blue atmospheric sheen along the rising dawn horizon. */
private val HORIZON_GLOW_TO_LIGHT = Color(0xFF8FAAD4)

/** Peak opacity of the horizon glow when nightfall sweeps downward. */
private const val HORIZON_GLOW_ALPHA_TO_DARK = 0.18f

/** Peak opacity of the horizon glow when morning light rises upward. */
private const val HORIZON_GLOW_ALPHA_TO_LIGHT = 0.20f

/** Soft transition band height as a fraction of the screen height. */
private const val BAND_HEIGHT_FRACTION = 0.34f

/** Large-circle curvature multiplier producing a gentle dome-like horizon arc. */
private const val ARC_RADIUS_WIDTH_FACTOR = 2.2f

/** Minimum arc radius relative to screen height so tall screens remain strictly inside at rest. */
private const val ARC_RADIUS_HEIGHT_FACTOR = 1.05f

/** Calm ease-in-out curve suited to a wide celestial sweep across the viewport. */
private val HorizonEasing = CubicBezierEasing(0.40f, 0.0f, 0.50f, 1.0f)

/** Reusable immutable default paint for offscreen DstOut compositing. */
private val LayerPaint = Paint()

/**
 * Atmospheric horizon theme transition. Switching to dark lowers nightfall from the top
 * down, while switching to light lifts morning light from the bottom up, separated by a
 * wide, gently arched horizon gradient accented with a subtle blue glow.
 */
object HorizonTransition : ThemeTransition {
    override val durationMillis = 580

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

        val eased = HorizonEasing.transform(p).coerceIn(0f, 1f)
        if (eased <= 0f) {
            drawOldFull(old)
            return
        }
        if (eased >= 1f) return

        val halfW = size.width * 0.5f
        val bandWidth = (size.height * BAND_HEIGHT_FRACTION).coerceAtLeast(1f)
        val arcRadius = maxOf(
            size.width * ARC_RADIUS_WIDTH_FACTOR,
            size.height * ARC_RADIUS_HEIGHT_FACTOR,
        )
        val innerR = (arcRadius - bandWidth * 0.5f).coerceAtLeast(size.width * 0.55f)
        val outerR = innerR + bandWidth

        // At topClearCenterY the entire viewport sits strictly inside innerR;
        // at bottomClearCenterY the entire viewport sits strictly outside outerR.
        val topClearCenterY = sqrt((innerR * innerR - halfW * halfW).coerceAtLeast(1f))
        val bottomClearCenterY = size.height + outerR
        val centerY = if (toDark) {
            lerp(topClearCenterY, bottomClearCenterY, eased)
        } else {
            lerp(bottomClearCenterY, topClearCenterY, eased)
        }
        val center = Offset(halfW, centerY)

        val innerStop = (innerR / outerR).coerceIn(0.01f, 0.99f)
        val span = 1f - innerStop

        val maskBrush = if (toDark) {
            // Erase everything above the curved horizon (outside innerR -> outerR).
            Brush.radialGradient(
                0f to Color.Transparent,
                innerStop to Color.Transparent,
                innerStop + span * 0.25f to Color.Black.copy(alpha = 0.16f),
                innerStop + span * 0.50f to Color.Black.copy(alpha = 0.50f),
                innerStop + span * 0.75f to Color.Black.copy(alpha = 0.84f),
                1f to Color.Black,
                center = center,
                radius = outerR,
                tileMode = TileMode.Clamp,
            )
        } else {
            // Erase everything below the curved horizon (inside innerR -> outerR).
            Brush.radialGradient(
                0f to Color.Black,
                innerStop to Color.Black,
                innerStop + span * 0.25f to Color.Black.copy(alpha = 0.84f),
                innerStop + span * 0.50f to Color.Black.copy(alpha = 0.50f),
                innerStop + span * 0.75f to Color.Black.copy(alpha = 0.16f),
                1f to Color.Transparent,
                center = center,
                radius = outerR,
                tileMode = TileMode.Clamp,
            )
        }

        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), LayerPaint)
            try {
                drawOldFull(old)
                drawRect(brush = maskBrush, blendMode = BlendMode.DstOut)
            } finally {
                canvas.restore()
            }
        }

        // Subtle atmospheric blue tint riding along the center of the horizon band.
        val glowEnvelope = sin(eased * PI).toFloat().coerceIn(0f, 1f)
        val glowAlpha = (if (toDark) HORIZON_GLOW_ALPHA_TO_DARK else HORIZON_GLOW_ALPHA_TO_LIGHT) * glowEnvelope
        if (glowAlpha > 0.002f) {
            val glowColor = if (toDark) HORIZON_GLOW_TO_DARK else HORIZON_GLOW_TO_LIGHT
            val glowBrush = Brush.radialGradient(
                0f to Color.Transparent,
                innerStop to Color.Transparent,
                innerStop + span * 0.28f to glowColor.copy(alpha = glowAlpha * 0.55f),
                innerStop + span * 0.50f to glowColor.copy(alpha = glowAlpha),
                innerStop + span * 0.72f to glowColor.copy(alpha = glowAlpha * 0.55f),
                1f to Color.Transparent,
                center = center,
                radius = outerR,
                tileMode = TileMode.Clamp,
            )
            drawRect(brush = glowBrush)
        }
    }
}

private fun DrawScope.drawOldFull(old: ImageBitmap) {
    val targetW = size.width.roundToInt()
    val targetH = size.height.roundToInt()
    if (old.width == targetW && old.height == targetH) {
        drawImage(old)
    } else {
        drawImage(image = old, dstSize = IntSize(targetW, targetH))
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
