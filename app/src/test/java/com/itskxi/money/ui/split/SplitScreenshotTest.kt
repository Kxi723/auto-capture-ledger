package com.itskxi.money.ui.split

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.SplitProblem
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests for the Split bill and Paid back bottom sheets (task 024).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class SplitScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun splitNew() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    SplitContent(
                        state = SplitUiState(
                            loading = false,
                            totalSen = 5_400L,
                            rows = emptyList(),
                            ownSen = 5_400L,
                            people = samplePeople(),
                            wasSplit = false,
                            problems = setOf(SplitProblem.NoPeople),
                        ),
                        hideAmounts = false,
                        actions = SplitActions(),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/split-new.png")
    }

    @Test
    fun splitEqual() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    SplitContent(
                        state = SplitUiState(
                            loading = false,
                            totalSen = 5_400L,
                            rows = listOf(
                                SplitRowUi("p1", "Alex", 1_800L, fixed = false),
                                SplitRowUi("p2", "Mei", 1_800L, fixed = false),
                            ),
                            ownSen = 1_800L,
                            people = listOf(SplitPersonUi("p3", "Sam", 0L)),
                            wasSplit = false,
                            problems = emptySet(),
                        ),
                        hideAmounts = false,
                        actions = SplitActions(),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/split-equal.png")
    }

    @Test
    fun splitFixed() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    SplitContent(
                        state = SplitUiState(
                            loading = false,
                            totalSen = 5_400L,
                            rows = listOf(
                                SplitRowUi("p1", "Alex", 2_400L, fixed = true),
                                SplitRowUi("p2", "Mei", 1_500L, fixed = false),
                            ),
                            ownSen = 1_500L,
                            people = listOf(SplitPersonUi("p3", "Sam", 0L)),
                            wasSplit = true,
                            problems = emptySet(),
                        ),
                        hideAmounts = false,
                        actions = SplitActions(),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/split-fixed.png")
    }

    @Test
    fun splitTooMuch() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    SplitContent(
                        state = SplitUiState(
                            loading = false,
                            totalSen = 5_400L,
                            rows = listOf(
                                SplitRowUi("p1", "Alex", 3_500L, fixed = true),
                                SplitRowUi("p2", "Mei", 2_500L, fixed = true),
                            ),
                            ownSen = -600L,
                            people = listOf(SplitPersonUi("p3", "Sam", 0L)),
                            wasSplit = false,
                            problems = setOf(SplitProblem.TooMuch),
                        ),
                        hideAmounts = false,
                        actions = SplitActions(),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/split-too-much.png")
    }

    @Test
    fun paidBack() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    PaidBackContent(
                        people = listOf(
                            SplitPersonUi("p3", "Sam", 0L),
                            SplitPersonUi("p1", "Alex", 2_000L),
                            SplitPersonUi("p4", "Kai", -1_500L),
                            SplitPersonUi("p2", "Mei", 4_550L),
                        ),
                        hideAmounts = false,
                        onPick = { _, _ -> },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/paid-back.png")
    }

    @Test
    fun paidBackNew() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    PaidBackContent(
                        people = emptyList(),
                        hideAmounts = false,
                        onPick = { _, _ -> },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/paid-back-new.png")
    }
}

private fun samplePeople(): List<SplitPersonUi> = listOf(
    SplitPersonUi("p1", "Alex", 2_000L),
    SplitPersonUi("p2", "Mei", 4_550L),
    SplitPersonUi("p3", "Sam", 0L),
)
