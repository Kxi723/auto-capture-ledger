package com.itskxi.money.ui.me

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.data.FxState
import com.itskxi.money.data.ai.AiModelInfo
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import java.time.LocalDate

/** Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class MeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun page(palette: ThemePalette) {
        compose.setContent {
            MoneyTheme(palette) { MeScreen(state = BackupUiState(driveConnected = true), actions = MeActions(), appLock = true, palette = palette) }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/me-${palette.name}.png")
    }

    @Test
    fun skyBlue() = page(ThemePalette.SkyBlue)

    @Test
    fun powderNavy() = page(ThemePalette.PowderNavy)

    @Test
    fun aiKey() {
        compose.setContent {
            MoneyTheme { AiKeyContent(
                    isSet = true,
                    checking = false,
                    models = AiModelsUi(
                        "gemini-helium",
                        listOf(AiModelInfo("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite"), AiModelInfo("gemini-helium", "Gemini Helium"), AiModelInfo("gemini-3.8-flash", "Gemini 3.8 Flash")),
                    ),
                    onSelectModel = {},
                    onSave = {},
                    onRemove = {},
                    modifier = Modifier.background(MoneyTheme.colors.bgSurface),
                ) }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/me-ai-key.png")
    }

    @Test
    fun themeChoice() {
        compose.setContent {
            MoneyTheme { ThemeContent(ThemePalette.DustyBlue, {}, Modifier.background(MoneyTheme.colors.bgSurface)) }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/me-theme.png")
    }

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
