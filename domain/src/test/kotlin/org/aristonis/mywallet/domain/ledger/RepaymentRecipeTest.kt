package org.aristonis.mywallet.domain.ledger

import org.aristonis.mywallet.domain.model.DebtSide.I_OWE
import org.aristonis.mywallet.domain.model.DebtSide.OWED_TO_ME
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.domain.service.CurrencyConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode

/** Repayments as stored legs: what each side writes, what the reader refuses, and the examples. */
class RepaymentRecipeTest : DebtRecipeFixtures() {

    @Test
    fun repaymentPayingTakesMoneyOutShrinksTheDebtAndBooksInterestPaid() {
        val parts = repaymentPaying.toParts()

        assertEquals(EntryHeader(6, "REPAYMENT", day, null, pairRate = null), parts.header)
        assertEquals(
            listOf(
                account(1, usd("-450")),
                debt(10, I_OWE, usd("-400")),
                category(LegRole.INTEREST_PAID, 7, null, usd("50"), BigDecimal.ONE),
            ),
            parts.legs,
        )
        assertRoundTrip(repaymentPaying)
    }

    @Test
    fun repaymentReceivingTakesMoneyInShrinksTheDebtAndBooksInterestReceived() {
        val parts = repaymentReceiving.toParts()

        assertEquals(
            listOf(
                account(1, usd("450")),
                debt(11, OWED_TO_ME, usd("-400")),
                category(LegRole.INTEREST_RECEIVED, 8, 9, usd("50"), BigDecimal.ONE),
            ),
            parts.legs,
        )
        assertRoundTrip(repaymentReceiving)
    }

    @Test
    fun aRepaymentOfInterestOnlyStillWritesTheDebtLegOfZero() {
        val entry = repaymentPaying.copy(id = 11, accountAmount = usd("50"), principal = usd("0"))

        val parts = entry.toParts()

        assertEquals(
            listOf(
                account(1, usd("-50")),
                debt(10, I_OWE, usd("0")),
                category(LegRole.INTEREST_PAID, 7, null, usd("50"), BigDecimal.ONE),
            ),
            parts.legs,
        )
        assertRoundTrip(entry)
    }

    @Test
    fun aRepaymentWithoutInterestWritesNoInterestLeg() {
        val entry = Transaction.Repayment(
            id = 12, side = OWED_TO_ME, accountId = 1, debtId = 11, accountAmount = usd("400"), principal = usd("400"), date = day,
        )

        val parts = entry.toParts()

        assertEquals(listOf(account(1, usd("400")), debt(11, OWED_TO_ME, usd("-400"))), parts.legs)
        assertRoundTrip(entry)
    }

    @Test
    fun aCrossCurrencyRepaymentKeepsThePairRateOnTheHeaderAndEachLegInItsOwnCurrency() {
        val parts = repaymentCrossCurrency.toParts()

        assertEquals(BigDecimal("0.0001"), parts.header.pairRate)
        assertEquals(
            listOf(
                account(2, syp("-1300000")),
                debt(10, I_OWE, usd("-125")),
                category(LegRole.INTEREST_PAID, 7, null, syp("50000"), BigDecimal("0.00008")),
            ),
            parts.legs,
        )
        assertRoundTrip(repaymentCrossCurrency)
    }

    @Test
    fun aRepaymentWhoseInterestRoleDoesNotMatchItsSideIsUnreadable() {
        assertUnreadable(withRole(repaymentPaying.toParts(), LegRole.INTEREST_PAID, LegRole.INTEREST_RECEIVED))
        assertUnreadable(withRole(repaymentReceiving.toParts(), LegRole.INTEREST_RECEIVED, LegRole.INTEREST_PAID))
    }

    @Test
    fun aSameCurrencyRepaymentWhosePartsDoNotAddUpIsUnreadable() {
        val parts = repaymentPaying.toParts()
        val tooMuchInterest = parts.copy(
            legs = parts.legs.map { if (it.role == LegRole.INTEREST_PAID) it.copy(amount = usd("60")) else it },
        )
        assertUnreadable(tooMuchInterest)
    }

