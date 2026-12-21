package com.itskxi.money.ui.accounts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

// Visual constants from docs/DESIGN.md section 7 and design/prototypes/i-blue.html (.card-front/.card-back).
private const val FLIP_CAMERA_DISTANCE_FACTOR = 12f
private val CenterCardShadow = 16.dp
private val SideCardShadow = 6.dp
private val AddCardCenterShadow = 4.dp
private val AddCardSideShadow = 2.dp
private val CardFrontHorizontalPadding = 20.dp
private val CardFrontVerticalPadding = 18.dp
private val CardBackHorizontalPadding = 18.dp
private val CardBackVerticalPadding = 14.dp
private val CardBackBorderWidth = 1.5.dp
private val FlowBoxRadius = 13.dp
private val ActionButtonRadius = 12.dp
private val ActionButtonHeight = 42.dp
private val DashedBorderStroke = 1.5.dp
private val DashSegmentLength = 8.dp
private val DashGapLength = 6.dp
private const val TabularNumbers = "tnum"

/**
 * Interactive account card that flips bottom-to-top around the horizontal axis to reveal
 * the balance, monthly flows and quick actions.
 *
 * @param card account data to display.
 * @param hideAmounts true to replace all monetary values with "****".
 * @param isCenter true when this card is the active front-most card on the wheel.
 * @param isFlipped true when the back face should be shown (only meaningful for [isCenter]).
 * @param clickEnabled false for invisible far-off cards so they cannot intercept touches.
 * @param onCardClick flips the active card or scrolls a side card to center.
 * @param onChangeCover launches the photo picker for a card that already has a cover photo.
 * @param onEdit opens the edit sheet for this account.
 * @param onAddEntry opens the add-transaction flow preselected to this account.
 * @param onTransfer opens the transfer flow starting from this account.
 * @param onAdjust opens the balance adjustment dialog for this account.
 */
@Composable
fun FlippableAccountCard(
    card: AccountCardUi,
    hideAmounts: Boolean,
    isCenter: Boolean,
    isFlipped: Boolean,
    clickEnabled: Boolean,
    onCardClick: () -> Unit,
    onChangeCover: () -> Unit,
    onEdit: () -> Unit,
    onAddEntry: () -> Unit,
    onTransfer: () -> Unit,
    onAdjust: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val cardShape = RoundedCornerShape(MoneyRadius.Hero)
    val flipRotation by animateFloatAsState(
        targetValue = if (isCenter && isFlipped) 180f else 0f,
        animationSpec = tween(
            durationMillis = MoneyMotion.FLIP_MILLIS,
            easing = MoneyMotion.Decelerate,
        ),
        label = "accountCardFlip",
    )
    val clickLabel = when {
        !isCenter -> stringResource(R.string.accounts_show_card_cd, card.name)
        isFlipped -> stringResource(R.string.accounts_flip_back_action)
        else -> stringResource(R.string.accounts_flip_card_action)
    }
    val shadowAlpha = if (isCenter) 0.28f else 0.14f
    val shadowElevation = if (isCenter) CenterCardShadow else SideCardShadow

    Box(
        modifier = modifier
            .graphicsLayer {
                rotationX = flipRotation
                cameraDistance = FLIP_CAMERA_DISTANCE_FACTOR * density
            }
            .shadow(
                elevation = shadowElevation,
                shape = cardShape,
                ambientColor = colors.inkPrimary.copy(alpha = shadowAlpha),
                spotColor = colors.inkPrimary.copy(alpha = shadowAlpha),
            )
            .clip(cardShape)
            .clickable(
                enabled = clickEnabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = clickLabel,
                onClick = onCardClick,
            ),
    ) {
        if (flipRotation <= 90f) {
            AccountCardFront(
                name = card.name,
                type = card.type,
                skin = card.skin,
                coverImagePath = card.coverImagePath,
                last4 = card.last4,
                currency = card.currency,
                showFlipHint = true,
                onChangeCover = if (card.coverImagePath != null && isCenter) onChangeCover else null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Counter-rotate by 180° around X so back-face text reads right-side up.
            AccountCardBack(
                card = card,
                hideAmounts = hideAmounts,
                onFlipBack = onCardClick,
                onEdit = onEdit,
                onAddEntry = onAddEntry,
                onTransfer = onTransfer,
                onAdjust = onAdjust,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationX = 180f },
            )
        }
    }
}

