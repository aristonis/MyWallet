package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.PersonDebtLine
import org.aristonis.mywallet.domain.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class DebtOverviewTest {
    private val day = LocalDate.of(2026, 10, 1)
    private val fx = FxSnapshot(
        "USD", mapOf("EUR" to BigDecimal("1.25")),
        listOf(Currency("USD", "$", 2), Currency("EUR", "€", 2), Currency("SYP", "S", 0)),
    )

    private fun money(v: String, code: String = "USD") = Money.of(v, code)

    private fun summary(id: Long, side: DebtSide, code: String, remaining: String) =
        DebtSummary(Debt(id, "Ali", side, code), money(remaining, code),
            if (money(remaining, code).isZero) DebtState.SETTLED else DebtState.OPEN)

    private fun borrow(id: Long, debt: Long, amount: String, code: String = "USD") =
        Transaction.OwedBefore(id, debt, DebtSide.I_OWE, money(amount, code), day)

    private fun lend(id: Long, debt: Long, amount: String, code: String = "USD") =
        Transaction.OwedBefore(id, debt, DebtSide.OWED_TO_ME, money(amount, code), day)

    private fun repay(id: Long, debt: Long, side: DebtSide, amount: String, code: String = "USD") =
        Transaction.Repayment(id = id, side = side, accountId = 1, debtId = debt,
            accountAmount = money(amount, code), principal = money(amount, code), date = day)

    private fun line(history: List<Transaction>, vararg s: DebtSummary): PersonDebtLine =
        DebtGrouping.group(s.toList(), fx, history = history).active.single().lines.single()

    @Test fun perCurrencyOverviewHasBothSidesAndTheNet() {
        val line = line(
            listOf(borrow(1, 1, "100"), repay(2, 1, DebtSide.I_OWE, "20"),
                lend(3, 2, "150"), repay(4, 2, DebtSide.OWED_TO_ME, "50")),
            summary(1, DebtSide.I_OWE, "USD", "80"), summary(2, DebtSide.OWED_TO_ME, "USD", "100"),
        )
        val iOwe = line.iOweFigures!!
        assertEquals(money("100"), iOwe.amounts.original)
        assertEquals(money("20"), iOwe.amounts.repaid)
        assertEquals(money("0"), iOwe.amounts.writtenOff)
        assertEquals(money("80"), line.iOwe!!.remaining)
        val owed = line.owedToMeFigures!!
        assertEquals(money("150"), owed.amounts.original)
        assertEquals(money("50"), owed.amounts.repaid)
        assertEquals(money("100"), line.owedToMe!!.remaining)
        assertEquals(money("20"), line.net)
        assertTrue(iOwe.isConsistent)
        assertTrue(owed.isConsistent)
    }

    @Test fun aWriteOffIsShownAndReducesTheRemaining() {
        val writeOff = Transaction.WriteOff(3, DebtSide.OWED_TO_ME, 1, money("30"), categoryId = 1, date = day)
        val line = line(
            listOf(lend(1, 1, "100"), repay(2, 1, DebtSide.OWED_TO_ME, "20"), writeOff),
            summary(1, DebtSide.OWED_TO_ME, "USD", "50"),
        )
        val figures = line.owedToMeFigures!!
        assertEquals(money("30"), figures.amounts.writtenOff)
        assertEquals(money("20"), figures.amounts.repaid)
        assertEquals(money("50"), line.owedToMe!!.remaining)
        assertTrue(figures.isConsistent)
    }

    @Test fun anOverviewThatDoesNotAddUpIsMarkedInconsistent() {
        val line = line(listOf(borrow(1, 1, "100")), summary(1, DebtSide.I_OWE, "USD", "60"))
        assertFalse(line.iOweFigures!!.isConsistent)
    }

    @Test fun everyFigureGetsItsMainCurrencyViewAtTheRegisteredRate() {
        val line = line(
            listOf(borrow(1, 1, "100", "EUR"), repay(2, 1, DebtSide.I_OWE, "20", "EUR")),
            summary(1, DebtSide.I_OWE, "EUR", "80"),
        )
        val inBase = line.iOweFigures!!.amountsInBase
        assertNotNull(inBase)
        assertEquals(money("125.00"), inBase!!.original)
        assertEquals(money("25.00"), inBase.repaid)
        assertEquals(money("0.00"), inBase.writtenOff)
        assertEquals(money("100.00"), line.iOweInBase)
    }

    @Test fun aCurrencyWithoutARateHasNoMainCurrencyView() {
        val line = line(listOf(borrow(1, 1, "500", "SYP")), summary(1, DebtSide.I_OWE, "SYP", "500"))
        assertNull(line.iOweFigures!!.amountsInBase)
        assertEquals(Money.of("500", "SYP"), line.iOweFigures!!.amounts.original)
    }

    @Test fun aSideWithoutADebtHasNoFigures() {
        val line = line(listOf(borrow(1, 1, "10")), summary(1, DebtSide.I_OWE, "USD", "10"))
        assertNull(line.owedToMeFigures)
    }
}
