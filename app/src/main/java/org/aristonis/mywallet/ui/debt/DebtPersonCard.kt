package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.ui.components.MoneyText
import org.aristonis.mywallet.ui.components.StatusCard
import org.aristonis.mywallet.ui.components.StatusTone
import org.aristonis.mywallet.ui.format.rememberDateFormatter
import org.aristonis.mywallet.ui.theme.WalletTheme

/** Screen totals in the main currency; currencies without a rate are named with the way to fix it. */
@Composable
internal fun DebtScreenTotalsCard(totals: DebtTotalsText, onManageRates: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer, contentColor = scheme.onSurface),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(WalletTheme.dimensions.cardPadding),
            verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
            TotalsRows(totals, MaterialTheme.typography.titleMedium)
            if (totals.missingCurrencies.isNotEmpty()) {
                StatusCard(StatusTone.WARNING, notIncludedText(totals), Modifier.testTag(DebtsTestTags.NOT_INCLUDED))
                TextButton(onClick = onManageRates, modifier = Modifier.heightIn(min = WalletTheme.dimensions.minTouchTarget)) {
                    Text(stringResource(R.string.debts_manage_rates))
                }
            }
            // The balance itself is still counted; the warning says it could not be checked against its entries.
            if (totals.includesUncheckedBalance) {
                StatusCard(StatusTone.WARNING, stringResource(R.string.debts_unchecked_balance),
                    Modifier.testTag(DebtsTestTags.UNCHECKED_BALANCE))
            }
        }
    }
}

/**
 * One person: the name with the net, an overview block per currency, the totals when they add
 * something, and the history, which starts closed.
 */
@Composable
internal fun DebtPersonCard(
    person: DebtPersonCard,
    onOpenDebt: (Long) -> Unit,
    onToggleHistory: (String) -> Unit = {},
    onOpenHistoryEntry: (DebtHistoryItem) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.testTag(DebtsTestTags.person(person.key)),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer, contentColor = scheme.onSurface),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = WalletTheme.dimensions.cardPadding),
            verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = WalletTheme.dimensions.cardPadding),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
                Text(debtRowHeadline(person.name), modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                MoneyText(person.totals.net, style = MaterialTheme.typography.titleMedium)
            }
            person.lines.forEach { line ->
                HorizontalDivider(color = scheme.outlineVariant)
                CurrencyBlock(line, onOpenDebt)
            }
            if (person.showsTotals) {
                HorizontalDivider(color = scheme.outlineVariant)
                Column(Modifier.padding(horizontal = WalletTheme.dimensions.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
                    TotalsRows(person.totals, MaterialTheme.typography.bodyMedium)
                    if (person.totals.missingCurrencies.isNotEmpty()) {
                        Text(notIncludedText(person.totals), style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant)
                    }
                }
            }
            if (person.isHistoryUnavailable) {
                HorizontalDivider(color = scheme.outlineVariant)
                Text(stringResource(R.string.debts_history_unavailable),
                    modifier = Modifier.padding(horizontal = WalletTheme.dimensions.cardPadding)
                        .testTag(DebtsTestTags.historyUnavailable(person.key)),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            } else if (person.historyCount > 0) {
                HorizontalDivider(color = scheme.outlineVariant)
                DebtHistorySection(person, onToggleHistory, onOpenHistoryEntry)
            }
        }
    }
}

@Composable
private fun CurrencyBlock(line: DebtCurrencyLine, onOpenDebt: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
        line.owedToMe?.let {
            SideBlock(R.string.debts_owed_to_me, it, WalletTheme.colors.income, onOpenDebt)
        }
        line.iOwe?.let {
            SideBlock(R.string.debts_i_owe, it, WalletTheme.colors.expense, onOpenDebt)
        }
        line.netDisplay?.let { net ->
            Row(Modifier.fillMaxWidth().padding(horizontal = WalletTheme.dimensions.cardPadding),
                horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
                Text(stringResource(R.string.debts_net_in_currency, line.currencyCode), modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium)
                MoneyText(net, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
        }
    }
}

/**
 * The remaining amount is neutral once a side is settled: nothing is owed any more, so the owe and
 * owed-to-me colours would claim a balance that is gone. An overpaid side keeps the error colour.
 */
internal fun remainingColor(state: DebtState, isBelowZero: Boolean, tone: Color, error: Color): Color = when {
    isBelowZero -> error
    state == DebtState.SETTLED -> Color.Unspecified
    else -> tone
}

/**
 * One debt: its side as a header, then what it started as, what came back, what was written off and
 * what is left, in the same words as the single-debt page. The whole block is the tap target, so a
 * thumb finds it at any font size and TalkBack reads it as one item.
 */
@Composable
private fun SideBlock(sideLabel: Int, side: DebtSideLine, tone: Color, onOpenDebt: (Long) -> Unit) {
    val formatDate = rememberDateFormatter()
    Column(
        Modifier.fillMaxWidth().heightIn(min = WalletTheme.dimensions.minTouchTarget)
            .clickable(role = Role.Button) { onOpenDebt(side.debtId) }
            .testTag(DebtsTestTags.side(side.debtId))
            .padding(horizontal = WalletTheme.dimensions.cardPadding, vertical = WalletTheme.dimensions.grid),
        verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.grid),
    ) {
        Text(stringResource(sideLabel), style = MaterialTheme.typography.titleSmall)
        side.overview?.let { overview ->
            FigureRow(stringResource(R.string.debt_original_w2), overview.original)
            FigureRow(stringResource(R.string.debt_repaid_w2), overview.paidBack)
            overview.writtenOff?.let { FigureRow(stringResource(R.string.debt_written_off_w2), it) }
        }
        FigureRow(
            stringResource(R.string.debt_remaining_w2), DebtFigure(side.amountDisplay, side.inMainCurrencyHint),
            emphasis = true, color = remainingColor(side.state, side.isBelowZero, tone, MaterialTheme.colorScheme.error),
        )
        // Open is the normal case and says nothing; only a state that needs attention gets a word.
        if (side.state != DebtState.OPEN) DebtStateLabel(side.state, Modifier)
        side.dueDate?.let { dueDate ->
            Text(stringResource(R.string.debts_due_w2, formatDate(dueDate)), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (side.isBelowZero) {
            Text(stringResource(R.string.debts_negative), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
        }
    }
}

/** A label with its amount in the debt's own currency and, under it, the main-currency view. */
@Composable
internal fun FigureRow(
    label: String,
    figure: DebtFigure,
    emphasis: Boolean = false,
    color: Color = Color.Unspecified,
) {
    val style = if (emphasis) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
    else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
        Text(label, modifier = Modifier.weight(1f), style = style.copy(fontWeight = null))
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(figure.amount, style = style, color = color)
            figure.inMainCurrencyHint?.let {
                MoneyText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TotalsRows(totals: DebtTotalsText, style: androidx.compose.ui.text.TextStyle) {
    TotalRow(stringResource(R.string.debts_owed_to_me), totals.owedToMe, style)
    TotalRow(stringResource(R.string.debts_i_owe), totals.iOwe, style)
    TotalRow(stringResource(R.string.debts_net), totals.net, style.copy(fontWeight = FontWeight.Bold))
}

@Composable
private fun TotalRow(label: String, amount: String, style: androidx.compose.ui.text.TextStyle) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
        Text(label, modifier = Modifier.weight(1f), style = style)
        MoneyText(amount, style = style)
    }
}

@Composable
private fun notIncludedText(totals: DebtTotalsText): String =
    stringResource(R.string.debts_not_included, totals.missingCurrencies.joinToString(", "))
