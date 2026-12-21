package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountFlowsTest {

    private fun entry(
        type: TransactionType,
        account: String,
        amount: Long,
        to: String? = null,
        toAmount: Long? = null,
        fee: Long = 0,
        status: TransactionStatus = TransactionStatus.CONFIRMED,
    ) = BalanceEntry(type, status, account, to, amount, toAmount, fee)

    @Test
    fun expensesAndIncomeMoveMoney() {
        val flows = accountFlows(
            listOf(
                entry(TransactionType.EXPENSE, "wallet", 1500),
                entry(TransactionType.EXPENSE, "wallet", 500),
                entry(TransactionType.INCOME, "wallet", 300),
            ),
        )
        assertEquals(AccountFlow(inSen = 300, outSen = 2000), flows["wallet"])
    }

    @Test
    fun transferCountsOnBothSidesWithFeeAsMoneyOut() {
        val flows = accountFlows(
            listOf(entry(TransactionType.TRANSFER, "bank", 5000, to = "wallet", fee = 50)),
        )
        assertEquals(AccountFlow(inSen = 0, outSen = 5050), flows["bank"])
        assertEquals(AccountFlow(inSen = 5000, outSen = 0), flows["wallet"])
    }

    @Test
    fun crossCurrencyTransferUsesArrivingAmount() {
        val flows = accountFlows(
            listOf(entry(TransactionType.TRANSFER, "bank", 33000, to = "sgd", toAmount = 10000)),
        )
        assertEquals(10000L, flows.getValue("sgd").inSen)
    }

    @Test
    fun iouEntriesMoveMoney() {
        val flows = accountFlows(
            listOf(
                entry(TransactionType.LEND, "wallet", 2000),
                entry(TransactionType.REPAY, "wallet", 1000),
                entry(TransactionType.COLLECT, "wallet", 700),
                entry(TransactionType.BORROW, "wallet", 300),
            ),
        )
        assertEquals(AccountFlow(inSen = 1000, outSen = 3000), flows["wallet"])
    }

    @Test
    fun adjustmentsAreNotFlows() {
        val flows = accountFlows(
            listOf(
                entry(TransactionType.ADJUST_UP, "wallet", 9999),
                entry(TransactionType.ADJUST_DOWN, "bank", 1),
            ),
        )
        assertTrue(flows.isEmpty())
    }

    @Test
    fun pendingCountsUnlessExcluded() {
        val entries = listOf(
            entry(TransactionType.EXPENSE, "wallet", 1000),
            entry(TransactionType.EXPENSE, "wallet", 320, status = TransactionStatus.PENDING),
        )
        assertEquals(1320L, accountFlows(entries).getValue("wallet").outSen)
        assertEquals(1000L, accountFlows(entries, includePending = false).getValue("wallet").outSen)
    }
}
