package org.aristonis.mywallet.ui.debt

/** Stable handles for the Debts screen, so UI tests do not depend on the device language. */
internal object DebtsTestTags {
    const val ADD_I_OWE = "debts_add_i_owe"
    const val ADD_OWED_TO_ME = "debts_add_owed_to_me"
    const val EMPTY = "debts_empty"
    const val NOT_INCLUDED = "debts_not_included"
    const val UNCHECKED_BALANCE = "debts_unchecked_balance"
    const val SETTLED_HEADER = "debts_settled_header"

    fun person(key: String) = "debts_person:$key"
    fun side(debtId: Long) = "debts_side:$debtId"
    fun historyToggle(key: String) = "debts_history_toggle:$key"
    fun historyRow(entryId: Long, debtId: Long) = "debts_history_row:$entryId:$debtId"
    fun historyUnavailable(key: String) = "debts_history_unavailable:$key"
}
