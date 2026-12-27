package com.itskxi.money.ui.categories

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests for the Categories screen and add/edit bottom sheet (task 018).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class CategoriesScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun categoriesList() {
        compose.setContent {
            MoneyTheme {
                CategoriesScreen(
                    state = sampleExpenseState(),
                    actions = CategoriesActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/categories-list.png")
    }

    @Test
    fun categoriesIncome() {
        compose.setContent {
            MoneyTheme {
                CategoriesScreen(
                    state = sampleIncomeState(),
                    actions = CategoriesActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/categories-income.png")
    }

    @Test
    fun categoriesDetail() {
        val state = sampleExpenseState()
        compose.setContent {
            MoneyTheme {
                CategoriesScreen(
                    state = state.copy(selected = state.active.first()),
                    actions = CategoriesActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/categories-detail.png")
    }

    @Test
    fun categoriesNew() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    CategoryEditContent(
                        editing = null,
                        isSubcategory = false,
                        onSave = { _, _ -> },
                        onArchive = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/categories-new.png")
    }

    @Test
    fun categoriesEdit() {
        val food = sampleExpenseState().active.first()
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    CategoryEditContent(
                        editing = food,
                        isSubcategory = false,
                        onSave = { _, _ -> },
                        onArchive = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/categories-edit.png")
    }

    @Test
    fun categoriesEditSub() {
        val meals = sampleExpenseState().active.first().children.first()
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    CategoryEditContent(
                        editing = meals,
                        isSubcategory = true,
                        onSave = { _, _ -> },
                        onArchive = {},
                        mergeChoices = sampleExpenseState().active.first().children.drop(1),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/categories-edit-sub.png")
    }

    @Test
    fun categoriesMerge() {
        var into: String? = null
        compose.setContent {
            MoneyTheme { MergeDialog("Meals", sampleExpenseState().active.first().children.drop(1), onMerge = { into = it }, onDismiss = {}) }
        }
        compose.onNodeWithText("Merge").assertIsNotEnabled()
        compose.onNodeWithText("Snacks & Desserts").performClick()
        compose.waitForIdle()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/categories-merge.png")
        compose.onNodeWithText("Merge").performClick()
        assertEquals("expense.food.snacks", into)
    }
}

private fun sampleExpenseState(): CategoriesUiState {
    val food = CategoryItemUi(
        id = "expense.food",
        name = "Food & Drinks",
        iconKey = "food",
        children = listOf(
            CategoryItemUi("expense.food.meals", "Meals", "food"),
            CategoryItemUi("expense.food.drinks", "Drinks", "food"),
            CategoryItemUi("expense.food.snacks", "Snacks & Desserts", "food"),
            CategoryItemUi("expense.food.groceries", "Groceries", "food"),
            CategoryItemUi("expense.food.delivery", "Delivery", "food"),
        ),
        archivedChildren = listOf(
            CategoryItemUi("expense.food.catering", "Catering", "food", archived = true),
        ),
    )
    val transport = CategoryItemUi(
        id = "expense.transport",
        name = "Transport",
        iconKey = "transport",
        children = listOf(
            CategoryItemUi("expense.transport.fuel", "Fuel", "transport"),
            CategoryItemUi("expense.transport.parking", "Parking", "transport"),
            CategoryItemUi("expense.transport.toll", "Toll", "transport"),
            CategoryItemUi("expense.transport.transit", "Public Transit", "transport"),
            CategoryItemUi("expense.transport.ehailing", "E-hailing", "transport"),
            CategoryItemUi("expense.transport.car", "Car Care", "transport"),
        ),
    )
    val home = CategoryItemUi(
        id = "expense.home",
        name = "Home",
        iconKey = "home",
        children = listOf(
            CategoryItemUi("expense.home.rent", "Rent", "home"),
            CategoryItemUi("expense.home.utilities", "Water & Electricity", "home"),
            CategoryItemUi("expense.home.internet", "Internet", "home"),
            CategoryItemUi("expense.home.supplies", "Household Supplies", "home"),
            CategoryItemUi("expense.home.repairs", "Repairs", "home"),
        ),
    )
    val bills = CategoryItemUi(
        id = "expense.bills",
        name = "Bills & Subscriptions",
        iconKey = "bills",
        children = listOf(
            CategoryItemUi("expense.bills.mobile", "Mobile Plan", "bills"),
            CategoryItemUi("expense.bills.streaming", "Streaming & Music", "bills"),
            CategoryItemUi("expense.bills.ai", "AI & Software", "bills"),
            CategoryItemUi("expense.bills.other", "Other Subscriptions", "bills"),
        ),
    )
    val shopping = CategoryItemUi(
        id = "expense.shopping",
        name = "Shopping",
        iconKey = "shopping",
        children = listOf(
            CategoryItemUi("expense.shopping.online", "Online", "shopping"),
            CategoryItemUi("expense.shopping.clothing", "Clothing", "shopping"),
            CategoryItemUi("expense.shopping.electronics", "Electronics", "shopping"),
            CategoryItemUi("expense.shopping.personal", "Personal Items", "shopping"),
        ),
    )
    val entertainment = CategoryItemUi(
        id = "expense.entertainment",
        name = "Entertainment",
        iconKey = "entertainment",
        children = listOf(
            CategoryItemUi("expense.entertainment.outings", "Outings", "entertainment"),
            CategoryItemUi("expense.entertainment.movies", "Movies", "entertainment"),
            CategoryItemUi("expense.entertainment.games", "Games", "entertainment"),
            CategoryItemUi("expense.entertainment.travel", "Travel", "entertainment"),
        ),
    )
    val health = CategoryItemUi(
        id = "expense.health",
        name = "Care & Health",
        iconKey = "health",
        children = listOf(
            CategoryItemUi("expense.health.haircut", "Haircut", "health"),
            CategoryItemUi("expense.health.medical", "Medical", "health"),
            CategoryItemUi("expense.health.fitness", "Fitness", "health"),
        ),
    )
    val other = CategoryItemUi(
        id = "expense.other",
        name = "Other",
        iconKey = "other",
    )

    return CategoriesUiState(
        loading = false,
        kind = CategoryKind.EXPENSE,
        active = listOf(food, transport, home, bills, shopping, entertainment, health, other),
        archived = listOf(
            CategoryItemUi("expense.hobbies", "Hobbies", "camera", archived = true),
            CategoryItemUi("expense.pets", "Pets", "tag", archived = true),
        ),
    )
}

private fun sampleIncomeState(): CategoriesUiState {
    val salary = CategoryItemUi(
        id = "income.salary",
        name = "Salary",
        iconKey = "salary",
        children = listOf(
            CategoryItemUi("income.salary.basic", "Basic", "salary"),
            CategoryItemUi("income.salary.ot", "OT", "salary"),
            CategoryItemUi("income.salary.bonus", "Bonus", "salary"),
            CategoryItemUi("income.salary.allowance", "Allowance", "salary"),
        ),
    )
    val interest = CategoryItemUi(
        id = "income.interest",
        name = "Interest & Returns",
        iconKey = "interest",
        children = listOf(
            CategoryItemUi("income.interest.wallet", "Wallet Interest", "interest"),
            CategoryItemUi("income.interest.bank", "Bank Interest", "interest"),
            CategoryItemUi("income.interest.invest", "Investment Returns", "interest"),
        ),
    )
    val otherIncome = CategoryItemUi(
        id = "income.other",
        name = "Other Income",
        iconKey = "other",
        children = listOf(
            CategoryItemUi("income.other.lottery", "Lottery", "other"),
            CategoryItemUi("income.other.misc", "Misc", "other"),
        ),
    )

    return CategoriesUiState(
        loading = false,
        kind = CategoryKind.INCOME,
        active = listOf(
            salary,
            CategoryItemUi("income.family", "Family Support", "family"),
            interest,
            CategoryItemUi("income.cashback", "Cashback & Rewards", "cashback"),
            CategoryItemUi("income.angpau", "Gifts & Angpau", "angpau"),
            CategoryItemUi("income.edu", "Education Funding", "edu"),
            otherIncome,
        ),
    )
}
