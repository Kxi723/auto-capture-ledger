package com.itskxi.money.ui.theme.transition

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Soft dusty-blue sheen along the expanding wave front when shifting to dark. */
private val HALO_TO_DARK = Color(0xFF6A8BBF)

/** Airy mist-blue sheen along the expanding wave front when shifting to light. */
private val HALO_TO_LIGHT = Color(0xFF8FAAD4)

/** Peak opacity of the leading-edge glow when shifting to dark. */
private const val HALO_ALPHA_TO_DARK = 0.24f

/** Peak opacity of the leading-edge glow when shifting to light. */
private const val HALO_ALPHA_TO_LIGHT = 0.22f

/** Width of the feathered wave edge as a fraction of the shorter screen dimension. */
private const val FEATHER_FRACTION = 0.34f

/** Smooth launch out of the touch point and a gentle settle into the farthest corner. */
private val RippleEasing = CubicBezierEasing(0.40f, 0.0f, 0.32f, 1.0f)

/** Reusable immutable default paint for offscreen DstOut compositing. */
private val LayerPaint = Paint()

/**
 * Circular soft-wave theme transition that expands from the user's touch [origin] to the
 * farthest corner of the screen, revealing the new theme beneath a feathered radial edge
 * accented with a delicate blue halo.
 */
object RippleTransition : ThemeTransition {
    override val durationMillis = 540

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

        val eased = RippleEasing.transform(p).coerceIn(0f, 1f)
        if (eased <= 0f) {
            drawOldFull(old)
            return
        }
        if (eased >= 1f) return

        val center = if (origin.isSpecified && origin.x.isFinite() && origin.y.isFinite()) {
            origin
        } else {
            Offset(size.width * 0.5f, size.height * 0.5f)
        }

        val maxDx = maxOf(abs(center.x), abs(size.width - center.x))
        val maxDy = maxOf(abs(center.y), abs(size.height - center.y))
        val maxRadius = hypot(maxDx, maxDy).coerceAtLeast(1f)
        val feather = (minOf(size.width, size.height) * FEATHER_FRACTION).coerceAtLeast(1f)

        val outerRadius = eased * (maxRadius + feather)
        if (outerRadius <= 0.5f) {
            drawOldFull(old)
            return
        }
        val innerRadius = outerRadius - feather

        val maskBrush = if (innerRadius <= 0f) {
            // Bloom smoothly from zero alpha at the touch point so there is no pop at start.
            val u0 = (1f - outerRadius / feather).coerceIn(0f, 1f)
            val du = 1f - u0
            Brush.radialGradient(
                0.00f to Color.Black.copy(alpha = 1f - smoothstep(u0)),
                0.25f to Color.Black.copy(alpha = 1f - smoothstep(u0 + du * 0.25f)),
                0.50f to Color.Black.copy(alpha = 1f - smoothstep(u0 + du * 0.50f)),
                0.75f to Color.Black.copy(alpha = 1f - smoothstep(u0 + du * 0.75f)),
                1.00f to Color.Transparent,
                center = center,
                radius = outerRadius,
                tileMode = TileMode.Clamp,
            )
        } else {
            val innerStop = (innerRadius / outerRadius).coerceIn(0f, 1f)
            val span = 1f - innerStop
            Brush.radialGradient(
                0f to Color.Black,
                innerStop to Color.Black,
                innerStop + span * 0.25f to Color.Black.copy(alpha = 0.84f),
                innerStop + span * 0.50f to Color.Black.copy(alpha = 0.50f),
                innerStop + span * 0.75f to Color.Black.copy(alpha = 0.16f),
                1f to Color.Transparent,
                center = center,
                radius = outerRadius,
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

        // Delicate blue halo riding along the feathered leading edge.
        val fadeIn = smoothstep((eased / 0.14f).coerceIn(0f, 1f))
        val fadeOut = 1f - smoothstep(((eased - 0.68f) / 0.32f).coerceIn(0f, 1f))
        val haloPeakAlpha = (if (toDark) HALO_ALPHA_TO_DARK else HALO_ALPHA_TO_LIGHT) * fadeIn * fadeOut
        val midR = (innerRadius + outerRadius) * 0.5f + feather * 0.08f
        val haloOuterR = midR + feather * 0.65f
        if (haloPeakAlpha > 0.002f && haloOuterR > 1f) {
            val haloInnerR = (midR - feather * 0.55f).coerceAtLeast(0f)
            val sInner = (haloInnerR / haloOuterR).coerceIn(0f, 0.96f)
            val sPeak = (midR.coerceAtLeast(0f) / haloOuterR).coerceIn(sInner, 0.99f)
            val sMidIn = (sInner + sPeak) * 0.5f
            val sMidOut = (sPeak + 1f) * 0.5f
            val haloColor = if (toDark) HALO_TO_DARK else HALO_TO_LIGHT
            val haloBrush = Brush.radialGradient(
                0f to Color.Transparent,
                sInner to Color.Transparent,
                sMidIn to haloColor.copy(alpha = haloPeakAlpha * 0.45f),
                sPeak to haloColor.copy(alpha = haloPeakAlpha),
                sMidOut to haloColor.copy(alpha = haloPeakAlpha * 0.35f),
                1f to Color.Transparent,
                center = center,
                radius = haloOuterR,
                tileMode = TileMode.Clamp,
            )
            drawRect(brush = haloBrush)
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

private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
