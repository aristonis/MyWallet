package org.aristonis.mywallet.ui.debt

import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.service.DebtGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class DebtsUiMapperTest {
    private val currencies = listOf(Currency("USD", "$", 2))
    private val fx = FxSnapshot("USD", emptyMap(), currencies)
    private val mapper = DebtsUiMapper(MoneyFormatter(Locale.US), currencies)

    private fun card(balance: String, historyAmount: String): DebtPersonCard {
        val debt = screenDebt(1, "Ali")
        val summary = DebtSummary(debt, Money.of(balance, "USD"), DebtState.OPEN)
        val grouped = DebtGrouping.group(listOf(summary), fx, history = listOf(screenOpening(debt, historyAmount)))
        return mapper.map(grouped).active.single()
    }

    @Test fun historyThatAddsUpToTheBalanceShowsTheBreakdown() {
        assertNotNull(card("10", "10").lines.single().iOwe?.overview)
    }

    @Test fun historyThatDoesNotAddUpHidesTheBreakdownButKeepsTheBalance() {
        val side = card("10", "7").lines.single().iOwe!!

        assertNull(side.overview)
        assertEquals("10.00 USD", side.amountDisplay)
    }
}
