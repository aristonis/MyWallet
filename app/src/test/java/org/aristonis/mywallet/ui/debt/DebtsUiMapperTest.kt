package org.aristonis.mywallet.ui.debt

import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.service.DebtGrouping
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class DebtsUiMapperTest {
    private val currencies = listOf(Currency("SYP", "SYP", 0), Currency("USD", "$", 2))
    private val fx = FxSnapshot("SYP", mapOf("USD" to BigDecimal("13000")), currencies)
    private val mapper = DebtsUiMapper(MoneyFormatter(Locale.US), currencies)

    private fun summary(id: Long, side: DebtSide, code: String, remaining: String) =
        DebtSummary(Debt(id, "Ali", side, code), Money.of(remaining, code), DebtState.OPEN)

    @Test fun whatAliOwesMeInDollarsAgainstWhatIOweHimInPoundsComesOutPositiveInThePounds() {
        val grouped = DebtGrouping.group(listOf(
            summary(1, DebtSide.OWED_TO_ME, "USD", "100"), summary(2, DebtSide.I_OWE, "SYP", "500000"),
        ), fx)

        val net = mapper.map(grouped).active.single().net

        assertEquals("+800,000 SYP", net.text)
        assertEquals(listOf(DebtTone.POSITIVE), net.parts.map { it.tone })
    }

    @Test fun theSameDebtsTheOtherWayRoundComeOutNegative() {
        val grouped = DebtGrouping.group(listOf(
            summary(1, DebtSide.I_OWE, "USD", "100"), summary(2, DebtSide.OWED_TO_ME, "SYP", "550000"),
        ), fx)

        val net = mapper.map(grouped).active.single().net

        assertEquals("-750,000 SYP", net.text)
        assertEquals(listOf(DebtTone.NEGATIVE), net.parts.map { it.tone })
    }

    @Test fun anOverpaidBalanceAddsNothingToTheNet() {
        val grouped = DebtGrouping.group(listOf(
            summary(1, DebtSide.OWED_TO_ME, "USD", "-4"), summary(2, DebtSide.OWED_TO_ME, "SYP", "1000"),
        ), fx)

        assertEquals("+1,000 SYP", mapper.map(grouped).active.single().net.text)
    }

    @Test fun aCurrencyWithoutARateFallsBackToEachOwnCurrencyNetAndKeepsTheirSigns() {
        val noRate = FxSnapshot("SYP", emptyMap(), currencies)
        val grouped = DebtGrouping.group(listOf(
            summary(1, DebtSide.I_OWE, "USD", "50"), summary(2, DebtSide.OWED_TO_ME, "SYP", "9000"),
        ), noRate)

        val net = mapper.map(grouped).active.single().net

        assertEquals("+9,000 SYP · -50.00 USD", net.text)
        assertEquals(listOf(DebtTone.POSITIVE, DebtTone.NEGATIVE), net.parts.map { it.tone })
    }
}
