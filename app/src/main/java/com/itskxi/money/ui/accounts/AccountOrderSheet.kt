package com.itskxi.money.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.categories.DragHandle
import com.itskxi.money.ui.categories.ReorderColumn
import com.itskxi.money.ui.theme.MoneyTheme

private val RowHeight = 60.dp
private val PictureHeight = 40.dp

/** Sheet where the accounts are dragged into another order. Every drop is saved at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountOrderSheet(cards: List<AccountCardUi>, onReorder: (List<String>) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MoneyTheme.colors.bgSurface,
    ) { AccountOrderContent(cards, onReorder) }
}

/** Body of [AccountOrderSheet], for screenshot tests. */
@Composable
internal fun AccountOrderContent(cards: List<AccountCardUi>, onReorder: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(
            stringResource(R.string.accounts_order_title),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Column(Modifier.verticalScroll(rememberScrollState())) {
            ReorderColumn(
                items = cards,
                itemId = { it.id },
                rowHeight = RowHeight,
                onReorder = onReorder,
                moveUpLabel = stringResource(R.string.categories_move_up),
                moveDownLabel = stringResource(R.string.categories_move_down),
            ) { card, handle, dragged ->
                Row(
                    Modifier.fillMaxSize().background(if (dragged) colors.bgSubtle else colors.bgSurface).padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // As wide as a card, so the names line up beside a slimmer banknote.
                    Box(Modifier.width(PictureHeight * 1.6f), contentAlignment = Alignment.Center) {
                        CardPicture(
                            card = card,
                            modifier = Modifier.width(PictureHeight * 1.6f).height(PictureHeight * 1.6f / card.shape.aspectRatio),
                        )
                    }
                    Text(
                        card.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                    )
                    DragHandle(handle)
                }
            }
        }
    }
}
