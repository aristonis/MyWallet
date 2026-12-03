package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.FxSnapshot
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.ReportDebts
import org.aristonis.mywallet.domain.port.DatedDebtLeg
import org.aristonis.mywallet.domain.port.DebtLeg
import java.time.LocalDate

/**
 * The debts section of a period report: what remained on each debt on [end], grouped by person as the
 * Debts screen groups it. Remaining on [end] is the remaining now minus the debt legs dated after it.
 *
 * Visibility follows the Debts screen: a debt no entry points at is hidden, and a negative (overpaid)
 * balance is listed but adds nothing to a total. A debt with nothing left on [end] is settled and not
 * listed, which also leaves out a debt whose first entry is dated after [end].
 */
object PeriodDebts {

    fun build(
        debts: List<Debt>,
        legsNow: List<DebtLeg>,
        laterLegs: List<DatedDebtLeg>,
        end: LocalDate,
        snapshot: FxSnapshot,
    ): ReportDebts {
        val now = DebtRemaining.byDebt(legsNow)
        val after = laterLegs.filter { it.date.isAfter(end) }.groupBy { it.debtId }
        val summaries = debts.mapNotNull { debt ->
            val current = now[debt.id]?.remaining ?: return@mapNotNull null
            val remaining = after[debt.id].orEmpty().fold(current) { sum, leg -> sum - leg.amount }
            if (remaining.isZero) null else DebtSummary.of(debt, remaining, hasLegs = true, today = end)
        }
        val grouped = DebtGrouping.group(summaries, snapshot)
        return ReportDebts(grouped.active, grouped.totals)
    }
}
