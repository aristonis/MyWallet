package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import org.aristonis.mywallet.R
import org.aristonis.mywallet.ui.theme.WalletTheme

/** Asks which of a person's open debts a repayment is for; each option shows what is left on it. */
@Composable
internal fun RepaymentChooser(options: List<DebtLineRow>, onDismiss: () -> Unit, onChoose: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(DebtsTestTags.REPAYMENT_CHOOSER),
        title = { Text(stringResource(R.string.debts_choose_debt)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.grid)) {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = WalletTheme.dimensions.minTouchTarget)
                            .clickable(role = Role.Button) { onChoose(option.debtId) }
                            .testTag(DebtsTestTags.chooserOption(option.debtId)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap),
                    ) {
                        Text(debtLineLabel(option), Modifier.weight(1f))
                        SignedMoneyText(option.remaining, MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
