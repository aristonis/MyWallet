package org.aristonis.mywallet.ui.debt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.domain.port.UnreadableDebtEntry
import org.aristonis.mywallet.domain.port.UnreadableRowRef
import org.aristonis.mywallet.ui.transaction.TransactionRowType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class DebtsViewModelTest {
    private val work = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(work)
    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun kotlinx.coroutines.test.TestScope.watch(rig: DebtScreenRig, owned: MutableList<ViewModel>): DebtsViewModel {
        val vm = rig.list().also { owned.add(it) }
        backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return vm
    }

    private fun DebtSideLine.withoutOverview() = copy(overview = null)

    private val eurRate = mapOf("EUR" to BigDecimal("1.25"))

    @Test fun aPersonWithTwoCurrenciesAndBothSidesMapsToLinesWithTheirTextsAndDebtIds() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val iOweUsd = screenDebt(1, "Ali")
            val theyOweUsd = screenDebt(2, "Ali", DebtSide.OWED_TO_ME)
            val iOweEur = screenDebt(3, "Ali", code = "EUR")
            val rig = DebtScreenRig(listOf(iOweUsd, theyOweUsd, iOweEur),
                listOf(screenOpening(iOweUsd), screenOpening(theyOweUsd, "30"), screenOpening(iOweEur, "8")), work)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            val vm = watch(rig, owned)

            assertFalse(vm.state.value.isLoading)
            val ali = vm.state.value.active.single()
            assertEquals("Ali", ali.name)
            assertEquals(listOf("EUR", "USD"), ali.lines.map { it.currencyCode })
            val eur = ali.lines[0]
            assertEquals(DebtSideLine(3, "8.00 EUR", "\u2248 10.00 USD", DebtState.OPEN), eur.iOwe?.withoutOverview())
            assertNull(eur.owedToMe)
            assertNull(eur.netDisplay)
            val usd = ali.lines[1]
            assertEquals(DebtSideLine(1, "10.00 USD", null, DebtState.OPEN), usd.iOwe?.withoutOverview())
            assertEquals(DebtSideLine(2, "30.00 USD", null, DebtState.OPEN), usd.owedToMe?.withoutOverview())
            assertEquals("+20.00 USD", usd.netDisplay)
            assertEquals(DebtTotalsText("30.00 USD", "20.00 USD", "+10.00 USD"), ali.totals)
            assertEquals(DebtTotalsText("30.00 USD", "20.00 USD", "+10.00 USD"), vm.state.value.totals)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aMissingRateGivesNoHintKeepsTheOwnAmountAndReachesTheScreenTotals() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali", code = "EUR")
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt)), work)
            val vm = watch(rig, owned)

            val line = vm.state.value.active.single().lines.single()
            assertEquals(DebtSideLine(1, "10.00 EUR", null, DebtState.OPEN), line.iOwe?.withoutOverview())
            assertEquals(listOf("EUR"), vm.state.value.totals?.missingCurrencies)
            assertEquals(listOf("EUR"), vm.state.value.active.single().totals.missingCurrencies)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            runCurrent()
            assertEquals("\u2248 12.50 USD", vm.state.value.active.single().lines.single().iOwe?.inMainCurrencyHint)
            assertTrue(vm.state.value.totals!!.missingCurrencies.isEmpty())
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun anOverpaidDebtShowsItsOwnNegativeAmountWithoutAHint() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val negative = screenDebt(4, "Zaid", code = "EUR")
            val rig = DebtScreenRig(listOf(negative), listOf(screenOpening(negative),
                Transaction.WriteOff(7, negative.side, negative.id, Money.of("13", "EUR"), 7, date = screenDay)), work)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            val vm = watch(rig, owned)

            val side = vm.state.value.active.single().lines.single().iOwe!!
            assertEquals("-3.00 EUR", side.amountDisplay)
            assertNull(side.inMainCurrencyHint)
            assertTrue(side.isBelowZero)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun settledPeopleAreSeparatedFromActiveOnes() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val open = screenDebt(1, "Ali")
            val settled = screenDebt(3, "Omar")
            val rig = DebtScreenRig(listOf(open, settled, screenDebt(5, "Hidden")),
                listOf(screenOpening(open), screenOpening(settled, "5"),
                    Transaction.WriteOff(6, settled.side, settled.id, Money.of("5", "USD"), 7, date = screenDay)), work)
            val vm = watch(rig, owned)

            assertEquals(listOf("Ali"), vm.state.value.active.map { it.name })
            assertEquals(listOf("Omar"), vm.state.value.settled.map { it.name })
            assertEquals(DebtState.SETTLED, vm.state.value.settled.single().lines.single().iOwe?.state)
            assertEquals(3L, vm.state.value.settled.single().lines.single().iOwe?.debtId)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aFailedReadReportsTheErrorAndRetryRecoversTheRowsWithoutCreatingAnEmptyWallet() = runTest(work) {
        val ownedViewModels = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali")
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt)), work)
            rig.readFailure = IllegalStateException("unreadable debt row")
            val vm = rig.list().also { ownedViewModels.add(it) }
            backgroundScope.launch { vm.state.collect {} }
            runCurrent()
            assertTrue(vm.state.value.loadFailed)
            assertFalse(vm.state.value.isLoading)
            assertEquals(1, rig.errors.reported.size)
            rig.readFailure = null
            vm.retry()
            runCurrent()
            assertFalse(vm.state.value.loadFailed)
            assertEquals(listOf(1L), vm.state.value.active.flatMap { p -> p.lines.mapNotNull { it.iOwe?.debtId } })
        } finally {
            ownedViewModels.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun anUnreadableKindElsewhereInTheLedgerDoesNotBlockTheDebtsList() = runTest(work) {
        val ownedViewModels = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali")
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt)), work)
            rig.unknown.value = UnreadableRowRef(90, "UNKNOWN")
            val vm = rig.list().also { ownedViewModels.add(it) }
            backgroundScope.launch { vm.state.collect {} }
            runCurrent()
            assertFalse(vm.state.value.loadFailed)
            assertEquals(1, vm.state.value.active.size)
        } finally {
            ownedViewModels.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun refreshTodayUsesTheNewZoneWithoutAnyWalletWrite() = runTest(work) {
        val ownedViewModels = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali").copy(dueDate = screenDay)
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt)), work)
            rig.clock = Clock.fixed(Instant.parse("2026-10-12T23:00:00Z"), ZoneOffset.UTC)
            val vm = rig.list().also { ownedViewModels.add(it) }
            backgroundScope.launch { vm.state.collect {} }
            runCurrent()
            assertEquals(DebtState.OPEN, vm.state.value.active.single().lines.single().iOwe?.state)
            rig.clock = rig.clock.withZone(ZoneOffset.ofHours(3))
            vm.refreshToday()
            runCurrent()
            assertEquals(DebtState.OVERDUE, vm.state.value.active.single().lines.single().iOwe?.state)
        } finally {
            ownedViewModels.forEach { it.viewModelScope.cancel() }
        }
    }

    private fun repayment(id: Long, debt: org.aristonis.mywallet.domain.model.Debt, amount: String, interest: String? = null) =
        Transaction.Repayment(id = id, side = debt.side, accountId = 1, debtId = debt.id,
            accountAmount = Money.of(amount, debt.currencyCode), principal = Money.of(amount, debt.currencyCode),
            interest = interest?.let { Money.of(it, debt.currencyCode) },
            interestCategoryId = interest?.let { 7L }, date = screenDay)

    @Test fun eachSideShowsWhatHappenedAndWhatIsLeftAndThePersonNetStaysInTheCurrency() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val iOwe = screenDebt(1, "Ali")
            val theyOwe = screenDebt(2, "Ali", DebtSide.OWED_TO_ME)
            val rig = DebtScreenRig(listOf(iOwe, theyOwe),
                listOf(screenOpening(iOwe, "100", 1), repayment(3, iOwe, "20"),
                    screenOpening(theyOwe, "150", 2), repayment(4, theyOwe, "50")), work)
            val line = watch(rig, owned).state.value.active.single().lines.single()

            val borrowed = line.iOwe!!
            assertEquals(DebtFigure("100.00 USD", null), borrowed.overview!!.original)
            assertEquals(DebtFigure("20.00 USD", null), borrowed.overview!!.paidBack)
            assertNull(borrowed.overview!!.writtenOff)
            assertEquals("80.00 USD", borrowed.amountDisplay)
            val lent = line.owedToMe!!
            assertEquals(DebtFigure("150.00 USD", null), lent.overview!!.original)
            assertEquals(DebtFigure("50.00 USD", null), lent.overview!!.paidBack)
            assertEquals("100.00 USD", lent.amountDisplay)
            assertEquals("+20.00 USD", line.netDisplay)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aWriteOffAppearsAsItsOwnFigureOnlyWhenThereIsOne() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali", DebtSide.OWED_TO_ME)
            val rig = DebtScreenRig(listOf(debt),
                listOf(screenOpening(debt, "100", 1), repayment(2, debt, "20"),
                    Transaction.WriteOff(3, debt.side, debt.id, Money.of("30", "USD"), 7, date = screenDay)), work)
            val side = watch(rig, owned).state.value.active.single().lines.single().owedToMe!!

            assertEquals(DebtFigure("30.00 USD", null), side.overview!!.writtenOff)
            assertEquals("50.00 USD", side.amountDisplay)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun everyFigureGetsAMainCurrencyHintOnlyWhenTheCurrencyHasARateAndIsNotTheMainOne() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val eur = screenDebt(1, "Ali", code = "EUR")
            val usd = screenDebt(2, "Ali", DebtSide.OWED_TO_ME)
            val rig = DebtScreenRig(listOf(eur, usd),
                listOf(screenOpening(eur, "100", 1), repayment(3, eur, "20"), screenOpening(usd, "10", 2)), work)
            val vm = watch(rig, owned)
            val noRate = vm.state.value.active.single().lines.first { it.currencyCode == "EUR" }.iOwe!!
            assertNull(noRate.overview!!.original.inMainCurrencyHint)
            assertNull(noRate.inMainCurrencyHint)

            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            runCurrent()
            val lines = vm.state.value.active.single().lines
            val withRate = lines.first { it.currencyCode == "EUR" }.iOwe!!
            assertEquals(DebtFigure("100.00 EUR", "\u2248 125.00 USD"), withRate.overview!!.original)
            assertEquals(DebtFigure("20.00 EUR", "\u2248 25.00 USD"), withRate.overview!!.paidBack)
            assertEquals("\u2248 100.00 USD", withRate.inMainCurrencyHint)
            val main = lines.first { it.currencyCode == "USD" }.owedToMe!!
            assertNull(main.overview!!.original.inMainCurrencyHint)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun theHistoryIsCollapsedByDefaultAndEachPersonKeepsItsOwnToggle() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val ali = screenDebt(1, "Ali")
            val omar = screenDebt(2, "Omar")
            val rig = DebtScreenRig(listOf(ali, omar), listOf(screenOpening(ali), screenOpening(omar)), work)
            val vm = watch(rig, owned)
            assertEquals(listOf(false, false), vm.state.value.active.map { it.isHistoryExpanded })

            vm.toggleHistory("ali")
            runCurrent()
            assertEquals(listOf(true, false), vm.state.value.active.map { it.isHistoryExpanded })
            vm.toggleHistory("ali")
            runCurrent()
            assertEquals(listOf(false, false), vm.state.value.active.map { it.isHistoryExpanded })
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun theHistoryListsEveryEntryOfThePersonNewestFirstWithPrincipalOnlyAndInterestApart() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val iOwe = screenDebt(1, "Ali", code = "EUR")
            val theyOwe = screenDebt(2, "Ali", DebtSide.OWED_TO_ME)
            val other = screenDebt(3, "Omar")
            val rig = DebtScreenRig(listOf(iOwe, theyOwe, other),
                listOf(screenOpening(iOwe, "100", 1), screenOpening(theyOwe, "40", 2), screenOpening(other, "9", 3),
                    repayment(4, iOwe, "20", interest = "2")), work)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            val vm = watch(rig, owned)
            vm.toggleHistory("ali")
            runCurrent()
            val ali = vm.state.value.active.first { it.name == "Ali" }

            assertEquals(listOf(4L, 2L, 1L), ali.history.map { it.entry.id })
            val repaid = ali.history.first()
            assertEquals(TransactionRowType.REPAYMENT_PAID, repaid.kind)
            assertEquals(1L, repaid.debtId)
            assertEquals("20.00 EUR", repaid.amountDisplay)
            assertEquals("\u2248 25.00 USD", repaid.inMainCurrencyHint)
            assertEquals("2.00 EUR", repaid.interestDisplay)
            val lent = ali.history[1]
            assertEquals(TransactionRowType.OWED_BEFORE, lent.kind)
            assertEquals("40.00 USD", lent.amountDisplay)
            assertNull(lent.inMainCurrencyHint)
            assertNull(lent.interestDisplay)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun anUnreadableEntryKeepsTheListLoadedAndOnlyThatPersonShowsHistoryUnavailable() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val ali = screenDebt(1, "Ali")
            val omar = screenDebt(2, "Omar")
            val rig = DebtScreenRig(listOf(ali, omar), listOf(screenOpening(ali), screenOpening(omar, "4")), work)
            val failure = WalletException.UnreadableRow(9, "FROM_THE_FUTURE")
            rig.unreadableOnDebts.value = listOf(UnreadableDebtEntry(failure, setOf(1L)))
            val vm = watch(rig, owned)

            assertFalse(vm.state.value.loadFailed)
            assertEquals(true, vm.state.value.totals?.includesUncheckedBalance)
            val people = vm.state.value.active.associateBy { it.name }
            val aliCard = people.getValue("Ali")
            assertTrue(aliCard.isHistoryUnavailable)
            assertTrue(aliCard.history.isEmpty())
            assertEquals("10.00 USD", aliCard.lines.single().iOwe?.amountDisplay)
            assertNull(aliCard.lines.single().iOwe?.overview)
            val omarCard = people.getValue("Omar")
            assertFalse(omarCard.isHistoryUnavailable)
            assertEquals(1, omarCard.historyCount)
            vm.toggleHistory("omar")
            runCurrent()
            assertEquals(listOf(2L), vm.state.value.active.first { it.name == "Omar" }.history.map { it.entry.id })
            assertNotNull(omarCard.lines.single().iOwe?.overview)
            assertEquals(listOf<Throwable>(failure), rig.errors.reported)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aZeroFigureStaysVisibleButGetsNoMainCurrencyHint() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali", code = "EUR")
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt, "100", 1)), work)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            val side = watch(rig, owned).state.value.active.single().lines.single().iOwe!!

            assertEquals(DebtFigure("0.00 EUR", null), side.overview!!.paidBack)
            assertEquals(DebtFigure("100.00 EUR", "\u2248 125.00 USD"), side.overview!!.original)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun theTotalsAreNotFlaggedWhenEveryHistoryIsReadable() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val ali = screenDebt(1, "Ali")
            val rig = DebtScreenRig(listOf(ali), listOf(screenOpening(ali)), work)
            val vm = watch(rig, owned)

            assertEquals(false, vm.state.value.totals?.includesUncheckedBalance)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aCollapsedPersonCarriesOnlyTheHistoryCountAndTheItemsAppearOnceOpened() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val ali = screenDebt(1, "Ali")
            val omar = screenDebt(2, "Omar")
            val rig = DebtScreenRig(listOf(ali, omar),
                listOf(screenOpening(ali, "10", 1), repayment(3, ali, "2"), screenOpening(omar, "4", 2)), work)
            val vm = watch(rig, owned)

            val closed = vm.state.value.active.associateBy { it.name }
            assertTrue(closed.getValue("Ali").history.isEmpty())
            assertEquals(2, closed.getValue("Ali").historyCount)
            assertEquals(1, closed.getValue("Omar").historyCount)

            vm.toggleHistory("ali")
            runCurrent()
            val open = vm.state.value.active.associateBy { it.name }
            assertEquals(listOf(3L, 1L), open.getValue("Ali").history.map { it.entry.id })
            assertTrue(open.getValue("Omar").history.isEmpty())
            assertEquals(1, open.getValue("Omar").historyCount)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun oneEntryUnreadableOnTwoPeoplesDebtsFlagsBothLeavesTheThirdAndWarnsTheTotals() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val ali = screenDebt(1, "Ali")
            val omar = screenDebt(2, "Omar")
            val sami = screenDebt(3, "Sami")
            val rig = DebtScreenRig(listOf(ali, omar, sami),
                listOf(screenOpening(ali), screenOpening(omar), screenOpening(sami)), work)
            val failure = WalletException.UnreadableRow(9, "FROM_THE_FUTURE")
            rig.unreadableOnDebts.value = listOf(UnreadableDebtEntry(failure, setOf(1L, 2L)))
            val vm = watch(rig, owned)

            val people = vm.state.value.active.associateBy { it.name }
            assertTrue(people.getValue("Ali").isHistoryUnavailable)
            assertTrue(people.getValue("Omar").isHistoryUnavailable)
            assertFalse(people.getValue("Sami").isHistoryUnavailable)
            assertNotNull(people.getValue("Sami").lines.single().iOwe?.overview)
            assertEquals(true, vm.state.value.totals?.includesUncheckedBalance)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun anUnreadableEntryIsReportedOnceAcrossRepeatedReads() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val ali = screenDebt(1, "Ali")
            val rig = DebtScreenRig(listOf(ali), listOf(screenOpening(ali)), work)
            val failure = WalletException.UnreadableRow(9, "FROM_THE_FUTURE")
            rig.unreadableOnDebts.value = listOf(UnreadableDebtEntry(failure, setOf(1L)))
            val vm = watch(rig, owned)

            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            runCurrent()
            rig.entries.restoreSnapshot(listOf(screenOpening(ali), screenOpening(ali, "5", 2)))
            runCurrent()

            assertTrue(vm.state.value.active.single().isHistoryUnavailable)
            assertEquals(listOf<Throwable>(failure), rig.errors.reported)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aPersonWhoseOnlyDebtIsOverpaidStaysActiveWithZeroNetAndNeedsNoRate() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val negative = screenDebt(4, "Zaid", code = "EUR")
            val rig = DebtScreenRig(listOf(negative), listOf(screenOpening(negative),
                Transaction.WriteOff(7, negative.side, negative.id, Money.of("13", "EUR"), 7, date = screenDay)), work)
            val state = watch(rig, owned).state.value

            val zaid = state.active.single()
            assertTrue(state.settled.isEmpty())
            assertEquals("0.00 USD", zaid.totals.net)
            assertTrue(zaid.totals.missingCurrencies.isEmpty())
            assertTrue(state.totals!!.missingCurrencies.isEmpty())
            assertEquals("-3.00 EUR", zaid.lines.single().iOwe?.amountDisplay)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }
}
