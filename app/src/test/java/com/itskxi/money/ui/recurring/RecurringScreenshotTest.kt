package com.itskxi.money.ui.recurring

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.RecurringDraft
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.SGD
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.CategoryOption
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Screenshot tests for the Recurring entries screen and form sheet (task 017).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class RecurringScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun recurringList() {
        compose.setContent {
            MoneyTheme {
                RecurringScreen(
                    state = sampleRecurringState(),
                    actions = RecurringActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recurring-list.png")
    }

    @Test
    fun recurringEmpty() {
        compose.setContent {
            MoneyTheme {
                RecurringScreen(
                    state = RecurringUiState(
                        loading = false,
                        accounts = sampleAccounts(),
                        expenseCategories = sampleExpenseCategories(),
                        incomeCategories = sampleIncomeCategories(),
                        today = SampleToday,
                    ),
                    actions = RecurringActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recurring-empty.png")
    }

    @Test
    fun recurringHidden() {
        compose.setContent {
            MoneyTheme {
                RecurringScreen(
                    state = sampleRecurringState(hideAmounts = true),
                    actions = RecurringActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recurring-hidden.png")
    }

    @Test
    fun recurringFormNew() {
        val state = sampleRecurringState()
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    RecurringFormContent(
                        editing = null,
                        accounts = state.accounts,
                        expenseCategories = state.expenseCategories,
                        incomeCategories = state.incomeCategories,
                        today = state.today,
                        onSave = { _, _ -> },
                        onSetPaused = { _, _ -> },
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recurring-form-new.png")
    }

    @Test
    fun recurringFormEdit() {
        val state = sampleRecurringState()
        val rent = state.running.first { it.id == "r-rent" }
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    RecurringFormContent(
                        editing = rent,
                        accounts = state.accounts,
                        expenseCategories = state.expenseCategories,
                        incomeCategories = state.incomeCategories,
                        today = state.today,
                        onSave = { _, _ -> },
                        onSetPaused = { _, _ -> },
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recurring-form-edit.png")
    }

    @Test
    fun recurringFormTransfer() {
        val state = sampleRecurringState()
        val transfer = state.running.first { it.id == "r-savings-transfer" }
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    RecurringFormContent(
                        editing = transfer,
                        accounts = state.accounts,
                        expenseCategories = state.expenseCategories,
                        incomeCategories = state.incomeCategories,
                        today = state.today,
                        onSave = { _, _ -> },
                        onSetPaused = { _, _ -> },
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recurring-form-transfer.png")
    }
}

private val SampleToday: LocalDate = LocalDate.of(2026, 12, 20)

private fun sampleAccounts(): List<AccountOption> = listOf(
    AccountOption("acc-savings", "Savings", MYR),
    AccountOption("acc-ewallet", "E-wallet", MYR),
    AccountOption("acc-sgd", "SGD Cash", SGD),
)

private fun sampleExpenseCategories(): List<CategoryOption> = listOf(
    CategoryOption(
        id = "expense.home",
        name = "Home",
        iconKey = "home",
        children = listOf(
            CategoryOption("expense.home.rent", "Rent", "home"),
            CategoryOption("expense.home.utilities", "Water & Electricity", "home"),
        ),
    ),
    CategoryOption(
        id = "expense.bills",
        name = "Bills & Subscriptions",
        iconKey = "bills",
        children = listOf(
            CategoryOption("expense.bills.mobile", "Mobile Plan", "bills"),
            CategoryOption("expense.bills.streaming", "Streaming & Music", "bills"),
        ),
    ),
    CategoryOption(
        id = "expense.health",
        name = "Care & Health",
        iconKey = "health",
        children = listOf(
            CategoryOption("expense.health.fitness", "Fitness", "health"),
        ),
    ),
)

private fun sampleIncomeCategories(): List<CategoryOption> = listOf(
    CategoryOption(
        id = "income.salary",
        name = "Salary",
        iconKey = "salary",
        children = listOf(
            CategoryOption("income.salary.basic", "Basic", "salary"),
            CategoryOption("income.salary.allowance", "Allowance", "salary"),
        ),
    ),
    CategoryOption("income.family", "Family Support", "family"),
)

private fun sampleRecurringState(hideAmounts: Boolean = false): RecurringUiState {
    val phoneBill = RecurringRuleUi(
        id = "r-phone",
        draft = RecurringDraft(
            type = TransactionType.EXPENSE,
            amountSen = 4_800L,
            categoryId = "expense.bills.mobile",
            accountId = "acc-ewallet",
            note = "Phone bill",
            unit = RepeatUnit.MONTH,
            every = 1,
            startOn = LocalDate.of(2026, 1, 25),
            needsConfirm = true,
        ),
        categoryName = "Mobile Plan",
        categoryIconKey = "bills",
        accountName = "E-wallet",
        toAccountName = null,
        currency = MYR,
        nextOn = LocalDate.of(2026, 12, 25),
        paused = false,
    )
    val savingsTransfer = RecurringRuleUi(
        id = "r-savings-transfer",
        draft = RecurringDraft(
            type = TransactionType.TRANSFER,
            amountSen = 30_000L,
            categoryId = null,
            accountId = "acc-savings",
            toAccountId = "acc-ewallet",
            note = null,
            unit = RepeatUnit.MONTH,
            every = 1,
            startOn = LocalDate.of(2026, 1, 28),
        ),
        categoryName = null,
        categoryIconKey = null,
        accountName = "Savings",
        toAccountName = "E-wallet",
        currency = MYR,
        nextOn = LocalDate.of(2026, 12, 28),
        paused = false,
    )
    val rent = RecurringRuleUi(
        id = "r-rent",
        draft = RecurringDraft(
            type = TransactionType.EXPENSE,
            amountSen = 80_000L,
            categoryId = "expense.home.rent",
            accountId = "acc-savings",
            note = "Rent",
            unit = RepeatUnit.MONTH,
            every = 1,
            startOn = LocalDate.of(2026, 1, 1),
        ),
        categoryName = "Rent",
        categoryIconKey = "home",
        accountName = "Savings",
        toAccountName = null,
        currency = MYR,
        nextOn = LocalDate.of(2027, 1, 1),
        paused = false,
    )
    val allowance = RecurringRuleUi(
        id = "r-allowance",
        draft = RecurringDraft(
            type = TransactionType.INCOME,
            amountSen = 120_000L,
            categoryId = "income.salary.allowance",
            accountId = "acc-savings",
            note = "Allowance",
            unit = RepeatUnit.MONTH,
            every = 1,
            startOn = LocalDate.of(2026, 1, 1),
        ),
        categoryName = "Allowance",
        categoryIconKey = "salary",
        accountName = "Savings",
        toAccountName = null,
        currency = MYR,
        nextOn = LocalDate.of(2027, 1, 1),
        paused = false,
    )
    val pausedGym = RecurringRuleUi(
        id = "r-gym",
        draft = RecurringDraft(
            type = TransactionType.EXPENSE,
            amountSen = 12_000L,
            categoryId = "expense.health.fitness",
            accountId = "acc-ewallet",
            note = "Gym",
            unit = RepeatUnit.MONTH,
            every = 1,
            startOn = LocalDate.of(2026, 3, 5),
        ),
        categoryName = "Fitness",
        categoryIconKey = "health",
        accountName = "E-wallet",
        toAccountName = null,
        currency = MYR,
        nextOn = LocalDate.of(2027, 1, 5),
        paused = true,
    )
    val endedPlan = RecurringRuleUi(
        id = "r-cloud",
        draft = RecurringDraft(
            type = TransactionType.EXPENSE,
            amountSen = 1_500L,
            categoryId = "expense.bills.streaming",
            accountId = "acc-sgd",
            note = "Music plan",
            unit = RepeatUnit.MONTH,
            every = 3,
            startOn = LocalDate.of(2026, 2, 1),
            endOn = LocalDate.of(2026, 11, 30),
        ),
        categoryName = "Streaming & Music",
        categoryIconKey = "bills",
        accountName = "SGD Cash",
        toAccountName = null,
        currency = SGD,
        nextOn = null,
        paused = false,
    )

    return RecurringUiState(
        loading = false,
        running = listOf(phoneBill, savingsTransfer, rent, allowance),
        stopped = listOf(pausedGym, endedPlan),
        accounts = sampleAccounts(),
        expenseCategories = sampleExpenseCategories(),
        incomeCategories = sampleIncomeCategories(),
        today = SampleToday,
        hideAmounts = hideAmounts,
    )
}
