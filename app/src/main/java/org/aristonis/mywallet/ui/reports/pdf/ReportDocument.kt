package org.aristonis.mywallet.ui.reports.pdf

import org.aristonis.mywallet.domain.model.Category
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.PeriodReport
import org.aristonis.mywallet.domain.model.PersonDebts
import org.aristonis.mywallet.domain.model.ReportAccount
import org.aristonis.mywallet.domain.model.ReportAccounts
import org.aristonis.mywallet.domain.model.ReportCategory
import org.aristonis.mywallet.domain.model.ReportDebts

/**
 * Turns a [PeriodReport] into the ordered blocks of the PDF: the title and header, the summary, the
 * expense and income categories, the accounts, the debts, and the closing note. A section with
 * nothing in it (no categories, no open debts) is left out rather than printed empty.
 */
object ReportDocument {
    private const val SEPARATOR = " · "
    private const val APPROX = "≈"
    private const val SUB_INDENT = 1

    fun build(report: PeriodReport, strings: ReportStrings, money: (Money) -> String): List<ReportBlock> =
        Builder(report, strings, money).build()

    private class Builder(val report: PeriodReport, val s: ReportStrings, val money: (Money) -> String) {
        private val blocks = mutableListOf<ReportBlock>()
        private val base = report.baseCurrencyCode

        fun build(): List<ReportBlock> {
            blocks += ReportBlock.Title(s.title)
            blocks += ReportBlock.Row(s.period, periodText(report.range), isAmount = false)
            blocks += ReportBlock.Row(s.baseCurrency, base, isAmount = false)
            blocks += ReportBlock.Row(s.madeOn, s.date(report.madeOn), isAmount = false)
            summary()
            categories(s.expenseByCategory, report.expense)
            categories(s.incomeByCategory, report.income)
            accounts(report.accounts)
            debts(report.debts)
            blocks += ReportBlock.Spacer
            blocks += ReportBlock.Note(s.note)
            return blocks
        }

        private fun periodText(range: DateRange): String =
            if (range.isAllTime) s.allTime else s.periodRange(s.date(range.start), s.date(range.endInclusive))

        private fun section(title: String) {
            blocks += ReportBlock.Spacer
            blocks += ReportBlock.Heading(title)
        }

        private fun summary() {
            section(s.summary)
            blocks += ReportBlock.Row(s.income, money(report.summary.income))
            blocks += ReportBlock.Row(s.expense, money(report.summary.expense))
            blocks += ReportBlock.Row(s.net, money(report.summary.net), isEmphasis = true)
        }

        private fun categories(title: String, rows: List<ReportCategory>) {
            if (rows.isEmpty()) return
            section(title)
            rows.forEach { row ->
                val share = row.share?.let { s.percent(it) }
                blocks += ReportBlock.Row(nameOf(row.category), listOfNotNull(money(row.total), share).joinToString(SEPARATOR))
                // A category with only its own remainder would repeat itself underneath.
                if (row.subCategories.any { it.subCategoryId != null }) {
                    row.subCategories.forEach { sub ->
                        val label = if (sub.subCategoryId == null) s.noSubCategory else nameOf(sub.category)
                        blocks += ReportBlock.Row(label, money(sub.total), SUB_INDENT)
                    }
                }
            }
        }

        private fun nameOf(category: Category?): String = when {
            category == null -> s.missing
            category.isSystem -> s.uncategorized
            else -> category.name
        }

        private fun accounts(accounts: ReportAccounts) {
            section(s.accounts)
            blocks += ReportBlock.TableRow(s.account, listOf(s.atStart, s.atEnd, s.atEndIn(base)), ReportBlock.TableRow.Kind.HEADER)
            accounts.rows.forEach(::account)
            blocks += ReportBlock.TableRow(
                s.totalIn(base),
                listOf(accounts.startTotal?.let(money) ?: s.missing, "", money(accounts.endTotal)),
                ReportBlock.TableRow.Kind.TOTAL,
            )
            if (accounts.missingRates.isNotEmpty()) {
                blocks += ReportBlock.Note(s.notIncluded(accounts.missingRates.joinToString(", ")))
            }
        }

        private fun account(row: ReportAccount) {
            blocks += ReportBlock.TableRow(
                label = row.account.name,
                values = listOf(row.start?.let(money) ?: s.missing, money(row.end), row.endInBase?.let(money) ?: s.missing),
                note = s.archivedNotCounted.takeIf { row.account.archived && !row.isCounted },
            )
        }

        private fun debts(debts: ReportDebts) {
            if (debts.people.isEmpty()) return
            section(s.debts)
            debts.people.forEach(::person)
            blocks += ReportBlock.Row(s.totalIn(base), null, isEmphasis = true)
            blocks += ReportBlock.Row(s.owedToMe, money(debts.totals.owedToMe), SUB_INDENT)
            blocks += ReportBlock.Row(s.iOwe, money(debts.totals.iOwe), SUB_INDENT)
            blocks += ReportBlock.Row(s.net, money(debts.totals.net), SUB_INDENT)
            if (debts.totals.missingRates.isNotEmpty()) {
                blocks += ReportBlock.Note(s.notIncluded(debts.totals.missingRates.sorted().joinToString(", ")))
            }
        }

        private fun person(person: PersonDebts) {
            blocks += ReportBlock.Row(person.name, null, isEmphasis = true)
            person.lines.forEach { line ->
                side(s.owedToMe, line.owedToMe, line.owedToMeInBase)
                side(s.iOwe, line.iOwe, line.iOweInBase)
                if (line.owedToMe != null && line.iOwe != null) {
                    blocks += ReportBlock.Row(s.net, withHint(line.net, line.netInBase), SUB_INDENT)
                }
            }
        }

        private fun side(label: String, summary: DebtSummary?, inBase: Money?) {
            val remaining = summary?.remaining?.takeUnless { it.isZero } ?: return
            blocks += ReportBlock.Row(label, withHint(remaining, inBase?.takeIf { remaining.isPositive }), SUB_INDENT)
        }

        /** The amount in its own currency, then the main-currency value at today's rate when there is one. */
        private fun withHint(own: Money, inBase: Money?): String =
            if (inBase == null || own.currencyCode == base) money(own) else "${money(own)} ($APPROX ${money(inBase)})"
    }
}
