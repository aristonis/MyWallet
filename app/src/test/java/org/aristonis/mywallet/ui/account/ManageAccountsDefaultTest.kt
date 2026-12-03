package org.aristonis.mywallet.ui.account

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.aristonis.mywallet.RecordingErrorReporter
import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.usecase.DeleteAccount
import org.aristonis.mywallet.domain.usecase.SetAccountArchived
import org.aristonis.mywallet.domain.usecase.SetDefaultAccount
import org.aristonis.mywallet.ui.HealthLedger
import org.aristonis.mywallet.ui.message.UiMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * The default account is the first active account in list order, and only worth a label once there
 * is more than one to choose from. Making one default moves it to the front; it never changes money.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ManageAccountsDefaultTest {

    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun account(id: Long, name: String, archived: Boolean = false, sortOrder: Int = 0) = Account(
        id = id, name = name, typeKey = "cash", currencyCode = "USD",
        openingBalance = Money.of("100", "USD"), archived = archived, sortOrder = sortOrder,
    )

    private val bank = account(1, "Bank")
    private val cash = account(2, "Cash")
    private val atm = account(3, "Atm")

    private fun TestScope.screen(accounts: List<Account>): Pair<ManageAccountsViewModel, FakeAccountRepository> {
        val repo = FakeAccountRepository(accounts)
        val ledger = HealthLedger()
        val vm = ManageAccountsViewModel(repo, ledger,
            FakeCurrencyRepository(listOf(Currency("USD", "$", 2))), MoneyFormatter(Locale.US), dispatcher,
            SetAccountArchived(repo), SetDefaultAccount(repo), DeleteAccount(repo, ledger), ledger.health(),
            RecordingErrorReporter())
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()
        return vm to repo
    }

    private val ManageAccountsViewModel.defaultNames get() = state.value.rows.filter { it.isDefault }.map { it.account.name }
    private val ManageAccountsViewModel.offeredNames get() = state.value.rows.filter { it.canMakeDefault }.map { it.account.name }

    @Test
    fun theFirstActiveAccountIsTheDefaultWhenThereAreTwoOrMore() = runTest {
        val (vm, _) = screen(listOf(bank, cash))

        assertEquals(listOf("Bank"), vm.defaultNames)
    }

    @Test
    fun aSingleActiveAccountGetsNoLabelAndNoAction() = runTest {
        val (vm, _) = screen(listOf(bank, account(4, "Old", archived = true)))

        assertTrue(vm.defaultNames.isEmpty())
        assertTrue(vm.offeredNames.isEmpty())
    }

    @Test
    fun theActionIsOfferedOnActiveAccountsThatAreNotTheDefault() = runTest {
        val (vm, _) = screen(listOf(bank, cash, atm, account(4, "Old", archived = true)))

        assertEquals(listOf("Atm"), vm.defaultNames)
        assertEquals(listOf("Bank", "Cash"), vm.offeredNames)
    }

    @Test
    fun makingAnAccountDefaultMovesTheLabelAndTheOrder() = runTest {
        val (vm, _) = screen(listOf(bank, cash))

        vm.makeDefault(cash.id); advanceUntilIdle()

        assertEquals(listOf("Cash", "Bank"), vm.state.value.rows.map { it.account.name })
        assertEquals(listOf("Cash"), vm.defaultNames)
        assertEquals(listOf("Bank"), vm.offeredNames)
        assertNull(vm.state.value.error)
    }

    @Test
    fun archivingTheDefaultHandsTheLabelToTheNextActiveAccount() = runTest {
        val (vm, _) = screen(listOf(bank, cash, atm))
        vm.makeDefault(cash.id); advanceUntilIdle()

        vm.archive(cash.id); advanceUntilIdle()

        assertEquals(listOf("Atm"), vm.defaultNames)
    }

    @Test
    fun anArchivedAccountIsRefusedAndTheDefaultStays() = runTest {
        val old = account(4, "Old", archived = true)
        val (vm, repo) = screen(listOf(bank, cash, old))

        vm.makeDefault(old.id); advanceUntilIdle()

        assertEquals(UiMessage.AccountArchived, vm.state.value.error)
        assertEquals(listOf(0, 0, 0), repo.upserted.map { it.sortOrder })
        assertEquals(listOf("Bank"), vm.defaultNames)
    }

    @Test
    fun theOrderIgnoresCaseLikeTheDatabaseDoes() = runTest {
        val (vm, _) = screen(listOf(bank, account(5, "atm")))

        assertEquals(listOf("atm"), vm.defaultNames)
    }

    @Test
    fun makingADefaultLeavesBalancesAlone() = runTest {
        val (vm, _) = screen(listOf(bank, cash))
        val before = vm.state.value.rows.associate { it.account.id to it.balance }

        vm.makeDefault(cash.id); advanceUntilIdle()

        assertEquals(before, vm.state.value.rows.associate { it.account.id to it.balance })
        assertFalse(vm.state.value.rows.any { it.account.openingBalance != Money.of("100", "USD") })
    }
}
