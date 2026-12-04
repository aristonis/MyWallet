package org.aristonis.mywallet.ui.debt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.domain.port.UnreadableDebtEntry
import org.aristonis.mywallet.ui.transaction.TransactionRowType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class DebtPersonViewModelTest {
    private val work = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(work)
    @After fun tearDown() = Dispatchers.resetMain()

    private val eurRate = mapOf("EUR" to BigDecimal("1.25"))

    private fun TestScope.open(rig: DebtScreenRig, key: String, owned: MutableList<ViewModel>): DebtPersonViewModel {
        val vm = rig.person().also { owned.add(it) }
        vm.load(key)
        backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return vm
    }

    private fun repayment(id: Long, debt: Debt, amount: String, interest: String? = null) =
        Transaction.Repayment(id = id, side = debt.side, accountId = 1, debtId = debt.id,
            accountAmount = Money.of(amount, debt.currencyCode), principal = Money.of(amount, debt.currencyCode),
            interest = interest?.let { Money.of(it, debt.currencyCode) },
            interestCategoryId = interest?.let { 7L }, date = screenDay)

    @Test fun aLinePerDebtShowsItsCurrencySideSignedRemainingAndAMainCurrencyHint() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val iOweUsd = screenDebt(1, "Ali")
            val theyOweUsd = screenDebt(2, "Ali", DebtSide.OWED_TO_ME)
            val iOweEur = screenDebt(3, "Ali", code = "EUR")
            val rig = DebtScreenRig(listOf(iOweUsd, theyOweUsd, iOweEur),
                listOf(screenOpening(iOweUsd), screenOpening(theyOweUsd, "30"), screenOpening(iOweEur, "8")), work)
            rig.fxState.value = rig.fxState.value.copy(ratesToBase = eurRate)
            val person = open(rig, "ali", owned).state.value.person!!

            assertEquals("Ali", person.name)
            assertEquals("+10.00 USD", person.net.text)
            assertEquals(listOf(
                DebtLineRow(3, "EUR", DebtSide.I_OWE, DebtSignedText("-8.00 EUR", DebtTone.NEGATIVE), "≈ 10.00 USD", DebtState.OPEN),
                DebtLineRow(2, "USD", DebtSide.OWED_TO_ME, DebtSignedText("+30.00 USD", DebtTone.POSITIVE), null, DebtState.OPEN),
                DebtLineRow(1, "USD", DebtSide.I_OWE, DebtSignedText("-10.00 USD", DebtTone.NEGATIVE), null, DebtState.OPEN),
            ), person.lines)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun allEntriesRunNewestFirstAcrossCurrenciesAndSidesSignedByTheirEffectOnTheNet() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val iOweEur = screenDebt(1, "Ali", code = "EUR")
            val theyOweUsd = screenDebt(2, "Ali", DebtSide.OWED_TO_ME)
            val other = screenDebt(3, "Omar")
            val rig = DebtScreenRig(listOf(iOweEur, theyOweUsd, other),
                listOf(screenOpening(iOweEur, "100", 1), screenOpening(theyOweUsd, "40", 2), screenOpening(other, "9", 3),
                    repayment(4, iOweEur, "20", interest = "2"),
                    Transaction.WriteOff(5, theyOweUsd.side, theyOweUsd.id, Money.of("10", "USD"), 7, date = screenDay)), work)
            val person = open(rig, "ali", owned).state.value.person!!

            assertEquals(listOf(5L, 4L, 2L, 1L), person.entries.map { it.entry.id })
            assertEquals(listOf("-10.00 USD", "+20.00 EUR", "+40.00 USD", "-100.00 EUR"), person.entries.map { it.amountDisplay })
            assertEquals(listOf(TransactionRowType.WRITE_OFF_LOSS, TransactionRowType.REPAYMENT_PAID,
                TransactionRowType.OWED_BEFORE, TransactionRowType.OWED_BEFORE), person.entries.map { it.kind })
            assertEquals(listOf(2L, 1L, 2L, 1L), person.entries.map { it.debtId })
            assertEquals("2.00 EUR", person.entries[1].interestDisplay)
            assertNull(person.entries[0].interestDisplay)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun repaymentGoesStraightToTheOnlyOpenDebtAndAsksWhichWhenThereAreSeveral() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val usd = screenDebt(1, "Ali")
            val eur = screenDebt(2, "Ali", code = "EUR")
            val rig = DebtScreenRig(listOf(usd, eur), listOf(screenOpening(usd), screenOpening(eur, "8"),
                Transaction.WriteOff(5, eur.side, eur.id, Money.of("8", "EUR"), 7, date = screenDay)), work)
            val vm = open(rig, "ali", owned)
            assertEquals(RepaymentAction.Direct(1), vm.state.value.person!!.repayment)

            rig.entries.restoreSnapshot(listOf(screenOpening(usd), screenOpening(eur, "8")))
            runCurrent()
            val choose = vm.state.value.person!!.repayment as RepaymentAction.Choose
            assertEquals(listOf(2L, 1L), choose.options.map { it.debtId })
            assertEquals(listOf("-8.00 EUR", "-10.00 USD"), choose.options.map { it.remaining.text })
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aSettledPersonOpensWithZeroNetNoRepaymentAndTheirEntries() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Omar")
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt, "5"),
                Transaction.WriteOff(2, debt.side, debt.id, Money.of("5", "USD"), 7, date = screenDay)), work)
            val person = open(rig, "omar", owned).state.value.person!!

            assertEquals("0.00 USD", person.net.text)
            assertEquals(listOf(DebtTone.NEUTRAL), person.net.parts.map { it.tone })
            assertEquals(RepaymentAction.None, person.repayment)
            assertEquals(2, person.entries.size)
            assertEquals(DebtSignedText("0.00 USD", DebtTone.NEUTRAL), person.lines.single().remaining)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun anUnknownKeyEndsLoadingWithNoPersonAndALaterDeletionOfEveryEntryEmptiesTheOpenPage() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali")
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt)), work)
            val missing = open(rig, "nobody", owned)
            assertFalse(missing.state.value.isLoading)
            assertNull(missing.state.value.person)

            val live = open(rig, "ali", owned)
            assertEquals("Ali", live.state.value.person?.name)
            rig.entries.restoreSnapshot(emptyList())
            runCurrent()
            assertNull(live.state.value.person)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun anUnreadableEntryKeepsTheBalancesAndWithholdsOnlyThatPersonsEntries() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val ali = screenDebt(1, "Ali")
            val omar = screenDebt(2, "Omar")
            val rig = DebtScreenRig(listOf(ali, omar), listOf(screenOpening(ali), screenOpening(omar, "4")), work)
            rig.unreadableOnDebts.value = listOf(UnreadableDebtEntry(WalletException.UnreadableRow(9, "FROM_THE_FUTURE"), setOf(1L)))

            val aliPage = open(rig, "ali", owned).state.value.person!!
            assertTrue(aliPage.isHistoryUnavailable)
            assertTrue(aliPage.entries.isEmpty())
            assertEquals("-10.00 USD", aliPage.net.text)
            val omarPage = open(rig, "omar", owned).state.value.person!!
            assertFalse(omarPage.isHistoryUnavailable)
            assertEquals(1, omarPage.entries.size)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun aFailedReadShowsTheErrorAndRetryRecoversThePerson() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali")
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt)), work)
            rig.readFailure = IllegalStateException("unreadable debt row")
            val vm = open(rig, "ali", owned)
            assertTrue(vm.state.value.loadFailed)
            assertEquals(1, rig.errors.reported.size)

            rig.readFailure = null
            vm.retry()
            runCurrent()
            assertFalse(vm.state.value.loadFailed)
            assertEquals("Ali", vm.state.value.person?.name)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun refreshTodayMovesALineToOverdueWithoutAnyWalletWrite() = runTest(work) {
        val owned = mutableListOf<ViewModel>()
        try {
            val debt = screenDebt(1, "Ali").copy(dueDate = screenDay)
            val rig = DebtScreenRig(listOf(debt), listOf(screenOpening(debt)), work)
            rig.clock = Clock.fixed(Instant.parse("2026-10-12T23:00:00Z"), ZoneOffset.UTC)
            val vm = open(rig, "ali", owned)
            assertEquals(DebtState.OPEN, vm.state.value.person!!.lines.single().state)

            rig.clock = rig.clock.withZone(ZoneOffset.ofHours(3))
            vm.refreshToday()
            runCurrent()
            assertEquals(DebtState.OVERDUE, vm.state.value.person!!.lines.single().state)
        } finally {
            owned.forEach { it.viewModelScope.cancel() }
        }
    }
}
