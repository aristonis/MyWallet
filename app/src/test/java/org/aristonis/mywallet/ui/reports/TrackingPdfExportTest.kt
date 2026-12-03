package org.aristonis.mywallet.ui.reports

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.aristonis.mywallet.RecordingErrorReporter
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.TrackingPeriod
import org.aristonis.mywallet.domain.model.TrackingWindow
import org.aristonis.mywallet.domain.port.UnreadableRowRef
import org.aristonis.mywallet.ui.HealthLedger
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.reports.pdf.PdfReport
import org.aristonis.mywallet.ui.reports.pdf.PdfReportMaker
import org.aristonis.mywallet.ui.reports.pdf.ReportShareFiles
import org.aristonis.mywallet.ui.settings.DocumentIo
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

/** The PDF export prepares everything that can fail before a document is picked or a chooser opens. */
@OptIn(ExperimentalCoroutinesApi::class)
class TrackingPdfExportTest {
    @get:Rule val folder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val march = DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
    private val bytes = byteArrayOf(37, 80, 68, 70)
    private val errors = RecordingErrorReporter()
    private val ledger = HealthLedger()
    private val requested = mutableListOf<DateRange>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val goodMaker = PdfReportMaker { range ->
        requested += range
        PdfReport("report-${range.start}.pdf", bytes)
    }

    private object NoDocuments : DocumentIo {
        override suspend fun write(uri: android.net.Uri, block: suspend (java.io.OutputStream) -> Unit) =
            error("the picker glue belongs to the device test")
        override suspend fun read(uri: android.net.Uri, block: suspend (java.io.InputStream) -> Unit) =
            error("the PDF export never imports documents")
    }

    private fun TestScope.export(
        maker: PdfReportMaker = goodMaker,
        saved: SavedStateHandle = SavedStateHandle(),
    ) = TrackingPdfExport(
        scope = this, dispatcher = dispatcher, health = ledger.health(), maker = maker, documents = NoDocuments,
        files = ReportShareFiles(File(folder.root, "reports")), errors = errors, savedState = saved,
    )

    @Test
    fun savingWritesTheRenderedBytesToTheChosenDocument() = runTest {
        val export = export()
        export.prepareSave(march)
        runCurrent()
        assertEquals(ReportsExportState.Ready("report-2026-03-01.pdf"), export.state.value)
        export.pickerLaunched()

        val output = ByteArrayOutputStream()
        export.write { block -> block(output) }

        assertEquals(listOf(march), requested)
        assertArrayEquals(bytes, output.toByteArray())
        assertEquals(ReportsExportState.Success, export.state.value)
    }

    @Test
    fun cancellingThePickerDropsTheReportAndAllowsANewExport() = runTest {
        val export = export()
        export.prepareSave(march)
        runCurrent()
        export.pickerLaunched()

        export.complete(null)

        assertEquals(ReportsExportState.Idle, export.state.value)
        var writes = 0
        export.write { writes++ }
        assertEquals(0, writes)
    }

    @Test
    fun sharingWritesTheFileToTheShareFolderAndOffersIt() = runTest {
        val export = export()
        export.prepareShare(march)
        runCurrent()

        val ready = export.state.value as ReportsExportState.ShareReady
        assertEquals(File(File(folder.root, "reports"), "report-2026-03-01.pdf"), ready.file)
        assertArrayEquals(bytes, ready.file.readBytes())
        export.shareHandedOver()
        assertEquals(ReportsExportState.Idle, export.state.value)
    }

    @Test
    fun aMissingRateIsAnErrorForBothWaysOutAndLeavesNoFile() = runTest {
        val broken = PdfReportMaker { throw WalletException.MissingRate("EUR") }
        listOf<(TrackingPdfExport) -> Unit>({ it.prepareSave(march) }, { it.prepareShare(march) }).forEach { start ->
            val export = export(broken)
            start(export)
            runCurrent()
            assertEquals(ReportsExportState.Error(UiMessage.MissingRate("EUR")), export.state.value)
            export.consumeResult()
            assertEquals(ReportsExportState.Idle, export.state.value)
        }
        assertFalse(File(folder.root, "reports").exists())
    }

    @Test
    fun tooManyEntriesIsAReportedErrorNotACrash() = runTest {
        val export = export(PdfReportMaker { error("too many entries after 2026-03-01 to build the report") })

        export.prepareShare(march)
        runCurrent()

        assertEquals(ReportsExportState.Error(UiMessage.Unexpected), export.state.value)
        assertEquals(1, errors.reported.size)
    }

    @Test
    fun anUnreadableEntryStopsTheExportBeforeAnyReportIsBuilt() = runTest {
        ledger.unknownKind.value = UnreadableRowRef(5, "FUTURE")
        val export = export()

        export.prepareSave(march)
        runCurrent()

        assertEquals(ReportsExportState.Error(UiMessage.DataUnreadable), export.state.value)
        assertTrue(requested.isEmpty())
    }

    @Test
    fun aSecondRequestWhilePreparingIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        val export = export(PdfReportMaker { range -> requested += range; gate.await(); PdfReport("a.pdf", bytes) })

        export.prepareSave(march)
        export.prepareShare(march)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, requested.size)
        assertEquals(ReportsExportState.Ready("a.pdf"), export.state.value)
    }

    @Test
    fun aPickerResultAfterProcessDeathAsksForANewExport() = runTest {
        val saved = SavedStateHandle()
        val first = export(saved = saved)
        first.prepareSave(march)
        runCurrent()
        first.pickerLaunched()

        val restored = export(saved = saved)
        assertEquals(ReportsExportState.AwaitingDestination, restored.state.value)
        var writes = 0
        restored.write { writes++ }

        assertEquals(0, writes)
        assertEquals(ReportsExportState.Error(UiMessage.PdfExportInterrupted), restored.state.value)
    }

    @Test
    fun exportIsOfferedOnlyWhenTheReportIsReadableAndNoExportIsRunning() {
        val ready = ReportsData.Ready("1", "2", "3", emptyList(), emptyList())
        val window = TrackingWindow.Period(TrackingPeriod.MONTH, march.start)

        assertTrue(canExport(ReportsUiState(window, ready), ReportsExportState.Idle, ReportsExportState.Idle))
        assertFalse(canExport(ReportsUiState(window), ReportsExportState.Idle, ReportsExportState.Idle))
        assertFalse(canExport(ReportsUiState(window, ReportsData.MissingRate("EUR")), ReportsExportState.Idle,
            ReportsExportState.Idle))
        assertFalse(canExport(ReportsUiState(window, ready, loadFailed = true), ReportsExportState.Idle,
            ReportsExportState.Idle))
        assertFalse(canExport(ReportsUiState(window, ready), ReportsExportState.Preparing, ReportsExportState.Idle))
        assertFalse(canExport(ReportsUiState(window, ready), ReportsExportState.Idle, ReportsExportState.Preparing))
    }
}
