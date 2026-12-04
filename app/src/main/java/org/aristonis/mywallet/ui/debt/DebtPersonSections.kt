package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.ui.components.MoneyText
import org.aristonis.mywallet.ui.format.bidiIsolate
import org.aristonis.mywallet.ui.format.rememberDateFormatter
import org.aristonis.mywallet.ui.icons.WalletIcons
import org.aristonis.mywallet.ui.theme.WalletTheme
import org.aristonis.mywallet.ui.transaction.kindLabel

/** "Net with <name>" and the big figure, in the same tones as the list row. */
@Composable
internal fun PersonHero(person: DebtPersonDetail) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer, contentColor = scheme.onSurface),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(WalletTheme.dimensions.cardPadding),
            verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
            Text(stringResource(R.string.debts_net_with, debtRowHeadline(person.name)),
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            PersonNetText(person.net, MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                Modifier.testTag(DebtsTestTags.PERSON_NET), textAlign = TextAlign.Start)
        }
    }
}

/** Lend and Borrow open the add form for this person; Repayment goes to the form or asks which debt first. */
@Composable
internal fun PersonActions(
    person: DebtPersonDetail,
    onAddDebt: (DebtSide, String) -> Unit,
    onRecordRepayment: (Long) -> Unit,
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
        ActionButton(R.string.debts_action_lend, DebtsTestTags.ACTION_LEND, Modifier.weight(1f)) {
            onAddDebt(DebtSide.OWED_TO_ME, person.name)
        }
        ActionButton(R.string.debts_action_borrow, DebtsTestTags.ACTION_BORROW, Modifier.weight(1f)) {
            onAddDebt(DebtSide.I_OWE, person.name)
        }
        when (val repayment = person.repayment) {
            RepaymentAction.None -> Unit
            is RepaymentAction.Direct -> ActionButton(R.string.debts_action_repayment, DebtsTestTags.ACTION_REPAYMENT,
                Modifier.weight(1f)) { onRecordRepayment(repayment.debtId) }
            is RepaymentAction.Choose -> ActionButton(R.string.debts_action_repayment, DebtsTestTags.ACTION_REPAYMENT,
                Modifier.weight(1f)) { isChoosing = true }
        }
    }
    val choice = person.repayment as? RepaymentAction.Choose
    if (isChoosing && choice != null) {
        RepaymentChooser(choice.options, onDismiss = { isChoosing = false },
            onChoose = { debtId -> isChoosing = false; onRecordRepayment(debtId) })
    }
}

@Composable
private fun ActionButton(label: Int, tag: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = WalletTheme.dimensions.minTouchTarget).testTag(tag),
        contentPadding = PaddingValues(horizontal = WalletTheme.dimensions.relatedGap)) {
        Text(stringResource(label), maxLines = 2)
    }
}

/** The side as a word beside the currency, shared by the line and the chooser. */
@Composable
internal fun debtLineLabel(line: DebtLineRow): String = stringResource(
    R.string.debts_line_label, line.currencyCode,
    stringResource(if (line.side == DebtSide.OWED_TO_ME) R.string.debts_owes_you else R.string.debts_you_owe),
)

/** One debt: currency and side with what is left. The whole row opens the single-debt page. */
@Composable
internal fun DebtLineItem(line: DebtLineRow, onOpenDebt: (Long) -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = WalletTheme.dimensions.minTouchTarget)
            .clickable(role = Role.Button) { onOpenDebt(line.debtId) }
            .testTag(DebtsTestTags.line(line.debtId))
            .padding(vertical = WalletTheme.dimensions.relatedGap),
        verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.grid),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
            Text(debtLineLabel(line), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.End) {
                SignedMoneyText(line.remaining, MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                line.inMainCurrencyHint?.let {
                    MoneyText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(WalletIcons.Forward, contentDescription = null)
        }
        if (line.state != DebtState.OPEN) DebtStateLabel(line.state, Modifier)
        if (line.isBelowZero) {
            Text(stringResource(R.string.debts_negative), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** One entry with this person; the amount is its effect on the net, in plain text colour. */
@Composable
internal fun PersonEntryRow(item: DebtHistoryItem, onOpen: (DebtHistoryItem) -> Unit) {
    val formatDate = rememberDateFormatter()
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(item) }
        .testTag(DebtsTestTags.entry(item.entry.id, item.debtId))) {
        Row(Modifier.fillMaxWidth().heightIn(min = WalletTheme.dimensions.minTouchTarget)
            .padding(vertical = WalletTheme.dimensions.grid),
            horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
            Column(Modifier.weight(1f)) {
                Text(kindLabel(item.kind), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                Text(bidiIsolate(formatDate(item.date)), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.End) {
                MoneyText(item.amountDisplay, style = MaterialTheme.typography.bodyMedium)
                item.interestDisplay?.let {
                    // Interest is a cost of the loan, not part of the debt, so it never joins the amount above.
                    Text(stringResource(R.string.debts_history_interest, bidiIsolate(it)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
