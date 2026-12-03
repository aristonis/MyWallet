package org.aristonis.mywallet.ui.home

import org.aristonis.mywallet.domain.model.DateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ReportCardWindowTest {
    @Test
    fun theFirstSevenDaysOfAMonthOfferThePreviousMonth() {
        assertEquals(YearMonth.of(2026, 3), ReportCardWindow.monthFor(LocalDate.of(2026, 4, 1)))
        assertEquals(YearMonth.of(2026, 3), ReportCardWindow.monthFor(LocalDate.of(2026, 4, 7)))
    }

    @Test
    fun fromTheEighthDayNothingIsOffered() {
        assertNull(ReportCardWindow.monthFor(LocalDate.of(2026, 4, 8)))
        assertNull(ReportCardWindow.monthFor(LocalDate.of(2026, 4, 30)))
    }

    @Test
    fun januaryOffersDecemberOfTheYearBefore() {
        assertEquals(YearMonth.of(2025, 12), ReportCardWindow.monthFor(LocalDate.of(2026, 1, 3)))
    }

    @Test
    fun theRangeCoversTheWholeMonthIncludingLeapDay() {
        assertEquals(
            DateRange(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29)),
            ReportCardWindow.rangeOf(YearMonth.of(2028, 2)),
        )
    }
}