/**
 * Front face of an account card (also reused at compact scale in the account editor preview).
 *
 * @param name account display name.
 * @param type account type providing the corner icon and subtitle.
 * @param skin preset gradient drawn when no cover photo is loaded.
 * @param coverImagePath app-private photo path, or null for the preset gradient.
 * @param last4 optional last four digits; when null/blank, shows "<currency> account".
 * @param currency currency code such as "MYR" or "SGD".
 * @param showFlipHint true on the wheel, false on the editor preview.
 * @param compact true when rendered at reduced width inside the editor sheet.
 * @param onChangeCover optional click handler for the "Change cover" pill; null hides the pill.
 */
@Composable
fun AccountCardFront(
    name: String,
    type: AccountType,
    skin: CardSkin,
    coverImagePath: String?,
    last4: String?,
    currency: String,
    modifier: Modifier = Modifier,
    showFlipHint: Boolean = true,
    compact: Boolean = false,
    onChangeCover: (() -> Unit)? = null,
) {
    val colors = MoneyTheme.colors
    val coverBitmap = rememberCoverBitmap(coverImagePath)
    val hasPhotoBackground = coverBitmap != null
    val contentColor = if (hasPhotoBackground) colors.onAccent else skin.content
    val isLightSkin = !hasPhotoBackground && (skin == CardSkin.Gold || skin == CardSkin.Silver)
    val cornerPillBg = colors.onAccent.copy(alpha = if (isLightSkin) 0.45f else 0.18f)
    val flipPillBg = colors.onAccent.copy(alpha = if (isLightSkin) 0.50f else 0.20f)
    val shape = RoundedCornerShape(if (compact) MoneyRadius.Tile else MoneyRadius.Hero)
    val horizontalPad = if (compact) 14.dp else CardFrontHorizontalPadding
    val verticalPad = if (compact) 12.dp else CardFrontVerticalPadding
    val displayName = name.ifBlank { stringResource(type.labelRes) }

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                if (!hasPhotoBackground) {
                    drawRect(skin.brush(size.width, size.height))
                }
            },
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Subtle dark scrim keeps white card labels legible over bright photos.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                colors.inkPrimary.copy(alpha = 0.42f),
                                colors.inkPrimary.copy(alpha = 0.20f),
                                colors.inkPrimary.copy(alpha = 0.52f),
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPad, vertical = verticalPad),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(CircleShape)
                        .background(cornerPillBg)
                        .padding(
                            horizontal = if (compact) 8.dp else 10.dp,
                            vertical = if (compact) 3.dp else 5.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = type.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(if (compact) 11.dp else 13.dp),
                    )
                    Spacer(Modifier.width(if (compact) 4.dp else 5.dp))
                    Text(
                        text = displayName.uppercase(),
                        fontSize = if (compact) 9.sp else 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.06.em,
                        lineHeight = if (compact) 11.sp else 13.sp,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (onChangeCover != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(CircleShape)
                            .background(colors.bgSurface.copy(alpha = 0.92f))
                            .clickable(role = Role.Button, onClick = onChangeCover)
                            .padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.accounts_change_cover),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.inkPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = displayName,
                    style = if (compact) {
                        MoneyTheme.type.cardName.copy(fontSize = 16.sp, lineHeight = 20.sp)
                    } else {
                        MoneyTheme.type.cardName
                    },
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(if (compact) 2.dp else 3.dp))
                Text(
                    text = stringResource(type.labelRes),
                    fontSize = if (compact) 10.5.sp else 12.5.sp,
                    lineHeight = if (compact) 13.sp else 16.sp,
                    color = contentColor.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                val trimmedLast4 = last4?.trim().orEmpty()
                if (trimmedLast4.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.accounts_card_last4, trimmedLast4),
                        style = TextStyle(
                            fontSize = if (compact) 12.sp else 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.08.em,
                            fontFeatureSettings = TabularNumbers,
                            color = contentColor.copy(alpha = 0.92f),
                        ),
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.accounts_card_currency_account, currency),
                        fontSize = if (compact) 10.5.sp else 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor.copy(alpha = 0.82f),
                        maxLines = 1,
                    )
                }

                if (showFlipHint) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(flipPillBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.accounts_tap_to_flip),
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            color = contentColor.copy(alpha = 0.88f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Back face of an account card showing the live balance, current-month flows, edit trigger
 * and Add / Transfer / Adjust quick actions.
 */
@Composable
fun AccountCardBack(
    card: AccountCardUi,
    hideAmounts: Boolean,
    onFlipBack: () -> Unit,
    onEdit: () -> Unit,
    onAddEntry: () -> Unit,
    onTransfer: () -> Unit,
    onAdjust: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val cardShape = RoundedCornerShape(MoneyRadius.Hero)

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(colors.bgSurface)
            .border(CardBackBorderWidth, colors.borderStrong, cardShape)
            .padding(horizontal = CardBackHorizontalPadding, vertical = CardBackVerticalPadding),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = card.type.icon,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.accounts_back_title, card.name),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 18.sp,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.bgSubtle)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.accounts_edit_account_cd),
                        onClick = onEdit,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MoneyIcons.Edit,
                    contentDescription = stringResource(R.string.accounts_edit_account_cd),
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.bgAccentSoft)
                    .clickable(role = Role.Button, onClick = onFlipBack)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.accounts_flip_back_action),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 14.sp,
                    color = colors.accentInk,
                    maxLines = 1,
                )
            }
        }

        Text(
            text = formatMoney(card.balanceSen, card.currency, hide = hideAmounts),
            style = MoneyTheme.type.cardBalance,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(FlowBoxRadius))
                .background(colors.bgCanvas)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.accounts_month_in),
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatMoney(card.monthInSen, card.currency, hide = hideAmounts),
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 17.sp,
                        fontFeatureSettings = TabularNumbers,
                        color = colors.accentInk,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.accounts_month_out),
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatMoney(card.monthOutSen, card.currency, hide = hideAmounts),
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 17.sp,
                        fontFeatureSettings = TabularNumbers,
                        color = colors.inkPrimary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardBackActionButton(
                label = stringResource(R.string.accounts_action_add),
                onClick = onAddEntry,
                modifier = Modifier.weight(1f),
            )
            CardBackActionButton(
                label = stringResource(R.string.accounts_action_transfer),
                onClick = onTransfer,
                modifier = Modifier.weight(1f),
            )
            CardBackActionButton(
                label = stringResource(R.string.accounts_action_adjust),
                onClick = onAdjust,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CardBackActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    Box(
        modifier = modifier
            .height(ActionButtonHeight)
            .clip(RoundedCornerShape(ActionButtonRadius))
            .background(colors.bgAccentSoft)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = colors.accentInk,
            maxLines = 1,
        )
    }
}

