package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import org.aristonis.mywallet.R
import org.aristonis.mywallet.ui.components.MoneyText
import org.aristonis.mywallet.ui.format.bidiIsolate
import org.aristonis.mywallet.ui.format.rememberDateFormatter
import org.aristonis.mywallet.ui.icons.WalletIcons
import org.aristonis.mywallet.ui.theme.WalletTheme
import org.aristonis.mywallet.ui.transaction.kindLabel

/** The closed-by-default history of one person: a header that opens every entry on any of their debts. */
@Composable
internal fun DebtHistorySection(
    person: DebtPersonCard,
    onToggle: (String) -> Unit,
    onOpenEntry: (DebtHistoryItem) -> Unit,
) {
    val expanded = person.isHistoryExpanded
    val state = stringResource(if (expanded) R.string.debts_history_expanded else R.string.debts_history_collapsed)
    Row(
        Modifier.fillMaxWidth().heightIn(min = WalletTheme.dimensions.minTouchTarget)
            .clickable(role = Role.Button) { onToggle(person.key) }
            .testTag(DebtsTestTags.historyToggle(person.key))
            .semantics { stateDescription = state }
            .padding(horizontal = WalletTheme.dimensions.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap),
    ) {
        Text(stringResource(R.string.debts_history), modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall)
        Icon(if (expanded) WalletIcons.Collapse else WalletIcons.Expand, contentDescription = null)
    }
    if (expanded) {
        person.history.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = WalletTheme.dimensions.cardPadding),
                color = MaterialTheme.colorScheme.outlineVariant)
            HistoryRow(item, onOpenEntry)
        }
    }
}

/** Opens the entry the way the single-debt page does; the whole row is the target. */
@Composable
private fun HistoryRow(item: DebtHistoryItem, onOpenEntry: (DebtHistoryItem) -> Unit) {
    val formatDate = rememberDateFormatter()
    Row(
        Modifier.fillMaxWidth().heightIn(min = WalletTheme.dimensions.minTouchTarget)
            .clickable(role = Role.Button) { onOpenEntry(item) }
            .testTag(DebtsTestTags.historyRow(item.entry.id, item.debtId))
            .padding(horizontal = WalletTheme.dimensions.cardPadding, vertical = WalletTheme.dimensions.grid),
        horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap),
    ) {
        Column(Modifier.weight(1f)) {
            Text(kindLabel(item.kind), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(bidiIsolate(formatDate(item.date)), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(item.amountDisplay, style = MaterialTheme.typography.bodyMedium)
            item.inMainCurrencyHint?.let {
                MoneyText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.interestDisplay?.let {
                // Interest is a cost of the loan, not part of the debt, so it never joins the amount above.
                Text(stringResource(R.string.debts_history_interest, bidiIsolate(it)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
