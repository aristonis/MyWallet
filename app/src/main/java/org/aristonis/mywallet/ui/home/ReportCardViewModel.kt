package org.aristonis.mywallet.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.aristonis.mywallet.di.DefaultDispatcher
import org.aristonis.mywallet.di.ErrorReporter
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.TrackingPeriod
import org.aristonis.mywallet.domain.model.TrackingWindow
import org.aristonis.mywallet.domain.port.EntryRepository
import org.aristonis.mywallet.ui.debt.TodaySource
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.reports.TrackingWindowRequest
import org.aristonis.mywallet.ui.reports.pdf.PdfReportMaker
import org.aristonis.mywallet.ui.reports.pdf.ReportShareFiles
import java.io.File
import java.time.YearMonth
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** The card Home shows for [month]; [isSharing] is true while its PDF is being built. */
data class ReportCardState(val month: YearMonth, val isSharing: Boolean = false)

/** One-time results of the card's Share action, for the screen to act on. */
sealed interface ReportCardEvent {
    /** The PDF is stored and ready for the share sheet. */
    data class Share(val file: File) : ReportCardEvent
    data class Failed(val message: UiMessage) : ReportCardEvent
}

/**
 * Home's last-month report card. It is offered on the first days of a month when the month before has
 * at least one entry, and stays away once the user closes it for that month. The day comes from
 * [TodaySource], which moves on at midnight, so the card goes on day 8 without a restart.
 *
 * It is its own view model so a problem reading or building the report can never touch the wallet's
 * balances on the same screen: a failed read here only means no card.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportCardViewModel @Inject constructor(
    entries: EntryRepository,
    today: TodaySource,
    private val preferences: ReportCardPreferences,
    private val maker: PdfReportMaker,
    private val files: ReportShareFiles,
    private val windowRequest: TrackingWindowRequest,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    private val errors: ErrorReporter,
) : ViewModel() {
    private val dismissed = MutableStateFlow(preferences.dismissedMonth())
    private val sharing = MutableStateFlow(false)
    private val mutableEvents = Channel<ReportCardEvent>(Channel.BUFFERED)

    val events: Flow<ReportCardEvent> = mutableEvents.receiveAsFlow()

    /** One entry is enough to know the month has something to report, so the read stops at the first row. */
    private val offered: Flow<YearMonth?> = today.dates.map(ReportCardWindow::monthFor).distinctUntilChanged()
        .flatMapLatest { month ->
            if (month == null) flowOf(null)
            else entries.observePage(ReportCardWindow.rangeOf(month), after = null, limit = 1)
                .map { found -> month.takeIf { found.isNotEmpty() } }
                .catch { error ->
                    if (error is CancellationException) throw error
                    errors.report("The report card could not read last month", error)
                    emit(null)
                }
        }

    val card: StateFlow<ReportCardState?> = combine(offered, dismissed, sharing) { month, closed, busy ->
        month?.takeIf { it != closed }?.let { ReportCardState(it, isSharing = busy) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Closes the card for the month it shows; the next month's card is a new one. */
    fun dismiss() {
        val month = card.value?.month ?: return
        preferences.dismiss(month)
        dismissed.value = month
    }

    /** Asks Tracking to open on the card's month; the screen then switches to that tab. */
    fun view() {
        val month = card.value?.month ?: return
        windowRequest.post(TrackingWindow.Period(TrackingPeriod.MONTH, month.atDay(1)))
    }

    /** Builds the card's month as a PDF and answers with [ReportCardEvent]; a second tap while building does nothing. */
    fun share() {
        val month = card.value?.month ?: return
        if (!sharing.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                val report = maker.make(ReportCardWindow.rangeOf(month))
                val file = withContext(defaultDispatcher) { files.store(report) }
                mutableEvents.send(ReportCardEvent.Share(file))
            } catch (error: CancellationException) {
                throw error
            } catch (error: WalletException.MissingRate) {
                mutableEvents.send(ReportCardEvent.Failed(UiMessage.MissingRate(error.code)))
            } catch (error: WalletException.UnreadableRow) {
                mutableEvents.send(ReportCardEvent.Failed(UiMessage.DataUnreadable))
            } catch (error: Exception) {
                errors.report("The report card could not build the PDF", error)
                mutableEvents.send(ReportCardEvent.Failed(UiMessage.Unexpected))
            } finally {
                sharing.value = false
            }
        }
    }

    /** The share sheet could not open; the screen reports it here so it is logged like the other failures. */
    fun onShareLaunchFailed(error: Exception) {
        errors.report("The report card could not open the share sheet", error)
        mutableEvents.trySend(ReportCardEvent.Failed(UiMessage.Unexpected))
    }

    private companion object { const val STOP_TIMEOUT_MS = 5_000L }
}
