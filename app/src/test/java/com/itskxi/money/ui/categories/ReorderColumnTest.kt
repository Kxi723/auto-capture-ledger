package com.itskxi.money.ui.categories

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Rows are 50dp and 1dp is 1px here. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w384dp-h832dp-mdpi")
class ReorderColumnTest {

    @get:Rule
    val compose = createComposeRule()

    private var items by mutableStateOf(listOf("a", "b", "c", "d"))
    private val saved = mutableListOf<List<String>>()

    @Before
    fun setUp() {
        compose.setContent {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ReorderColumn(items, { it }, 50.dp, { saved += it }, "Up", "Down") { item, handle, _ ->
                    Box(Modifier.fillMaxSize().testTag(item).then(handle))
                }
            }
        }
    }

    private fun drag(fromY: Float, byY: Float, release: Boolean = true) {
        compose.onRoot().performTouchInput {
            down(Offset(centerX, fromY))
            repeat(20) { moveBy(Offset(0f, byY / 20)) }
            if (release) up()
        }
        compose.waitForIdle()
    }

    private fun top(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top.value

    @Test
    fun droppingFurtherDownReportsTheNewOrderOnce() {
        drag(25f, 120f)
        assertEquals(listOf(listOf("b", "c", "a", "d")), saved)
        // Until the new order is saved and comes back, the rows stay where they were dropped.
        assertEquals(listOf(100f, 0f, 50f, 150f), listOf("a", "b", "c", "d").map(::top))
        compose.runOnIdle { items = saved.last() }
        compose.waitForIdle()
        assertEquals(listOf(100f, 0f, 50f, 150f), listOf("a", "b", "c", "d").map(::top))
    }

    @Test
    fun otherRowsMakeRoomWhileDragging() {
        drag(175f, -130f, release = false)
        assertEquals(listOf(0f, 100f, 150f), listOf("a", "b", "c").map(::top))
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf(listOf("a", "d", "b", "c")), saved)
    }

    @Test
    fun aSmallNudgeOrLeavingTheListChangesNothingElse() {
        drag(75f, 25f)
        assertEquals(emptyList<List<String>>(), saved)
        drag(75f, 700f)
        assertEquals(listOf(listOf("a", "c", "d", "b")), saved)
    }
}
