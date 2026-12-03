package org.aristonis.mywallet.data.db

import org.aristonis.mywallet.domain.error.WalletException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

/**
 * The debts list reads every entry on any debt at once. An entry it cannot decode must be named with
 * the debts it touches, not stop the read, so the other people's history is still built.
 */
class DebtHistoryReadTest {
    private val date = LocalDate.of(2026, 8, 1)

    private fun leg(entryId: Long, legId: Long, role: String, amount: String, accountId: Long? = null,
        categoryId: Long? = null, debtId: Long? = null) = LegRow(
        entryId = entryId, legId = legId, role = role, position = 0, accountId = accountId, debtId = debtId,
        categoryId = categoryId, subCategoryId = null, amount = amount, currencyCode = "USD", rateToBase = null,
        debtSide = null,
    )

    private val rows = EntryRangeRows(
        headers = listOf(
            EntryEntity(9, "FROM_THE_FUTURE", date, null, null),
            EntryEntity(2, "EXPENSE", date, null, null),
        ),
        legs = listOf(
            leg(9, 90, "DEBT", "5", debtId = 4),
            leg(2, 20, "ACCOUNT", "-3", accountId = 1),
            leg(2, 21, "MAIN", "3", categoryId = 3),
        ),
    )

    @Test fun anUnreadableEntryIsNamedWithItsDebtsAndTheOthersStillRead() {
        val history = rows.toDebtHistory()

        assertEquals(listOf(2L), history.entries.map { it.id })
        val unreadable = history.unreadable.single()
        assertEquals(9L, unreadable.error.id)
        assertEquals("FROM_THE_FUTURE", unreadable.error.kind)
        assertEquals(setOf(4L), unreadable.debtIds)
    }

    @Test fun theStrictReadStillStopsAtTheUnreadableEntry() {
        val failure = assertThrows(WalletException.UnreadableRow::class.java) { rows.toTransactions() }

        assertEquals(9L, failure.id)
    }
}
