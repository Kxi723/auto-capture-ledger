package com.itskxi.money.ui.accounts

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Which card is in front while the owner slides through them. [position] counts cards: 2.5 is half way
 * between the third and the fourth.
 *
 * Only layout and drawing may read [position]. Reading it in a composable would compose the cards again on
 * every frame, which is what made the first card wheel stutter.
 */
internal class CardSpin(start: Float, count: Int, private val scope: CoroutineScope) {
    private var raw by mutableFloatStateOf(start)
    private var motion: Job? = null

    var count by mutableIntStateOf(count)

    /** Few cards have an end; more go round for ever. */
    var endless = false

    val position: Float get() = raw

    /** Index of the card in front. Changes only when another card takes over. */
    val front: Int by derivedStateOf { if (this.count == 0) 0 else Math.floorMod(raw.roundToInt(), this.count) }

    var moving by mutableStateOf(false)
        private set

    /** How far card [index] is behind the front, in cards: negative above, positive below. */
    fun distance(index: Int, from: Float = raw): Float {
        val straight = index - from
        return if (endless) straight - count * floor(straight / count + 0.5f) else straight
    }

    /** Follows the finger by [cards]; past the ends it follows less and less. */
    fun drag(cards: Float) {
        motion?.cancel()
        val beyond = if (endless) 0f else maxOf(-raw, raw - (count - 1), 0f)
        raw += if (beyond > 0f) cards * 0.35f / (1f + beyond * 3f) else cards
    }

    /** Lets go at [velocity] cards a second: glides on and stops with one card in front. */
    fun release(velocity: Float) {
        val glide = (velocity * GLIDE_SECONDS).coerceIn(-MAX_GLIDE, MAX_GLIDE)
        settle((raw + glide).roundToInt(), velocity.coerceIn(-MAX_SPEED, MAX_SPEED))
    }

    /** Brings card [index] to the front, the shorter way round. */
    fun bring(index: Int) = settle((raw + distance(index)).roundToInt(), 0f)

    private fun settle(target: Int, velocity: Float) {
        val end = (if (endless) target else target.coerceIn(0, (count - 1).coerceAtLeast(0))).toFloat()
        motion?.cancel()
        motion = scope.launch {
            moving = true
            try {
                // A long glide is softer than a short step.
                val stiffness = if (abs(end - raw) > 1.5f) 110f else 210f
                animate(raw, end, velocity, spring(dampingRatio = 0.86f, stiffness = stiffness, visibilityThreshold = 0.0008f)) { value, _ -> raw = value }
            } finally {
                moving = false
            }
        }
    }

    private companion object {
        const val GLIDE_SECONDS = 0.16f
        const val MAX_GLIDE = 5f
        const val MAX_SPEED = 22f
    }
}
