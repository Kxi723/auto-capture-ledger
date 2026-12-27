package com.itskxi.money.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.DefaultCategories
import com.itskxi.money.domain.EntryProblem
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.SGD
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Screenshot tests for the add-entry sheet states (task 009).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class AddEntryScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun addEmpty() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.EXPENSE,
                        keypadText = "",
                        amountSen = 0L,
                        showSum = false,
                        categories = sampleCategories(CategoryKind.EXPENSE),
                        accounts = sampleAccounts(),
                        accountId = "acc-ewallet",
                        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(13, 7)),
                        problems = setOf(EntryProblem.AmountMissing, EntryProblem.CategoryMissing),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-empty.png")
    }

    @Test
    fun addExpense() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.EXPENSE,
                        keypadText = "1250+300",
                        amountSen = 1_550L,
                        showSum = true,
                        categories = sampleCategories(CategoryKind.EXPENSE),
                        selectedTopCategoryId = "expense.food",
                        selectedCategoryId = "expense.food.meals",
                        accounts = sampleAccounts(),
                        accountId = "acc-ewallet",
                        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(13, 7)),
                        note = "Chicken rice and iced tea",
                        problems = emptySet(),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-expense.png")
    }

    @Test
    fun addIncome() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.INCOME,
                        keypadText = "320000",
                        amountSen = 320_000L,
                        showSum = false,
                        categories = sampleCategories(CategoryKind.INCOME),
                        selectedTopCategoryId = "income.salary",
                        selectedCategoryId = "income.salary.basic",
                        accounts = sampleAccounts(),
                        accountId = "acc-savings",
                        occurredAt = LocalDateTime.of(2026, 12, 19, 13, 7),
                        problems = emptySet(),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-income.png")
    }

    @Test
    fun addTransfer() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.TRANSFER,
                        keypadText = "5000",
                        amountSen = 5_000L,
                        showSum = false,
                        accounts = sampleAccounts(),
                        accountId = "acc-savings",
                        toAccountId = "acc-ewallet",
                        feeSen = 50L,
                        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(13, 7)),
                        transferShortcuts = listOf(
                            TransferShortcutUi(
                                fromAccountId = "acc-savings",
                                fromName = "Savings",
                                toAccountId = "acc-ewallet",
                                toName = "E-wallet",
                                amountSen = 5_000L,
                            ),
                            TransferShortcutUi(
                                fromAccountId = "acc-ewallet",
                                fromName = "E-wallet",
                                toAccountId = "acc-cash",
                                toName = "Cash",
                                amountSen = 2_000L,
                            ),
                        ),
                        problems = emptySet(),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-transfer.png")
    }

    @Test
    fun addNoAccounts() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.EXPENSE,
                        keypadText = "",
                        amountSen = 0L,
                        showSum = false,
                        categories = sampleCategories(CategoryKind.EXPENSE),
                        accounts = emptyList(),
                        accountId = null,
                        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(13, 7)),
                        problems = setOf(
                            EntryProblem.AmountMissing,
                            EntryProblem.CategoryMissing,
                            EntryProblem.AccountMissing,
                        ),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-no-accounts.png")
    }

    @Test
    fun addSgd() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.EXPENSE,
                        keypadText = "1200",
                        amountSen = 1_200L,
                        showSum = false,
                        categories = sampleCategories(CategoryKind.EXPENSE),
                        selectedTopCategoryId = "expense.food",
                        selectedCategoryId = "expense.food.meals",
                        accounts = sampleAccounts(),
                        accountId = "acc-ewallet",
                        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(13, 7)),
                        note = "Laksa at Maxwell",
                        currency = SGD,
                        converted = ConvertedAmountUi(sen = 3_851L, currency = MYR),
                        usesRate = true,
                        rateMicros = 3_209_100L,
                        rateDate = LocalDate.of(2026, 12, 18),
                        accountCurrency = MYR,
                        problems = emptySet(),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-sgd.png")
    }

    @Test
    fun addSgdNoRate() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.EXPENSE,
                        keypadText = "1200",
                        amountSen = 1_200L,
                        showSum = false,
                        categories = sampleCategories(CategoryKind.EXPENSE),
                        selectedTopCategoryId = "expense.food",
                        selectedCategoryId = "expense.food.meals",
                        accounts = sampleAccounts(),
                        accountId = "acc-ewallet",
                        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(13, 7)),
                        currency = SGD,
                        converted = null,
                        usesRate = true,
                        rateMicros = null,
                        rateDate = null,
                        accountCurrency = MYR,
                        problems = setOf(EntryProblem.RateMissing),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-sgd-no-rate.png")
    }

    @Test
    fun addRateDialog() {
        // Dialog renders in a separate window that onRoot() does not capture reliably in
        // Robolectric, so we render ExchangeRateDialogContent directly on a stage surface.
        compose.setContent {
            MoneyTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MoneyTheme.colors.bgStage)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ExchangeRateDialogContent(
                        currentRateMicros = 3_209_100L,
                        rateDate = null,
                        onConfirm = {},
                        onUseToday = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-rate-dialog.png")
    }
}

private fun sampleAccounts(): List<AccountOption> = listOf(
    AccountOption("acc-savings", "Savings"),
    AccountOption("acc-ewallet", "E-wallet"),
    AccountOption("acc-cash", "Cash"),
)

private fun sampleCategories(kind: CategoryKind): List<CategoryOption> {
    val all = DefaultCategories.all.filter { it.kind == kind }
    val childrenByParent = all.filter { it.parentCode != null }.groupBy { it.parentCode }
    return all.filter { it.parentCode == null }.map { top ->
        CategoryOption(
            id = top.code,
            name = top.name,
            iconKey = top.iconKey,
            children = childrenByParent[top.code].orEmpty().map { child ->
                CategoryOption(child.code, child.name, child.iconKey)
            },
        )
    }
}
