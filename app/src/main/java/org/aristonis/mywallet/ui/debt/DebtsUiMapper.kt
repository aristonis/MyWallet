package org.aristonis.mywallet.ui.debt

import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.DebtFigures
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.DebtTimelineEntry
import org.aristonis.mywallet.domain.model.DebtTotalsInBase
import org.aristonis.mywallet.domain.model.DebtsByPerson
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.PersonDebtLine
import org.aristonis.mywallet.domain.model.PersonDebts
import org.aristonis.mywallet.ui.format.display
import org.aristonis.mywallet.ui.transaction.rowType

private const val APPROXIMATELY = "≈ "

/** Turns the grouped debts into display text; every amount is formatted by the one shared formatter. */
internal class DebtsUiMapper(
    private val formatter: MoneyFormatter,
    private val currencies: List<Currency>,
    private val expandedHistories: Set<String> = emptySet(),
) {
    fun map(byPerson: DebtsByPerson): DebtsUiState = DebtsUiState(
        totals = totals(byPerson.totals).copy(
            includesUncheckedBalance = (byPerson.active + byPerson.settled).any { it.isHistoryUnavailable },
        ),
        active = byPerson.active.map(::person),
        settled = byPerson.settled.map(::person),
        isLoading = false,
    )

    private fun person(person: PersonDebts): DebtPersonCard {
        val isExpanded = person.key.value in expandedHistories
        return DebtPersonCard(
            key = person.key.value,
            name = person.name,
            lines = person.lines.map(::line),
            totals = totals(person.totals),
            // Formatting every entry of every person on each change is wasted work for closed cards.
            history = if (isExpanded) person.timeline.map(::historyItem) else emptyList(),
            historyCount = person.timeline.size,
            isHistoryExpanded = isExpanded,
            isHistoryUnavailable = person.isHistoryUnavailable,
        )
    }

    private fun historyItem(item: DebtTimelineEntry) = DebtHistoryItem(
        entry = item.entry,
        debtId = item.debtId,
        kind = item.entry.rowType(),
        date = item.entry.date,
        amountDisplay = formatter.display(item.amount, currencies),
        inMainCurrencyHint = hint(item.amount, item.amountInBase),
        interestDisplay = item.interest?.let { formatter.display(it, currencies) },
    )

    private fun line(line: PersonDebtLine) = DebtCurrencyLine(
        currencyCode = line.currencyCode,
        iOwe = line.iOwe?.let { side(it, line.iOweInBase, line.iOweFigures) },
        owedToMe = line.owedToMe?.let { side(it, line.owedToMeInBase, line.owedToMeFigures) },
        netDisplay = if (line.iOwe != null && line.owedToMe != null) signed(line.net) else null,
    )

    // A hint only helps while money is still owed; a settled or overpaid balance has nothing to convert.
    private fun side(summary: DebtSummary, inBase: Money?, figures: DebtFigures?) = DebtSideLine(
        debtId = summary.debt.id,
        amountDisplay = formatter.display(summary.remaining, currencies),
        inMainCurrencyHint = if (summary.remaining.isPositive) hint(summary.remaining, inBase) else null,
        state = summary.state,
        dueDate = summary.debt.dueDate,
        isBelowZero = summary.remaining.isNegative,
        overview = figures?.takeIf { it.isConsistent }?.let(::overview),
    )

    private fun overview(figures: DebtFigures): DebtOverviewText {
        val own = figures.amounts
        val base = figures.amountsInBase
        return DebtOverviewText(
            original = figure(own.original, base?.original),
            paidBack = figure(own.repaid, base?.repaid),
            writtenOff = if (own.writtenOff.isZero) null else figure(own.writtenOff, base?.writtenOff),
        )
    }

    private fun figure(own: Money, inBase: Money?) =
        DebtFigure(formatter.display(own, currencies), hint(own, inBase))

    // No hint for the main currency itself, a currency without a rate, or zero: nothing to convert.
    private fun hint(own: Money, inBase: Money?): String? =
        inBase?.takeIf { it.currencyCode != own.currencyCode && !own.isZero }?.let { APPROXIMATELY + formatter.display(it, currencies) }

    private fun totals(totals: DebtTotalsInBase) = DebtTotalsText(
        owedToMe = formatter.display(totals.owedToMe, currencies),
        iOwe = formatter.display(totals.iOwe, currencies),
        net = signed(totals.net),
        missingCurrencies = totals.missingRates.sorted(),
    )

    private fun signed(money: Money): String =
        formatter.display(money, currencies).let { if (money.isPositive) "+$it" else it }
}
