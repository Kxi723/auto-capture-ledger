package com.itskxi.money.ui.add

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.DefaultCategories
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
 * Screenshot test for the add-entry screen with suggested category chips (task 023).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class SuggestionScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun addSuggestions() {
        val suggestions = listOf(
            CategoryOption("expense.food.meals", "Meals", "food"),
            CategoryOption("expense.food.drinks", "Drinks", "food"),
            CategoryOption("expense.transport.parking", "Parking", "transport"),
            CategoryOption("expense.shopping.online", "Online", "shopping"),
        )
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    state = AddEntryUiState(
                        loading = false,
                        type = TransactionType.EXPENSE,
                        keypadText = "12.50",
                        amountSen = 1_250L,
                        showSum = false,
                        categories = sampleExpenseCategories(),
                        suggestions = suggestions,
                        aiReady = true,
                        selectedTopCategoryId = "expense.food",
                        selectedCategoryId = "expense.food.meals",
                        accounts = sampleAccounts(),
                        accountId = "acc-ewallet",
                        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(12, 35)),
                        timeMissing = true,
                        problems = setOf(com.itskxi.money.domain.EntryProblem.WhenMissing),
                    ),
                    actions = AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/add-suggestions.png")
    }
}

private fun sampleAccounts(): List<AccountOption> = listOf(
    AccountOption("acc-savings", "Savings"),
    AccountOption("acc-ewallet", "E-wallet"),
    AccountOption("acc-cash", "Cash"),
)

private fun sampleExpenseCategories(): List<CategoryOption> {
    val all = DefaultCategories.all.filter { it.kind == CategoryKind.EXPENSE }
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
