package com.itskxi.money.ui.accounts

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.itskxi.money.ui.theme.MoneyMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Which card is open while the owner slides through them. [position] counts cards: 2.5 is half way
 * between the third and the fourth.
 *
 * Only layout and drawing may read [position] and [openness]. Reading them in a composable would compose the
 * cards again on every frame, which is what made the first card wheel stutter.
 */
internal class CardSpin(start: Float, count: Int, private val scope: CoroutineScope, looping: Boolean = false) {
    /** The last card is followed by the first again. Then [position] runs on without an end. */
    var looping by mutableStateOf(looping)
        private set

    private var raw by mutableFloatStateOf(start)
    private var motion: Job? = null

    /** A tap opens its card straight away, without opening the ones between. */
    private class Jump(val from: FloatArray, val to: Int)

    private var jump by mutableStateOf<Jump?>(null)
    private var jumped by mutableFloatStateOf(0f)

    var count by mutableIntStateOf(count)
        private set

    val position: Float get() = raw

    /** Index of the open card. Changes only when another one takes over. */
    val front: Int by derivedStateOf {
        jump?.to ?: if (this.looping) raw.roundToInt().mod(this.count.coerceAtLeast(1)) else raw.roundToInt().coerceIn(0, (this.count - 1).coerceAtLeast(0))
    }

    /** True while the cards move by themselves. */
    var moving by mutableStateOf(false)
        private set

    /**
     * True once the cards have all but come to rest, so what waits for it does not wait for the last pixels;
     * false as soon as they are touched.
     */
    var resting by mutableStateOf(true)
        private set

    val jumping: Boolean get() = jump != null

    /** How far card [index] is open, from 0 to 1. */
    fun openness(index: Int): Float {
        val now = jump ?: return (1f - abs(index - raw)).coerceIn(0f, 1f)
        val before = now.from.getOrElse(index) { 0f }
        return before + ((if (index == now.to) 1f else 0f) - before) * jumped
    }

    /** Takes over another number of cards and keeps the same one open, or the last when there are fewer now. */
    fun resize(count: Int, looping: Boolean) {
        if (count == this.count && looping == this.looping) return
        val open = front.coerceIn(0, (count - 1).coerceAtLeast(0))
        motion?.cancel()
        jump = null
        moving = false
        resting = true
        this.count = count
        this.looping = looping
        raw = open.toFloat()
    }

    /** Follows the finger by [cards]; past the ends it follows less and less. */
    fun drag(cards: Float) {
        if (jumping) return
        motion?.cancel()
        resting = false
        val beyond = if (looping) 0f else maxOf(-raw, raw - (count - 1), 0f)
        raw += if (beyond > 0f) cards * 0.35f / (1f + beyond * 3f) else cards
    }

    /** Lets go at [velocity] cards a second: glides on and stops with one card open. */
    fun release(velocity: Float) {
        if (jumping) return
        val glide = (velocity * GLIDE_SECONDS).coerceIn(-MAX_GLIDE, MAX_GLIDE)
        val stop = (raw + glide).roundToInt()
        val end = (if (looping) stop else stop.coerceIn(0, (count - 1).coerceAtLeast(0))).toFloat()
        // A long glide is softer than a short step.
        val stiffness = if (abs(end - raw) > 1.5f) 110f else 210f
        move {
            animate(raw, end, velocity.coerceIn(-MAX_SPEED, MAX_SPEED), spring(0.86f, stiffness, visibilityThreshold = 0.0008f)) { value, speed ->
                raw = value
                if (abs(end - value) < NEAR && abs(speed) < NEAR_SPEED) resting = true
            }
        }
    }

    /** Opens card [index]. It takes the same short time however far away the card is. */
    fun bring(index: Int) {
        if (looping) return roll(index)
        val from = raw
        val next = Jump(FloatArray(count, ::openness), index)
        jumped = 0f
        jump = next
        move {
            try {
                animate(0f, 1f, animationSpec = tween(JUMP_MILLIS, easing = FastOutSlowInEasing)) { value, _ ->
                    jumped = value
                    raw = from + (index - from) * value
                    if (value > 1f - NEAR) resting = true
                }
            } finally {
                if (jump === next) {
                    raw = index.toFloat()
                    jump = null
                }
            }
        }
    }

    /** Turns the loop the shorter way until card [index] lies open in its place. */
    private fun roll(index: Int) {
        val from = raw
        val ahead = (index - from).mod(count.toFloat())
        val end = (from + if (ahead > count / 2f) ahead - count else ahead).roundToInt().toFloat()
        move {
            animate(from, end, animationSpec = tween(ROLL_MILLIS, easing = MoneyMotion.Standard)) { value, _ ->
                raw = value
                if (abs(end - value) < NEAR) resting = true
            }
        }
    }

    private fun move(animation: suspend () -> Unit) {
        motion?.cancel()
        resting = false
        moving = true
        motion = scope.launch {
            animation()
            moving = false
            resting = true
        }
    }

    companion object {
        const val JUMP_MILLIS = 320
        const val ROLL_MILLIS = 430

        /** Close enough to the end to count as rest, in cards, and slow enough, in cards a second. */
        private const val NEAR = 0.04f
        private const val NEAR_SPEED = 0.8f
        private const val GLIDE_SECONDS = 0.1f
        private const val MAX_GLIDE = 5f
        private const val MAX_SPEED = 22f
    }
}
