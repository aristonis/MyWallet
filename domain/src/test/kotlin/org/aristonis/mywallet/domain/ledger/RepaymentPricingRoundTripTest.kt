package org.aristonis.mywallet.domain.ledger

import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.domain.usecase.RepaymentPricing
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.Random

/**
 * Ties the reader's cross-currency check to the save pricing: whatever [RepaymentPricing] produces,
 * with or without interest, must read back unchanged.
 */
class RepaymentPricingRoundTripTest : DebtRecipeFixtures() {

    private val snapshot = FxSnapshot(
        "USD",
        mapOf(
            "SYP" to BigDecimal("0.00008"), "TND" to BigDecimal("0.32"),
            "JPY" to BigDecimal("0.0067"), "EUR" to BigDecimal("1.08370"),
        ),
        listOf(
            Currency("USD", "$", 2), Currency("SYP", "S", 0), Currency("TND", "T", 3),
            Currency("JPY", "Y", 0), Currency("EUR", "E", 2),
        ),
    )
    private val codes = snapshot.decimalPlaces.keys.toList()
    private val pricing = RepaymentPricing(snapshot, emptyMap())

    @Test
    fun everyPricedCrossCurrencyRepaymentReadsBackEqual() {
        val random = Random(SEED)
        var checked = 0
        repeat(CASES) { index ->
            val case = randomCase(random, index)
            val priced = try {
                pricing.price(case.principal, case.accountCode, case.typedAccountPrincipal, null, null)
            } catch (e: WalletException.AmountRoundsToZero) {
                return@repeat
            }
            assertRoundTrip(case.entry(index + 1L, priced.accountPrincipal, priced.pairRate))
            checked++
        }
        assertTrue("enough priced cases ($checked)", checked > CASES / 2)
    }

    private class Case(
        val side: DebtSide,
        val principal: Money,
        val accountCode: String,
        val typedAccountPrincipal: Money?,
        val interest: Money?,
    ) {
        fun entry(id: Long, accountPrincipal: Money, pairRate: BigDecimal?) = Transaction.Repayment(
            id = id, side = side, accountId = 1, debtId = 1,
            accountAmount = interest?.let { accountPrincipal + it } ?: accountPrincipal,
            principal = principal, interest = interest, interestCategoryId = interest?.let { 7L },
            interestRateToBase = interest?.let { BigDecimal.ONE }, pairRate = pairRate,
            date = java.time.LocalDate.of(2026, 5, 20),
        )
    }

    private fun randomCase(random: Random, index: Int): Case {
        val debtCode = codes[random.nextInt(codes.size)]
        val accountCode = codes.filter { it != debtCode }.let { it[random.nextInt(it.size)] }
        val principal = randomMoney(random, debtCode)
        val typed = if (index % 2 == 0) null else randomMoney(random, accountCode)
        val interest = if (random.nextBoolean()) randomMoney(random, accountCode) else null
        val side = if (random.nextBoolean()) DebtSide.I_OWE else DebtSide.OWED_TO_ME
        return Case(side, principal, accountCode, typed, interest)
    }

    private fun randomMoney(random: Random, code: String): Money {
        val places = snapshot.decimalPlaces.getValue(code)
        val digits = 1 + random.nextInt(MAX_DIGITS)
        val units = BigDecimal(java.math.BigInteger(digits * 3, random)).add(BigDecimal.ONE)
        return Money.of(units.movePointLeft(places), code)
    }

    private companion object {
        const val SEED = 20261203L
        const val CASES = 2000
        const val MAX_DIGITS = 4
    }
}
