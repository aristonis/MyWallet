package org.aristonis.mywallet.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Category
import org.aristonis.mywallet.domain.model.CategoryKind
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.ExchangeRate
import org.aristonis.mywallet.domain.model.MAX_CHART_LEGS
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.PeriodReport
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.domain.port.DatedLegs
import org.aristonis.mywallet.domain.port.NetWorthLegReader
import org.aristonis.mywallet.domain.usecase.fake.FakeAccountRepository
import org.aristonis.mywallet.domain.usecase.fake.FakeCategoryRepository
import org.aristonis.mywallet.domain.usecase.fake.FakeDebtRepository
import org.aristonis.mywallet.domain.usecase.fake.FakeEntryRepository
import org.aristonis.mywallet.domain.usecase.fake.FakeLedgerQueries
import org.aristonis.mywallet.domain.usecase.fake.FakeNetWorthLegReader
import org.aristonis.mywallet.domain.usecase.fake.fakeFx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** Today is 10 April and the report is for March unless a test says otherwise; base is USD. */
class BuildPeriodReportTest {

    private val today = LocalDate.of(2026, 4, 10)
    private val march = DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
    private val currencies = listOf(
        Currency("USD", "$", 2), Currency("SYP", "S", 0), Currency("EUR", "E", 2), Currency("KWD", "K", 3),
    )
    private val rates = listOf(
        ExchangeRate("SYP", BigDecimal("0.0001")), ExchangeRate("EUR", BigDecimal("1.1")),
    )

    private fun on(month: Int, day: Int) = LocalDate.of(2026, month, day)
    private fun usd(a: String) = Money.of(a, "USD")
    private fun syp(a: String) = Money.of(a, "SYP")
    private fun eur(a: String) = Money.of(a, "EUR")

    private fun account(id: Long, opening: Money, archived: Boolean = false, type: String = "cash") = Account(
        id = id, name = "Account $id", typeKey = type, currencyCode = opening.currencyCode,
        openingBalance = opening, archived = archived,
    )

    private fun stamp(tx: Transaction): Transaction = when (tx) {
        is Transaction.Income -> tx.copy(rateToBase = rates.firstOrNull { it.currencyCode == tx.amount.currencyCode }?.rateToBase)
        is Transaction.Expense -> tx.copy(rateToBase = rates.firstOrNull { it.currencyCode == tx.amount.currencyCode }?.rateToBase)
        else -> tx
    }

    private fun expense(day: LocalDate, amount: Money, category: Long = 7, sub: Long? = null, account: Long = 1) =
        stamp(Transaction.Expense(accountId = account, amount = amount, categoryId = category, subCategoryId = sub, date = day))

    private fun income(day: LocalDate, amount: Money, category: Long = 1, account: Long = 1) =
        stamp(Transaction.Income(accountId = account, amount = amount, categoryId = category, date = day))

    private val categories = listOf(
        Category(1, "Salary", CategoryKind.INCOME),
        Category(7, "Food", CategoryKind.EXPENSE),
        Category(8, "Rent", CategoryKind.EXPENSE),
        Category(9, "Fun", CategoryKind.EXPENSE),
        Category(70, "Groceries", CategoryKind.EXPENSE, parentId = 7),
    )

    private fun build(
        accounts: List<Account>,
        entries: List<Transaction> = emptyList(),
        debts: List<Debt> = emptyList(),
        rateList: List<ExchangeRate> = rates,
        reader: ((FakeEntryRepository) -> NetWorthLegReader)? = null,
    ): suspend (DateRange) -> PeriodReport {
        val repo = FakeEntryRepository(entries)
        val ledger = FakeLedgerQueries(repo)
        val fx = fakeFx(currencies, rateList, "USD")
        val useCase = BuildPeriodReport(
            breakdown = ComputeCategoryBreakdown(ledger, fx),
            balances = GetAccountBalances(FakeAccountRepository(accounts), ledger),
            ledger = ledger,
            legs = reader?.invoke(repo) ?: FakeNetWorthLegReader(repo),
            debts = FakeDebtRepository(debts),
            categories = FakeCategoryRepository(categories),
            fx = fx,
            today = { today },
        )
        return { range -> useCase(range) }
    }

    private val cashSyp = account(1, syp("850000"))

    private val marchAndAprilCash = listOf(
        income(on(3, 5), syp("200000")),
        expense(on(3, 10), syp("50000")),
        expense(on(4, 2), syp("100000")),
    )

