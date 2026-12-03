package org.aristonis.mywallet.domain.usecase

import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.service.ReportCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class ReportCategoriesTest {

    private fun usd(a: String) = Money.of(a, "USD")

    @Test
    fun aShareIsTheCategoryTotalOverTheSideTotalRoundedHalfUpToOneDecimal() {
        assertEquals(BigDecimal("33.3"), ReportCategories.shareOf(usd("1"), usd("3")))
        assertEquals(BigDecimal("66.7"), ReportCategories.shareOf(usd("2"), usd("3")))
        assertEquals(BigDecimal("12.5"), ReportCategories.shareOf(usd("1"), usd("8")))
        assertEquals(BigDecimal("0.1"), ReportCategories.shareOf(usd("0.5"), usd("1000")))
        assertEquals(BigDecimal("100.0"), ReportCategories.shareOf(usd("7"), usd("7")))
    }

    @Test
    fun threeEqualCategoriesEachShowOneThirdWithoutInventingAHundred() {
        val shares = List(3) { ReportCategories.shareOf(usd("10"), usd("30")) }

        assertEquals(List(3) { BigDecimal("33.3") }, shares)
    }

    @Test
    fun aSideThatDoesNotAddUpToAPositiveTotalHasNoShares() {
        assertNull(ReportCategories.shareOf(usd("5"), usd("0")))
        assertNull(ReportCategories.shareOf(usd("-5"), usd("-5")))
    }
}