    @Test
    fun aSameCurrencyRepaymentWithoutInterestWhosePrincipalDiffersFromTheAccountLegIsUnreadable() {
        val entry = Transaction.Repayment(
            id = 12, side = I_OWE, accountId = 1, debtId = 10, accountAmount = usd("400"), principal = usd("400"), date = day,
        )
        val parts = entry.toParts()
        assertUnreadable(
            parts.copy(legs = parts.legs.map { if (it.role == LegRole.DEBT) it.copy(amount = usd("-350")) else it }),
        )
    }

    @Test
    fun aPairRateOnASameCurrencyRepaymentIsUnreadable() {
        val parts = repaymentPaying.toParts()
        assertUnreadable(parts.copy(header = parts.header.copy(pairRate = BigDecimal.ONE)))
    }

    @Test
    fun aCrossCurrencyRepaymentNeedsItsPairRate() {
        val parts = repaymentCrossCurrency.toParts()
        assertUnreadable(parts.copy(header = parts.header.copy(pairRate = null)))
        assertUnreadable(parts.copy(header = parts.header.copy(pairRate = BigDecimal.ZERO)))
    }

    @Test
    fun aRoundedFullPayoffWhoseConversionIsOffByLessThanOneAccountUnitReads() {
        // 100.00 USD at 0.00007 is 1,428,571.43 SYP, which the save rounds to a whole SYP.
        val payTheRest = repaymentCrossCurrency.copy(
            accountAmount = syp("1478571"), principal = usd("100.00"), pairRate = BigDecimal("0.00007"),
        )

        assertRoundTrip(payTheRest)
    }

    @Test
    fun aCrossCurrencyRepaymentWhoseAccountAmountDoesNotMatchItsPrincipalAtTheRateIsUnreadable() {
        val parts = repaymentCrossCurrency.copy(principal = usd("125.03")).toParts()

        assertUnreadable(parts)
    }

    @Test
    fun aCrossCurrencyRepaymentWithoutInterestPricedByConversionReadsWhenTheRateDoesNotDivideEvenly() {
        val rate = BigDecimal("0.000076923")
        val principal = usd("100.00")
        val account = principal.amount.divide(rate, 0, RoundingMode.HALF_UP)
        val entry = repaymentCrossCurrency.copy(
            accountAmount = Money.of(account, "SYP"), principal = principal, interest = null,
            interestCategoryId = null, interestRateToBase = null, pairRate = rate,
        )

        assertRoundTrip(entry)
    }

    @Test
    fun aCrossCurrencyRepaymentWithTypedLargeAmountsAndADerivedRateReads() {
        val account = syp("9876543210")
        val principal = usd("759734.09")
        val rate = principal.amount.divide(account.amount, CurrencyConverter.RATE_SCALE, RoundingMode.HALF_UP)
        val entry = repaymentCrossCurrency.copy(
            accountAmount = account, principal = principal, interest = null,
            interestCategoryId = null, interestRateToBase = null, pairRate = rate,
        )

        assertRoundTrip(entry)
    }

    @Test
    fun typedAmountsWithExtraDigitsOnBothSidesRead() {
        val account = syp("9876543210.123")
        val principal = usd("759734.091234")
        val rate = principal.amount.divide(account.amount, CurrencyConverter.RATE_SCALE, RoundingMode.HALF_UP)
        val entry = repaymentCrossCurrency.copy(
            accountAmount = account, principal = principal, interest = null,
            interestCategoryId = null, interestRateToBase = null, pairRate = rate,
        )

        assertRoundTrip(entry)
    }

    @Test
    fun amountsStoredWithTrailingZerosBeyondTheCurrencyDecimalsRead() {
        val entry = repaymentCrossCurrency.copy(
            accountAmount = syp("1300000.000"), principal = usd("125.000000"), interest = syp("50000.000"),
        )

        assertRoundTrip(entry)
    }

    @Test
    fun aCrossCurrencyRepaymentOfInterestOnlyReads() {
        val entry = repaymentCrossCurrency.copy(accountAmount = syp("50000"), principal = usd("0.00"))

        assertRoundTrip(entry)
    }

    @Test
    fun aCrossCurrencyPayingRepaymentWhoseInterestLegWasLostIsUnreadable() {
        val example = examples().single { it.id == 5L }

        assertRoundTrip(example)
        assertUnreadable(withoutInterestLeg(example.toParts()))
    }

