package com.itskxi.money.ui.accounts

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.abs
import kotlin.math.exp

/**
 * Where the light on the cards comes from, from -1 to 1 to each side. It follows how the phone is held, so the cards
 * shine like real ones without a finger having to do anything.
 *
 * Only drawing may read it, or the cards would be composed again all the time.
 */
@Stable
internal class CardLight {
    var x by mutableFloatStateOf(REST_X)
        private set
    var y by mutableFloatStateOf(REST_Y)
        private set

    private var usualX = Float.NaN
    private var usualY = 0f
    private var awake = false

    /**
     * Takes the direction of gravity along the screen, in parts of its whole strength, [seconds] after the one before.
     * What counts is the change against how the phone is usually held, which is learned slowly. The small shaking of a
     * hand does not wake the light, so nothing is drawn while the owner only reads.
     */
    fun tilt(gravityX: Float, gravityY: Float, seconds: Float) {
        if (usualX.isNaN()) {
            usualX = gravityX
            usualY = gravityY
        }
        val learn = (seconds / LEARN_SECONDS).coerceIn(0f, 1f)
        usualX += (gravityX - usualX) * learn
        usualY += (gravityY - usualY) * learn
        val toX = (REST_X + (gravityX - usualX) * REACH).coerceIn(-1f, 1f)
        val toY = (REST_Y + (usualY - gravityY) * REACH).coerceIn(-1f, 1f)
        val away = maxOf(abs(toX - x), abs(toY - y))
        if (away > WAKE) awake = true else if (away < SLEEP) awake = false
        if (!awake) return
        val follow = 1f - exp(-seconds / FOLLOW_SECONDS)
        x += (toX - x) * follow
        y += (toY - y) * follow
    }

    companion object {
        const val REST_X = -0.25f
        const val REST_Y = -0.2f
        private const val REACH = 2.6f
        private const val LEARN_SECONDS = 4f
        private const val FOLLOW_SECONDS = 0.11f

        /** How far the light has to be off before it moves, about one and a half degrees, and when it is there. */
        private const val WAKE = 0.07f
        private const val SLEEP = 0.012f
    }
}

/** A [CardLight] that listens to the phone only while this page is in front. Without animations it stands still. */
@Composable
internal fun rememberCardLight(): CardLight {
    val light = remember { CardLight() }
    val context = LocalContext.current
    if (LocalInspectionMode.current) return light
    LifecycleResumeEffect(light) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gravity = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val still = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        val listener = object : SensorEventListener {
            private var last = 0L

            override fun onSensorChanged(event: SensorEvent) {
                val seconds = if (last == 0L) 0f else ((event.timestamp - last) / 1e9f).coerceIn(0f, 0.1f)
                last = event.timestamp
                light.tilt(event.values[0] / SensorManager.GRAVITY_EARTH, event.values[1] / SensorManager.GRAVITY_EARTH, seconds)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (gravity != null && !still) sensors?.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose { sensors?.unregisterListener(listener) }
    }
    return light
}

/**
 * Light on the face of a card: a broad soft shine, a narrow streak, and an edge that is bright towards the light. It only
 * adds light and stays faint, so the photo of the card stays what it is.
 *
 * @param phase makes the streak lie elsewhere on every card, or they would form one line over a pile.
 * @param shift moves the light along with a slide, read while drawing.
 * @param glint a flash that runs over the card once while it goes from 0 to 1, read while drawing.
 */
internal fun Modifier.cardLight(light: CardLight, corner: Dp, phase: Float = 0f, shift: () -> Float = { 0f }, glint: () -> Float = { 0f }): Modifier = drawWithCache {
    val wide = size.width
    val high = size.height
    val reach = wide * 0.62f
    val broad = Brush.radialGradient(
        0f to Color.White.copy(alpha = 0.20f),
        0.5f to Color.White.copy(alpha = 0.07f),
        1f to Color.Transparent,
        center = Offset.Zero,
        radius = reach,
    )
    val half = wide * 0.15f
    val streak = Brush.horizontalGradient(
        0f to Color.Transparent,
        0.32f to Color.White.copy(alpha = 0.03f),
        0.5f to Color.White.copy(alpha = 0.13f),
        0.66f to Color.White.copy(alpha = 0.04f),
        1f to Color.Transparent,
        startX = -half,
        endX = half,
    )
    val flash = Brush.horizontalGradient(
        0f to Color.Transparent,
        0.5f to Color.White.copy(alpha = 0.46f),
        1f to Color.Transparent,
        startX = -half * 1.5f,
        endX = half * 1.5f,
    )
    val line = 1.dp.toPx()
    val edge = CornerRadius(corner.toPx() - line / 2)
    val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.22f)))
    fun bar(width: Float) = Size(width * 2, high * 2.4f)
    onDrawWithContent {
        drawContent()
        val x = light.x
        val y = light.y
        translate(wide * (0.5f + x * 0.42f), high * (0.42f + y * 0.5f)) { drawRect(broad, Offset(-reach, -reach), Size(reach * 2, reach * 2)) }
        val turned = 20f + phase * 22f + y * 8f
        val along = 0.62f + phase * 1.1f + x * 0.75f + shift()
        rotate(turned) { translate(wide * along, -high * 0.7f) { drawRect(streak, Offset(-half, 0f), bar(half)) } }
        val now = glint()
        if (now > 0f && now < 1f) rotate(20f) { translate(wide * (now * 1.7f - 0.35f), -high * 0.7f) { drawRect(flash, Offset(-half * 1.5f, 0f), bar(half * 1.5f), alpha = (1f - now).coerceAtMost(0.5f) * 2f) } }
        drawRoundRect(rim, Offset(line / 2, line / 2), Size(wide - line, high - line), edge, style = Stroke(line))
    }
}

/** A fixed number from -0.5 to 0.5 for the card at [index]. */
internal fun lightPhase(index: Int): Float = ((index * 37 + 11) % 100) / 100f - 0.5f
