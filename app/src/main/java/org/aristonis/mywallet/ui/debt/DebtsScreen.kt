package org.aristonis.mywallet.ui.debt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.ui.components.AristonisLoader
import org.aristonis.mywallet.ui.components.LoadFailedState
import org.aristonis.mywallet.ui.components.SectionHeader
import org.aristonis.mywallet.ui.components.WalletTopAppBar
import org.aristonis.mywallet.ui.icons.WalletIcons
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.message.text
import org.aristonis.mywallet.ui.theme.WalletTheme
import org.aristonis.mywallet.ui.window.RefreshOnStart

/** The debts list: one card per person with every currency and both sides, then the two add actions. */
@Composable
fun DebtsScreen(
    onDone: () -> Unit,
    onOpenDebt: (Long) -> Unit,
    onManageRates: () -> Unit,
    onAddDebt: (DebtSide) -> Unit,
    onEditEntry: (Long) -> Unit,
    onEditRepayment: (debtId: Long, repaymentId: Long) -> Unit,
    viewModel: DebtsViewModel = hiltViewModel(),
) {
    RefreshOnStart(viewModel::refreshToday)
    val state by viewModel.state.collectAsStateWithLifecycle()
    DebtsContent(state, onDone, onOpenDebt, onManageRates, viewModel::retry, onAddDebt,
        viewModel::toggleHistory, onEditEntry, onEditRepayment)
}

@Composable
internal fun DebtsContent(
    state: DebtsUiState,
    onDone: () -> Unit,
    onOpenDebt: (Long) -> Unit,
    onManageRates: () -> Unit,
    onRetry: () -> Unit,
    onAddDebt: (DebtSide) -> Unit,
    onToggleHistory: (String) -> Unit = {},
    onEditEntry: (Long) -> Unit = {},
    onEditRepayment: (debtId: Long, repaymentId: Long) -> Unit = { _, _ -> },
) {
    BackHandler(onBack = onDone)
    Scaffold(topBar = { WalletTopAppBar(stringResource(R.string.debts_title), onBack = onDone) }) { padding ->
        if (state.isLoading) {
            AristonisLoader(Modifier.padding(padding).fillMaxSize().padding(WalletTheme.dimensions.screenPadding))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(WalletTheme.dimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.regionGap),
        ) {
            if (state.loadFailed) {
                item { LoadFailedState((state.loadError ?: UiMessage.DataUnreadable).text(), onRetry) }
            } else {
                debtRows(state, onOpenDebt, onManageRates, onAddDebt, onToggleHistory, onEditEntry, onEditRepayment)
            }
        }
    }
}

private fun LazyListScope.debtRows(state: DebtsUiState, onOpenDebt: (Long) -> Unit,
    onManageRates: () -> Unit, onAddDebt: (DebtSide) -> Unit, onToggleHistory: (String) -> Unit,
    onEditEntry: (Long) -> Unit, onEditRepayment: (debtId: Long, repaymentId: Long) -> Unit) {
    val openEntry = { item: DebtHistoryItem -> openHistoryEntry(item.entry, item.debtId, onEditEntry, onEditRepayment) }
    state.totals?.let { totals -> item { DebtScreenTotalsCard(totals, onManageRates) } }
    if (state.isEmpty) item { Text(stringResource(R.string.debts_empty), Modifier.testTag(DebtsTestTags.EMPTY)) }
    if (state.active.isNotEmpty()) item { SectionHeader(stringResource(R.string.debts_active_w2)) }
    items(state.active, key = { "active:${it.key}" }) { DebtPersonCard(it, onOpenDebt, onToggleHistory, openEntry) }
    if (state.settled.isNotEmpty()) item {
        Box(Modifier.testTag(DebtsTestTags.SETTLED_HEADER)) { SectionHeader(stringResource(R.string.debts_settled)) }
    }
    items(state.settled, key = { "settled:${it.key}" }) { DebtPersonCard(it, onOpenDebt, onToggleHistory, openEntry) }
    item { DebtAddActions(onAddDebt) }
}

@Composable
private fun DebtAddActions(onAddDebt: (DebtSide) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap)) {
        Button(onClick = { onAddDebt(DebtSide.I_OWE) }, modifier = Modifier.fillMaxWidth().testTag(DebtsTestTags.ADD_I_OWE)) {
            Text(stringResource(R.string.debts_add_i_owe))
        }
        Button(onClick = { onAddDebt(DebtSide.OWED_TO_ME) }, modifier = Modifier.fillMaxWidth().testTag(DebtsTestTags.ADD_OWED_TO_ME)) {
            Text(stringResource(R.string.debts_add_owed_to_me))
        }
    }
}

/** The state of a debt as a word, with a warning icon when it is overdue. */
@Composable
internal fun DebtStateLabel(
    state: DebtState,
    modifier: Modifier = Modifier.padding(horizontal = WalletTheme.dimensions.screenPadding),
) {
    val label = when (state) {
        DebtState.OPEN -> R.string.debts_open
        DebtState.OVERDUE -> R.string.debts_overdue
        DebtState.SETTLED -> R.string.debts_settled
        DebtState.HIDDEN -> R.string.debts_hidden
    }
    Row(horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap),
        verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        if (state == DebtState.OVERDUE) {
            Icon(WalletIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        }
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
    }
}
