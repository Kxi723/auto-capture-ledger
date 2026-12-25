package com.itskxi.money.ui.capture

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests for the Auto-add payments page.
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class CaptureScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, palette: ThemePalette, state: CaptureUiState) {
        compose.setContent { MoneyTheme(palette) { CaptureScreen(state, CaptureActions()) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private val sample = CaptureUiState(
        loading = false,
        allowed = true,
        ownName = "ALEX SAMPLE TAN",
        ownBankId = "acc-1",
        accounts = listOf(AccountOption("acc-1", "Savings"), AccountOption("acc-2", "TnG eWallet")),
        sources = listOf(
            PaymentSourceUi("tng_account", "TnG eWallet", "acc-2"),
            PaymentSourceUi("card:sample debit card", "Sample Debit Card", null, waiting = 2),
        ),
    )

    @Test
    fun captureOff() = shoot("capture-off", ThemePalette.Light, CaptureUiState(loading = false))

    @Test
    fun captureOn() = shoot("capture-on", ThemePalette.Light, sample)

    @Test
    fun captureOnDark() = shoot("capture-on-dark", ThemePalette.Dark, sample)
}
