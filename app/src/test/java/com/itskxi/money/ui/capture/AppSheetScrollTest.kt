package com.itskxi.money.ui.capture

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A list that reaches its end must not shake the sheet it is in. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class AppSheetScrollTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var dismissed = false

    private fun titleTop() = compose.onNodeWithText("Add an app").getUnclippedBoundsInRoot().top.value

    private fun open() {
        val apps = (100..160).map { CaptureApp("com.example.a$it", "Sample $it") }
        compose.setContent { MoneyTheme { AppSheet(apps, {}, { dismissed = true }) } }
        compose.waitForIdle()
    }

    @Test
    fun reachingTheEndKeepsTheSheetStill() {
        open()
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(50)
        compose.waitForIdle()
        val still = titleTop()
        compose.mainClock.autoAdvance = false
        val seen = mutableListOf<Float>()
        repeat(3) {
            list.performTouchInput {
                down(Offset(centerX, bottom - 40f))
                repeat(6) { moveBy(Offset(0f, -230f), delayMillis = 8) }
                up()
            }
            repeat(50) {
                compose.mainClock.advanceTimeByFrame()
                seen += titleTop()
            }
        }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Sample 160").assertIsDisplayed()
        assertEquals("moved between ${seen.min()} and ${seen.max()}, was $still", 0f, seen.maxOf { kotlin.math.abs(it - still) }, 0.5f)
    }

    @Test
    fun pullingDownAtTheTopStillClosesIt() {
        open()
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            down(Offset(centerX, top + 40f))
            repeat(12) { moveBy(Offset(0f, 110f), delayMillis = 8) }
            up()
        }
        compose.waitForIdle()
        assertTrue(dismissed)
    }
}
