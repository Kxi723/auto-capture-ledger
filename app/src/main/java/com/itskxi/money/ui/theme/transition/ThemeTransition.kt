package com.itskxi.money.ui.theme.transition

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import kotlinx.coroutines.CancellationException

/**
 * One way to go from the light look to the dark one and back. The new look is already on the screen; a
 * picture of the old one lies over it, and the transition takes it away.
 */
interface ThemeTransition {
    val durationMillis: Int

    /**
     * Draws what is still left of the [old] picture, which is as large as the screen. Nothing drawn means the
     * new look shows.
     *
     * @param toDark true when the new look is the dark one.
     * @param progress 0 at the start (all of [old] is there) to 1 (none of it), linear in time.
     * @param origin where the finger touched the switch.
     */
    fun DrawScope.drawOld(old: ImageBitmap, toDark: Boolean, progress: Float, origin: Offset)

    /** Moves or scales the new look meanwhile. At [progress] 1 it must be back in place. */
    fun GraphicsLayerScope.placeNew(toDark: Boolean, progress: Float) = Unit
}

/**
 * [MoneyTheme] that changes to another [palette] with a [transition].
 *
 * @param onShown called when the look on the screen changes, for the system bars around it.
 */
@Composable
fun AnimatedMoneyTheme(
    palette: ThemePalette,
    transition: ThemeTransition,
    onShown: (ThemePalette) -> Unit,
    content: @Composable () -> Unit,
) {
    var shown by remember { mutableStateOf(palette) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var recording by remember { mutableStateOf(false) }
    // Not a state: nothing is drawn again because of a touch.
    val touch = remember { floatArrayOf(0f, 0f) }
    val progress = remember { Animatable(0f) }
    val layer = rememberGraphicsLayer()
    val current by rememberUpdatedState(transition)
    val wanted by rememberUpdatedState(palette)

    LaunchedEffect(palette) {
        if (palette == shown) return@LaunchedEffect
        try {
            recording = true
            // The first frame records the screen, the second is sure to come after it.
            repeat(2) { withFrameNanos { } }
            // Without a picture the look changes at once.
            val picture = try {
                layer.toImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@LaunchedEffect
            }
            progress.snapTo(0f)
            old = picture
            shown = palette
            recording = false
            progress.animateTo(1f, tween(current.durationMillis, easing = { it }))
        } finally {
            // Also when it is switched back meanwhile; then the look asked for last counts.
            recording = false
            shown = wanted
            old = null
        }
    }

    MoneyTheme(shown) {
        SideEffect { onShown(shown) }
        Box(
            Modifier
                .fillMaxSize()
                .background(MoneyTheme.colors.bgStage)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type != PointerEventType.Press) continue
                            event.changes.firstOrNull()?.position?.let { touch[0] = it.x; touch[1] = it.y }
                        }
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { if (old != null) with(current) { placeNew(shown.colors.isDark, progress.value) } }
                    .drawWithContent {
                        if (recording) {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        } else {
                            drawContent()
                        }
                    },
            ) { content() }
            old?.let { picture ->
                Canvas(Modifier.fillMaxSize()) {
                    with(current) { drawOld(picture, shown.colors.isDark, progress.value, Offset(touch[0], touch[1])) }
                }
            }
        }
    }
}
