package com.itskxi.money.ui.me

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.data.FxState
import com.itskxi.money.data.ai.AiModelInfo
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import com.itskxi.money.ui.trial.TrialRows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.time.LocalDate
import java.time.LocalDateTime

/** Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class MeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, palette: ThemePalette, content: @Composable () -> Unit) {
        compose.setContent { MoneyTheme(palette) { content() } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun me(palette: ThemePalette) = MeUiState(
        backup = BackupUiState(driveConnected = true, lastBackupAt = LocalDateTime.of(2026, 12, 18, 9, 0)),
        fx = FxState(rateMicros = 3_209_100, rateDate = LocalDate.of(2026, 12, 18), singaporeMode = true),
        palette = palette,
        aiOn = true,
    )

    @Test
    fun meLight() = shoot("me-light", ThemePalette.Light) { MeScreen(me(ThemePalette.Light), MeActions(), trial = { TrialRows(0, 0, {}, {}) }) }

    @Test
    fun meDark() = shoot("me-dark", ThemePalette.Dark) { MeScreen(me(ThemePalette.Dark), MeActions()) }

    @Test
    fun backupConnected() = shoot("me-backup", ThemePalette.Light) { BackupScreen(me(ThemePalette.Light).backup, BackupActions()) }

    @Test
    fun backupDark() = shoot("me-backup-dark", ThemePalette.Dark) { BackupScreen(BackupUiState(lastError = "Sample error"), BackupActions()) }

    @Test
    fun importStart() = shoot("me-import", ThemePalette.Light) { ImportStartScreen(ImportUiState(), {}, {}, {}) }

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
}
