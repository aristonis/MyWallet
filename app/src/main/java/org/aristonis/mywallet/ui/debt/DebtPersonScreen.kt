package org.aristonis.mywallet.ui.debt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.ui.components.AristonisLoader
import org.aristonis.mywallet.ui.components.LoadFailedState
import org.aristonis.mywallet.ui.components.SectionHeader
import org.aristonis.mywallet.ui.components.WalletTopAppBar
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.message.text
import org.aristonis.mywallet.ui.theme.WalletTheme
import org.aristonis.mywallet.ui.window.RefreshOnStart

/** One person: what they come to, a line per debt and every entry with them, plus the actions. */
@Composable
fun DebtPersonScreen(
    personKey: String,
    onDone: () -> Unit,
    onOpenDebt: (Long) -> Unit,
    onAddDebt: (side: DebtSide, counterparty: String) -> Unit,
    onRecordRepayment: (Long) -> Unit,
    onEditEntry: (Long) -> Unit,
    onEditRepayment: (debtId: Long, repaymentId: Long) -> Unit,
    viewModel: DebtPersonViewModel = hiltViewModel(),
) {
    LaunchedEffect(personKey) { viewModel.load(personKey) }
    RefreshOnStart(viewModel::refreshToday)
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Deleting a person's last debt leaves nobody to show, so the page closes instead of staying empty.
    val isMissing = !state.isLoading && !state.loadFailed && state.person == null
    LaunchedEffect(isMissing) { if (isMissing) onDone() }
    DebtPersonContent(state, onDone, onOpenDebt, onAddDebt, onRecordRepayment, viewModel::retry) { item ->
        openHistoryEntry(item.entry, item.debtId, onEditEntry, onEditRepayment)
    }
}

@Composable
internal fun DebtPersonContent(
    state: DebtPersonUiState,
    onDone: () -> Unit,
    onOpenDebt: (Long) -> Unit,
    onAddDebt: (side: DebtSide, counterparty: String) -> Unit,
    onRecordRepayment: (Long) -> Unit,
    onRetry: () -> Unit,
    onOpenEntry: (DebtHistoryItem) -> Unit,
) {
    BackHandler(onBack = onDone)
    val person = state.person
    Scaffold(topBar = { WalletTopAppBar(person?.name?.let(::debtRowHeadline) ?: "", onBack = onDone) }) { padding ->
        if (state.isLoading) {
            AristonisLoader(Modifier.padding(padding).fillMaxSize().padding(WalletTheme.dimensions.screenPadding))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(WalletTheme.dimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap),
        ) {
            when {
                state.loadFailed -> item { LoadFailedState((state.loadError ?: UiMessage.DataUnreadable).text(), onRetry) }
                person == null -> item { Text(UiMessage.DebtNotFound.text(), Modifier.testTag(DebtsTestTags.NOT_FOUND)) }
                else -> personRows(person, onOpenDebt, onAddDebt, onRecordRepayment, onOpenEntry)
            }
        }
    }
}

private fun LazyListScope.personRows(
    person: DebtPersonDetail,
    onOpenDebt: (Long) -> Unit,
    onAddDebt: (DebtSide, String) -> Unit,
    onRecordRepayment: (Long) -> Unit,
    onOpenEntry: (DebtHistoryItem) -> Unit,
) {
    item { PersonHero(person) }
    item { PersonActions(person, onAddDebt, onRecordRepayment) }
    item { SectionHeader(stringResource(R.string.debts_by_currency)) }
    items(person.lines, key = { "line:${it.debtId}" }) { DebtLineItem(it, onOpenDebt) }
    item { SectionHeader(stringResource(R.string.debts_all_entries, person.entries.size)) }
    if (person.isHistoryUnavailable) {
        item {
            Text(stringResource(R.string.debts_history_unavailable), Modifier.testTag(DebtsTestTags.HISTORY_UNAVAILABLE),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        items(person.entries, key = { "entry:${it.entry.id}:${it.debtId}" }) { PersonEntryRow(it, onOpenEntry) }
    }
}
