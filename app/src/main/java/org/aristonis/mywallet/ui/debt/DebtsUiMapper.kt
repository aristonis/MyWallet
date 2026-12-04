package org.aristonis.mywallet.ui.debt

import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.DebtTimelineEntry
import org.aristonis.mywallet.domain.model.DebtTotalsInBase
import org.aristonis.mywallet.domain.model.DebtsByPerson
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.PersonDebts
import org.aristonis.mywallet.domain.model.PersonDebtLine
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.ui.format.display
import org.aristonis.mywallet.ui.transaction.rowType

private const val APPROXIMATELY = "≈ "

/** Turns the grouped debts into display text; every amount is formatted by the one shared formatter. */
internal class DebtsUiMapper(
    private val formatter: MoneyFormatter,
    private val currencies: List<Currency>,
) {
    fun map(byPerson: DebtsByPerson): DebtsUiState = DebtsUiState(
        totals = totals(byPerson.totals).copy(
            includesUncheckedBalance = (byPerson.active + byPerson.settled).any { it.isHistoryUnavailable },
        ),
        active = byPerson.active.map(::row),
        settled = byPerson.settled.map(::row),
        isLoading = false,
    )

    fun detail(person: PersonDebts): DebtPersonDetail {
        val lines = person.lines.flatMap(::lineRows)
        val sideByDebt = lines.associate { it.debtId to it.side }
        return DebtPersonDetail(
            key = person.key.value,
            name = person.name,
            net = net(person),
            lines = lines,
            entries = person.timeline.map { historyItem(it, sideByDebt.getValue(it.debtId)) },
            repayment = repaymentAction(lines.filter { it.isOpen }),
            isHistoryUnavailable = person.isHistoryUnavailable,
        )
    }

    private fun row(person: PersonDebts) = DebtPersonRow(person.key.value, person.name, net(person))

    /**
     * The person's net in the main currency, summed the way the screen totals are, so overpaid
     * balances count as zero. Without a rate for every currency that sum would leave money out, so the
     * net of each currency is shown instead.
     */
    private fun net(person: PersonDebts): PersonNet {
        if (person.totals.missingRates.isEmpty()) return PersonNet(listOf(signed(person.totals.net)))
        val nets = person.lines.map { it.net }
        val shown = nets.filterNot { it.isZero }.ifEmpty { nets.filter { it.currencyCode in person.totals.missingRates } }
        return PersonNet(shown.map(::signed))
    }

    private fun signed(money: Money) = DebtSignedText(
        text = formatter.display(money, currencies).let { if (money.isPositive) "+$it" else it },
        tone = when {
            money.isPositive -> DebtTone.POSITIVE
            money.isNegative -> DebtTone.NEGATIVE
            else -> DebtTone.NEUTRAL
        },
    )

    // Owed to me first: it is what the person owes the user, so it reads before what the user owes.
    private fun lineRows(line: PersonDebtLine): List<DebtLineRow> = listOfNotNull(
        line.owedToMe?.let { lineRow(it, line.owedToMeInBase) },
        line.iOwe?.let { lineRow(it, line.iOweInBase) },
    )

    private fun lineRow(summary: DebtSummary, inBase: Money?) = DebtLineRow(
        debtId = summary.debt.id,
        currencyCode = summary.debt.currencyCode,
        side = summary.debt.side,
        remaining = remaining(summary),
        // A hint only helps while money is still owed; a settled or overpaid balance has nothing to convert.
        inMainCurrencyHint = if (summary.remaining.isPositive) hint(summary.remaining, inBase) else null,
        state = summary.state,
        isBelowZero = summary.remaining.isNegative,
    )

    /** Plus when they owe the user, minus when the user owes them; settled and overpaid stay plain. */
    private fun remaining(summary: DebtSummary): DebtSignedText {
        val money = summary.remaining
        return when {
            !money.isPositive -> DebtSignedText(formatter.display(money, currencies), DebtTone.NEUTRAL)
            summary.debt.side == DebtSide.OWED_TO_ME -> signed(money)
            else -> signed(-money)
        }
    }

    private val DebtLineRow.isOpen: Boolean get() = state != DebtState.SETTLED && !isBelowZero

    private fun repaymentAction(open: List<DebtLineRow>): RepaymentAction = when (open.size) {
        0 -> RepaymentAction.None
        1 -> RepaymentAction.Direct(open.single().debtId)
        else -> RepaymentAction.Choose(open)
    }

    private fun historyItem(item: DebtTimelineEntry, side: DebtSide) = DebtHistoryItem(
        entry = item.entry,
        debtId = item.debtId,
        kind = item.entry.rowType(),
        date = item.entry.date,
        amountDisplay = signed(effectOnNet(item, side)).text,
        interestDisplay = item.interest?.let { formatter.display(it, currencies) },
    )

    /**
     * A repayment or write-off shrinks the debt and everything else grows it; a growing debt owed to
     * the user raises the net and one the user owes lowers it, so the sign follows from both.
     */
    private fun effectOnNet(item: DebtTimelineEntry, side: DebtSide): Money {
        val shrinks = item.entry is Transaction.Repayment || item.entry is Transaction.WriteOff
        val owedToUser = side == DebtSide.OWED_TO_ME
        return if (shrinks == owedToUser) -item.amount else item.amount
    }

    // No hint for the main currency itself, a currency without a rate, or zero: nothing to convert.
    private fun hint(own: Money, inBase: Money?): String? =
        inBase?.takeIf { it.currencyCode != own.currencyCode && !own.isZero }?.let { APPROXIMATELY + formatter.display(it, currencies) }

    private fun totals(totals: DebtTotalsInBase) = DebtTotalsText(
        owedToMe = formatter.display(totals.owedToMe, currencies),
        iOwe = formatter.display(totals.iOwe, currencies),
        net = signed(totals.net).text,
        missingCurrencies = totals.missingRates.sorted(),
    )
}
