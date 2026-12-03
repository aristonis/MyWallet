package org.aristonis.mywallet.ui.reports.pdf

import android.content.Context
import android.content.res.Resources
import android.text.TextUtils
import android.view.View
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.aristonis.mywallet.R
import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.di.DefaultDispatcher
import org.aristonis.mywallet.domain.model.PeriodReport
import org.aristonis.mywallet.domain.port.CurrencyRepository
import org.aristonis.mywallet.ui.format.AppLocale
import org.aristonis.mywallet.ui.format.display
import java.io.OutputStream
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

/**
 * The one entry point for turning a [PeriodReport] into a PDF: save to a chosen document and share
 * both call [write] with the stream they own, and this class never closes it. Amounts are formatted
 * with the stored decimals of each currency, and the page mirrors when the app language is Arabic.
 */
class PeriodReportPdfWriter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val formatter: MoneyFormatter,
    private val currencies: CurrencyRepository,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    suspend fun write(report: PeriodReport, output: OutputStream) {
        val known = currencies.observeAll().first()
        withContext(dispatcher) {
            val locale = AppLocale.current()
            val strings = strings(context.resources, locale)
            val blocks = ReportDocument.build(report, strings) { formatter.display(it, known) }
            val isRtl = TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
            val pageTemplate = context.resources.getString(R.string.report_pdf_page)
            val pageLabel = { page: Int, pages: Int -> ReportPageLabel.of(pageTemplate, locale, page, pages) }
            PdfReportRenderer(isRtl, pageLabel).render(blocks, output)
        }
    }

    companion object {
        private const val SHARE_DECIMALS = 1
        private const val PERCENT_SIGN = "%"

        /** Resolves every word and format of the report for [locale] from [resources]. */
        fun strings(resources: Resources, locale: Locale): ReportStrings {
            val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            val numbers = NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = SHARE_DECIMALS
                maximumFractionDigits = SHARE_DECIMALS
            }
            fun text(id: Int) = resources.getString(id)
            return ReportStrings(
                title = text(R.string.report_pdf_title),
                period = text(R.string.report_pdf_period),
                baseCurrency = text(R.string.field_base_currency),
                madeOn = text(R.string.report_pdf_made_on),
                summary = text(R.string.report_pdf_summary),
                income = text(R.string.reports_income),
                expense = text(R.string.reports_expenses),
                net = text(R.string.reports_net),
                expenseByCategory = text(R.string.reports_spending_by_category),
                incomeByCategory = text(R.string.reports_income_by_category),
                accounts = text(R.string.home_accounts),
                account = text(R.string.report_pdf_account),
                atStart = text(R.string.report_pdf_at_start),
                atEnd = text(R.string.report_pdf_at_end),
                debts = text(R.string.report_pdf_debts),
                owedToMe = text(R.string.debts_owed_to_me),
                iOwe = text(R.string.debts_i_owe),
                allTime = text(R.string.period_all_time),
                missing = text(R.string.value_missing),
                noSubCategory = text(R.string.category_no_sub_category),
                uncategorized = text(R.string.category_uncategorized),
                note = text(R.string.report_pdf_note),
                archivedNotCounted = text(R.string.report_pdf_archived_not_counted),
                totalIn = { resources.getString(R.string.report_pdf_total_in, it) },
                atEndIn = { resources.getString(R.string.report_pdf_at_end_in, it) },
                notIncluded = { resources.getString(R.string.debts_not_included, it) },
                periodRange = { from, to -> resources.getString(R.string.report_pdf_period_range, from, to) },
                date = { dates.format(it) },
                percent = { numbers.format(it) + PERCENT_SIGN },
            )
        }
    }
}
