package com.itskxi.money.ui.me

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.data.FxState
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class MeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun mePage() {
        compose.setContent {
            MoneyTheme {
                MeScreen(
                    state = BackupUiState(),
                    actions = MeActions(),
                    fx = FxState(rateMicros = 3_209_100, rateDate = LocalDate.of(2026, 12, 18), singaporeMode = true),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/me-page.png")
    }
}
