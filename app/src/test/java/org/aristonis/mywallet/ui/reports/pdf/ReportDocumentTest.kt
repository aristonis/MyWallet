package org.aristonis.mywallet.ui.reports.pdf

import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Category
import org.aristonis.mywallet.domain.model.CategoryKind
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.DebtTotalsInBase
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.PeriodReport
import org.aristonis.mywallet.domain.model.PeriodSummary
import org.aristonis.mywallet.domain.model.ReportAccount
import org.aristonis.mywallet.domain.model.ReportAccounts
import org.aristonis.mywallet.domain.model.ReportCategory
import org.aristonis.mywallet.domain.model.ReportDebts
import org.aristonis.mywallet.domain.model.ReportSubCategory
import org.aristonis.mywallet.domain.service.DebtGrouping
import org.aristonis.mywallet.ui.format.AppLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

class ReportDocumentTest {

    private val march = DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
    private fun usd(a: String) = Money.of(a, "USD")
    private fun syp(a: String) = Money.of(a, "SYP")

    private val strings = ReportStrings(
        title = "MyWallet report", period = "Period", baseCurrency = "Main currency", madeOn = "Made on",
        summary = "Summary", income = "Income", expense = "Expense", net = "Net",
        expenseByCategory = "Expense by category", incomeByCategory = "Income by category",
        accounts = "Accounts", account = "Account", atStart = "At start", atEnd = "At end", debts = "Debts at period end",
        owedToMe = "Owed to me", iOwe = "I owe", allTime = "All time", missing = "—",
        noSubCategory = "No sub-category", uncategorized = "Uncategorized",
        note = "Balances are worked back from today's records.",
        archivedNotCounted = "Archived, not in total",
        totalIn = { "Total in $it" }, atEndIn = { "At end in $it" },
        notIncluded = { "Not included (no rate): $it" },
        periodRange = { from, to -> "$from to $to" },
        date = { it.toString() },
        percent = { "$it%" },
    )

    private val food = Category(7, "Food", CategoryKind.EXPENSE)
    private val groceries = Category(70, "Groceries", CategoryKind.EXPENSE, parentId = 7)
    private val salary = Category(1, "Salary", CategoryKind.INCOME)
    private val cash = Account(1, "Cash", "cash", "SYP", syp("0"))

    private fun report(
        range: DateRange = march,
        accounts: ReportAccounts = ReportAccounts(
            rows = listOf(ReportAccount(cash, syp("850000"), syp("1000000"), usd("100.00"))),
            startTotal = usd("85.00"), endTotal = usd("100.00"), missingRates = emptyList(),
        ),
        debts: ReportDebts = ReportDebts(emptyList(), DebtTotalsInBase(usd("0"), usd("0"), usd("0"), emptySet())),
    ) = PeriodReport(
        range = range, madeOn = LocalDate.of(2026, 4, 10), baseCurrencyCode = "USD",
        summary = PeriodSummary(usd("400"), usd("150"), usd("250")),
        expense = listOf(
            ReportCategory(
                7, food, usd("150"), BigDecimal("100.0"),
                listOf(ReportSubCategory(70, groceries, usd("100")), ReportSubCategory(null, null, usd("50"))),
            ),
        ),
        income = listOf(ReportCategory(1, salary, usd("400"), BigDecimal("100.0"), emptyList())),
        accounts = accounts,
        debts = debts,
    )

    private fun money(m: Money) = "${m.amount.toPlainString()} ${m.currencyCode}"
    private fun build(r: PeriodReport) = ReportDocument.build(r, strings, ::money)

    private fun List<ReportBlock>.headings() = filterIsInstance<ReportBlock.Heading>().map { it.text }

    @Test
    fun sectionsComeInOrderAndEmptyDebtsAreLeftOut() {
        val blocks = build(report())

        assertEquals(ReportBlock.Title("MyWallet report"), blocks.first())
        assertEquals(
            listOf("Summary", "Expense by category", "Income by category", "Accounts"),
            blocks.headings(),
        )
        assertEquals(ReportBlock.Note("Balances are worked back from today's records."), blocks.last())
    }

    @Test
    fun theHeaderStatesPeriodMainCurrencyAndDateMade() {
        val rows = build(report()).filterIsInstance<ReportBlock.Row>().take(3)

        assertEquals(
            listOf("Period" to "2026-03-01 to 2026-03-31", "Main currency" to "USD", "Made on" to "2026-04-10"),
            rows.map { it.label to it.value },
        )
        val allTime = build(report(range = DateRange.ALL_TIME)).filterIsInstance<ReportBlock.Row>().first()
        assertEquals("All time", allTime.value)
    }

    @Test
    fun subCategoriesSitOneLevelInUnderTheirParentAndTheRemainderIsLabelled() {
        val rows = build(report()).filterIsInstance<ReportBlock.Row>()

        val food = rows.indexOfFirst { it.label == "Food" }
        assertEquals(ReportBlock.Row("Food", "150 USD · 100.0%", indent = 0, isEmphasis = false), rows[food])
        assertEquals(ReportBlock.Row("Groceries", "100 USD", indent = 1), rows[food + 1])
        assertEquals(ReportBlock.Row("No sub-category", "50 USD", indent = 1), rows[food + 2])
    }

