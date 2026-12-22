package com.itskxi.money.ui.accounts

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests for the Accounts screen states (task 008).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class AccountsScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun accountsList() {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = sampleAccountsState(hideAmounts = false),
                    actions = AccountsActions(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-list.png")
    }

    @Test
    fun accountsScrolled() {
        // Cards scroll underneath the half see-through Total assets block.
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = sampleAccountsState(hideAmounts = false),
                    actions = AccountsActions(),
                )
            }
        }
        compose.onNodeWithTag(ACTIVE_CARD_TEST_TAG).performTouchInput { swipeUp(startY = bottom, endY = bottom - 300f) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-scrolled.png")
    }

    @Test
    fun accountsHidden() {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = sampleAccountsState(hideAmounts = true),
                    actions = AccountsActions(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-hidden.png")

    }

    @Test
    fun accountsEmpty() {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = AccountsUiState(
                        loading = false,
                        hideAmounts = false,
                        totalAssetsSen = 0L,
                        cards = emptyList(),
                    ),
                    actions = AccountsActions(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-empty.png")
    }

    @Test
    fun accountsEditor() {
        // ModalBottomSheet renders in a separate Dialog window that onRoot() does not capture
        // reliably in Robolectric, so we render AccountEditorContent directly on a surface.
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AccountEditorContent(
                        existing = null,
                        onCreate = { _, _, _ -> },
                        onUpdate = { _, _ -> },
                        onArchive = {},
                        onChangeCover = { _, _ -> },
                        onRemoveCover = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-editor.png")
    }

    @Test
    fun accountsEditorEdit() {
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    AccountEditorContent(
                        existing = sampleAccountsState(hideAmounts = false).cards.first(),
                        onCreate = { _, _, _ -> },
                        onUpdate = { _, _ -> },
                        onArchive = {},
                        onChangeCover = { _, _ -> },
                        onRemoveCover = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-editor-edit.png")
    }

    @Test
    fun accountsEditorSgd() {
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    AccountEditorContent(
                        existing = null,
                        onCreate = { _, _, _ -> },
                        onUpdate = { _, _ -> },
                        onArchive = {},
                        onChangeCover = { _, _ -> },
                        onRemoveCover = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.onNodeWithText("SGD (S$)").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-editor-sgd.png")
    }
}

private fun sampleAccountsState(hideAmounts: Boolean): AccountsUiState {
    val cards = listOf(
        AccountCardUi(
            id = "acc-savings",
            name = "Savings",
            type = AccountType.BANK,
            skin = CardSkin.Bank,
            coverImagePath = null,
            last4 = "2048",
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 481_255L,
            monthInSen = 250_000L,
            monthOutSen = 118_730L,
        ),
        AccountCardUi(
            id = "acc-ewallet",
            name = "E-wallet",
            type = AccountType.EWALLET,
            skin = CardSkin.EWallet,
            coverImagePath = null,
            last4 = null,
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 23_640L,
            monthInSen = 0L,
            monthOutSen = 0L,
        ),
        AccountCardUi(
            id = "acc-cash",
            name = "Cash",
            type = AccountType.CASH,
            skin = CardSkin.Cash,
            coverImagePath = null,
            last4 = null,
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 5_800L,
            monthInSen = 0L,
            monthOutSen = 0L,
        ),
        AccountCardUi(
            id = "acc-transit",
            name = "Transit card",
            type = AccountType.TRANSIT_CARD,
            skin = CardSkin.Transit,
            coverImagePath = null,
            last4 = "7731",
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 2_310L,
            monthInSen = 0L,
            monthOutSen = 0L,
        ),
    )
    return AccountsUiState(
        loading = false,
        hideAmounts = hideAmounts,
        totalAssetsSen = cards.sumOf { it.balanceSen },
        cards = cards,
        iouTotals = IouTotals(owedToYouSen = 2_576L, youOweSen = 2_000L),
    )
}
