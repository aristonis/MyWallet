package org.aristonis.mywallet.domain.model

/**
 * What happened on one debt, in its own currency, with the same figures in the base currency when a
 * rate exists. [isConsistent] is false when the saved history does not add up to the remaining
 * balance, in which case the breakdown should not be shown.
 */
data class DebtFigures(
    val amounts: DebtAmounts,
    val amountsInBase: DebtAmounts?,
    val isConsistent: Boolean,
)

/** One entry of a person's history as it affects one of their debts; debt figures are principal only. */
data class DebtTimelineEntry(
    val entry: Transaction,
    val debtId: Long,
    /** The change on the debt, in the debt's own currency. */
    val amount: Money,
    val amountInBase: Money?,
    /** Interest paid or received with a repayment, in its own currency; null when there is none. */
    val interest: Money?,
)

/**
 * One currency of one person. Each side keeps its own summary so the per-currency amounts stay the
 * record; the converted values are only a view and are null when the currency has no rate.
 *
 * @property net Owed to me minus I owe, in this currency, counting positive balances only.
 */
data class PersonDebtLine(
    val currencyCode: String,
    val iOwe: DebtSummary?,
    val owedToMe: DebtSummary?,
    val net: Money,
    val owedToMeInBase: Money?,
    val iOweInBase: Money?,
    val netInBase: Money?,
    val iOweFigures: DebtFigures? = null,
    val owedToMeFigures: DebtFigures? = null,
)

/** Base-currency totals over the lines that have a rate; [missingRates] lists what was left out. */
data class DebtTotalsInBase(
    val owedToMe: Money,
    val iOwe: Money,
    val net: Money,
    val missingRates: Set<String>,
)

/** Everything one person owes or is owed, grouped by name key. */
data class PersonDebts(
    val key: NameKey,
    val name: String,
    val lines: List<PersonDebtLine>,
    val totals: DebtTotalsInBase,
    val isSettled: Boolean,
    /** Every entry on any of this person's debts, newest first. */
    val timeline: List<DebtTimelineEntry> = emptyList(),
    /** True when an entry on one of this person's debts could not be read, so no history or breakdown is shown. */
    val isHistoryUnavailable: Boolean = false,
)

/** The Debts screen view: people with open balances, settled people, and the screen totals. */
data class DebtsByPerson(
    val active: List<PersonDebts>,
    val settled: List<PersonDebts>,
    val totals: DebtTotalsInBase,
)
