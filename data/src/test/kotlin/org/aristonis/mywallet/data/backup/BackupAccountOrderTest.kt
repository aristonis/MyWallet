package org.aristonis.mywallet.data.backup

import org.aristonis.mywallet.data.db.AccountEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/** The default account is stored as a sort order of -1, so a backup must carry it through unchanged. */
class BackupAccountOrderTest {

    private val defaultAccount = AccountEntity(
        id = 2, name = "Cash", typeKey = "cash", currencyCode = "USD",
        openingBalanceAmount = "10.00", sortOrder = -1,
    )

    @Test
    fun theDefaultAccountsSortOrderSurvivesTheBackupMappers() {
        assertEquals(defaultAccount, defaultAccount.toDto().toEntity())
        assertEquals(-1, defaultAccount.toDto().sortOrder)
    }
}
