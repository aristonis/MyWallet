package org.aristonis.mywallet.ui.debt

import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.ui.transaction.TransactionRowType
import org.aristonis.mywallet.ui.message.UiMessage
import java.time.LocalDate

/** One figure in its own currency, with its main-currency view when there is one. */
data class DebtFigure(val amount: String, val inMainCurrencyHint: String?)

/**
 * What happened on one debt. A write-off is null when nothing was written off, so the screen only
 * names it when it matters.
 */
data class DebtOverviewText(
    val original: DebtFigure,
    val paidBack: DebtFigure,
    val writtenOff: DebtFigure?,
)

/**
 * One side of one currency of one person. The amount is in the debt's own currency and is the
 * record; [inMainCurrencyHint] is only a view and is null for the main currency, a missing rate or
 * a balance that is not positive.
 */
data class DebtSideLine(
    val debtId: Long,
    val amountDisplay: String,
    val inMainCurrencyHint: String?,
    val state: DebtState,
    val dueDate: LocalDate? = null,
    val isBelowZero: Boolean = false,
    /** Null when the saved history does not add up to the balance, so the screen shows only the balance. */
    val overview: DebtOverviewText? = null,
)

/**
 * One entry of a person's history. [amountDisplay] is the change on the debt, principal only, in the
 * debt's own currency; [interestDisplay] is a repayment's interest, kept apart from it.
 */
data class DebtHistoryItem(
    val entry: Transaction,
    val debtId: Long,
    val kind: TransactionRowType,
    val date: LocalDate,
    val amountDisplay: String,
    val inMainCurrencyHint: String?,
    val interestDisplay: String?,
)

/** One currency of a person with both sides; [netDisplay] is set only when both sides exist. */
data class DebtCurrencyLine(
    val currencyCode: String,
    val iOwe: DebtSideLine?,
    val owedToMe: DebtSideLine?,
    val netDisplay: String?,
)

/** Totals in the main currency; [missingCurrencies] were left out because they have no rate. */
data class DebtTotalsText(
    val owedToMe: String,
    val iOwe: String,
    val net: String,
    val missingCurrencies: List<String> = emptyList(),
    /** Some person's entries could not be read, so their balance is shown but could not be cross-checked. */
    val includesUncheckedBalance: Boolean = false,
)

/** One person; [key] is the stable name key the list uses to keep rows in place. */
data class DebtPersonCard(
    val key: String,
    val name: String,
    val lines: List<DebtCurrencyLine>,
    val totals: DebtTotalsText,
    /** Filled only while the history is open; a closed card carries just [historyCount] for its header. */
    val history: List<DebtHistoryItem> = emptyList(),
    val historyCount: Int = history.size,
    val isHistoryExpanded: Boolean = false,
    /** An entry on one of this person's debts could not be read; balances are right, the rest is withheld. */
    val isHistoryUnavailable: Boolean = false,
) {
    /** A single plain line already says everything; totals only help when there is something to add up. */
    val showsTotals: Boolean
        get() = lines.size > 1 || lines.any { it.iOwe != null && it.owedToMe != null } ||
            totals.missingCurrencies.isNotEmpty()
}

/** What the debts screen shows: screen totals, people with open balances, settled people and the read state. */
data class DebtsUiState(
    val totals: DebtTotalsText? = null,
    val active: List<DebtPersonCard> = emptyList(),
    val settled: List<DebtPersonCard> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val loadError: UiMessage? = null,
) {
    val isEmpty: Boolean get() = active.isEmpty() && settled.isEmpty()
}
