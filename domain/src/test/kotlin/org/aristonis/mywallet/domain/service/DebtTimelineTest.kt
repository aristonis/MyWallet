package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.DebtTimelineEntry
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class DebtTimelineTest {
    private val fx = FxSnapshot(
        "USD", mapOf("EUR" to BigDecimal("1.25")),
        listOf(Currency("USD", "$", 2), Currency("EUR", "€", 2), Currency("SYP", "S", 0)),
    )

    private fun money(v: String, code: String = "USD") = Money.of(v, code)
    private fun on(d: Int) = LocalDate.of(2026, 10, d)

    private fun summary(id: Long, name: String, side: DebtSide, code: String) =
        DebtSummary(Debt(id, name, side, code), money("1", code), DebtState.OPEN)

    private fun timeline(history: List<Transaction>, vararg s: DebtSummary): List<DebtTimelineEntry> =
        DebtGrouping.group(s.toList(), fx, history = history).active.first { it.name == "Ali" }.timeline

    @Test fun isNewestFirstAcrossBothSidesAndAllCurrencies() {
        val history = listOf(
            Transaction.OwedBefore(1, 1, DebtSide.I_OWE, money("100"), on(1)),
            Transaction.OwedBefore(2, 2, DebtSide.OWED_TO_ME, money("50", "EUR"), on(5)),
            Transaction.Borrow(3, accountId = 1, debtId = 1, amount = money("10"), date = on(3)),
        )
        val result = timeline(history, summary(1, "Ali", DebtSide.I_OWE, "USD"), summary(2, "Ali", DebtSide.OWED_TO_ME, "EUR"))
        assertEquals(listOf(2L, 3L, 1L), result.map { it.entry.id })
    }

    @Test fun sameDayEntriesKeepAStableOrderNewestIdFirst() {
        val history = listOf(
            Transaction.OwedBefore(4, 1, DebtSide.I_OWE, money("1"), on(2)),
            Transaction.OwedBefore(9, 2, DebtSide.OWED_TO_ME, money("1"), on(2)),
            Transaction.OwedBefore(6, 1, DebtSide.I_OWE, money("1"), on(2)),
        )
        val s = arrayOf(summary(1, "Ali", DebtSide.I_OWE, "USD"), summary(2, "Ali", DebtSide.OWED_TO_ME, "USD"))
        assertEquals(listOf(9L, 6L, 4L), timeline(history, *s).map { it.entry.id })
        assertEquals(listOf(9L, 6L, 4L), timeline(history.reversed(), *s).map { it.entry.id })
    }

    @Test fun leavesOutEntriesOfOtherPeople() {
        val history = listOf(
            Transaction.OwedBefore(1, 1, DebtSide.I_OWE, money("1"), on(1)),
            Transaction.OwedBefore(2, 2, DebtSide.I_OWE, money("1"), on(2)),
        )
        val result = timeline(history, summary(1, "Ali", DebtSide.I_OWE, "USD"), summary(2, "Bob", DebtSide.I_OWE, "USD"))
        assertEquals(listOf(1L), result.map { it.entry.id })
        assertEquals(listOf(1L), result.map { it.debtId })
    }

    @Test fun aRepaymentWithInterestKeepsThePrincipalAsTheDebtAmountAndExposesTheInterest() {
        val repayment = Transaction.Repayment(
            id = 7, side = DebtSide.I_OWE, accountId = 1, debtId = 1,
            accountAmount = money("55"), principal = money("50"), interest = money("5"), date = on(4),
        )
        val entry = timeline(listOf(repayment), summary(1, "Ali", DebtSide.I_OWE, "USD")).single()
        assertEquals(money("50"), entry.amount)
        assertEquals(money("5"), entry.interest)
    }

    @Test fun anEntryWithoutInterestExposesNone() {
        val entry = timeline(listOf(Transaction.OwedBefore(1, 1, DebtSide.I_OWE, money("9"), on(1))),
            summary(1, "Ali", DebtSide.I_OWE, "USD")).single()
        assertNull(entry.interest)
    }

    @Test fun theAmountHasAMainCurrencyViewOnlyWhenTheCurrencyHasARate() {
        val history = listOf(
            Transaction.OwedBefore(1, 1, DebtSide.I_OWE, money("100", "EUR"), on(1)),
            Transaction.OwedBefore(2, 2, DebtSide.I_OWE, money("500", "SYP"), on(2)),
        )
        val result = timeline(history, summary(1, "Ali", DebtSide.I_OWE, "EUR"), summary(2, "Ali", DebtSide.I_OWE, "SYP"))
        assertNull(result.first { it.debtId == 2L }.amountInBase)
        assertEquals(money("125.00"), result.first { it.debtId == 1L }.amountInBase)
    }

    @Test fun aPaidLaterExpenseCountsOnlyTheOwedPartOnTheDebt() {
        val expense = Transaction.Expense(
            id = 3, accountId = 1, amount = money("1000"), categoryId = 2, date = on(3),
            owed = money("700"), owedDebtId = 1,
        )
        val entry = timeline(listOf(expense), summary(1, "Ali", DebtSide.I_OWE, "USD")).single()
        assertEquals(money("700"), entry.amount)
    }
}
