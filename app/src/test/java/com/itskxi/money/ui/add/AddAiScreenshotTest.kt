package com.itskxi.money.ui.add

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AiInput
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.DefaultCategories
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.accounts.samplePhoto
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Screenshot tests of the add-entry screen with the AI buttons and card photos.
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class AddAiScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun state() = AddEntryUiState(
        loading = false,
        type = TransactionType.EXPENSE,
        keypadText = "450*3",
        amountSen = 1_350L,
        showSum = true,
        categories = sampleExpenseCategories(),
        aiReady = true,
        selectedTopCategoryId = "expense.food",
        selectedCategoryId = "expense.food.meals",
        accounts = sampleAccounts(),
        accountId = "acc-ewallet",
        occurredAt = LocalDateTime.of(LocalDate.now(), LocalTime.of(12, 35)),
    )

    private fun capture(name: String, palette: ThemePalette, state: AddEntryUiState, act: () -> Unit = {}) {
        compose.setContent { MoneyTheme(palette) { AddEntryScreen(state = state, actions = AddEntryActions()) } }
        compose.waitForIdle()
        // The card photos are read on another thread.
        Thread.sleep(400)
        compose.waitForIdle()
        act()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** As large as the owner's phone. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun addAi() = capture("add-ai", ThemePalette.Light, state())

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun addDark() = capture("add-dark", ThemePalette.Dark, state())

    /** Before anything is chosen the row of parts keeps its place. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun addAiEmpty() = capture(
        "add-ai-empty", ThemePalette.Light,
        state().copy(keypadText = "", amountSen = 0, showSum = false, selectedTopCategoryId = null, selectedCategoryId = null),
    )

    /** The size of the owner's phone, with the operators in. */
    @Test
    fun addOperators() = capture("add-operators", ThemePalette.Light, state()) { compose.onNodeWithContentDescription("Calculate").performClick() }

    @Test
    fun addTall() = capture("add-tall", ThemePalette.Light, state())

    @Test
    fun addReading() = capture("add-reading", ThemePalette.Light, state().copy(aiReading = AiInput.Voice))

    @Test
    fun addTransferPhotos() = capture(
        "add-transfer-photos", ThemePalette.Dark,
        state().copy(type = TransactionType.TRANSFER, keypadText = "5000", amountSen = 5_000, showSum = false, toAccountId = "acc-cash"),
    )
}

private fun sampleAccounts(): List<AccountOption> = listOf(
    AccountOption("acc-savings", "Savings", coverImagePath = samplePhoto(1)),
    AccountOption("acc-ewallet", "E-wallet", coverImagePath = samplePhoto(4)),
    AccountOption("acc-cash", "Cash", coverImagePath = samplePhoto(7), shape = AccountShape.NOTE),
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