/**
 * Dashed "Add account" card shown at the end of the wheel (or centered alone when there are
 * no accounts yet). Cannot be flipped.
 *
 * @param isCenter true when this card is currently centered.
 * @param clickEnabled false for invisible far-off slots.
 * @param onClick opens the new-account editor when centered, or scrolls to this card otherwise.
 */
@Composable
fun AddAccountCard(
    isCenter: Boolean,
    clickEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val cardShape = RoundedCornerShape(MoneyRadius.Hero)
    val shadowElevation = if (isCenter) AddCardCenterShadow else AddCardSideShadow
    val title = stringResource(R.string.accounts_add_card_title)

    Box(
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = cardShape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.12f),
                spotColor = colors.inkPrimary.copy(alpha = 0.12f),
            )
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
                            intervals = floatArrayOf(DashSegmentLength.toPx(), DashGapLength.toPx()),
                            phase = 0f,
                        ),
                    ),
                )
            }
            .clickable(
                enabled = clickEnabled,
                role = Role.Button,
                onClickLabel = title,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.bgAccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MoneyIcons.Plus,
                    contentDescription = null,
                    tint = colors.accentInk,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.accounts_add_card_subtitle),
                fontSize = 12.5.sp,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val PreviewSavingsCard = AccountCardUi(
    id = "preview-savings",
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
)

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun AccountCardFrontPreview() {
    MoneyTheme {
        Box(Modifier.background(MoneyTheme.colors.bgCanvas).padding(16.dp)) {
            AccountCardFront(
                name = PreviewSavingsCard.name,
                type = PreviewSavingsCard.type,
                skin = PreviewSavingsCard.skin,
                coverImagePath = null,
                last4 = PreviewSavingsCard.last4,
                currency = PreviewSavingsCard.currency,
                modifier = Modifier.fillMaxWidth().aspectRatio(MoneySize.CARD_ASPECT_RATIO),
            )
        }
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun AccountCardBackPreview() {
    MoneyTheme {
        Box(Modifier.background(MoneyTheme.colors.bgCanvas).padding(16.dp)) {
            AccountCardBack(
                card = PreviewSavingsCard,
                hideAmounts = false,
                onFlipBack = {},
                onEdit = {},
                onAddEntry = {},
                onTransfer = {},
                onAdjust = {},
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
            AddAccountCard(
                isCenter = true,
                clickEnabled = true,
                onClick = {},
                modifier = Modifier.fillMaxWidth().aspectRatio(MoneySize.CARD_ASPECT_RATIO),
            )
        }
    }
}
