package org.aristonis.mywallet.ui.reports

import android.net.Uri
import androidx.annotation.MainThread
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.aristonis.mywallet.di.ErrorReporter
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.usecase.ObserveLedgerHealth
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.reports.pdf.PdfReport
import org.aristonis.mywallet.ui.reports.pdf.PdfReportMaker
import org.aristonis.mywallet.ui.reports.pdf.ReportShareFiles
import org.aristonis.mywallet.ui.settings.DocumentIo
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException

/**
 * The PDF sibling of [TrackingCsvExport], with the same order of states: the report is built and
 * drawn first, and only then does a document picker open (save) or a file land in the share folder
 * (share). A report that cannot be built (a missing rate, too many entries) is an error value before
 * the user has been asked for anything, and a chosen document is never opened for a report that
 * failed to draw. The finished bytes are held in memory between the picker opening and its result.
 */
internal class TrackingPdfExport(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val health: ObserveLedgerHealth,
    private val maker: PdfReportMaker,
    private val documents: DocumentIo,
    private val files: ReportShareFiles,
    private val errors: ErrorReporter,
    private val savedState: SavedStateHandle,
) {
    private val mutableState = MutableStateFlow<ReportsExportState>(
        if (savedState.get<Boolean>(PICKER_PENDING_KEY) == true) ReportsExportState.AwaitingDestination
        else ReportsExportState.Idle,
    )
    val state: StateFlow<ReportsExportState> = mutableState.asStateFlow()
    private var artifact: PdfReport? = null

    /** Builds the report for [range]; Ready then permits the picker to open. */
    @MainThread
    fun prepareSave(range: DateRange) = prepare(range) { report ->
        artifact = report
        ReportsExportState.Ready(report.fileName)
    }

    /** Builds the report for [range] and stores it for the share sheet; ShareReady then permits it to open. */
    @MainThread
    fun prepareShare(range: DateRange) = prepare(range) { report ->
        ReportsExportState.ShareReady(withContext(dispatcher) { files.store(report) })
    }

    @MainThread
    private fun prepare(range: DateRange, finish: suspend (PdfReport) -> ReportsExportState) {
        if (mutableState.value != ReportsExportState.Idle) return
        mutableState.value = ReportsExportState.Preparing
        scope.launch {
            try {
                health().first()
                val report = maker.make(range)
                mutableState.value = finish(report)
            } catch (error: CancellationException) {
                clear(ReportsExportState.Idle)
                throw error
            } catch (error: WalletException.MissingRate) {
                clear(ReportsExportState.Error(UiMessage.MissingRate(error.code)))
            } catch (error: WalletException.UnreadableRow) {
                clear(ReportsExportState.Error(UiMessage.DataUnreadable))
            } catch (error: Exception) {
                errors.report("PDF report preparation failed", error)
                clear(ReportsExportState.Error(UiMessage.Unexpected))
            } catch (error: OutOfMemoryError) {
                // A long history is read and drawn in memory; the half-built report is garbage once this attempt ends.
                errors.report("PDF report preparation ran out of memory", error)
                clear(ReportsExportState.Error(UiMessage.Unexpected))
            }
        }
    }

    @MainThread
    fun pickerLaunched() {
        if (mutableState.value is ReportsExportState.Ready) {
            savedState[PICKER_PENDING_KEY] = true
            mutableState.value = ReportsExportState.AwaitingDestination
        }
    }

    @MainThread
    fun pickerFailed(error: Exception) {
        if (mutableState.value != ReportsExportState.AwaitingDestination) return
        errors.report("PDF export document picker failed", error)
        clear(ReportsExportState.Error(UiMessage.Unexpected))
    }

    /** The share sheet was handed the file; nothing is left to wait for. */
    @MainThread
    fun shareHandedOver() {
        if (mutableState.value is ReportsExportState.ShareReady) clear(ReportsExportState.Idle)
    }

    @MainThread
    fun shareFailed(error: Exception) {
        if (mutableState.value !is ReportsExportState.ShareReady) return
        errors.report("PDF share sheet failed", error)
        clear(ReportsExportState.Error(UiMessage.Unexpected))
    }

    @MainThread
    fun complete(uri: Uri?) {
        if (mutableState.value != ReportsExportState.AwaitingDestination) return
        if (uri == null) {
            clear(ReportsExportState.Idle)
            return
        }
        val report = consumeDestination() ?: return
        scope.launch { writeArtifact(report) { block -> documents.write(uri, block) } }
    }

    /** Marks success only after the document owner has flushed and closed its stream. */
    suspend fun write(open: suspend (suspend (OutputStream) -> Unit) -> Unit): Unit =
        withContext(Dispatchers.Main.immediate) {
            val report = consumeDestination() ?: return@withContext
            writeArtifact(report, open)
        }

    /** Only an external picker remains pending; consume its callback before starting any write job. */
    @MainThread
    private fun consumeDestination(): PdfReport? {
        if (mutableState.value != ReportsExportState.AwaitingDestination) return null
        savedState[PICKER_PENDING_KEY] = false
        val report = artifact
        if (report == null) {
            // The result outlived the process, and the report was only in memory: build it again rather
            // than open an empty document.
            clear(ReportsExportState.Error(UiMessage.PdfExportInterrupted))
            return null
        }
        artifact = null
        mutableState.value = ReportsExportState.Writing
        return report
    }

    /**
     * Opening the document has already emptied it, so a write that stopped half-way would leave a
     * short file under a name the user chose. Once started, the write therefore runs to its end even
     * when the screen goes away; the bytes are already drawn, so it only copies them.
     */
    private suspend fun writeArtifact(report: PdfReport, open: suspend (suspend (OutputStream) -> Unit) -> Unit): Unit =
        withContext(NonCancellable) {
            try {
                open { output -> output.write(report.bytes) }
                clear(ReportsExportState.Success)
            } catch (error: CancellationException) {
                clear(ReportsExportState.Idle)
                throw error
            } catch (error: Exception) {
                errors.report("PDF export document write failed", error)
                clear(ReportsExportState.Error(UiMessage.Unexpected))
            }
        }

    @MainThread
    fun consumeResult() {
        if (mutableState.value is ReportsExportState.Error || mutableState.value == ReportsExportState.Success) {
            clear(ReportsExportState.Idle)
        }
    }

    @MainThread
    private fun clear(next: ReportsExportState) {
        savedState[PICKER_PENDING_KEY] = false
        artifact = null
        mutableState.value = next
    }

    private companion object {
        const val PICKER_PENDING_KEY = "tracking_pdf_picker_pending"
    }
}

/**
 * Whether the export menu is usable: the figures on screen are readable (not loading, failed or
 * missing a rate) and neither export is already running.
 */
internal fun canExport(state: ReportsUiState, vararg exports: ReportsExportState): Boolean =
    !state.loadFailed && state.data is ReportsData.Ready && exports.all { it == ReportsExportState.Idle }
