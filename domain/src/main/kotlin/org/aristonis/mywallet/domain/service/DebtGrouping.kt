package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.DebtAmounts
import org.aristonis.mywallet.domain.model.DebtFigures
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.DebtTotalsInBase
import org.aristonis.mywallet.domain.model.DebtsByPerson
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.NameKey
import org.aristonis.mywallet.domain.model.PersonDebtLine
import org.aristonis.mywallet.domain.model.PersonDebts
import org.aristonis.mywallet.domain.model.Transaction

/**
 * Groups debts by person for the Debts screen. The per-currency amounts on each line are the
 * record; the base-currency values are a view built the way Home builds its totals: each positive
 * balance is converted on its own and the rounded results are summed. Overpaid (negative) balances
 * stay visible on their line but add nothing to a net or a total.
 */
object DebtGrouping {
    fun group(
        summaries: List<DebtSummary>,
        snapshot: FxSnapshot,
        nameOrder: Comparator<String> = String.CASE_INSENSITIVE_ORDER,
        history: List<Transaction> = emptyList(),
        unreadableDebtIds: Set<Long> = emptySet(),
    ): DebtsByPerson {
        val converter = CurrencyConverter(snapshot.baseCurrencyCode, snapshot.ratesToBase, snapshot.decimalPlaces)
        val index = DebtTimeline.byDebt(history)
        val people = summaries.groupBy { it.debt.key }
            .map { (key, debts) -> person(key, debts, snapshot, converter, index, unreadableDebtIds) }
            .sortedWith(
                compareBy<PersonDebts, String>(nameOrder) { it.name }
                    .thenBy { it.key.value }
                    .thenBy { oldestId(it) },
            )
        return DebtsByPerson(
            active = people.filterNot { it.isSettled },
            settled = people.filter { it.isSettled },
            totals = sum(snapshot.baseCurrencyCode, people.map { it.totals }),
        )
    }

    private fun oldestId(person: PersonDebts): Long =
        person.lines.flatMap { listOfNotNull(it.iOwe, it.owedToMe) }.minOf { it.debt.id }

    private fun person(
        key: NameKey,
        debts: List<DebtSummary>,
        snapshot: FxSnapshot,
        converter: CurrencyConverter,
        index: Map<Long, List<Transaction>>,
        unreadableDebtIds: Set<Long>,
    ): PersonDebts {
        // Balances come from debt legs and stay exact; only what is built from decoded entries is withheld.
        val isHistoryUnavailable = debts.any { it.debt.id in unreadableDebtIds }
        val lines = debts.groupBy { it.debt.currencyCode }.toSortedMap()
            .map { (code, inCurrency) -> line(code, inCurrency, snapshot, converter, index, isHistoryUnavailable) }
        return PersonDebts(
            key = key,
            // The oldest debt's spelling is the one the user typed first, so the name does not flip
            // when a later debt is added with different casing.
            name = debts.minBy { it.debt.id }.debt.counterparty,
            lines = lines,
            totals = totals(snapshot.baseCurrencyCode, lines),
            isSettled = debts.all { it.state == DebtState.SETTLED },
            timeline = if (isHistoryUnavailable) emptyList() else
                DebtTimeline.build(debts.map { it.debt.id }.toSet(), index) { amount ->
                    if (snapshot.hasRateFor(amount.currencyCode)) converter.convert(amount, snapshot.baseCurrencyCode) else null
                },
            isHistoryUnavailable = isHistoryUnavailable,
        )
    }

    private fun line(
        code: String,
        debts: List<DebtSummary>,
        snapshot: FxSnapshot,
        converter: CurrencyConverter,
        index: Map<Long, List<Transaction>>,
        isHistoryUnavailable: Boolean,
    ): PersonDebtLine {
        val iOwe = single(debts, DebtSide.I_OWE, code)
        val owedToMe = single(debts, DebtSide.OWED_TO_ME, code)
        val iOweAmount = positive(iOwe, code)
        val owedAmount = positive(owedToMe, code)
        val hasRate = snapshot.hasRateFor(code)
        val base = snapshot.baseCurrencyCode
        fun inBase(m: Money): Money? = if (hasRate) converter.convert(m, base) else null
        // Each figure is converted on its own, so the rounded parts need not add up exactly.
        fun inBase(a: DebtAmounts) = DebtAmounts(
            converter.convert(a.original, base), converter.convert(a.repaid, base), converter.convert(a.writtenOff, base),
        )
        fun figures(summary: DebtSummary?): DebtFigures? = summary?.takeUnless { isHistoryUnavailable }?.let {
            val amounts = DebtAmountsFromHistory.calculate(it.debt.id, code, index[it.debt.id].orEmpty())
            DebtFigures(
                amounts = amounts,
                amountsInBase = if (hasRate) inBase(amounts) else null,
                isConsistent = amounts.original - amounts.repaid - amounts.writtenOff == it.remaining,
            )
        }
        val iOweInBase = inBase(iOweAmount)
        val owedInBase = inBase(owedAmount)
        return PersonDebtLine(
            currencyCode = code,
            iOwe = iOwe,
            owedToMe = owedToMe,
            net = owedAmount - iOweAmount,
            owedToMeInBase = owedInBase,
            iOweInBase = iOweInBase,
            netInBase = if (owedInBase != null && iOweInBase != null) owedInBase - iOweInBase else null,
            iOweFigures = figures(iOwe),
            owedToMeFigures = figures(owedToMe),
        )
    }

    private fun single(debts: List<DebtSummary>, side: DebtSide, code: String): DebtSummary? {
        val onSide = debts.filter { it.debt.side == side }
        require(onSide.size <= 1) { "more than one $side debt in $code for one person" }
        return onSide.firstOrNull()
    }

    private fun positive(summary: DebtSummary?, code: String): Money =
        summary?.remaining?.takeIf { it.isPositive } ?: Money.zero(code)

    private fun totals(base: String, lines: List<PersonDebtLine>): DebtTotalsInBase {
        val owedToMe = lines.fold(Money.zero(base)) { sum, l -> sum + (l.owedToMeInBase ?: Money.zero(base)) }
        val iOwe = lines.fold(Money.zero(base)) { sum, l -> sum + (l.iOweInBase ?: Money.zero(base)) }
        // A currency is missing only when money actually sits on it; a settled or overpaid line needs no rate.
        val missing = lines.filter { it.netInBase == null && hasPositive(it) }.map { it.currencyCode }.toSet()
        return DebtTotalsInBase(owedToMe, iOwe, owedToMe - iOwe, missing)
    }

    private fun hasPositive(line: PersonDebtLine): Boolean =
        listOfNotNull(line.iOwe, line.owedToMe).any { it.remaining.isPositive }

    private fun sum(base: String, parts: List<DebtTotalsInBase>): DebtTotalsInBase {
        val owedToMe = parts.fold(Money.zero(base)) { s, t -> s + t.owedToMe }
        val iOwe = parts.fold(Money.zero(base)) { s, t -> s + t.iOwe }
        return DebtTotalsInBase(owedToMe, iOwe, owedToMe - iOwe, parts.flatMap { it.missingRates }.toSet())
    }
}