    @Test
    fun aCrossCurrencyCollectingRepaymentWhoseInterestLegWasLostIsUnreadable() {
        val example = examples().single { it.id == 6L }

        assertRoundTrip(example)
        assertUnreadable(withoutInterestLeg(example.toParts()))
    }

    @Test
    fun aCrossCurrencyRepaymentWhoseInterestChangedByAMinorUnitOrMoreIsUnreadable() {
        val parts = repaymentCrossCurrency.toParts()

        listOf("50001", "49999", "60000", "1").forEach { changed ->
            assertUnreadable(
                parts.copy(legs = parts.legs.map { if (it.role == LegRole.INTEREST_PAID) it.copy(amount = syp(changed)) else it }),
            )
        }
    }

    private fun withoutInterestLeg(parts: EntryParts) = parts.copy(
        legs = parts.legs.filter { it.role != LegRole.INTEREST_PAID && it.role != LegRole.INTEREST_RECEIVED },
    )

    @Test
    fun aRepaymentWhoseDebtLegGrowsOrWhoseAccountLegPointsTheWrongWayIsUnreadable() {
        val parts = repaymentPaying.toParts()
        assertUnreadable(parts.copy(legs = parts.legs.map { if (it.role == LegRole.DEBT) it.copy(amount = usd("400")) else it }))
        assertUnreadable(parts.copy(legs = parts.legs.map { if (it.role == LegRole.ACCOUNT) it.copy(amount = usd("450")) else it }))
    }

    @Test
    fun aRepaymentWhoseDebtSideFlipsAgainstItsAccountSignIsUnreadable() {
        assertUnreadable(withDebtSide(repaymentPaying.toParts(), OWED_TO_ME))
        assertUnreadable(withDebtSide(repaymentReceiving.toParts(), I_OWE))
    }

    @Test
    fun aRepaymentThatMovesNothingIsUnreadable() {
        // A zero debt leg and no interest leg: the save never writes this, so a stored one is damaged.
        val parts = repaymentCrossCurrency.toParts()
        val nothingMoved = parts.copy(
            legs = parts.legs
                .filter { it.role != LegRole.INTEREST_PAID }
                .map { if (it.role == LegRole.DEBT) it.copy(amount = usd("0")) else it },
        )

        assertUnreadable(nothingMoved)
    }

    @Test
    fun aRepaymentWithBothInterestRolesIsUnreadable() {
        val parts = repaymentPaying.toParts()
        val interest = parts.legs.single { it.role == LegRole.INTEREST_PAID }
        val both = parts.copy(legs = parts.legs + interest.copy(role = LegRole.INTEREST_RECEIVED))

        assertUnreadable(both)
    }

    @Test
    fun aRepaymentWhoseInterestIsInAnotherCurrencyThanItsAccountIsUnreadable() {
        val parts = repaymentPaying.toParts()
        val otherCurrency = parts.copy(
            legs = parts.legs.map { if (it.role == LegRole.INTEREST_PAID) it.copy(amount = syp("50")) else it },
        )

        assertUnreadable(otherCurrency)
    }

    @Test
    fun theExamplesIncludeACollectedCrossCurrencyRepaymentThatRoundTrips() {
        val repayments = examples()

        val collected = repayments.filter { it.side == OWED_TO_ME && it.pairRate != null }

        assertTrue("collected cross-currency example", collected.isNotEmpty())
        collected.forEach { assertRoundTrip(it) }
    }

    @Test
    fun everyRepaymentExampleRoundTrips() {
        examples().forEach { assertRoundTrip(it) }
    }

    @Test
    fun theRepaymentExamplesCoverBothSidesAndEveryShape() {
        val repayments = examples()

        assertEquals(setOf(I_OWE, OWED_TO_ME), repayments.map { it.side }.toSet())
        assertTrue("interest only", repayments.any { it.principal.isZero })
        assertTrue("no interest", repayments.any { it.interest == null })
        assertTrue("cross currency", repayments.any { it.pairRate != null })
    }

    @Suppress("UNCHECKED_CAST")
    private fun examples(): List<Transaction.Repayment> =
        (EntryRecipes.forKind("REPAYMENT")!! as EntryRecipe<Transaction>).examples().map { it as Transaction.Repayment }
}
