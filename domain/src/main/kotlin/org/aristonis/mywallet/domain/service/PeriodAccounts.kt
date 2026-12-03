package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.AccountBalance
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.ReportAccount
import org.aristonis.mywallet.domain.model.ReportAccounts
import org.aristonis.mywallet.domain.port.DatedAccountLeg
import java.time.LocalDate

/**
 * The accounts section of a period report, from today's balances and the legs dated after the
 * period's day before. A balance on a day is today's balance minus the account legs dated after that
 * day, the same restatement the net worth series uses, so a future-dated entry is taken away too.
 *
 * Listed: every non-archived account, and an archived one that held something at either edge or
 * moved in the period. All time has no start and cannot see movement, so an archived account is
 * listed there only when it holds something now.
 *
 * Totals follow Home ([HomeSummaryMath]): a non-archived account counts, and a card below zero counts
 * as the negative it is, archived or not; an archived account that is not an owing card does not. An
 * account with a balance at neither edge adds nothing, so it never puts a currency in the missing list.
 */
object PeriodAccounts {

    fun build(
        balances: List<AccountBalance>,
        legs: List<DatedAccountLeg>,
        range: DateRange,
        snapshot: FxSnapshot,
    ): ReportAccounts {
        val byAccount = legs.groupBy { it.accountId }
        val converter = CurrencyConverter(snapshot.baseCurrencyCode, snapshot.ratesToBase, snapshot.decimalPlaces)
        val edges = balances.map { Edges(it, startOf(it, byAccount, range), endOf(it, byAccount, range)) }
        val listed = edges.filter { it.isListed(byAccount[it.row.account.id].orEmpty(), range) }
            .sortedBy { it.row.account.archived }
        val base = snapshot.baseCurrencyCode
        val missing = listed.flatMap { listOfNotNull(it.counted(it.start), it.counted(it.end)) }
            .filter { !it.isZero && !snapshot.hasRateFor(it.currencyCode) }
            .map { it.currencyCode }.toSortedSet().toList()
        fun total(pick: (Edges) -> Money?): Money = listed.mapNotNull(pick)
            .filter { snapshot.hasRateFor(it.currencyCode) }
            .fold(Money.zero(base)) { sum, m -> sum + converter.convert(m, base) }
        return ReportAccounts(
            rows = listed.map { edge ->
                val inBase = edge.end.takeIf { snapshot.hasRateFor(it.currencyCode) }?.let { converter.convert(it, base) }
                ReportAccount(edge.row.account, edge.start, edge.end, inBase, edge.isCounted)
            },
            startTotal = if (range.isAllTime) null else total { it.counted(it.start) },
            endTotal = total { it.counted(it.end) },
            missingRates = missing,
        )
    }

    private fun startOf(row: AccountBalance, byAccount: Map<Long, List<DatedAccountLeg>>, range: DateRange): Money? =
        if (range.isAllTime) null else balanceOn(row.balance, byAccount[row.account.id].orEmpty(), range.start.minusDays(1))

    private fun endOf(row: AccountBalance, byAccount: Map<Long, List<DatedAccountLeg>>, range: DateRange): Money =
        balanceOn(row.balance, byAccount[row.account.id].orEmpty(), range.endInclusive)

    private fun balanceOn(current: Money, legs: List<DatedAccountLeg>, day: LocalDate): Money =
        legs.filter { it.date.isAfter(day) }.fold(current) { balance, leg -> balance - leg.amount }

    /** One account's balances at the two edges. */
    private class Edges(val row: AccountBalance, val start: Money?, val end: Money) {
        val hasBalance: Boolean get() = !end.isZero || start?.isZero == false

        /** Whether either edge enters the totals. */
        val isCounted: Boolean get() = counted(start) != null || counted(end) != null

        /** [edge] when Home would count it: an open account, or a card that is owed at that edge. */
        fun counted(edge: Money?): Money? =
            edge?.takeIf { !row.account.archived || (row.credit != null && it.isNegative) }

        fun isListed(legs: List<DatedAccountLeg>, range: DateRange): Boolean =
            !row.account.archived || hasBalance || legs.any { it.date in range }
    }
}
