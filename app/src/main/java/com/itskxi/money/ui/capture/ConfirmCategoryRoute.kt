package com.itskxi.money.ui.capture

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.add.CategoryOption
import com.itskxi.money.ui.add.categoryTree
import com.itskxi.money.ui.recurring.CategoryPickerSheet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private class Choice(val categories: List<CategoryOption>, val categoryId: String?)

/** "Choose category" in the notification of a payment: pick one, and the entry is confirmed with it. */
@Composable
fun ConfirmCategoryRoute(entryId: String, onClose: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current.applicationContext
    val container = (context as MoneyApplication).container
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)
    // Null while it loads; a pair with null when the entry is no longer waiting.
    val loaded by produceState<Pair<String, Choice?>?>(null, entryId) {
        val entry = container.transactionRepository.byId(entryId)?.takeIf { it.status == TransactionStatus.PENDING && it.deletedAt == null }
        val kind = when (entry?.type) {
            TransactionType.EXPENSE -> CategoryKind.EXPENSE
            TransactionType.INCOME -> CategoryKind.INCOME
            else -> null
        }
        value = entryId to kind?.let { Choice(categoryTree(container.categoryRepository.observe(it).first()), entry?.categoryId) }
    }
    val ready = loaded?.takeIf { it.first == entryId } ?: return
    val choice = ready.second
    if (choice == null) {
        LaunchedEffect(entryId) {
            PaymentPrompts.hide(context, entryId)
            showMessage(resources.getString(R.string.prompt_gone))
            close()
        }
        return
    }
    var chosen by remember(entryId) { mutableStateOf(choice.categoryId) }
    CategoryPickerSheet(
        categories = choice.categories,
        selectedCategoryId = chosen,
        onSelectCategory = { chosen = it },
        onDismiss = onClose,
        doneLabel = stringResource(R.string.prompt_confirm),
        onDone = {
            val category = chosen
            container.applicationScope.launch {
                if (category != null) container.transactionRepository.confirm(entryId, category)
                PaymentPrompts.hide(context, entryId)
            }
            close()
        },
    )
}
