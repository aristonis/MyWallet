package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.aristonis.mywallet.R
import org.aristonis.mywallet.ui.components.MoneyText
import org.aristonis.mywallet.ui.components.StatusCard
import org.aristonis.mywallet.ui.components.StatusTone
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
            TotalRow(stringResource(R.string.debts_owed_to_me), totals.owedToMe, MaterialTheme.typography.titleMedium)
            TotalRow(stringResource(R.string.debts_i_owe), totals.iOwe, MaterialTheme.typography.titleMedium)
            TotalRow(stringResource(R.string.debts_net), totals.net,
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            if (totals.missingCurrencies.isNotEmpty()) {
                StatusCard(StatusTone.WARNING,
                    stringResource(R.string.debts_not_included, totals.missingCurrencies.joinToString(", ")),
                    Modifier.testTag(DebtsTestTags.NOT_INCLUDED))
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

@Composable
private fun TotalRow(label: String, amount: String, style: TextStyle) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
        Text(label, modifier = Modifier.weight(1f), style = style)
        MoneyText(amount, style = style)
    }
}
