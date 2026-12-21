package com.itskxi.money.ui.accounts

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.itskxi.money.R
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.CardSkin

/** Name of the type as shown under the account name on the card face and in the editor. */
@get:StringRes
val AccountType.labelRes: Int
    get() = when (this) {
        AccountType.CASH -> R.string.account_type_cash
        AccountType.BANK -> R.string.account_type_bank
        AccountType.EWALLET -> R.string.account_type_ewallet
        AccountType.TRANSIT_CARD -> R.string.account_type_transit
        AccountType.CREDIT_CARD -> R.string.account_type_credit
        AccountType.INVESTMENT -> R.string.account_type_investment
    }

/** Line icon of the type: the card's corner mark, the card back title and the type chips. */
val AccountType.icon: ImageVector
    get() = when (this) {
        AccountType.CASH -> MoneyIcons.Cash
        AccountType.BANK -> MoneyIcons.Bank
        AccountType.EWALLET -> MoneyIcons.Wallet
        AccountType.TRANSIT_CARD -> MoneyIcons.Train
        AccountType.CREDIT_CARD -> MoneyIcons.Card
        AccountType.INVESTMENT -> MoneyIcons.Gem
    }

/** Card face preselected when the owner picks this type for a new account. */
val AccountType.defaultSkin: CardSkin
    get() = when (this) {
        AccountType.CASH -> CardSkin.Cash
        AccountType.BANK -> CardSkin.Bank
        AccountType.EWALLET -> CardSkin.EWallet
        AccountType.TRANSIT_CARD -> CardSkin.Transit
        AccountType.CREDIT_CARD -> CardSkin.Silver
        AccountType.INVESTMENT -> CardSkin.Gold
    }
