package com.itskxi.money.ui.me

import com.itskxi.money.data.health.HealthIssue
import com.itskxi.money.ui.MoneyBottomBar
import com.itskxi.money.ui.MainTab
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.data.FxState
import com.itskxi.money.data.ai.AiModelInfo
import com.itskxi.money.data.update.AppUpdate
import com.itskxi.money.data.update.UpdateState
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.ui.MePage
import com.itskxi.money.ui.budgets.BudgetUi
import com.itskxi.money.ui.budgets.MonthBudgets
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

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
        fx = FxState(rateMicros = 3_209_100, rateDate = LocalDate.of(2026, 12, 18), travelMode = true),
        palette = palette,
        aiOn = true,
        captureOn = true,
        captureWanted = true,
        budgets = MonthBudgets(month, 158_000, BudgetUi(null, "", "bills", budgetProgress(200_000, 158_000, month, month.atDay(20)))),
        nextRepeat = LocalDate.of(2027, 1, 1),
        version = "Kept 1.0.0 (1)",
    )

    private val month = YearMonth.of(2026, 12)

    @Test
    fun meNotices() {
        val food = BudgetUi("expense.food", "Food & Drinks", "food", budgetProgress(50_000, 61_200, month, month.atDay(20)))
        val state = me(ThemePalette.Light).copy(captureOn = false, budgets = MonthBudgets(month, 158_000, null, listOf(food)))
        val opened = mutableListOf<Any>()
        shoot("me-notices", ThemePalette.Light) {
            MeScreen(state.copy(backup = state.backup.copy(lastError = "Sample error")), MeActions(onOpenPage = { opened += it }, onDismissCaptureNotice = { opened += "dismissed" }))
        }
        compose.onNodeWithText("Payments are no longer added").performClick()
        compose.onNodeWithContentDescription("Dismiss").performClick()
        compose.onNodeWithText("The last backup failed").performClick()
        assertEquals(listOf(MePage.Captures, "dismissed", MePage.Backup), opened)
    }

    @Test
    fun meUpdate() {
        val found = AppUpdate(2, "1.1.0", "Swipe between months on Stats.", "a.bin", 1, "")
        var update by mutableStateOf(UpdateState(found))
        val pressed = mutableListOf<String>()
        val actions = MeActions(onUpdate = { pressed += "update" }, onCheckForUpdate = { pressed += "check" })
        shoot("me-update", ThemePalette.Light) { MeScreen(me(ThemePalette.Light).copy(update = update), actions) }
        compose.onNodeWithText("Version 1.1.0 is ready").performClick()
        compose.onNodeWithText("Check for updates").performScrollTo().performClick()
        update = UpdateState(found, UpdateState.Phase.Downloading, 0.42f)
        compose.waitForIdle()
        compose.onNodeWithText("Downloading 42%").performScrollTo().performClick()
        compose.onNodeWithText("Check for updates").performScrollTo().performClick()
        // Nothing twice while it is busy.
        assertEquals(listOf("update", "check"), pressed)
        compose.onNodeWithText("Downloading 42%").performScrollTo()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/me-update-busy.png")
    }

    @Test
    fun aNoticeOnlyAfterItWasOn() {
        compose.setContent { MoneyTheme { MeScreen(MeUiState(), MeActions()) } }
        compose.onNodeWithText("Payments are no longer added").assertDoesNotExist()
    }

    @Test
    fun meLight() = shoot("me-light", ThemePalette.Light) { MeScreen(me(ThemePalette.Light), MeActions()) }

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

    @Test
    fun currencies() = shoot("me-currencies", ThemePalette.Light) {
        CurrencyContent(Currencies.Usual, CurrencyLocks(home = true, travel = false), {}, {}, Modifier.background(MoneyTheme.colors.bgSurface).padding(top = 20.dp))
    }

    @Test
    fun currencyList() = shoot("me-currency-list", ThemePalette.Dark) {
        CurrencyContent(Currencies.Usual, CurrencyLocks(home = false, travel = false), {}, {}, Modifier.background(MoneyTheme.colors.bgSurface).padding(top = 20.dp), choosing = false)
    }

    @Test
    fun meStopped() {
        val opened = mutableListOf<Any>()
        val issues = listOf(HealthIssue(HealthIssue.Kind.NotListening), HealthIssue(HealthIssue.Kind.Unrecognised, "Sample Bank"), HealthIssue(HealthIssue.Kind.BackupLate))
        shoot("me-stopped", ThemePalette.Light) { MeScreen(me(ThemePalette.Light).copy(issues = issues), MeActions(onOpenPage = { opened += it }, onOpenAppSettings = { opened += "settings" })) }
        compose.onNodeWithText("Payments are no longer added").performClick()
        compose.onNodeWithText("Sample Bank may be missing payments").performClick()
        compose.onNodeWithText("There is no new backup").performClick()
        assertEquals(listOf("settings", MePage.Captures, MePage.Backup), opened)
    }

    @Test
    fun aDotOnTheMeTab() {
        shoot("me-dot", ThemePalette.Light) { MoneyBottomBar(MainTab.Ledger, {}, {}, attention = true) }
        compose.onNodeWithContentDescription("Needs attention", useUnmergedTree = true).assertExists()
    }
}
