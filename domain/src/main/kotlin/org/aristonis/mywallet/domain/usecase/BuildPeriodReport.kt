package org.aristonis.mywallet.domain.usecase

import kotlinx.coroutines.flow.first
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.PeriodReport
import org.aristonis.mywallet.domain.port.CategoryRepository
import org.aristonis.mywallet.domain.port.DatedLegs
import org.aristonis.mywallet.domain.port.DebtRepository
import org.aristonis.mywallet.domain.port.FxRepository
import org.aristonis.mywallet.domain.port.LedgerQueries
import org.aristonis.mywallet.domain.port.NetWorthLegReader
import org.aristonis.mywallet.domain.service.PeriodAccounts
import org.aristonis.mywallet.domain.service.PeriodDebts
import org.aristonis.mywallet.domain.service.ReportCategories
import java.time.LocalDate

/**
 * Builds the one-shot report for a Tracking window: the Tracking figures, the categories with their
 * shares, the accounts at both edges of the period and the debts at its end.
 *
 * The summary and categories come from the same breakdown Tracking shows, so they always agree with
 * the screen; a missing rate there fails the report with [WalletException.MissingRate], as the CSV
 * export does, rather than printing a partial report. Balances and debts are restated from today's
 * records (see [PeriodAccounts] and [PeriodDebts]) and converted at today's rates.
 *
 * The legs dated after the period's start are read without the chart cap: a report is a single
 * action, so it reads everything it needs rather than refusing a long history. A read that still
 * reports more than the bound fails instead of restating from part of the legs. All time has no start
 * to restate to and nothing dated after its end, so it reads no legs.
 */
class BuildPeriodReport(
    private val breakdown: ComputeCategoryBreakdown,
    private val balances: GetAccountBalances,
    private val ledger: LedgerQueries,
    private val legs: NetWorthLegReader,
    private val debts: DebtRepository,
    private val categories: CategoryRepository,
    private val fx: FxRepository,
    private val today: () -> LocalDate,
) {
    suspend operator fun invoke(range: DateRange): PeriodReport {
        val madeOn = today()
        val snapshot = fx.currentFx()
        val resolved = when (val result = breakdown(range).first()) {
            is CategoryBreakdownResult.MissingRate -> throw WalletException.MissingRate(result.currencyCode)
            is CategoryBreakdownResult.Resolved -> result.breakdown
        }
        val names = categories.observeAll().first().associateBy { it.id }
        val later = laterLegs(range)
        val summary = resolved.summary
        return PeriodReport(
            range = range,
            madeOn = madeOn,
            baseCurrencyCode = resolved.baseCurrencyCode,
            summary = summary,
            expense = ReportCategories.build(resolved.expense, names, summary.expense),
            income = ReportCategories.build(resolved.income, names, summary.income),
            accounts = PeriodAccounts.build(balances().first(), later.account, range, snapshot),
            debts = PeriodDebts.build(
                debts.observeAll().first(), ledger.observeDebtLegs().first(), later.debt, range.endInclusive, snapshot,
            ),
        )
    }

    private suspend fun laterLegs(range: DateRange): DatedLegs {
        if (range.isAllTime) return DatedLegs(emptyList(), emptyList(), overLimit = false)
        val read = legs.observeLegsAfter(range.start.minusDays(1), UNBOUNDED_LEGS).first()
        check(!read.overLimit) { "too many entries after ${range.start} to build the report" }
        return read
    }

    private companion object {
        /** One less than Int.MAX_VALUE, because the reader asks for one row more than the limit. */
        const val UNBOUNDED_LEGS = Int.MAX_VALUE - 1
    }
}
