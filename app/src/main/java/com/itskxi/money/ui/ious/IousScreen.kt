package com.itskxi.money.ui.ious

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDateTime

private sealed interface ActiveIouSheet {
    data class Form(
        val editing: IouEntryUi? = null,
        val fixedPersonId: String? = null,
        val initialType: TransactionType = TransactionType.LEND,
    ) : ActiveIouSheet

    data class EditPerson(val personId: String) : ActiveIouSheet
}

/**
 * The IOUs screen: switches smoothly between the people list ([IouPeopleList]) and a single
 * person's chat-style timeline ([IouTimeline]), and hosts the add/edit entry sheet and edit-person
 * sheet. Stateless with respect to persistence; see [IousRoute].
 *
 * @param state current people, totals, selected timeline and accounts.
 * @param actions callbacks wired to [IousViewModel] and back navigation.
 */
@Composable
fun IousScreen(state: IousUiState, actions: IousActions, modifier: Modifier = Modifier) {
    var activeSheet by remember { mutableStateOf<ActiveIouSheet?>(null) }

    // Cache recently viewed people so the departing timeline keeps its content while animating out
    // after selected becomes null (or after a merge/delete removes that person).
    val cachedPeople = remember { HashMap<String, IouPersonUi>() }
    state.selected?.let { cachedPeople[it.id] = it }

    AnimatedContent(
        targetState = state.selected?.id,
        transitionSpec = {
            val enteringPerson = targetState != null && initialState == null
            val leavingPerson = targetState == null && initialState != null
            val duration = MoneyMotion.FAST_MILLIS
            val easing = MoneyMotion.Standard
            when {
                enteringPerson -> (
                    fadeIn(tween(duration, easing = easing)) +
                        slideInHorizontally(tween(duration, easing = easing)) { it / 4 }
                    ).togetherWith(
                    fadeOut(tween(duration, easing = easing)) +
                        slideOutHorizontally(tween(duration, easing = easing)) { -it / 6 },
                )
                leavingPerson -> (
                    fadeIn(tween(duration, easing = easing)) +
                        slideInHorizontally(tween(duration, easing = easing)) { -it / 6 }
                    ).togetherWith(
                    fadeOut(tween(duration, easing = easing)) +
                        slideOutHorizontally(tween(duration, easing = easing)) { it / 4 },
                )
                else -> fadeIn(tween(duration, easing = easing))
                    .togetherWith(fadeOut(tween(duration, easing = easing)))
            }
        },
        label = "ious_screen_transition",
        modifier = modifier.fillMaxSize(),
    ) { personId ->
        if (personId == null) {
            IouPeopleList(
                state = state,
                onBack = actions.onBack,
                onAddIou = {
                    activeSheet = ActiveIouSheet.Form(
                        editing = null,
                        fixedPersonId = null,
                        initialType = TransactionType.LEND,
                    )
                },
                onOpenPerson = actions.onOpenPerson,
            )
        } else {
            val person = state.people.firstOrNull { it.id == personId } ?: cachedPeople[personId]
            if (person != null) {
                IouTimeline(
                    person = person,
                    hideAmounts = state.hideAmounts,
                    onBack = actions.onBack,
                    onEditPerson = { activeSheet = ActiveIouSheet.EditPerson(person.id) },
                    onEditEntry = { entry ->
                        activeSheet = ActiveIouSheet.Form(
                            editing = entry,
                            fixedPersonId = person.id,
                            initialType = entry.type,
                        )
                    },
                    onAddWithType = { type ->
                        activeSheet = ActiveIouSheet.Form(
                            editing = null,
                            fixedPersonId = person.id,
                            initialType = type,
                        )
                    },
                )
            }
        }
    }

    when (val sheet = activeSheet) {
        is ActiveIouSheet.Form -> {
            val fixedPerson = sheet.fixedPersonId?.let { id ->
                state.people.firstOrNull { it.id == id }
            }
            if (sheet.fixedPersonId == null || fixedPerson != null) {
                IouFormSheet(
                    editing = sheet.editing,
                    fixedPerson = fixedPerson,
                    initialType = sheet.initialType,
                    people = state.people,
                    accounts = state.accounts,
                    defaultAccountId = state.defaultAccountId,
                    hideAmounts = state.hideAmounts,
                    onSave = actions.onSave,
                    onDelete = actions.onDeleteEntry,
                    onDismiss = { activeSheet = null },
                )
            }
        }
        is ActiveIouSheet.EditPerson -> {
            val person = state.people.firstOrNull { it.id == sheet.personId }
            if (person != null) {
                IouPersonSheet(
                    person = person,
                    otherPeople = state.people.filter { it.id != person.id },
                    hideAmounts = state.hideAmounts,
                    onRename = actions.onRename,
                    onMerge = actions.onMerge,
                    onDeletePerson = actions.onDeletePerson,
                    onDismiss = { activeSheet = null },
                )
            }
        }
        null -> Unit
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun IousScreenListPreview() {
    val alex = IouPersonUi(
        id = "p-alex",
        name = "Alex",
        balanceSen = 2_576L,
        entries = listOf(
            IouEntryUi(
                id = "e-1",
                type = TransactionType.LEND,
                occurredAt = LocalDateTime.of(2026, 12, 20, 12, 30),
                amountSen = 2_576L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = "Lunch",
            ),
        ),
    )
    val mei = IouPersonUi(
        id = "p-mei",
        name = "Mei",
        balanceSen = -2_000L,
        entries = listOf(
            IouEntryUi(
                id = "e-2",
                type = TransactionType.BORROW,
                occurredAt = LocalDateTime.of(2026, 12, 18, 19, 10),
                amountSen = 2_000L,
                accountId = "acc-savings",
                accountName = "Savings",
                note = "Tickets",
            ),
        ),
    )
    MoneyTheme {
        IousScreen(
            state = IousUiState(
                loading = false,
                totals = IouTotals(owedToYouSen = 2_576L, youOweSen = 2_000L),
                open = listOf(alex, mei),
                accounts = listOf(
                    AccountOption("acc-savings", "Savings"),
                    AccountOption("acc-ewallet", "E-wallet"),
                ),
                defaultAccountId = "acc-ewallet",
            ),
            actions = IousActions(),
        )
    }
}
