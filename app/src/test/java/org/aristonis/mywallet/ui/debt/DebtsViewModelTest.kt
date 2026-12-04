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
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.domain.port.UnreadableDebtEntry
import org.aristonis.mywallet.domain.port.UnreadableRowRef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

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

    private val eurRate = mapOf("EUR" to BigDecimal("1.25"))

    private fun DebtPersonRow.tones() = net.parts.map { it.tone }

    @Test fun aPersonRowShowsTheNetInTheMainCurrencyWithItsSignAndTone() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val theyOwe = screenDebt(1, "Ali", DebtSide.OWED_TO_ME, "EUR")
            val iOwe = screenDebt(2, "Ali")
            val rig = DebtScreenRig(listOf(theyOwe, iOwe),
                listOf(screenOpening(theyOwe, "100"), screenOpening(iOwe, "50")), work)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            val ali = watch(rig, owned).state.value.active.single()

            assertEquals("ali", ali.key)
            assertEquals("Ali", ali.name)
            assertEquals("+75.00 USD", ali.net.text)
            assertEquals(listOf(DebtTone.POSITIVE), ali.tones())
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aPersonIOweIsNegativeAndAnOverpaidBalanceCountsAsZeroLikeTheTotals() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val iOwe = screenDebt(1, "Omar")
            val overpaid = screenDebt(2, "Omar", DebtSide.OWED_TO_ME)
            val rig = DebtScreenRig(listOf(iOwe, overpaid), listOf(screenOpening(iOwe, "30"), screenOpening(overpaid, "5"),
                Transaction.WriteOff(7, overpaid.side, overpaid.id, Money.of("8", "USD"), 7, date = screenDay)), work)
            val omar = watch(rig, owned).state.value.active.single()

            assertEquals("-30.00 USD", omar.net.text)
            assertEquals(listOf(DebtTone.NEGATIVE), omar.tones())
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aSettledPersonShowsAMutedZeroAndSitsAfterTheActiveOnes() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val open = screenDebt(1, "Zaid")
            val settled = screenDebt(3, "Ali")
            val rig = DebtScreenRig(listOf(open, settled, screenDebt(5, "Hidden")),
                listOf(screenOpening(open), screenOpening(settled, "5"),
                    Transaction.WriteOff(6, settled.side, settled.id, Money.of("5", "USD"), 7, date = screenDay)), work)
            val state = watch(rig, owned).state.value

            assertEquals(listOf("Zaid"), state.active.map { it.name })
            val ali = state.settled.single()
            assertEquals("Ali", ali.name)
            assertEquals("0.00 USD", ali.net.text)
            assertEquals(listOf(DebtTone.NEUTRAL), ali.tones())
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun peopleAreSortedByNameIgnoringCaseWithSettledAfterAllActive() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debts = listOf(screenDebt(1, "zaid"), screenDebt(2, "Omar"), screenDebt(3, "Ali"), screenDebt(4, "Bara"))
            val rig = DebtScreenRig(debts, debts.map { screenOpening(it) } +
                Transaction.WriteOff(9, DebtSide.I_OWE, 3, Money.of("10", "USD"), 7, date = screenDay), work)
            val state = watch(rig, owned).state.value

            assertEquals(listOf("Bara", "Omar", "zaid"), state.active.map { it.name })
            assertEquals(listOf("Ali"), state.settled.map { it.name })
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aMissingRateShowsTheOwnCurrencyNetsAndLeavesThePersonOutOfTheTotals() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val iOweEur = screenDebt(1, "Ali", code = "EUR")
            val theyOweUsd = screenDebt(2, "Ali", DebtSide.OWED_TO_ME)
            val rig = DebtScreenRig(listOf(iOweEur, theyOweUsd), listOf(screenOpening(iOweEur, "8"), screenOpening(theyOweUsd, "30")), work)
            val vm = watch(rig, owned)

            val ali = vm.state.value.active.single()
            assertEquals("-8.00 EUR \u00b7 +30.00 USD", ali.net.text)
            assertEquals(listOf(DebtTone.NEGATIVE, DebtTone.POSITIVE), ali.tones())
            assertEquals(listOf("EUR"), vm.state.value.totals?.missingCurrencies)
            assertEquals("30.00 USD", vm.state.value.totals?.owedToMe)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            runCurrent()
            assertEquals("+20.00 USD", vm.state.value.active.single().net.text)
            assertTrue(vm.state.value.totals!!.missingCurrencies.isEmpty())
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
            assertEquals(listOf("ali"), vm.state.value.active.map { it.key })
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

    @Test fun anUnreadableEntryKeepsTheListLoadedAndWarnsTheTotalsWithoutHidingAnyNet() = runTest(work) {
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
            assertEquals(listOf("-10.00 USD", "-4.00 USD"), vm.state.value.active.map { it.net.text })
            assertEquals(listOf<Throwable>(failure), rig.errors.reported)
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

    @Test fun oneEntryUnreadableOnTwoPeoplesDebtsWarnsTheTotalsOnce() = runTest(work) {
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

            assertEquals(3, vm.state.value.active.size)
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

            assertEquals(true, vm.state.value.totals?.includesUncheckedBalance)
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
            assertEquals("0.00 USD", zaid.net.text)
            assertEquals(listOf(DebtTone.NEUTRAL), zaid.tones())
            assertTrue(state.totals!!.missingCurrencies.isEmpty())
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }
}
