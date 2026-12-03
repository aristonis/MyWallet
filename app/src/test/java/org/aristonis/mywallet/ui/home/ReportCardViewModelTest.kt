package org.aristonis.mywallet.ui.home

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.aristonis.mywallet.RecordingErrorReporter
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.TrackingPeriod
import org.aristonis.mywallet.domain.model.TrackingWindow
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.ui.debt.TodaySource
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.reports.TrackingWindowRequest
import org.aristonis.mywallet.ui.reports.pdf.PdfReport
import org.aristonis.mywallet.ui.reports.pdf.PdfReportMaker
import org.aristonis.mywallet.ui.reports.pdf.ReportShareFiles
import org.aristonis.mywallet.ui.transaction.FakeEntryRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ReportCardViewModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val errors = RecordingErrorReporter()
    private val request = TrackingWindowRequest { 0L }
    private val march = YearMonth.of(2026, 3)
    private var day: LocalDate = LocalDate.of(2026, 4, 3)
    private val today = TodaySource { Clock.fixed(day.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC) }
    private val requested = mutableListOf<DateRange>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakePreferences(var dismissed: YearMonth? = null) : ReportCardPreferences {
        override fun dismissedMonth(): YearMonth? = dismissed
        override fun dismiss(month: YearMonth) { dismissed = month }
    }

    private val maker = PdfReportMaker { range ->
        requested += range
        PdfReport("r.pdf", byteArrayOf(1))
    }

    private fun entry(date: LocalDate) =
        Transaction.Expense(id = 0, accountId = 1, amount = Money.of("5", "USD"), categoryId = 7, date = date)

    private fun TestScope.viewModel(
        entries: FakeEntryRepository,
        preferences: FakePreferences = FakePreferences(),
        reportMaker: PdfReportMaker = maker,
    ): ReportCardViewModel {
        val vm = ReportCardViewModel(
            entries = entries, today = today, preferences = preferences, maker = reportMaker,
            files = ReportShareFiles(File(folder.root, "reports")), windowRequest = request,
            defaultDispatcher = dispatcher, errors = errors,
        )
        backgroundScope.launch { vm.card.collect {} }
        runCurrent()
        return vm
    }

    private fun lastMonthEntries() = FakeEntryRepository(listOf(entry(LocalDate.of(2026, 3, 15))))

    @Test
    fun theCardShowsOnTheFirstAndSeventhDayWhenLastMonthHasAnEntry() = runTest {
        day = LocalDate.of(2026, 4, 1)
        val vm = viewModel(lastMonthEntries())
        assertEquals(march, vm.card.value?.month)

        day = LocalDate.of(2026, 4, 7)
        today.refresh()
        runCurrent()
        assertEquals(march, vm.card.value?.month)
    }

    @Test
    fun theCardGoesWhenTheDayPassesTheSeventhWithoutARestart() = runTest {
        day = LocalDate.of(2026, 4, 7)
        val vm = viewModel(lastMonthEntries())
        assertEquals(march, vm.card.value?.month)

        day = LocalDate.of(2026, 4, 8)
        today.refresh()
        runCurrent()

        assertNull(vm.card.value)
    }

    @Test
    fun theCardStaysHiddenWhenLastMonthHasNoEntry() = runTest {
        val vm = viewModel(FakeEntryRepository(listOf(entry(LocalDate.of(2026, 2, 28)), entry(LocalDate.of(2026, 4, 2)))))

        assertNull(vm.card.value)
    }

    @Test
    fun theCardAppearsWhenTheFirstEntryOfLastMonthIsAdded() = runTest {
        val entries = FakeEntryRepository()
        val vm = viewModel(entries)
        assertNull(vm.card.value)

        entries.insert(entry(LocalDate.of(2026, 3, 31)))
        runCurrent()

        assertEquals(march, vm.card.value?.month)
    }

    @Test
    fun dismissingHidesThatMonthAndIsRememberedByTheNextScreen() = runTest {
        val preferences = FakePreferences()
        val entries = lastMonthEntries()
        val vm = viewModel(entries, preferences)

        vm.dismiss()
        runCurrent()

        assertNull(vm.card.value)
        assertEquals(march, preferences.dismissed)
        assertNull(viewModel(entries, preferences).card.value)
    }

    @Test
    fun theNextMonthsCardShowsAgainAfterADismissal() = runTest {
        val preferences = FakePreferences(dismissed = march)
        val entries = FakeEntryRepository(listOf(entry(LocalDate.of(2026, 3, 15)), entry(LocalDate.of(2026, 4, 15))))
        day = LocalDate.of(2026, 5, 2)

        val vm = viewModel(entries, preferences)

        assertEquals(YearMonth.of(2026, 4), vm.card.value?.month)
    }

    @Test
    fun viewingPostsLastMonthsWindowForTracking() = runTest {
        val vm = viewModel(lastMonthEntries())

        vm.view()

        assertEquals(TrackingWindow.Period(TrackingPeriod.MONTH, LocalDate.of(2026, 3, 1)), request.take())
    }

    @Test
    fun sharingBuildsLastMonthsReportAndOffersTheFile() = runTest {
        val vm = viewModel(lastMonthEntries())

        vm.share()
        runCurrent()

        assertEquals(listOf(DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))), requested)
        val event = vm.events.first() as ReportCardEvent.Share
        assertEquals(File(File(folder.root, "reports"), "r.pdf"), event.file)
        assertEquals(false, vm.card.value?.isSharing)
    }

    @Test
    fun aSecondShareTapWhileBuildingIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        val vm = viewModel(lastMonthEntries(), reportMaker = PdfReportMaker { range ->
            requested += range
            gate.await()
            PdfReport("r.pdf", byteArrayOf(1))
        })

        vm.share()
        runCurrent()
        assertEquals(true, vm.card.value?.isSharing)
        vm.share()
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, requested.size)
    }

    @Test
    fun aMissingRateIsToldNotThrown() = runTest {
        val vm = viewModel(lastMonthEntries(), reportMaker = PdfReportMaker { throw WalletException.MissingRate("EUR") })

        vm.share()
        runCurrent()

        assertEquals(ReportCardEvent.Failed(UiMessage.MissingRate("EUR")), vm.events.first())
        assertEquals(false, vm.card.value?.isSharing)
    }
}