    private fun List<ReportBlock>.tableRows() = filterIsInstance<ReportBlock.TableRow>()

    @Test
    fun accountsAreATableWithAHeadingRowOneRowPerAccountAndATotalRow() {
        val rows = build(report()).tableRows()

        assertEquals(
            ReportBlock.TableRow("Account", listOf("At start", "At end", "At end in USD"), ReportBlock.TableRow.Kind.HEADER),
            rows.first(),
        )
        assertEquals(ReportBlock.TableRow("Cash", listOf("850000 SYP", "1000000 SYP", "100.00 USD")), rows[1])
        assertEquals(
            ReportBlock.TableRow("Total in USD", listOf("85.00 USD", "", "100.00 USD"), ReportBlock.TableRow.Kind.TOTAL),
            rows.last(),
        )
        assertEquals(3, rows.size)
    }

    @Test
    fun aMissingStartAndAMissingRateAreDashes() {
        val kwd = Account(2, "Kuwait", "cash", "KWD", Money.of("0", "KWD"))
        val accounts = ReportAccounts(
            listOf(ReportAccount(kwd, null, Money.of("5", "KWD"), null)),
            null, usd("0"), listOf("KWD"),
        )
        val blocks = build(report(range = DateRange.ALL_TIME, accounts = accounts))
        val rows = blocks.tableRows()

        assertEquals(listOf("—", "5 KWD", "—"), rows[1].values)
        assertEquals(listOf("—", "", "0 USD"), rows.last().values)
        assertTrue(blocks.contains(ReportBlock.Note("Not included (no rate): KWD")))
    }

    @Test
    fun anArchivedAccountOutsideTheTotalsSaysSoUnderItsName() {
        val old = Account(3, "Old", "cash", "SYP", syp("0"), archived = true)
        val accounts = ReportAccounts(
            listOf(
                ReportAccount(cash, syp("1"), syp("2"), usd("1.00")),
                ReportAccount(old, syp("5"), syp("5"), usd("0.50"), isCounted = false),
            ),
            usd("1.00"), usd("1.00"), emptyList(),
        )
        val rows = build(report(accounts = accounts)).tableRows()

        assertEquals("Archived, not in total", rows.first { it.label == "Old" }.note)
        assertEquals(null, rows.first { it.label == "Cash" }.note)
    }

    @Test
    fun amountsAreFlaggedLeftToRightAndColumnHeadingsAreNot() {
        val blocks = build(report())

        assertFalse(blocks.tableRows().first().hasAmounts)
        assertTrue(blocks.tableRows().drop(1).all { it.hasAmounts })
        val rows = blocks.filterIsInstance<ReportBlock.Row>()
        assertTrue(rows.first { it.label == "Net" }.isAmount)
        assertFalse(rows.first { it.label == "Period" }.isAmount)
        assertFalse(rows.first { it.label == "Made on" }.isAmount)
    }

    @Test
    fun anAmountAndItsShareKeepNumberCurrencyThenShareInOneValue() {
        val food = build(report()).filterIsInstance<ReportBlock.Row>().first { it.label == "Food" }

        assertEquals("150 USD · 100.0%", food.value)
        assertTrue(food.isAmount)
    }

    @Test
    fun pageNumbersUseLatinDigitsForArabic() {
        val label = ReportPageLabel.of("صفحة %1\$d من %2\$d", AppLocale.from(Locale("ar")), 1, 12)

        assertEquals("صفحة 1 من 12", label)
    }

    @Test
    fun debtsListEachPersonWithTheirSidesAndTheMainCurrencyHint() {
        val ali = Debt(1, "Ali", DebtSide.OWED_TO_ME, "EUR")
        val snapshot = FxSnapshot("USD", mapOf("EUR" to BigDecimal("1.1")), emptyList())
        val grouped = DebtGrouping.group(
            listOf(DebtSummary(ali, Money.of("100", "EUR"), DebtState.OPEN)), snapshot,
        )
        val blocks = build(report(debts = ReportDebts(grouped.active, grouped.totals)))
        val rows = blocks.filterIsInstance<ReportBlock.Row>()

        assertTrue(blocks.headings().contains("Debts at period end"))
        val person = rows.indexOfFirst { it.label == "Ali" }
        assertEquals(ReportBlock.Row("Owed to me", "100 EUR (≈ 110.00 USD)", indent = 1), rows[person + 1])
    }

    @Test
    fun fileNamesFollowTheRange() {
        assertEquals("mywallet-report-2026-03.pdf", ReportFileName.of(march))
        assertEquals(
            "mywallet-report-2026-03-05-to-2026-03-20.pdf",
            ReportFileName.of(DateRange(LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 20))),
        )
        assertEquals(
            "mywallet-report-2026-01-01-to-2026-12-31.pdf",
            ReportFileName.of(DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))),
        )
        assertEquals("mywallet-report-all-time.pdf", ReportFileName.of(DateRange.ALL_TIME))
        assertEquals(
            "mywallet-report-2024-02.pdf",
            ReportFileName.of(DateRange(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29))),
        )
    }
}
