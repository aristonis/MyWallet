package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.DebtTimelineEntry
import org.aristonis.mywallet.domain.model.DeductionTiming
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction

/**
 * Lists the entries that touch a set of debts, newest first, with what each did to the debt. The
 * amounts are the same principal figures [DebtAmountsFromHistory] counts, so the history and the
 * overview never disagree; a repayment's interest is kept apart because it is not debt.
 */
object DebtTimeline {
    private val newestFirst = compareByDescending<DebtTimelineEntry> { it.entry.date }
        .thenByDescending { it.entry.id }
        .thenBy { it.debtId }

    fun build(debtIds: Set<Long>, history: List<Transaction>, inBase: (Money) -> Money?): List<DebtTimelineEntry> =
        build(debtIds, byDebt(history), inBase)

    /**
     * Groups the history once by the debts each entry changes, so a caller that needs many people's
     * timelines and many debts' amounts does not walk the whole history for each of them.
     */
    fun byDebt(history: List<Transaction>): Map<Long, List<Transaction>> {
        val index = HashMap<Long, MutableList<Transaction>>()
        history.forEach { entry ->
            effects(entry).map { it.debtId }.distinct().forEach { index.getOrPut(it) { ArrayList() }.add(entry) }
        }
        return index
    }

    fun build(debtIds: Set<Long>, index: Map<Long, List<Transaction>>, inBase: (Money) -> Money?): List<DebtTimelineEntry> {
        // An entry on two debts of one person sits in both buckets but must be read once.
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Transaction, Boolean>())
        return debtIds.flatMap { index[it].orEmpty() }.filter { seen.add(it) }
            .flatMap { entry -> effects(entry).filter { it.debtId in debtIds }.map { it.toEntry(entry, inBase) } }
            .sortedWith(newestFirst)
    }

    private class Effect(val debtId: Long, val amount: Money, val interest: Money? = null) {
        fun toEntry(entry: Transaction, inBase: (Money) -> Money?) =
            DebtTimelineEntry(entry, debtId, amount, inBase(amount), interest)
    }

    private fun effects(entry: Transaction): List<Effect> = when (entry) {
        is Transaction.Borrow -> listOf(Effect(entry.debtId, entry.amount))
        is Transaction.Lend -> listOf(Effect(entry.debtId, entry.amount))
        is Transaction.OwedBefore -> listOf(Effect(entry.debtId, entry.amount))
        is Transaction.CreditPurchase -> listOf(Effect(entry.debtId, entry.amount))
        is Transaction.EarnedUnpaid -> listOf(Effect(entry.debtId, entry.amount))
        is Transaction.Repayment -> listOf(Effect(entry.debtId, entry.principal, entry.interest))
        is Transaction.WriteOff -> listOf(Effect(entry.debtId, entry.amount))
        is Transaction.Expense ->
            if (entry.owedDebtId != null && entry.owed != null) listOf(Effect(entry.owedDebtId, entry.owed)) else emptyList()
        is Transaction.Income -> entry.deductions
            .filter { it.timing == DeductionTiming.LATER && it.debtId != null && it.amount.isPositive }
            .groupBy { it.debtId!! }
            .map { (debtId, lines) -> Effect(debtId, lines.map { it.amount }.reduce { a, b -> a + b }) }
        is Transaction.Refund, is Transaction.Transfer -> emptyList()
    }
}
