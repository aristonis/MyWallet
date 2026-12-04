package org.aristonis.mywallet.ui.debt

/** Stable handles for the debts screens, so UI tests do not depend on the device language. */
internal object DebtsTestTags {
    const val ADD_I_OWE = "debts_add_i_owe"
    const val ADD_OWED_TO_ME = "debts_add_owed_to_me"
    const val EMPTY = "debts_empty"
    const val NOT_INCLUDED = "debts_not_included"
    const val UNCHECKED_BALANCE = "debts_unchecked_balance"
    const val PEOPLE_HEADER = "debts_people_header"
    const val SETTLED_HEADER = "debts_settled_header"

    // The person page
    const val PERSON_NET = "debt_person_net"
    const val ACTION_LEND = "debt_person_lend"
    const val ACTION_BORROW = "debt_person_borrow"
    const val ACTION_REPAYMENT = "debt_person_repayment"
    const val REPAYMENT_CHOOSER = "debt_person_repayment_chooser"
    const val HISTORY_UNAVAILABLE = "debt_person_history_unavailable"
    const val NOT_FOUND = "debt_person_not_found"

    fun person(key: String) = "debts_person:$key"
    fun personNet(key: String) = "debts_person_net:$key"
    fun line(debtId: Long) = "debt_person_line:$debtId"
    fun entry(entryId: Long, debtId: Long) = "debt_person_entry:$entryId:$debtId"
    fun chooserOption(debtId: Long) = "debt_person_choice:$debtId"
}