    @Test
    fun accountBalancesAreWorkedBackFromTodaysBalance() = runTest {
        val report = build(listOf(cashSyp), marchAndAprilCash)(march)

        val row = report.accounts.rows.single()
        assertEquals(syp("1000000"), row.end)
        assertEquals(syp("850000"), row.start)
        assertEquals(Money.of("100", "USD"), row.endInBase)
    }

    @Test
    fun allTimeHasNoStartBalanceAndEndsAtTheCurrentBalance() = runTest {
        val report = build(listOf(cashSyp), marchAndAprilCash)(DateRange.ALL_TIME)

        assertNull(report.accounts.rows.single().start)
        assertNull(report.accounts.startTotal)
        assertEquals(syp("900000"), report.accounts.rows.single().end)
    }

    @Test
    fun theSummaryIsTheTrackingBreakdownSummary() = runTest {
        val entries = listOf(income(on(3, 5), usd("500")), expense(on(3, 6), usd("120")), expense(on(4, 2), usd("9")))
        val ledger = FakeLedgerQueries(FakeEntryRepository(entries))
        val fx = fakeFx(currencies, rates, "USD")
        val expected = (ComputeCategoryBreakdown(ledger, fx)(march).first() as CategoryBreakdownResult.Resolved).breakdown.summary

        val report = build(listOf(account(1, usd("1000"))), entries)(march)

        assertEquals(expected, report.summary)
        assertEquals(usd("380"), report.summary.net)
    }

    @Test
    fun aMissingRateInTheBreakdownFailsTheReport() = runTest {
        // Recorded while EUR had no rate, so the leg carries none.
        val entries = listOf(Transaction.Expense(accountId = 1, amount = eur("10"), categoryId = 7, date = on(3, 6)))

        val failure = assertThrows(WalletException.MissingRate::class.java) {
            kotlinx.coroutines.runBlocking { build(listOf(account(1, eur("100"))), entries, rateList = emptyList())(march) }
        }

        assertEquals("EUR", failure.code)
    }

    @Test
    fun categoriesListExpenseAndIncomeWithSharesAndSubCategories() = runTest {
        val entries = listOf(
            expense(on(3, 2), usd("100"), category = 7, sub = 70),
            expense(on(3, 3), usd("50"), category = 7),
            expense(on(3, 4), usd("100"), category = 8),
            expense(on(3, 5), usd("100"), category = 9),
            income(on(3, 6), usd("400")),
        )

        val report = build(listOf(account(1, usd("0"))), entries)(march)

        assertEquals(listOf(7L, 8L, 9L), report.expense.map { it.categoryId })
        assertEquals(listOf("Food", "Rent", "Fun"), report.expense.map { it.category?.name })
        assertEquals(listOf(BigDecimal("42.9"), BigDecimal("28.6"), BigDecimal("28.6")), report.expense.map { it.share })
        val food = report.expense.first()
        assertEquals(listOf(70L, null), food.subCategories.map { it.subCategoryId })
        assertEquals(listOf("Groceries", null), food.subCategories.map { it.category?.name })
        assertEquals(BigDecimal("100.0"), report.income.single().share)
    }

    @Test
    fun anArchivedAccountIsListedOnlyWhenItHadABalanceOrMovementInThePeriod() = runTest {
        val accounts = listOf(
            account(1, usd("100")),
            account(2, usd("0"), archived = true),
            account(3, usd("0"), archived = true),
            account(4, usd("30"), archived = true),
        )
        val entries = listOf(income(on(3, 9), usd("10"), account = 3), expense(on(3, 9), usd("10"), account = 3))

        val report = build(accounts, entries)(march)

        assertEquals(listOf(1L, 3L, 4L), report.accounts.rows.map { it.account.id })
    }

    @Test
    fun aCurrencyWithoutARateKeepsItsOwnAmountAndIsLeftOutOfTheTotals() = runTest {
        val accounts = listOf(account(1, usd("100")), account(2, Money.of("5", "KWD")))

        val report = build(accounts)(march)

        val kwd = report.accounts.rows.first { it.account.id == 2L }
        assertEquals(Money.of("5", "KWD"), kwd.end)
        assertNull(kwd.endInBase)
        assertEquals(usd("100"), report.accounts.endTotal)
        assertEquals(usd("100"), report.accounts.startTotal)
        assertEquals(listOf("KWD"), report.accounts.missingRates)
    }

