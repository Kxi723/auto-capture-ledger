package com.itskxi.money.domain

import com.itskxi.money.domain.TransactionStatus.CONFIRMED
import com.itskxi.money.domain.TransactionStatus.PENDING
import com.itskxi.money.domain.TransactionType.ADJUST_DOWN
import com.itskxi.money.domain.TransactionType.ADJUST_UP
import com.itskxi.money.domain.TransactionType.BORROW
import com.itskxi.money.domain.TransactionType.COLLECT
import com.itskxi.money.domain.TransactionType.EXPENSE
import com.itskxi.money.domain.TransactionType.INCOME
import com.itskxi.money.domain.TransactionType.LEND
import com.itskxi.money.domain.TransactionType.REPAY
import com.itskxi.money.domain.TransactionType.TRANSFER
import org.junit.Assert.assertEquals
import org.junit.Test

class BalancesTest {

    private fun entry(type: TransactionType, amount: Long, account: String = "wallet", status: TransactionStatus = CONFIRMED) =
        BalanceEntry(type = type, status = status, accountId = account, amountSen = amount)

    @Test
    fun expensesAndIncomeMoveTheirAccount() {
        val balances = accountBalances(
            listOf(entry(ADJUST_UP, 10_000), entry(EXPENSE, 950), entry(INCOME, 35)),
        )
        assertEquals(mapOf("wallet" to 9_085L), balances)
    }

    @Test
    fun transferMovesMoneyAndChargesTheFeeToTheSource() {
        val transfer = BalanceEntry(
            type = TRANSFER, status = CONFIRMED, accountId = "bank", toAccountId = "wallet",
            amountSen = 5_000, feeSen = 50,
        )
        assertEquals(mapOf("bank" to -5_050L, "wallet" to 5_000L), accountBalances(listOf(transfer)))
    }

    @Test
    fun crossCurrencyTransferCreditsTheConvertedAmount() {
        // RM 33.00 out of a MYR account arrives as S$ 10.00 in an SGD account.
        val transfer = BalanceEntry(
            type = TRANSFER, status = CONFIRMED, accountId = "bank", toAccountId = "sgdCash",
            amountSen = 3_300, toAmountSen = 1_000,
        )
        assertEquals(mapOf("bank" to -3_300L, "sgdCash" to 1_000L), accountBalances(listOf(transfer)))
    }

    @Test
    fun pendingEntriesCountUnlessExcluded() {
        val entries = listOf(entry(ADJUST_UP, 1_000), entry(EXPENSE, 320, status = PENDING))
        assertEquals(680L, accountBalances(entries).getValue("wallet"))
        assertEquals(1_000L, accountBalances(entries, includePending = false).getValue("wallet"))
    }

    @Test
    fun adjustmentsAndIousMoveBalancesInTheRightDirection() {
        val entries = listOf(
            entry(ADJUST_UP, 10_000),
            entry(ADJUST_DOWN, 500),
            entry(LEND, 2_000),
            entry(COLLECT, 750),
            entry(BORROW, 2_000),
            entry(REPAY, 1_000),
        )
        // 10000 - 500 - 2000 + 750 + 2000 - 1000
        assertEquals(9_250L, accountBalances(entries).getValue("wallet"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun transferWithoutDestinationIsRejected() {
        accountBalances(listOf(BalanceEntry(type = TRANSFER, status = CONFIRMED, accountId = "bank", amountSen = 1)))
    }
}
