package com.itskxi.money.ui.export

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests for the Export bottom sheet states (task 023).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class ExportScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun exportExcel() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    ExportContent(
                        state = ExportUiState(
                            format = ExportFormat.Excel,
                            period = ExportPeriod.ThisMonth,
                            entries = 214,
                            busy = false,
                        ),
                        actions = ExportActions(),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/export-excel.png")
    }

    @Test
    fun exportEmpty() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    ExportContent(
                        state = ExportUiState(
                            format = ExportFormat.Excel,
                            period = ExportPeriod.LastMonth,
                            entries = 0,
                            busy = false,
                        ),
                        actions = ExportActions(),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/export-empty.png")
    }

    @Test
    fun exportBusy() {
        // Pause auto-advance so the indeterminate LinearProgressIndicator does not block idle,
        // then step forward into the sweep so the active bar is clearly visible.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    ExportContent(
                        state = ExportUiState(
                            format = ExportFormat.Csv,
                            period = ExportPeriod.ThisYear,
                            entries = 214,
                            busy = true,
                        ),
                        actions = ExportActions(),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(450L)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/export-busy.png")
    }
}
