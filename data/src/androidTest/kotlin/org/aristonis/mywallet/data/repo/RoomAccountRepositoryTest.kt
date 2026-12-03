package org.aristonis.mywallet.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.aristonis.mywallet.data.db.AccountEntity
import org.aristonis.mywallet.data.db.WalletDatabase
import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Money
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Makes an account the default against the real accounts table and its list order. */
@RunWith(AndroidJUnit4::class)
class RoomAccountRepositoryTest {

    private lateinit var db: WalletDatabase
    private lateinit var repository: RoomAccountRepository

    private fun row(id: Long, name: String, archived: Boolean = false) = AccountEntity(
        id = id, name = name, typeKey = "cash", currencyCode = "USD",
        openingBalanceAmount = "0.00", archived = archived,
    )

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), WalletDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = RoomAccountRepository(db.accountDao())
        db.accountDao().insertAll(listOf(row(1, "bank"), row(2, "Cash"), row(3, "Atm"), row(4, "Old", archived = true)))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun names() = repository.observeAll().first().map { it.name }

    @Test
    fun theChosenAccountComesFirstAndTheOthersKeepNameOrder() = runTest {
        assertEquals(listOf("Atm", "bank", "Cash", "Old"), names())

        repository.makeDefault(2)

        assertEquals(listOf("Cash", "Atm", "bank", "Old"), names())
        assertEquals(-1, repository.findById(2)!!.sortOrder)
    }

    @Test
    fun choosingAnotherAccountClearsThePreviousDefault() = runTest {
        repository.makeDefault(2)
        repository.makeDefault(1)

        assertEquals(listOf(-1, 0, 0, 0), repository.observeAll().first().map { it.sortOrder })
        assertEquals("bank", names().first())
    }

    @Test
    fun anArchivedOrUnknownAccountChangesNothing() = runTest {
        repository.makeDefault(2)
        val before = repository.observeAll().first()

        repository.makeDefault(4)
        repository.makeDefault(99)

        assertEquals(before, repository.observeAll().first())
    }

    @Test
    fun savingAnAccountKeepsItsSortOrder() = runTest {
        repository.makeDefault(2)
        val cash: Account = repository.findById(2)!!

        repository.upsert(cash.copy(name = "Cash box", openingBalance = Money.of("5", "USD")))

        assertEquals(-1, repository.findById(2)!!.sortOrder)
    }
}
