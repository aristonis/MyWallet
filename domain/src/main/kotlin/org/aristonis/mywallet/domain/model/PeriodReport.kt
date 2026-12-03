package org.aristonis.mywallet.domain.model

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Everything a period report says, in plain values; layout and wording belong to the document layer.
 * The report restates the ledger as it is on [madeOn]: balances are worked back from today's records
 * and converted at today's rates, so editing an old entry changes a past report built later.
 *
 * @property summary Exactly the Tracking figures for [range], in [baseCurrencyCode].
 */
data class PeriodReport(
    val range: DateRange,
    val madeOn: LocalDate,
    val baseCurrencyCode: String,
    val summary: PeriodSummary,
    val expense: List<ReportCategory>,
    val income: List<ReportCategory>,
    val accounts: ReportAccounts,
    val debts: ReportDebts,
)

/**
 * One category's total with its share of its side. [category] is null when the id no longer
 * resolves. [share] is a percentage rounded to one decimal, or null when the side has no positive
 * total to measure against.
 */
data class ReportCategory(
    val categoryId: Long,
    val category: Category?,
    val total: Money,
    val share: BigDecimal?,
    val subCategories: List<ReportSubCategory>,
)

/** A null [subCategoryId] is the remainder recorded without a sub-category; [category] is null then. */
data class ReportSubCategory(val subCategoryId: Long?, val category: Category?, val total: Money)

/**
 * One account at the two edges of the period, in its own currency. [start] is null for all time.
 * [endInBase] is the end balance at today's rate, or null when that currency has no rate.
 * [isCounted] is false for a listed account the totals leave out (archived, and not a card that is
 * owed at either edge), so a printed row is never mistaken for part of a total it does not belong to.
 */
data class ReportAccount(
    val account: Account,
    val start: Money?,
    val end: Money,
    val endInBase: Money?,
    val isCounted: Boolean = true,
)

/**
 * The listed accounts and their totals in the base currency. The totals follow Home: they count the
 * non-archived accounts and any card that is owed, and leave out the currencies in [missingRates].
 * [startTotal] is null for all time.
 */
data class ReportAccounts(
    val rows: List<ReportAccount>,
    val startTotal: Money?,
    val endTotal: Money,
    val missingRates: List<String>,
)

/** The people with something open at the period end, grouped as on the Debts screen. */
data class ReportDebts(val people: List<PersonDebts>, val totals: DebtTotalsInBase)
