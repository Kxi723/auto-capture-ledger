package com.itskxi.money.ui.accounts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

// Owner's decisions (2026-12-21): every card uses the Bank gradient (deep blue to light blue)
// unless the owner uploads a photo; the card no longer flips. The front carries the name mark,
// a settings gear and the balance. Tapping the card opens that account's ledger.
/** The single preset card face; an uploaded photo replaces it. */
val DefaultCardSkin = CardSkin.Bank

private val CardShadow = 10.dp
private val CardHorizontalPadding = 20.dp
private val CardVerticalPadding = 18.dp
private val GearTouchSize = 40.dp
private val DashedBorderStroke = 1.5.dp
private val DashSegmentLength = 8.dp
private val DashGapLength = 6.dp

/**
 * One account on the Accounts list: card face with the name, the balance and a settings gear.
 *
 * @param card account data to display.
 * @param hideAmounts true to show the balance as "****".
 * @param onClick opens this account's ledger.
 * @param onSettings opens the account settings sheet.
 */
@Composable
fun AccountCard(
    card: AccountCardUi,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Hero)
    AccountCardFace(
        name = card.name,
        coverImagePath = card.coverImagePath,
        balanceText = formatMoney(card.balanceSen, card.currency, hide = hideAmounts),
        onSettings = onSettings,
        modifier = modifier
            .shadow(
                elevation = CardShadow,
                shape = shape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.22f),
                spotColor = colors.inkPrimary.copy(alpha = 0.22f),
            )
            .clip(shape)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.accounts_open_ledger_action),
                onClick = onClick,
            ),
    )
}

/**
 * Card face shared by the list and the settings sheet preview.
 *
 * @param name account name, shown upper case in the top-left mark. A photo shows whose card it is by itself, so
 *   there the name is only read out by screen readers.
 * @param coverImagePath app-private photo path, or null for [DefaultCardSkin].
 * @param balanceText formatted balance for the bottom-left, or null to leave it out.
 * @param onSettings click handler of the top-right gear, or null to hide the gear.
 * @param compact true for the smaller preview in the settings sheet.
 */
@Composable
fun AccountCardFace(
    name: String,
    coverImagePath: String?,
    balanceText: String?,
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val colors = MoneyTheme.colors
    val coverBitmap = rememberCoverBitmap(coverImagePath)
    val hasPhoto = coverBitmap != null
    val contentColor = if (hasPhoto) colors.onAccent else DefaultCardSkin.content
    val shape = RoundedCornerShape(if (compact) MoneyRadius.Tile else MoneyRadius.Hero)

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind { if (!hasPhoto) drawRect(DefaultCardSkin.brush(size.width, size.height)) },
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Dark wash keeps the white name and balance readable over bright photos.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                colors.inkPrimary.copy(alpha = 0.40f),
                                colors.inkPrimary.copy(alpha = 0.12f),
                                colors.inkPrimary.copy(alpha = 0.50f),
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (compact) 14.dp else CardHorizontalPadding,
                    vertical = if (compact) 12.dp else CardVerticalPadding,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasPhoto) {
                    Spacer(Modifier.weight(1f).semantics { contentDescription = name })
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(CircleShape)
                            .background(colors.onAccent.copy(alpha = 0.18f))
                            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 3.dp else 5.dp),
                    ) {
                        Text(
                            text = name.ifBlank { stringResource(R.string.accounts_editor_name_label) }.uppercase(),
                            fontSize = if (compact) 9.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.06.em,
                            lineHeight = if (compact) 11.sp else 13.sp,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (onSettings != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(GearTouchSize)
                            .clip(CircleShape)
                            .background(colors.onAccent.copy(alpha = 0.18f))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.accounts_edit_account_cd),
                                onClick = onSettings,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MoneyIcons.Settings,
                            contentDescription = stringResource(R.string.accounts_edit_account_cd),
                            tint = contentColor,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            if (balanceText != null) {
                Text(
                    text = balanceText,
                    style = if (compact) {
                        MoneyTheme.type.cardBalance.copy(fontSize = 20.sp, lineHeight = 24.sp)
                    } else {
                        MoneyTheme.type.cardBalance
                    },
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Dashed "Add account" card at the end of the list (alone when there are no accounts yet).
 *
 * @param onClick opens the new-account sheet.
 */
@Composable
fun AddAccountCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val cardShape = RoundedCornerShape(MoneyRadius.Hero)
    val title = stringResource(R.string.accounts_add_card_title)

    Box(
        modifier = modifier
            .clip(cardShape)
            .background(colors.bgSurface)
            .drawBehind {
                val strokePx = DashedBorderStroke.toPx()
                val half = strokePx / 2f
                val corner = MoneyRadius.Hero.toPx()
                drawRoundRect(
                    color = colors.borderStrong,
                    topLeft = Offset(half, half),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(DashSegmentLength.toPx(), DashGapLength.toPx()),
                        ),
                    ),
                )
            }
            .clickable(role = Role.Button, onClickLabel = title, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.bgAccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(MoneyIcons.Plus, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary, maxLines = 1)
        }
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun AccountCardPreview() {
    MoneyTheme {
        Box(Modifier.background(MoneyTheme.colors.bgCanvas).padding(16.dp)) {
            AccountCard(
                card = AccountCardUi(
                    id = "preview", name = "Savings", type = AccountType.BANK, skin = CardSkin.Bank,
                    coverImagePath = null, last4 = null, currency = "MYR", includeInTotal = true,
                    balanceSen = 481_255L, monthInSen = 0L, monthOutSen = 0L,
                ),
                hideAmounts = false,
                onClick = {},
                onSettings = {},
                modifier = Modifier.fillMaxWidth().aspectRatio(MoneySize.CARD_ASPECT_RATIO),
            )
        }
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun AddAccountCardPreview() {
    MoneyTheme {
        Box(Modifier.background(MoneyTheme.colors.bgCanvas).padding(16.dp)) {
            AddAccountCard(onClick = {}, modifier = Modifier.width(328.dp).aspectRatio(MoneySize.CARD_ASPECT_RATIO))
        }
    }
}
