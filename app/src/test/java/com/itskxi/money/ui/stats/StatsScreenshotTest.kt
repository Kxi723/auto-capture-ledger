package com.itskxi.money.ui.stats

import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/**
 * Screenshot tests for the Stats screen states (task 013).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h1300dp-xxhdpi")
class StatsScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /** A small phone with larger letters. */
    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun largeLetters() {
        compose.setContent {
            MoneyTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f)) {
                    StatsScreen(state = sampleStatsState(), actions = StatsActions())
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/stats-large-letters.png")
    }

    @Test
    fun statsMonth() {
        compose.setContent {
            MoneyTheme {
                StatsScreen(
                    state = sampleStatsState(),
                    actions = StatsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/stats-month.png")
    }

    @Test
    fun statsDark() = capture("stats-dark", ThemePalette.Dark, sampleStatsState())

    @Test
    fun statsMany() = capture("stats-many", ThemePalette.Light, sampleStatsState().copy(categories = manyCategories()))

    @Test
    fun statsManyDark() = capture("stats-many-dark", ThemePalette.Dark, sampleStatsState(selectedCategoryId = "expense.transport").copy(categories = manyCategories()))

    @Test
    fun statsMore() {
        compose.setContent { MoneyTheme { StatsScreen(state = sampleStatsState().copy(categories = manyCategories()), actions = StatsActions()) } }
        compose.onNodeWithContentDescription("3 more", substring = true).performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/stats-more.png")
    }

    private fun capture(name: String, palette: ThemePalette, state: StatsUiState) {
        compose.setContent { MoneyTheme(palette) { StatsScreen(state = state, actions = StatsActions()) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun statsCategory() {
        compose.setContent {
            MoneyTheme {
                StatsScreen(
                    state = sampleStatsState(selectedCategoryId = "expense.food"),
                    actions = StatsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/stats-category.png")
    }

    @Test
    fun statsIncome() {
        compose.setContent {
            MoneyTheme {
                StatsScreen(
                    state = sampleStatsState(kind = CategoryKind.INCOME),
                    actions = StatsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/stats-income.png")
    }

    @Test
    fun statsEmpty() {
        val emptyMonth = YearMonth.of(2027, 1)
        compose.setContent {
            MoneyTheme {
                StatsScreen(
                    state = StatsUiState(
                        loading = false,
                        summary = StatsMonthUi(emptyMonth),
                        isCurrentMonth = false,
                        kind = CategoryKind.EXPENSE,
                        categories = emptyList(),
                        selectedCategoryId = null,
                        trend = (5 downTo 0).map { back ->
                            StatsMonthUi(emptyMonth.minusMonths(back.toLong()))
                        },
                        hideAmounts = false,
                        trendIsLatest = false,
                    ),
                    actions = StatsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/stats-empty.png")
    }

    @Test
    fun statsOlderMonth() = capture(
        "stats-older",
        ThemePalette.Light,
        sampleStatsState().let { s ->
            s.copy(
                summary = s.summary.copy(month = YearMonth.of(2026, 6)), isCurrentMonth = false, trendIsLatest = false,
                trend = s.trend.map { it.copy(month = it.month.minusMonths(4)) },
            )
        },
    )

    @Test
    fun statsHidden() {
        compose.setContent {
            MoneyTheme {
                StatsScreen(
                    state = sampleStatsState(hideAmounts = true),
                    actions = StatsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/stats-hidden.png")
    }
}

private fun sampleStatsState(
    kind: CategoryKind = CategoryKind.EXPENSE,
    selectedCategoryId: String? = null,
    hideAmounts: Boolean = false,
): StatsUiState {
    val dec = YearMonth.of(2026, 12)
    val categories = if (kind == CategoryKind.EXPENSE) {
        sampleExpenseCategories()
    } else {
        sampleIncomeCategories()
    }
    return StatsUiState(
        loading = false,
        summary = StatsMonthUi(dec, spentSen = 160_000L, incomeSen = 510_000L),
        isCurrentMonth = true,
        kind = kind,
        categories = categories,
        selectedCategoryId = selectedCategoryId,
        trend = listOf(
            StatsMonthUi(YearMonth.of(2026, 7), spentSen = 142_000L, incomeSen = 480_000L),
            StatsMonthUi(YearMonth.of(2026, 8), spentSen = 131_000L, incomeSen = 485_000L),
            StatsMonthUi(YearMonth.of(2026, 9), spentSen = 158_000L, incomeSen = 480_000L),
            StatsMonthUi(YearMonth.of(2026, 10), spentSen = 138_000L, incomeSen = 495_000L),
            StatsMonthUi(YearMonth.of(2026, 11), spentSen = 176_000L, incomeSen = 480_000L),
            StatsMonthUi(dec, spentSen = 160_000L, incomeSen = 510_000L),
        ),
        pace = StatsPaceUi(dec, 31, samplePace(20, 8_000), samplePace(31, 8_600)),
        hideAmounts = hideAmounts,
    )
}

private fun sampleExpenseCategories(): List<StatsCategoryUi> = listOf(
    StatsCategoryUi(
        id = "expense.food",
        name = "Food & Drinks",
        iconKey = "food",
        amountSen = 61_200L,
        share = 0.3825f,
        entries = 34,
        children = listOf(
            StatsSubcategoryUi("expense.food.meals", "Meals", 34_500L, 0.5637f, 20),
            StatsSubcategoryUi("expense.food.drinks", "Drinks", 12_400L, 0.2026f, 8),
            StatsSubcategoryUi("expense.food.groceries", "Groceries", 9_800L, 0.1601f, 4),
            StatsSubcategoryUi("expense.food", null, 4_500L, 0.0735f, 2),
        ),
    ),
    StatsCategoryUi(
        id = "expense.home",
        name = "Home",
        iconKey = "home",
        amountSen = 38_000L,
        share = 0.2375f,
        entries = 3,
        children = listOf(
            StatsSubcategoryUi("expense.home.rent", "Rent", 30_000L, 0.7895f, 1),
            StatsSubcategoryUi("expense.home.utilities", "Water & Electricity", 8_000L, 0.2105f, 2),
        ),
    ),
    StatsCategoryUi(
        id = "expense.transport",
        name = "Transport",
        iconKey = "transport",
        amountSen = 24_500L,
        share = 0.1531f,
        entries = 14,
        children = emptyList(),
    ),
    StatsCategoryUi(
        id = "expense.bills",
        name = "Bills & Subscriptions",
        iconKey = "bills",
        amountSen = 16_800L,
        share = 0.1050f,
        entries = 5,
        children = emptyList(),
    ),
    StatsCategoryUi(
        id = "expense.shopping",
        name = "Shopping",
        iconKey = "shopping",
        amountSen = 11_200L,
        share = 0.0700f,
        entries = 4,
        children = emptyList(),
    ),
    StatsCategoryUi(
        id = "expense.entertainment",
        name = "Entertainment",
        iconKey = "entertainment",
        amountSen = 7_500L,
        share = 0.0469f,
        entries = 3,
        children = emptyList(),
    ),
    StatsCategoryUi(
        id = "expense.other",
        name = "Other",
        iconKey = "other",
        amountSen = 800L,
        share = 0.0050f,
        entries = 1,
        children = emptyList(),
    ),
)

private fun sampleIncomeCategories(): List<StatsCategoryUi> = listOf(
    StatsCategoryUi(
        id = "income.salary",
        name = "Salary",
        iconKey = "salary",
        amountSen = 480_000L,
        share = 0.9412f,
        entries = 1,
        children = listOf(
            StatsSubcategoryUi("income.salary.basic", "Basic", 440_000L, 0.9167f, 1),
            StatsSubcategoryUi("income.salary.allowance", "Allowance", 40_000L, 0.0833f, 1),
        ),
    ),
    StatsCategoryUi(
        id = "income.interest",
        name = "Interest & Returns",
        iconKey = "interest",
        amountSen = 18_500L,
        share = 0.0363f,
        entries = 2,
        children = emptyList(),
    ),
    StatsCategoryUi(
        id = "income.cashback",
        name = "Cashback & Rewards",
        iconKey = "cashback",
        amountSen = 11_500L,
        share = 0.0225f,
        entries = 4,
        children = emptyList(),
    ),
)

/** Rent on the 1st and uneven days after it. */
private fun samplePace(days: Int, perDay: Long): List<Long> =
    (1..days).map { day -> if (day == 1) 30_000L else perDay * listOf(3, 5, 12, 2, 8, 20, 6)[day % 7] / 10 }.runningReduce(Long::plus)

/** Ten categories, the last ones tiny. */
private fun manyCategories(): List<StatsCategoryUi> = listOf(
    Triple("food", "Food & Drinks", 34f), Triple("transport", "Transport", 17f), Triple("shopping", "Shopping", 13f), Triple("dating", "Dating", 10f),
    Triple("entertainment", "Entertainment", 8f), Triple("health", "Care & Health", 6f), Triple("bills", "Bills & Subscriptions", 5f), Triple("home", "Home", 3f),
    Triple("education", "Education", 2.5f), Triple("other", "Other", 1.5f),
).map { (id, name, percent) -> StatsCategoryUi("expense.$id", name, if (id == "education") "edu" else id, (percent * 1_600).toLong(), percent / 100, 2, emptyList()) }
