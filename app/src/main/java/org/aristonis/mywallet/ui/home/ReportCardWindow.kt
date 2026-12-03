package org.aristonis.mywallet.ui.home

import android.content.Context
import androidx.core.content.edit
import org.aristonis.mywallet.domain.model.DateRange
import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth

/** Which month Home's report card offers, and the dates it covers. */
object ReportCardWindow {
    /** The card is offered on the first this-many days of a month. */
    const val LAST_DAY_OFFERED = 7

    /** The month before [today]'s while [today] is early in its month; null from the eighth day on. */
    fun monthFor(today: LocalDate): YearMonth? =
        if (today.dayOfMonth <= LAST_DAY_OFFERED) YearMonth.from(today).minusMonths(1) else null

    fun rangeOf(month: YearMonth): DateRange = DateRange(month.atDay(1), month.atEndOfMonth())
}

/**
 * Which month's report card the user closed. It is screen state, not wallet data, so it lives in the
 * app's own preferences and stays out of the backup.
 */
interface ReportCardPreferences {
    fun dismissedMonth(): YearMonth?
    fun dismiss(month: YearMonth)
}

/** Keeps the dismissed month as `2026-03` in the app's private preferences file. */
class SharedPreferencesReportCardPreferences(context: Context) : ReportCardPreferences {
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun dismissedMonth(): YearMonth? =
        preferences.getString(KEY, null)?.let { stored ->
            try {
                YearMonth.parse(stored)
            } catch (_: DateTimeException) {
                // An unreadable value only means the card shows again; it holds nothing worth failing over.
                null
            }
        }

    override fun dismiss(month: YearMonth) = preferences.edit { putString(KEY, month.toString()) }

    private companion object {
        const val FILE = "report_card"
        const val KEY = "dismissed_month"
    }
}
