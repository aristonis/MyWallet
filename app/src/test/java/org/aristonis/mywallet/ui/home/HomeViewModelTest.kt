package org.aristonis.mywallet.ui.home

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.aristonis.mywallet.RecordingErrorReporter
import org.aristonis.mywallet.ThreadRecordingList
import org.aristonis.mywallet.cancelAndAwait
import org.aristonis.mywallet.data.format.MoneyFormatter
import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.ExchangeRate
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Settings
import org.aristonis.mywallet.domain.port.AccountLeg
import org.aristonis.mywallet.domain.port.AccountRepository
import org.aristonis.mywallet.domain.port.CategoryLeg
import org.aristonis.mywallet.domain.port.CurrencyRepository
import org.aristonis.mywallet.domain.port.DebtLeg
import org.aristonis.mywallet.domain.port.LedgerQueries
import org.aristonis.mywallet.domain.port.LegRate
import org.aristonis.mywallet.domain.port.RateRepository
import org.aristonis.mywallet.domain.port.SettingsRepository
import org.aristonis.mywallet.domain.port.UnreadableRowRef
import org.aristonis.mywallet.domain.usecase.ComputeHomeSummary
import org.aristonis.mywallet.domain.usecase.GetAccountBalances
import org.aristonis.mywallet.domain.usecase.GetAccountBalancesInBase
import org.aristonis.mywallet.domain.usecase.ObserveLedgerHealth
import org.aristonis.mywallet.namedWorkThread
import org.aristonis.mywallet.ui.transaction.FakeFxRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    // Locale.US pins grouping/decimal separators so "1,000.50 USD" is deterministic on any host.
    private val moneyFormatter = MoneyFormatter(Locale.US)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun account(currency: String, opening: String) =
        Account(id = 1, name = "Acc", typeKey = "cash", currencyCode = currency, openingBalance = Money.of(opening, currency))

    private fun buildVm(
        accounts: List<Account>,
        currencies: List<Currency>,
        rates: List<ExchangeRate> = emptyList(),
        base: String = "USD",
        work: CoroutineDispatcher = dispatcher,
        ledger: LedgerQueries = AccountLegsLedger(),
        errors: RecordingErrorReporter = RecordingErrorReporter(),
    ): HomeViewModel {
        val accountRepo = FakeAccountRepository(accounts)
        val currencyRepo = FakeCurrencyRepository(currencies)
        val rateRepo = FakeRateRepository(rates)
        val settingsRepo = FakeSettingsRepository(Settings(baseCurrencyCode = base))
        val getBalances = GetAccountBalances(accountRepo, ledger)
        val getBalancesInBase = GetAccountBalancesInBase(FakeFxRepository(currencyRepo, rateRepo, settingsRepo))
        val computeHomeSummary = ComputeHomeSummary(ledger, FakeFxRepository(currencyRepo, rateRepo, settingsRepo))
        return HomeViewModel(
            getBalances, getBalancesInBase, computeHomeSummary, ObserveLedgerHealth(ledger), currencyRepo, settingsRepo, moneyFormatter, work, errors,
        )
    }

    @Test
    fun singleBaseAccount_balanceEqualsItsBalance() = runTest {
        val vm = buildVm(
            accounts = listOf(account("USD", "100")),
            currencies = listOf(Currency("USD", "$", 2)),
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals("USD", state.baseCurrencyCode)
        assertEquals(1, state.accounts.size)
        assertEquals(Money.of("100", "USD"), state.accounts.first().native)
        assertEquals(Money.of("100", "USD"), state.accounts.first().base)
        assertEquals(HomeSummaryState.Amounts("100.00 USD", "0.00 USD", "0.00 USD", "100.00 USD"), state.summary)
    }

    @Test
    fun balanceAndAccountRows_areFormattedPerCurrencyAndLocale() = runTest {
        // USD 2-decimals with thousands grouping: balance and the native row both render "1,000.50 USD".
        val vm = buildVm(
            accounts = listOf(account("USD", "1000.5")),
            currencies = listOf(Currency("USD", "$", 2)),
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(HomeSummaryState.Amounts("1,000.50 USD", "0.00 USD", "0.00 USD", "1,000.50 USD"), state.summary)
        assertEquals("1,000.50 USD", state.accounts.first().nativeDisplay)
        assertEquals("1,000.50 USD", state.accounts.first().baseDisplay)
    }

    @Test
    fun jpyAccountRow_formatsWithNoDecimals() = runTest {
        // A JPY account (0 fraction digits) renders "1,000 JPY" from the STORED Currency.decimalPlaces.
        val vm = buildVm(
            accounts = listOf(account("JPY", "1000")),
            currencies = listOf(Currency("USD", "$", 2), Currency("JPY", "¥", 0)),
            rates = listOf(ExchangeRate("JPY", BigDecimal("0.0067"))),
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        assertEquals("1,000 JPY", vm.state.value.accounts.first().nativeDisplay)
    }

    @Test
    fun archivedAccounts_areHiddenFromTheList() = runTest {
        val active = Account(id = 1, name = "Cash", typeKey = "cash", currencyCode = "USD", openingBalance = Money.of("100", "USD"))
        val archived = Account(id = 2, name = "Old", typeKey = "cash", currencyCode = "USD", openingBalance = Money.of("50", "USD"), archived = true)
        val vm = buildVm(
            accounts = listOf(active, archived),
            currencies = listOf(Currency("USD", "$", 2)),
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        // Archived accounts stay out of the active list (they're already out of balance).
        assertEquals(listOf(1L), vm.state.value.accounts.map { it.account.id })
    }

    @Test
    fun nonBaseAccountWithRate_convertsToBase() = runTest {
        val vm = buildVm(
            accounts = listOf(account("EUR", "50")),
            currencies = listOf(Currency("USD", "$", 2), Currency("EUR", "€", 2)),
            rates = listOf(ExchangeRate("EUR", BigDecimal("1.10"))), // 1 EUR = 1.10 USD
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        assertEquals(HomeSummaryState.Amounts("55.00 USD", "0.00 USD", "0.00 USD", "55.00 USD"), vm.state.value.summary)
    }

    @Test
    fun nonBaseAccountWithoutRate_failsLoudWithMissingRate() = runTest {
        val vm = buildVm(
            accounts = listOf(account("EUR", "50")),
            currencies = listOf(Currency("USD", "$", 2), Currency("EUR", "€", 2)),
            rates = emptyList(), // no EUR rate
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        assertEquals(HomeSummaryState.MissingRate("EUR"), vm.state.value.summary)
        assertEquals(1, vm.state.value.accounts.size) // accounts still shown
    }

    @Test
    fun balanceReResolvesLive_whenRateIsAddedWhileSubscribed() = runTest {
        // The regression this guards: balance must recover from MissingRate to a total once the rate
        // is set, on the SAME live state subscription (the old .catch terminated the flow and never did).
        val accountRepo = FakeAccountRepository(listOf(account("EUR", "50")))
        val currencyRepo = FakeCurrencyRepository(listOf(Currency("USD", "$", 2), Currency("EUR", "€", 2)))
        val rateRepo = FakeRateRepository(emptyList())
        val settingsRepo = FakeSettingsRepository(Settings(baseCurrencyCode = "USD"))
        val ledger = AccountLegsLedger()
        val getBalances = GetAccountBalances(accountRepo, ledger)
        val vm = HomeViewModel(
            getBalances,
            GetAccountBalancesInBase(FakeFxRepository(currencyRepo, rateRepo, settingsRepo)),
            ComputeHomeSummary(ledger, FakeFxRepository(currencyRepo, rateRepo, settingsRepo)),
            ObserveLedgerHealth(ledger),
            currencyRepo,
            settingsRepo,
            moneyFormatter,
            dispatcher,
            RecordingErrorReporter(),
        )

        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()
        assertEquals(HomeSummaryState.MissingRate("EUR"), vm.state.value.summary)

        rateRepo.upsert(ExchangeRate("EUR", BigDecimal("1.10")))
        advanceUntilIdle()

        assertEquals(HomeSummaryState.Amounts("55.00 USD", "0.00 USD", "0.00 USD", "55.00 USD"), vm.state.value.summary)
    }

    @Test
    fun startsLoadingNotEmpty() = runTest {
        val vm = buildVm(accounts = listOf(account("USD", "100")), currencies = listOf(Currency("USD", "$", 2)))

        // Nothing has been read yet: Home must not claim the wallet has no accounts.
        assertTrue(vm.state.value.isLoading)

        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()
        assertFalse(vm.state.value.isLoading)
        assertEquals(1, vm.state.value.accounts.size)
    }

    @Test
    fun aWalletWithNoAccountsStopsLoadingAndIsEmpty() = runTest {
        val vm = buildVm(accounts = emptyList(), currencies = listOf(Currency("USD", "$", 2)))
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        assertFalse(vm.state.value.isLoading)
        assertTrue(vm.state.value.accounts.isEmpty())
    }

    @Test
    fun buildsOnTheWorkDispatcher() = runTest {
        val work = namedWorkThread(WORK_THREAD)
        // Balances are converted and formatted against the currencies, so whoever walks them built Home.
        val homeData = ThreadRecordingList(listOf(Currency("USD", "$", 2)))
        val vm = buildVm(accounts = listOf(account("USD", "100")), currencies = homeData, work = work)

        try {
            val built = vm.state.first { it.accounts.isNotEmpty() }

            assertEquals(1, built.accounts.size)
            assertEquals(setOf(WORK_THREAD), homeData.threads)
        } finally {
            vm.cancelAndAwait()
        }
    }

    @Test
    fun aFailedReadShowsAnError() = runTest {
        val unreadable = object : AccountLegsLedger() {
            override fun observeAccountLegs(): Flow<List<AccountLeg>> = flow { throw IllegalStateException("a stored row could not be read") }
        }
        val errors = RecordingErrorReporter()
        val vm = buildVm(
            accounts = listOf(account("USD", "100")),
            currencies = listOf(Currency("USD", "$", 2)),
            ledger = unreadable,
            errors = errors,
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()

        assertTrue(vm.state.value.loadFailed)
        assertFalse(vm.state.value.isLoading)
        assertEquals(listOf("a stored row could not be read"), errors.reported.map { it.message })
    }

    @Test
    fun retryShowsHomeLoadingAgainWhileItReads() = runTest {
        val flaky = UnreadableUntilRecoveredLedger(hangOnceRecovered = true)
        val vm = buildVm(
            accounts = listOf(account("USD", "100")),
            currencies = listOf(Currency("USD", "$", 2)),
            ledger = flaky,
            errors = RecordingErrorReporter(),
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()
        assertTrue(vm.state.value.loadFailed)

        flaky.recover()
        vm.retry()
        advanceUntilIdle()

        assertFalse(vm.state.value.loadFailed)
        assertTrue(vm.state.value.isLoading)
    }

    @Test
    fun retryAfterAFailedReadReadsAgainAndShowsTheWallet() = runTest {
        val flaky = UnreadableUntilRecoveredLedger()
        val errors = RecordingErrorReporter()
        val vm = buildVm(
            accounts = listOf(account("USD", "100")),
            currencies = listOf(Currency("USD", "$", 2)),
            ledger = flaky,
            errors = errors,
        )
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()
        assertTrue(vm.state.value.loadFailed)
        assertEquals(listOf("a stored row could not be read"), errors.reported.map { it.message })

        flaky.recover()
        vm.retry()
        advanceUntilIdle()

        assertFalse(vm.state.value.loadFailed)
        assertFalse(vm.state.value.isLoading)
        assertEquals(1, vm.state.value.accounts.size)
        assertEquals(HomeSummaryState.Amounts("100.00 USD", "0.00 USD", "0.00 USD", "100.00 USD"), vm.state.value.summary)
    }
}

private const val WORK_THREAD = "work-test"

/** Every read of the account legs fails until [recover] is called, then serves an empty history. */
private class UnreadableUntilRecoveredLedger(
    private val hangOnceRecovered: Boolean = false,
) : AccountLegsLedger() {
    private var failing = true

    fun recover() { failing = false }

    override fun observeAccountLegs(): Flow<List<AccountLeg>> = flow {
        if (failing) throw IllegalStateException("a stored row could not be read")
        if (hangOnceRecovered) awaitCancellation()
        emit(emptyList())
    }
}

private class FakeAccountRepository(initial: List<Account>) : AccountRepository {
    private val items = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<Account>> = items
    override suspend fun findById(id: Long): Account? = items.value.firstOrNull { it.id == id }
    override suspend fun upsert(account: Account): Long = account.id
    override suspend fun delete(id: Long) { items.value = items.value.filterNot { it.id == id } }
    override suspend fun makeDefault(id: Long) = error("not used by this test")
}

/**
 * A ledger with no entries. Home reads account legs and the ledger's health, which is always good
 * here (the unreadable cases are in HomeLedgerHealthTest); every other read fails so a drifting test
 * does not pass quietly.
 */
private open class AccountLegsLedger : LedgerQueries {
    override fun observeAccountLegs(): Flow<List<AccountLeg>> = flowOf(emptyList())
    override suspend fun debtLegs(debtIds: Set<Long>): List<DebtLeg> = emptyList()
    override fun observeDebtLegs(): Flow<List<DebtLeg>> = flowOf(emptyList())
    override fun observeCategoryLegs(range: DateRange): Flow<List<CategoryLeg>> = error("Home does not read Tracking")
    override fun observeUnknownKind(known: Set<String>): Flow<UnreadableRowRef?> = flowOf(null)
    override suspend fun isAccountInUse(accountId: Long): Boolean = error("Home does not check account use")
    override fun observeAccountsInUse(): Flow<Set<Long>> = error("Home does not check account use")
    override fun observeCategoryUsage(): Flow<Map<Long, Int>> = error("Home does not read category usage")
    override suspend fun fillMissingRate(code: String, rate: BigDecimal): Int = error("Home does not write rates")
    override suspend fun distinctLegRates(): List<LegRate> = error("Home does not read leg rates")
}

private class FakeCurrencyRepository(initial: List<Currency>) : CurrencyRepository {
    private val items = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<Currency>> = items
    override suspend fun findByCode(code: String): Currency? = items.value.firstOrNull { it.code == code }
}

private class FakeRateRepository(initial: List<ExchangeRate>) : RateRepository {
    private val items = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<ExchangeRate>> = items
    override suspend fun findByCode(code: String): ExchangeRate? = items.value.firstOrNull { it.currencyCode == code }
    override suspend fun upsert(rate: ExchangeRate) {
        items.value = items.value.filterNot { it.currencyCode == rate.currencyCode } + rate
    }
}

private class FakeSettingsRepository(initial: Settings) : SettingsRepository {
    private val state = MutableStateFlow<Settings?>(initial)
    override fun observe(): Flow<Settings> = state.filterNotNull()
    override fun observeOrNull(): Flow<Settings?> = state
    override suspend fun get(): Settings = state.value ?: error("settings not initialized")
    override suspend fun save(settings: Settings) { state.value = settings }
}
