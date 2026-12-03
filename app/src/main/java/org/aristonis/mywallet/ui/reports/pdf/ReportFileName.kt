package org.aristonis.mywallet.ui.reports.pdf

import org.aristonis.mywallet.domain.model.DateRange
import java.time.YearMonth

/** The file name a report is saved or shared under; dates are ISO so names sort by time. */
object ReportFileName {
    private const val PREFIX = "mywallet-report"
    private const val EXTENSION = "pdf"

    fun of(range: DateRange): String {
        if (range.isAllTime) return "$PREFIX-all-time.$EXTENSION"
        val month = YearMonth.from(range.start)
        val isWholeMonth = range.start == month.atDay(1) && range.endInclusive == month.atEndOfMonth()
        val span = if (isWholeMonth) month.toString() else "${range.start}-to-${range.endInclusive}"
        return "$PREFIX-$span.$EXTENSION"
    }
}
