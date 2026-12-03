package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.DebtsByPerson
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class DebtGroupingTest {
    private val fx = FxSnapshot(
        "USD", mapOf("EUR" to BigDecimal("1.25")),
        listOf(Currency("USD", "$", 2), Currency("EUR", "€", 2), Currency("SYP", "S", 0)),
    )

    private fun summary(
        id: Long, name: String, side: DebtSide, code: String, remaining: String,
        state: DebtState? = null,
    ): DebtSummary {
        val money = Money.of(remaining, code)
        val resolved = state ?: if (money.isZero) DebtState.SETTLED else DebtState.OPEN
        return DebtSummary(Debt(id, name, side, code), money, resolved)
    }

    private fun group(vararg s: DebtSummary, snapshot: FxSnapshot = fx, order: Comparator<String> = String.CASE_INSENSITIVE_ORDER): DebtsByPerson =
        DebtGrouping.group(s.toList(), snapshot, order)

    private fun usd(v: String) = Money.of(v, "USD")

    @Test fun onePersonWithTwoCurrenciesIsOneGroupWithTwoLines() {
        val result = group(
            summary(1, "Ali", DebtSide.OWED_TO_ME, "USD", "100"),
            summary(2, "Ali", DebtSide.I_OWE, "SYP", "500000"),
        )
        val person = result.active.single()
        assertEquals(listOf("SYP", "USD"), person.lines.map { it.currencyCode })
        assertEquals(Money.of("500000", "SYP"), person.lines[0].iOwe!!.remaining)
        assertNull(person.lines[0].owedToMe)
        assertEquals(Money.of("100", "USD"), person.lines[1].owedToMe!!.remaining)
        assertNull(person.lines[1].iOwe)
    }

    @Test fun bothSidesInOneCurrencyShareOneLineWithNegativeNet() {
        val line = group(
            summary(1, "Ali", DebtSide.OWED_TO_ME, "USD", "50"),
            summary(2, "Ali", DebtSide.I_OWE, "USD", "80"),
        ).active.single().lines.single()
        assertEquals(usd("-30"), line.net)
        assertEquals(usd("-30"), line.netInBase)
        assertEquals(usd("50"), line.owedToMeInBase)
        assertEquals(usd("80"), line.iOweInBase)
    }

    @Test fun nameVariantsFormOneGroupNamedAfterTheOldestDebt() {
        val result = group(
            summary(3, "ALI", DebtSide.OWED_TO_ME, "EUR", "1"),
            summary(2, " ali ", DebtSide.I_OWE, "USD", "1"),
            summary(1, "Ali", DebtSide.OWED_TO_ME, "USD", "1"),
        )
        assertEquals(1, result.active.size)
        assertEquals("Ali", result.active.single().name)
    }

    @Test fun currencyWithoutRateKeepsAmountsButLeavesTotalsAndReportsMissing() {
        val result = group(
            summary(1, "Ali", DebtSide.I_OWE, "SYP", "500000"),
            summary(2, "Ali", DebtSide.OWED_TO_ME, "USD", "100"),
        )
        val person = result.active.single()
        val syp = person.lines.first { it.currencyCode == "SYP" }
        assertEquals(Money.of("-500000", "SYP"), syp.net)
        assertNull(syp.iOweInBase)
        assertNull(syp.owedToMeInBase)
        assertNull(syp.netInBase)
        assertEquals(usd("100"), person.totals.owedToMe)
        assertEquals(usd("0"), person.totals.iOwe)
        assertEquals(usd("100"), person.totals.net)
        assertEquals(setOf("SYP"), person.totals.missingRates)
        assertEquals(usd("100"), result.totals.net)
        assertEquals(setOf("SYP"), result.totals.missingRates)
    }

    @Test fun settledCurrencyWithoutRateIsNotMissing() {
        val result = group(
            summary(1, "Ali", DebtSide.I_OWE, "SYP", "0"),
            summary(2, "Ali", DebtSide.OWED_TO_ME, "USD", "5"),
        )
        assertTrue(result.totals.missingRates.isEmpty())
        assertTrue(result.active.single().totals.missingRates.isEmpty())
    }

    @Test fun baseCurrencyDebtConvertsToItselfAndCounts() {
        val result = group(summary(1, "Ali", DebtSide.OWED_TO_ME, "USD", "42.50"))
        val line = result.active.single().lines.single()
        assertEquals(usd("42.50"), line.owedToMeInBase)
        assertEquals(usd("0"), line.iOweInBase)
        assertEquals(usd("42.50"), result.totals.owedToMe)
        assertEquals(usd("42.50"), result.totals.net)
    }

    @Test fun convertedValuesUseTheRate() {
        val line = group(summary(1, "Ali", DebtSide.OWED_TO_ME, "EUR", "10")).active.single().lines.single()
        assertEquals(usd("12.50"), line.owedToMeInBase)
        assertEquals(usd("12.50"), line.netInBase)
    }

    @Test fun negativeRemainingStaysVisibleButContributesNothing() {
        val result = group(
            summary(1, "Ali", DebtSide.I_OWE, "USD", "-7"),
            summary(2, "Ali", DebtSide.OWED_TO_ME, "USD", "20"),
            summary(3, "Bob", DebtSide.I_OWE, "SYP", "-9"),
        )
        val ali = result.active.first { it.name == "Ali" }
        val line = ali.lines.single()
        assertEquals(usd("-7"), line.iOwe!!.remaining)
        assertEquals(usd("20"), line.net)
        assertEquals(usd("0"), line.iOweInBase)
        assertEquals(usd("20"), ali.totals.net)
        assertEquals(usd("20"), result.totals.net)
        assertTrue(result.totals.missingRates.isEmpty())
    }

    @Test fun personWithEveryDebtSettledGoesToTheSettledList() {
        val result = group(
            summary(1, "Ali", DebtSide.I_OWE, "USD", "0"),
            summary(2, "Ali", DebtSide.OWED_TO_ME, "EUR", "0"),
            summary(3, "Bob", DebtSide.I_OWE, "USD", "5"),
        )
        assertEquals(listOf("Ali"), result.settled.map { it.name })
        assertTrue(result.settled.single().isSettled)
        assertEquals(listOf("Bob"), result.active.map { it.name })
    }

    @Test fun settledLineInsideAnActivePersonStaysInTheGroup() {
        val person = group(
            summary(1, "Ali", DebtSide.I_OWE, "USD", "0"),
            summary(2, "Ali", DebtSide.OWED_TO_ME, "EUR", "5"),
        ).active.single()
        assertEquals(listOf("EUR", "USD"), person.lines.map { it.currencyCode })
        assertEquals(false, person.isSettled)
    }

    @Test fun peopleAreSortedByTheComparatorAndStayStableOnEqualNames() {
        val byLength = Comparator<String> { a, b -> a.length.compareTo(b.length) }
        val result = group(
            summary(5, "Zed", DebtSide.I_OWE, "USD", "1"),
            summary(4, "Yan", DebtSide.I_OWE, "USD", "1"),
            summary(3, "Maximilian", DebtSide.I_OWE, "USD", "1"),
            summary(2, "Al", DebtSide.I_OWE, "USD", "1"),
            order = byLength,
        )
        assertEquals(listOf("Al", "Yan", "Zed", "Maximilian"), result.active.map { it.name })
    }

    @Test fun equalNamesAreOrderedByKeyThenSmallestDebtId() {
        val constant = Comparator<String> { _, _ -> 0 }
        val result = group(
            summary(9, "bob", DebtSide.I_OWE, "USD", "1"),
            summary(8, "alice", DebtSide.I_OWE, "USD", "1"),
            summary(7, "Carl", DebtSide.I_OWE, "USD", "1"),
            order = constant,
        )
        assertEquals(listOf("alice", "bob", "Carl"), result.active.map { it.name })
    }

    @Test fun screenTotalsAreTheSumOfPersonTotalsAcrossActiveAndSettled() {
        val result = group(
            summary(1, "Ali", DebtSide.OWED_TO_ME, "EUR", "10"),
            summary(2, "Bob", DebtSide.I_OWE, "USD", "4"),
            summary(3, "Cy", DebtSide.I_OWE, "SYP", "9"),
            summary(4, "Dee", DebtSide.I_OWE, "USD", "0"),
        )
        val people = result.active + result.settled
        assertEquals(people.fold(usd("0")) { s, p -> s + p.totals.owedToMe }, result.totals.owedToMe)
        assertEquals(people.fold(usd("0")) { s, p -> s + p.totals.iOwe }, result.totals.iOwe)
        assertEquals(usd("12.50"), result.totals.owedToMe)
        assertEquals(usd("4"), result.totals.iOwe)
        assertEquals(usd("8.50"), result.totals.net)
        assertEquals(setOf("SYP"), result.totals.missingRates)
    }

    @Test fun conversionIsPerDebtThenSummedNotPerSum() {
        // 0.004 EUR at 1.25 is 0.005 -> 0.01 each; two of them are 0.02, whereas converting 0.008 gives 0.01.
        val snapshot = FxSnapshot(
            "USD", mapOf("EUR" to BigDecimal("1.25")),
            listOf(Currency("USD", "$", 2), Currency("EUR", "€", 3)),
        )
        val result = group(
            summary(1, "Ali", DebtSide.OWED_TO_ME, "EUR", "0.004"),
            summary(2, "Bob", DebtSide.OWED_TO_ME, "EUR", "0.004"),
            snapshot = snapshot,
        )
        assertEquals(usd("0.02"), result.totals.owedToMe)
    }

    @Test(expected = IllegalArgumentException::class)
    fun twoDebtsOnTheSameSideAndCurrencyFailLoudly() {
        group(
            summary(1, "Ali", DebtSide.I_OWE, "USD", "1"),
            summary(2, "ali", DebtSide.I_OWE, "USD", "2"),
        )
    }
}
