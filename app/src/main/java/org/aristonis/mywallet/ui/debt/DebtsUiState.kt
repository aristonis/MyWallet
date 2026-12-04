package org.aristonis.mywallet.ui.debt

import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.transaction.TransactionRowType
import java.time.LocalDate

/** How an amount is coloured: money coming to the user, money going out, or nothing owed either way. */
enum class DebtTone { POSITIVE, NEGATIVE, NEUTRAL }

/** One signed amount with the tone its sign calls for. */
data class DebtSignedText(val text: String, val tone: DebtTone)

/**
 * What a person comes to. Normally one amount in the main currency; when a currency has no rate it
 * is the net in each currency instead, so the figure never mixes currencies or hides one.
 */
data class PersonNet(val parts: List<DebtSignedText>) {
    val text: String get() = parts.joinToString(NET_SEPARATOR) { it.text }
}

internal const val NET_SEPARATOR = " · "

/** Totals in the main currency; [missingCurrencies] were left out because they have no rate. */
data class DebtTotalsText(
    val owedToMe: String,
    val iOwe: String,
    val net: String,
    val missingCurrencies: List<String> = emptyList(),
    /** Some person's entries could not be read, so their balance is shown but could not be cross-checked. */
    val includesUncheckedBalance: Boolean = false,
)

/** One row of the people list; [key] is the stable name key that keeps rows in place and opens the person. */
data class DebtPersonRow(
    val key: String,
    val name: String,
    val net: PersonNet,
)

/** What the debts screen shows: screen totals, people with open balances, settled people and the read state. */
data class DebtsUiState(
    val totals: DebtTotalsText? = null,
    val active: List<DebtPersonRow> = emptyList(),
    val settled: List<DebtPersonRow> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val loadError: UiMessage? = null,
) {
    val isEmpty: Boolean get() = active.isEmpty() && settled.isEmpty()
}

/**
 * One debt of a person. [remaining] carries the sign the debt has for the user: plus when they owe
 * the user, minus when the user owes them. [inMainCurrencyHint] is only a view and is null for the
 * main currency, a missing rate or a balance that is not positive.
 */
data class DebtLineRow(
    val debtId: Long,
    val currencyCode: String,
    val side: DebtSide,
    val remaining: DebtSignedText,
    val inMainCurrencyHint: String?,
    val state: DebtState,
    val isBelowZero: Boolean = false,
)

/**
 * One entry of a person's history. [amountDisplay] is the change on the debt, principal only, signed
 * as its effect on what the person comes to; [interestDisplay] is a repayment's interest, kept apart.
 */
data class DebtHistoryItem(
    val entry: Transaction,
    val debtId: Long,
    val kind: TransactionRowType,
    val date: LocalDate,
    val amountDisplay: String,
    val interestDisplay: String?,
)

/** What the Repayment action does on a person's page. */
sealed interface RepaymentAction {
    /** Nothing is open, so there is nothing to repay. */
    data object None : RepaymentAction

    /** One open debt: go straight to its repayment form. */
    data class Direct(val debtId: Long) : RepaymentAction

    /** Several open debts: ask which one first. */
    data class Choose(val options: List<DebtLineRow>) : RepaymentAction
}

/** One person's page: the net, a line per debt and every entry, newest first. */
data class DebtPersonDetail(
    val key: String,
    val name: String,
    val net: PersonNet,
    val lines: List<DebtLineRow>,
    val entries: List<DebtHistoryItem>,
    val repayment: RepaymentAction,
    /** An entry on one of this person's debts could not be read; balances are right, the entries are withheld. */
    val isHistoryUnavailable: Boolean = false,
)

/** [person] is null once loading ends when nobody has that key any more. */
data class DebtPersonUiState(
    val person: DebtPersonDetail? = null,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val loadError: UiMessage? = null,
)