    @Test
    fun totalsFollowHomeForOwingCardsAndArchivedAccounts() = runTest {
        val accounts = listOf(
            account(1, usd("100")),
            account(2, usd("-30"), type = "credit_card"),
            account(3, usd("500"), archived = true),
            account(4, usd("-20"), archived = true, type = "credit_card"),
        )

        val report = build(accounts)(march)

        assertEquals(usd("50"), report.accounts.endTotal)
        assertEquals(usd("50"), report.accounts.startTotal)
        assertEquals(4, report.accounts.rows.size)
    }

    @Test
    fun eachRowSaysWhetherTheTotalsCountIt() = runTest {
        val accounts = listOf(
            account(1, usd("100")),
            account(2, usd("500"), archived = true),
            account(3, usd("-20"), archived = true, type = "credit_card"),
            account(4, usd("10"), archived = true, type = "credit_card"),
        )

        val rows = build(accounts)(march).accounts.rows.associateBy { it.account.id }

        assertEquals(true, rows.getValue(1).isCounted)
        assertEquals(false, rows.getValue(2).isCounted)
        assertEquals(true, rows.getValue(3).isCounted)
        assertEquals(false, rows.getValue(4).isCounted)
    }

    @Test
    fun aDebtShowsWhatWasOwedAtPeriodEndAtTodaysRate() = runTest {
        val ali = Debt(id = 1, counterparty = "Ali", side = DebtSide.OWED_TO_ME, currencyCode = "EUR")
        val entries = listOf(
            Transaction.Lend(accountId = 1, debtId = 1, amount = eur("100"), date = on(2, 10)),
            Transaction.Repayment(
                side = DebtSide.OWED_TO_ME, accountId = 1, debtId = 1,
                accountAmount = eur("50"), principal = eur("50"), date = on(4, 5),
            ),
        )

        val report = build(listOf(account(1, eur("500"))), entries, debts = listOf(ali))(march)

        val line = report.debts.people.single().lines.single()
        assertEquals(eur("100"), line.owedToMe?.remaining)
        assertEquals(usd("110.00"), line.owedToMeInBase)
        assertEquals(usd("110.00"), report.debts.totals.owedToMe)
    }

    @Test
    fun debtsCreatedAfterTheEndOrSettledByThenAreNotListed() = runTest {
        val debts = listOf(
            Debt(id = 1, counterparty = "Later", side = DebtSide.OWED_TO_ME, currencyCode = "EUR"),
            Debt(id = 2, counterparty = "Paid", side = DebtSide.OWED_TO_ME, currencyCode = "EUR"),
            Debt(id = 3, counterparty = "Hidden", side = DebtSide.I_OWE, currencyCode = "EUR"),
        )
        val entries = listOf(
            Transaction.Lend(accountId = 1, debtId = 1, amount = eur("10"), date = on(4, 3)),
            Transaction.Lend(accountId = 1, debtId = 2, amount = eur("20"), date = on(2, 3)),
            Transaction.Repayment(
                side = DebtSide.OWED_TO_ME, accountId = 1, debtId = 2,
                accountAmount = eur("20"), principal = eur("20"), date = on(3, 3),
            ),
        )

        val report = build(listOf(account(1, eur("500"))), entries, debts = debts)(march)

        assertTrue(report.debts.people.isEmpty())
    }

    @Test
    fun theReportStatesItsPeriodBaseCurrencyAndDay() = runTest {
        val report = build(listOf(cashSyp))(march)

        assertEquals(march, report.range)
        assertEquals("USD", report.baseCurrencyCode)
        assertEquals(today, report.madeOn)
    }

    @Test
    fun legsAreReadWithoutTheChartCapAndAnOverLimitReadFailsInsteadOfTruncating() = runTest {
        var asked = 0
        val over = { _: FakeEntryRepository ->
            object : NetWorthLegReader {
                override fun observeLegsAfter(after: LocalDate, limit: Int): Flow<DatedLegs> {
                    asked = limit
                    return flowOf(DatedLegs(emptyList(), emptyList(), overLimit = true))
                }
            }
        }

        assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking { build(listOf(cashSyp), reader = over)(march) }
        }
        assertTrue(asked > MAX_CHART_LEGS)
    }
}
