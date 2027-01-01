package com.itskxi.money.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/** What the floating bottom bar covers. A page that scrolls keeps this much free at its end and shows through the bar. */
internal val LocalBarRoom = compositionLocalOf { 0.dp }

/** How much of the blue light a page shows behind its panels. */
enum class LightStrength(internal val light: Float, internal val dark: Float) {
    Quiet(0.34f, 0.32f),
    Cards(0.44f, 0.42f),
    Ledger(0.58f, 0.48f),
}

/** One soft light: its middle and radius in parts of the width, the height counted from the top or from the bottom. */
private class Blob(val x: Float, val y: Float, val radius: Float, val fromBottom: Boolean = false)

private val Blobs = listOf(
    Blob(x = 0.25f, y = 0.27f, radius = 0.46f),
    Blob(x = 0.83f, y = 0.87f, radius = 0.48f),
    Blob(x = 0.27f, y = 0.66f, radius = 0.51f, fromBottom = true),
    Blob(x = 0.71f, y = 0.22f, radius = 0.40f, fromBottom = true),
)

/**
 * The page with its blue light: a few large soft spots on the canvas. It stands still, so it costs nothing while
 * something moves over it.
 */
@Composable
internal fun Modifier.blueLight(strength: LightStrength): Modifier {
    val colors = MoneyTheme.colors
    val amount = if (colors.isDark) strength.dark else strength.light
    return drawWithCache {
        val spots = Blobs.mapIndexed { i, blob ->
            val color = colors.lights[i]
            val middle = Offset(size.width * blob.x, if (blob.fromBottom) size.height - size.width * blob.y else size.width * blob.y)
            Brush.radialGradient(
                0f to color.copy(alpha = color.alpha * amount),
                0.46f to color.copy(alpha = color.alpha * amount * 0.46f),
                1f to color.copy(alpha = 0f),
                center = middle,
                radius = size.width * blob.radius,
            )
        }
        onDrawBehind {
            drawRect(colors.bgCanvas)
            spots.forEach { drawRect(it) }
        }
    }
}

/** The surface of a card on a page with blue light: it lets a little of the light through. */
@Composable
internal fun Modifier.panel(shape: Shape = RoundedCornerShape(MoneyRadius.Card), rim: Boolean = true): Modifier {
    val colors = MoneyTheme.colors
    return clip(shape)
        .background(colors.panel)
        .then(if (rim) Modifier.border(1.dp, colors.panelRim, shape) else Modifier)
}

/** What lies below a piece of glass, as it was drawn last. */
internal class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

@Composable
internal fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** Keeps the picture of this element for the [glass] above it. */
internal fun Modifier.backdrop(backdrop: Backdrop): Modifier = this
    .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/**
 * Frosted glass over what [backdrop] keeps. Only for small areas, because what is below is blurred on every frame in
 * which it moves.
 */
@Composable
internal fun Modifier.glass(backdrop: Backdrop?, tint: Color, shape: Shape, blur: Dp = 14.dp): Modifier {
    val blurred = rememberGraphicsLayer()
    var place by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { place = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            if (backdrop != null) {
                val radius = blur.toPx()
                blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                blurred.record {
                    translate(backdrop.origin.x - place.x, backdrop.origin.y - place.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(blurred)
            }
            drawRect(tint)
        }
}

/**
 * Lets the content dissolve towards the top, over the first [height]. [cover] of it lies behind something else, where
 * hardly anything may be left. Only this strip is drawn on a picture of its own, so the rest costs nothing.
 */
@Composable
internal fun Modifier.dissolveTop(cover: Dp, height: Dp): Modifier {
    val content = rememberGraphicsLayer()
    val strip = rememberGraphicsLayer()
    return drawWithCache {
        // Whole pixels, or a line would stay open between the strip and the rest.
        val end = ceil(height.toPx().coerceAtMost(size.height)).coerceAtMost(size.height)
        val under = if (end < 1f) 0f else (cover.toPx() / end).coerceIn(0f, 1f)
        val fade = if (end < 1f || size.width < 1f) null else Brush.verticalGradient(
            0f to Color.Transparent,
            under * 0.5f to Color.Black.copy(alpha = 0.16f),
            under to Color.Black.copy(alpha = 0.30f),
            under + (1f - under) * 0.55f to Color.Black.copy(alpha = 0.85f),
            1f to Color.Black,
            endY = end,
        )
        onDrawWithContent {
            if (fade == null) {
                drawContent()
                return@onDrawWithContent
            }
            content.record { this@onDrawWithContent.drawContent() }
            clipRect(top = end) { drawLayer(content) }
            strip.compositingStrategy = CompositingStrategy.Offscreen
            strip.record(size = IntSize(ceil(size.width).toInt(), end.toInt())) {
                drawLayer(content)
                drawRect(fade, size = Size(size.width, end), blendMode = BlendMode.DstIn)
            }
            drawLayer(strip)
        }
    }
}

/** A wide, soft shadow. Only below something that hides it, because it is dark under all of [shape]. */
@Composable
internal fun Modifier.softShadow(shape: Shape, strength: Float = 1f): Modifier {
    val shade = MoneyTheme.colors.shade
    val alpha = (if (MoneyTheme.colors.isDark) 0.55f else 0.16f) * strength
    return dropShadow(shape) {
        radius = 22.dp.toPx()
        offset = Offset(0f, 8.dp.toPx())
        color = shade.copy(alpha = alpha)
        spread = -4.dp.toPx()
    }
}

/** The month and the totals at the top of a page: a light surface without a line around. */
@Composable
internal fun Modifier.topPanel(): Modifier = clip(RoundedCornerShape(MoneyRadius.Panel)).background(MoneyTheme.colors.panelTop)

/**
 * A part of a [panel] that is put together from several items of a list: only the [first] has round corners at the top
 * and only the [last] at the bottom.
 */
@Composable
internal fun Modifier.panelSlice(first: Boolean, last: Boolean): Modifier {
    val colors = MoneyTheme.colors
    return drawWithCache {
        val corner = MoneyRadius.Panel.toPx()
        val line = 1.dp.toPx()
        val above = if (first) 0f else corner * 2f
        val below = if (last) 0f else corner * 2f
        val height = size.height + above + below
        onDrawBehind {
            clipRect {
                drawRoundRect(colors.panel, Offset(0f, -above), Size(size.width, height), CornerRadius(corner))
                drawRoundRect(colors.panelRim, Offset(line / 2f, line / 2f - above), Size(size.width - line, height - line), CornerRadius(corner - line / 2f), style = Stroke(line))
            }
        }
    }
}
