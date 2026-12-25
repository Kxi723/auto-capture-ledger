package com.itskxi.money.ui.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * Screenshot tests for the Budgets screen, add/edit bottom sheet and Stats budget card (task 022).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class BudgetsScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun budgetsList() {
        compose.setContent {
            MoneyTheme {
                BudgetsScreen(
                    state = sampleBudgetsState(),
                    actions = BudgetsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/budgets-list.png")
    }

    @Test
    fun budgetsEmpty() {
        compose.setContent {
            MoneyTheme {
                BudgetsScreen(
                    state = BudgetsUiState(
                        loading = false,
                        budgets = MonthBudgets(SampleMonth),
                        choices = sampleChoices(),
                    ),
                    actions = BudgetsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/budgets-empty.png")
    }

    @Test
    fun budgetsHidden() {
        compose.setContent {
            MoneyTheme {
                BudgetsScreen(
                    state = sampleBudgetsState().copy(hideAmounts = true),
                    actions = BudgetsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/budgets-hidden.png")
    }

    @Test
    fun budgetsNew() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    BudgetEditContent(
                        editing = null,
                        choices = sampleChoices(),
                        hideAmounts = false,
                        onSave = { _, _ -> },
                        onRemove = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/budgets-new.png")
    }

    @Test
    fun budgetsEdit() {
        val food = sampleBudgetsState().budgets.categories.first { it.categoryId == "expense.food" }
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    BudgetEditContent(
                        editing = food,
                        choices = emptyList(),
                        hideAmounts = false,
                        onSave = { _, _ -> },
                        onRemove = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/budgets-edit.png")
    }

    @Test
    fun budgetsStatsCard() {
        val total = requireNotNull(sampleBudgetsState().budgets.total)
        compose.setContent {
            MoneyTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MoneyTheme.colors.bgCanvas)
                        .padding(16.dp),
                ) {
                    BudgetStatsCard(
                        budget = total,
                        hideAmounts = false,
                        onOpen = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/budgets-stats-card.png")
    }
}

private val SampleMonth: YearMonth = YearMonth.of(2026, 12)
private val SampleToday: LocalDate = LocalDate.of(2026, 12, 20)

private fun sampleBudgetsState(): BudgetsUiState {
    val total = BudgetUi(
        categoryId = null,
        name = "",
        iconKey = "bills",
        progress = budgetProgress(200_000L, 124_050L, SampleMonth, SampleToday),
    )
    // Includes one Over (Transport), one Ahead (Food & Drinks) and two OnTrack categories.
    val categories = listOf(
        BudgetUi(
            categoryId = "expense.transport",
            name = "Transport",
            iconKey = "transport",
            progress = budgetProgress(25_000L, 26_200L, SampleMonth, SampleToday),
        ),
        BudgetUi(
            categoryId = "expense.food",
            name = "Food & Drinks",
            iconKey = "food",
            progress = budgetProgress(60_000L, 46_000L, SampleMonth, SampleToday),
        ),
        BudgetUi(
            categoryId = "expense.shopping",
            name = "Shopping",
            iconKey = "shopping",
            progress = budgetProgress(30_000L, 14_500L, SampleMonth, SampleToday),
        ),
        BudgetUi(
            categoryId = "expense.entertainment",
            name = "Entertainment",
            iconKey = "entertainment",
            progress = budgetProgress(20_000L, 6_800L, SampleMonth, SampleToday),
        ),
    )
    return BudgetsUiState(
        loading = false,
        budgets = MonthBudgets(
            month = SampleMonth,
            spentSen = 124_050L,
            total = total,
            categories = categories,
        ),
        choices = listOf(
            BudgetChoiceUi("expense.home", "Home", "home", averageSen = 95_000L),
            BudgetChoiceUi("expense.bills", "Bills & Subscriptions", "bills", averageSen = 18_500L),
            BudgetChoiceUi("expense.health", "Care & Health", "health", averageSen = 12_000L),
        ),
        alertsOn = true,
        hideAmounts = false,
    )
}

private fun sampleChoices(): List<BudgetChoiceUi> = listOf(
    BudgetChoiceUi(null, "", "bills", averageSen = 185_000L),
    BudgetChoiceUi("expense.food", "Food & Drinks", "food", averageSen = 42_000L),
    BudgetChoiceUi("expense.transport", "Transport", "transport", averageSen = 21_500L),
    BudgetChoiceUi("expense.shopping", "Shopping", "shopping", averageSen = 18_000L),
    BudgetChoiceUi("expense.entertainment", "Entertainment", "entertainment", averageSen = 14_000L),
)
