package org.aristonis.mywallet.ui.reports.pdf

import java.math.BigDecimal
import java.time.LocalDate

/**
 * One drawable piece of the report, with its text already localized and formatted. The renderer only
 * lays blocks out; it never decides wording, so the document can be checked without Android.
 */
sealed interface ReportBlock {
    data class Title(val text: String) : ReportBlock

    /** Opens a section. A section that runs onto another page gets its heading again there. */
    data class Heading(val text: String) : ReportBlock

    /**
     * A label at the start of the line and an optional [value] at the end. [indent] steps the label in
     * from the start edge, and [isEmphasis] draws the row bold. An [isAmount] value (money, with an
     * optional share) is always drawn left to right, so "1,000 SYP" reads the same on a right-to-left
     * page; any other value is words or a date and follows the page direction.
     */
    data class Row(
        val label: String,
        val value: String?,
        val indent: Int = 0,
        val isEmphasis: Boolean = false,
        val isAmount: Boolean = true,
    ) : ReportBlock

    /**
     * One row of a table: [label] in the first column and one cell per value column after it. A
     * [Kind.HEADER] row names the columns and is drawn again at the top of a continued page; the cells
     * of every other row are amounts, drawn left to right and end-aligned. [note] is a muted line
     * under the label. A table row is never split across pages.
     */
    data class TableRow(
        val label: String,
        val values: List<String>,
        val kind: Kind = Kind.BODY,
        val note: String? = null,
    ) : ReportBlock {
        enum class Kind { HEADER, BODY, TOTAL }

        /** True when the value cells hold amounts that must keep their left-to-right order. */
        val hasAmounts: Boolean get() = kind != Kind.HEADER
    }

    data class Note(val text: String) : ReportBlock

    data object Spacer : ReportBlock
}

/**
 * The words and formats the report needs, resolved for the current language. A plain value so the
 * document is built the same on a device and in a JVM test.
 */
data class ReportStrings(
    val title: String,
    val period: String,
    val baseCurrency: String,
    val madeOn: String,
    val summary: String,
    val income: String,
    val expense: String,
    val net: String,
    val expenseByCategory: String,
    val incomeByCategory: String,
    val accounts: String,
    val account: String,
    val atStart: String,
    val atEnd: String,
    val debts: String,
    val owedToMe: String,
    val iOwe: String,
    val allTime: String,
    /** Shown where a value does not exist, such as the start balance of all time. */
    val missing: String,
    val noSubCategory: String,
    val uncategorized: String,
    val note: String,
    /** Said under an archived account the totals leave out. */
    val archivedNotCounted: String,
    val totalIn: (currencyCode: String) -> String,
    val atEndIn: (currencyCode: String) -> String,
    val notIncluded: (codes: String) -> String,
    val periodRange: (from: String, to: String) -> String,
    val date: (LocalDate) -> String,
    val percent: (BigDecimal) -> String,
)
