package com.itskxi.money.ui.ious

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.domain.IouDraft
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Screenshot tests for the IOUs screens and form sheets (task 014).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class IousScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun iousList() {
        compose.setContent {
            MoneyTheme {
                IousScreen(
                    state = sampleIousState(),
                    actions = IousActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-list.png")
    }

    @Test
    fun iousEmpty() {
        compose.setContent {
            MoneyTheme {
                IousScreen(
                    state = IousUiState(
                        loading = false,
                        accounts = sampleAccounts(),
                        defaultAccountId = "acc-ewallet",
                    ),
                    actions = IousActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-empty.png")
    }

    @Test
    fun iousPerson() {
        val state = sampleIousState()
        compose.setContent {
            MoneyTheme {
                IousScreen(
                    state = state.copy(selected = state.open.first()),
                    actions = IousActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-person.png")
    }

    @Test
    fun iousPersonOwe() {
        val state = sampleIousState()
        compose.setContent {
            MoneyTheme {
                IousScreen(
                    state = state.copy(selected = state.open[1]),
                    actions = IousActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-person-owe.png")
    }

    @Test
    fun iousFormNew() {
        val state = sampleIousState()
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    IouFormContent(
                        editing = null,
                        fixedPerson = null,
                        initialType = TransactionType.LEND,
                        people = state.people,
                        accounts = state.accounts,
                        defaultAccountId = state.defaultAccountId,
                        hideAmounts = false,
                        onSave = { _, _ -> },
                        onDelete = {},
                        initialOccurredAt = LocalDateTime.of(2026, 12, 18, 12, 30),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-form-new.png")
    }

    private fun writeOffForm(name: String, hideAmounts: Boolean = false, typed: String? = null) {
        val state = sampleIousState()
        val saved = mutableListOf<IouDraft>()
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    IouFormContent(
                        editing = null,
                        fixedPerson = state.open[0],
                        initialType = TransactionType.COLLECT,
                        people = state.people,
                        accounts = state.accounts,
                        defaultAccountId = "acc-savings",
                        hideAmounts = hideAmounts,
                        onSave = { _, draft -> saved += draft },
                        onDelete = {},
                        initialOccurredAt = LocalDateTime.of(2026, 12, 18, 12, 30),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.onNodeWithText("Write off").performClick()
        if (typed != null) compose.onNodeWithText("Amount").performTextReplacement(typed)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        if (typed == null) {
            assertEquals(TransactionType.WRITE_OFF to state.open[0].balanceSen, saved.single().let { it.type to it.amountSen })
        } else {
            assertTrue(saved.isEmpty())
        }
    }

    @Test
    fun iousFormWriteOff() = writeOffForm("ious-form-write-off")

    @Test
    fun iousFormWriteOffTooMuch() = writeOffForm("ious-form-write-off-too-much", typed = "99")

    @Test
    fun iousPersonWriteOff() {
        val state = sampleIousState()
        val alex = state.open[0]
        val lost = alex.entries.last().copy(id = "lost", type = TransactionType.WRITE_OFF, amountSen = alex.balanceSen, accountName = "", note = "Moved away")
        val settled = alex.copy(balanceSen = 0, entries = alex.entries + lost)
        compose.setContent { MoneyTheme { IousScreen(state.copy(open = state.open - alex, settled = listOf(settled), selected = settled), IousActions()) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-person-write-off.png")
    }

    @Test
    fun iousFormRepay() {
        val state = sampleIousState()
        val mei = state.open[1]
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    IouFormContent(
                        editing = null,
                        fixedPerson = mei,
                        initialType = TransactionType.REPAY,
                        people = state.people,
                        accounts = state.accounts,
                        defaultAccountId = "acc-savings",
                        hideAmounts = false,
                        onSave = { _, _ -> },
                        onDelete = {},
                        initialOccurredAt = LocalDateTime.of(2026, 12, 18, 12, 30),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-form-repay.png")
    }

    @Test
    fun iousFormEdit() {
        val state = sampleIousState()
        val alex = state.open.first()
        val entry = alex.entries.first()
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    IouFormContent(
                        editing = entry,
                        fixedPerson = alex,
                        initialType = entry.type,
                        people = state.people,
                        accounts = state.accounts,
                        defaultAccountId = state.defaultAccountId,
                        hideAmounts = false,
                        onSave = { _, _ -> },
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-form-edit.png")
    }

    @Test
    fun iousPersonEdit() {
        val state = sampleIousState()
        val alex = state.open.first()
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    IouPersonSheetContent(
                        person = alex,
                        otherPeople = state.people.filter { it.id != alex.id },
                        hideAmounts = false,
                        onRename = { _, _ -> },
                        onMerge = { _, _ -> },
                        onDeletePerson = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-person-edit.png")
    }

    @Test
    fun iousHidden() {
        compose.setContent {
            MoneyTheme {
                IousScreen(
                    state = sampleIousState(hideAmounts = true),
                    actions = IousActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ious-hidden.png")
    }
}

private fun sampleAccounts(): List<AccountOption> = listOf(
    AccountOption("acc-savings", "Savings"),
    AccountOption("acc-ewallet", "E-wallet"),
)

private fun sampleIousState(hideAmounts: Boolean = false): IousUiState {
    val alex = IouPersonUi(
        id = "p-alex",
        name = "Alex",
        balanceSen = 2_576L,
        entries = listOf(
            IouEntryUi(
                id = "e-alex-1",
                type = TransactionType.LEND,
                occurredAt = LocalDateTime.of(2026, 12, 12, 13, 15),
                amountSen = 3_500L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = "Group lunch split",
            ),
            IouEntryUi(
                id = "e-alex-2",
                type = TransactionType.COLLECT,
                occurredAt = LocalDateTime.of(2026, 12, 15, 18, 40),
                amountSen = 2_000L,
                accountId = "acc-savings",
                accountName = "Savings",
                note = null,
            ),
            IouEntryUi(
                id = "e-alex-3",
                type = TransactionType.LEND,
                occurredAt = LocalDateTime.of(2026, 12, 20, 11, 20),
                amountSen = 1_076L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = "Coffee and parking",
            ),
        ),
    )
    val mei = IouPersonUi(
        id = "p-mei",
        name = "Mei",
        balanceSen = -2_000L,
        entries = listOf(
            IouEntryUi(
                id = "e-mei-1",
                type = TransactionType.BORROW,
                occurredAt = LocalDateTime.of(2026, 12, 16, 20, 5),
                amountSen = 3_000L,
                accountId = "acc-savings",
                accountName = "Savings",
                note = "Concert tickets",
            ),
            IouEntryUi(
                id = "e-mei-2",
                type = TransactionType.REPAY,
                occurredAt = LocalDateTime.of(2026, 12, 18, 19, 10),
                amountSen = 1_000L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = null,
            ),
        ),
    )
    val sam = IouPersonUi(
        id = "p-sam",
        name = "Sam",
        balanceSen = 0L,
        entries = listOf(
            IouEntryUi(
                id = "e-sam-1",
                type = TransactionType.LEND,
                occurredAt = LocalDateTime.of(2026, 12, 5, 12, 0),
                amountSen = 1_500L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = "Badminton court",
            ),
            IouEntryUi(
                id = "e-sam-2",
                type = TransactionType.COLLECT,
                occurredAt = LocalDateTime.of(2026, 12, 8, 15, 30),
                amountSen = 1_500L,
                accountId = "acc-savings",
                accountName = "Savings",
                note = null,
            ),
        ),
    )
    val jordan = IouPersonUi(
        id = "p-jordan",
        name = "Jordan",
        balanceSen = 0L,
        entries = listOf(
            IouEntryUi(
                id = "e-jordan-1",
                type = TransactionType.BORROW,
                occurredAt = LocalDateTime.of(2026, 11, 28, 18, 0),
                amountSen = 850L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = null,
            ),
            IouEntryUi(
                id = "e-jordan-2",
                type = TransactionType.REPAY,
                occurredAt = LocalDateTime.of(2026, 12, 1, 9, 45),
                amountSen = 850L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = null,
            ),
        ),
    )
    return IousUiState(
        loading = false,
        totals = IouTotals(owedToYouSen = 2_576L, youOweSen = 2_000L),
        open = listOf(alex, mei),
        settled = listOf(sam, jordan),
        selected = null,
        accounts = sampleAccounts(),
        defaultAccountId = "acc-ewallet",
        hideAmounts = hideAmounts,
    )
}
