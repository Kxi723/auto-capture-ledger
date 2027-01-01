package com.itskxi.money.ui.accounts

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class EndlessFanTest {
    /** Six cards and, among them, a slimmer banknote. */
    private val heights = listOf(140f, 140f, 100f, 140f, 140f, 140f, 140f)
    private val strip = 140f * FanLayout.SHOWN
    private val anchor = 48f + strip
    private val loop = LoopLayout(heights, gap = 14f, anchor = anchor, lead = strip)

    @Test
    fun everyOpenCardLiesInTheSamePlace() {
        for (position in -14..14) assertEquals(anchor, loop.place(position.mod(7), position.toFloat()).top, 0.01f)
    }

    @Test
    fun oneClosedCardLooksOutAboveAndTheOthersFollowBelow() {
        val rels = (0..6).map { loop.place(it, 3f).rel }
        assertEquals(listOf(4f, 5f, -1f, 0f, 1f, 2f, 3f), rels)
        // The slimmer banknote looks out as far as a card, or what lies above it would show.
        assertEquals(anchor - strip, loop.place(2, 3f).top, 0.01f)
        assertEquals(anchor + 154f, loop.place(4, 3f).top, 0.01f)
        assertEquals(anchor + 154f + strip, loop.place(5, 3f).top, 0.01f)
    }

    /** What the owner saw in the first draft: a card that suddenly stood at the top. */
    @Test
    fun noCardEverAppearsOrVanishesInSight() {
        for (direction in listOf(1, -1)) {
            var before = (0..6).map { loop.place(it, 0f) }
            var leavingBefore = loop.leaving(0f)
            for (step in 1..2800) {
                val position = direction * step * 0.005f
                val now = (0..6).map { loop.place(it, position) }
                val leaving = loop.leaving(position)
                for (i in 0..6) {
                    if (abs(now[i].top - before[i].top) < 3f) continue
                    // It changed ends. At the top all that is not covered by the next card lies behind the IOUs.
                    val upper = if (now[i].top < before[i].top) now[i] else before[i]
                    val lower = if (now[i].top < before[i].top) before[i] else now[i]
                    val next = (if (now[i].top < before[i].top) now else before)[(i + 1) % 7]
                    assertTrue("$position card $i", upper.rel < -1.98f && next.top <= 52f)
                    assertTrue("covered to its lower end", upper.top + heights[i] <= next.top + heights[(i + 1) % 7] + 0.01f)
                    // And at the lower end its picture goes on from the same place.
                    val picture = if (now[i].top < before[i].top) leaving else leavingBefore
                    assertEquals(i, picture!!.first)
                    assertEquals(lower.top, picture.second.top, 3f)
                    assertTrue(loop.fading(picture.second) > 0.98f)
                }
                before = now
                leavingBefore = leaving
            }
        }
    }

    @Test
    fun aCardAtRestIsThereOnlyOnce() {
        for (position in -7..7) assertNull(loop.leaving(position.toFloat()))
        assertTrue(loop.fading(loop.leaving(2.95f)!!.second) > loop.fading(loop.leaving(2.5f)!!.second) || loop.leaving(2.95f)!!.second.rel < loop.leaving(2.5f)!!.second.rel)
    }

    private fun roll(from: Float, to: Int): Float {
        val frames = BroadcastFrameClock()
        val clock = TestScope(frames)
        val spin = CardSpin(from, 7, clock, looping = true)
        spin.bring(to)
        for (millis in 0L..480L step 16L) {
            clock.runCurrent()
            frames.sendFrame(millis * 1_000_000)
            clock.runCurrent()
        }
        assertTrue(spin.resting)
        assertEquals(to, spin.front)
        return spin.position
    }

    @Test
    fun aTapTurnsTheLoopTheShorterWay() {
        assertEquals(7f, roll(6f, 0), 0.001f)
        assertEquals(-1f, roll(0f, 6), 0.001f)
        assertEquals(3f, roll(0f, 3), 0.001f)
        assertEquals(-2f, roll(-1f, 5), 0.001f)
    }

    @Test
    fun slidingGoesOnPastTheLastCard() {
        val spin = CardSpin(6f, 7, TestScope(), looping = true)
        spin.drag(1f)
        assertEquals(7f, spin.position, 0.001f)
        assertEquals(0, spin.front)
        spin.drag(-9f)
        assertEquals(5, spin.front)
    }

    @Test
    fun theSameCardStaysOpenWhenAnAccountIsAddedOrRemoved() {
        val spin = CardSpin(0f, 7, TestScope(), looping = true)
        spin.drag(24f)
        assertEquals(3, spin.front)
        spin.resize(8, looping = true)
        assertEquals(3, spin.front)
        spin.resize(3, looping = false)
        assertEquals(2, spin.front)
        assertEquals(2f, spin.position, 0.001f)
    }

    @Test
    fun theLightFollowsAChangeAndComesBackToRest() {
        val light = CardLight()
        light.tilt(0f, 0.7f, 0f)
        // The hand shakes a little.
        repeat(200) { light.tilt(if (it % 2 == 0) 0.02f else -0.02f, 0.7f, 0.02f) }
        assertEquals(CardLight.REST_X, light.x, 0f)
        repeat(20) { light.tilt(0.25f, 0.7f, 0.02f) }
        assertTrue("${light.x}", light.x > CardLight.REST_X + 0.3f && light.x <= 1f)
        // Held like this for a while it becomes the usual way.
        repeat(1_500) { light.tilt(0.25f, 0.7f, 0.02f) }
        assertEquals(CardLight.REST_X, light.x, 0.08f)
    }
}
