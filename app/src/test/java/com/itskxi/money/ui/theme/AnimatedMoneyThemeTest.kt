package com.itskxi.money.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.ui.theme.transition.AnimatedMoneyTheme
import com.itskxi.money.ui.theme.transition.ThemeTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class AnimatedMoneyThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private var palette by mutableStateOf(ThemePalette.Light)
    private val shown = mutableListOf<ThemePalette>()
    private val drawn = mutableListOf<Float>()

    private val probe = object : ThemeTransition {
        override val durationMillis = 300
        override fun DrawScope.drawOld(old: ImageBitmap, toDark: Boolean, progress: Float, origin: Offset) {
            drawn += progress
        }
    }

    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            AnimatedMoneyTheme(palette, onShown = { if (shown.lastOrNull() != it) shown += it }, transition = probe) {
                Box(Modifier.fillMaxSize().background(MoneyTheme.colors.bgCanvas)) { Text("Page") }
            }
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun change(to: ThemePalette) {
        compose.runOnIdle { palette = to }
        compose.mainClock.advanceTimeByFrame()
    }

    /** On the JVM nothing is drawn unless a picture is taken. */
    private fun frame() {
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/theme-switch.png")
    }

    @Test
    fun theOldLookIsTakenAwayOnce() {
        show()
        assertEquals(listOf(ThemePalette.Light), shown)
        change(ThemePalette.Dark)
        repeat(30) { frame() }
        assertEquals(listOf(ThemePalette.Light, ThemePalette.Dark), shown)
        assertTrue("$drawn", drawn.size > 5 && drawn == drawn.sorted())
        val count = drawn.size
        repeat(3) { frame() }
        assertEquals(count, drawn.size)
    }

    @Test
    fun switchingBackAtOnceEndsOnTheLastChoice() {
        for (frames in 0..6) {
            if (frames == 0) show()
            change(ThemePalette.Dark)
            repeat(frames) { frame() }
            change(ThemePalette.Light)
            repeat(28) { frame() }
            assertEquals("after $frames frames", ThemePalette.Light, shown.last())
        }
    }
}
