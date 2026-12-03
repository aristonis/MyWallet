package org.aristonis.mywallet.ui.debt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.di.DefaultDispatcher
import org.aristonis.mywallet.di.ErrorReporter
import org.aristonis.mywallet.domain.port.CurrencyRepository
import org.aristonis.mywallet.domain.usecase.ObserveDebts
import org.aristonis.mywallet.domain.usecase.ObserveLedgerHealth
import org.aristonis.mywallet.ui.load.ReadAttempts
import org.aristonis.mywallet.ui.load.toLoadFailure
import org.aristonis.mywallet.ui.message.UiMessage
import javax.inject.Inject

/** Reads the debts grouped by person, with each currency and side on its own line. */
@HiltViewModel
class DebtsViewModel @Inject constructor(
    observeDebts: ObserveDebts,
    observeLedgerHealth: ObserveLedgerHealth,
    currencies: CurrencyRepository,
    moneyFormatter: MoneyFormatter,
    private val today: TodaySource,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
    private val errors: ErrorReporter,
) : ViewModel() {
    private val attempts = ReadAttempts()

    // Kept here, not in the composition, so a person's open history survives scrolling and rotation.
    private val expandedHistories = MutableStateFlow<Set<String>>(emptySet())

    val state: StateFlow<DebtsUiState> = attempts.reading(loading = { DebtsUiState() }) {
        combine(observeDebts(), observeLedgerHealth(), currencies.observeAll(), expandedHistories) { snapshot, _, codes, open ->
            DebtsUiMapper(moneyFormatter, codes, open).map(snapshot.byPerson)
        }.catch { failure ->
            if (failure is CancellationException) throw failure
            errors.report("Debts could not read the wallet", failure)
            emit(DebtsUiState(isLoading = false, loadFailed = true,
                loadError = failure.toLoadFailure()))
        }
    }.flowOn(defaultDispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DebtsUiState())

    /** Opens or closes one person's history; every history starts closed. */
    fun toggleHistory(personKey: String) =
        expandedHistories.update { if (personKey in it) it - personKey else it + personKey }

    fun retry() = attempts.retry()
    fun refreshToday() = today.refresh()

    private companion object { const val STOP_TIMEOUT_MS = 5_000L }
}
