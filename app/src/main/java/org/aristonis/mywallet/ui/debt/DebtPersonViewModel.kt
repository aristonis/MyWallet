package org.aristonis.mywallet.ui.debt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.di.DefaultDispatcher
import org.aristonis.mywallet.di.ErrorReporter
import org.aristonis.mywallet.domain.port.CurrencyRepository
import org.aristonis.mywallet.domain.usecase.ObserveDebts
import org.aristonis.mywallet.ui.load.ReadAttempts
import org.aristonis.mywallet.ui.load.toLoadFailure
import javax.inject.Inject

/**
 * One person's page, read from the same debts snapshot as the list so it stays live. The person is
 * found by name key, so a person whose debts are all deleted ends in a not-found state, not a crash.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DebtPersonViewModel @Inject constructor(
    observeDebts: ObserveDebts,
    currencies: CurrencyRepository,
    moneyFormatter: MoneyFormatter,
    private val today: TodaySource,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
    private val errors: ErrorReporter,
) : ViewModel() {
    private val attempts = ReadAttempts()
    private val personKey = MutableStateFlow<String?>(null)

    val state: StateFlow<DebtPersonUiState> = attempts.reading(loading = { DebtPersonUiState() }) {
        personKey.filterNotNull().flatMapLatest { key ->
            combine(observeDebts(), currencies.observeAll()) { snapshot, codes ->
                val person = (snapshot.byPerson.active + snapshot.byPerson.settled).firstOrNull { it.key.value == key }
                DebtPersonUiState(
                    person = person?.let { DebtsUiMapper(moneyFormatter, codes).detail(it) },
                    isLoading = false,
                )
            }
        }.catch { failure ->
            if (failure is CancellationException) throw failure
            errors.report("A person's debts could not be read", failure)
            emit(DebtPersonUiState(isLoading = false, loadFailed = true, loadError = failure.toLoadFailure()))
        }
    }.flowOn(defaultDispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DebtPersonUiState())

    /** Points the page at one person; asking again for the same key changes nothing. */
    fun load(key: String) {
        personKey.value = key
    }

    fun retry() = attempts.retry()
    fun refreshToday() = today.refresh()

    private companion object { const val STOP_TIMEOUT_MS = 5_000L }
}
