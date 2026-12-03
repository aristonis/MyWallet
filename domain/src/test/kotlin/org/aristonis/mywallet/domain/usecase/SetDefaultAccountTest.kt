package org.aristonis.mywallet.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.usecase.fake.FakeAccountRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetDefaultAccountTest {

    private fun account(id: Long, name: String, archived: Boolean = false, sortOrder: Int = 0) = Account(
        id = id, name = name, typeKey = "cash", currencyCode = "USD",
        openingBalance = Money.of("100", "USD"), archived = archived, sortOrder = sortOrder,
    )

    private val bank = account(1, "Bank")
    private val cash = account(2, "Cash")
    private val atm = account(3, "Atm")

    private suspend fun FakeAccountRepository.names() = observeAll().first().map { it.name }

    @Test
    fun theChosenAccountComesFirstAndTheOthersKeepNameOrder() = runTest {
        val accounts = FakeAccountRepository(listOf(bank, cash, atm))

        SetDefaultAccount(accounts)(cash.id)

        assertEquals(listOf("Cash", "Atm", "Bank"), accounts.names())
        assertEquals(-1, accounts.findById(cash.id)!!.sortOrder)
    }

    @Test
    fun choosingAnotherAccountMovesTheDefault() = runTest {
        val accounts = FakeAccountRepository(listOf(bank, cash, atm))
        val makeDefault = SetDefaultAccount(accounts)

        makeDefault(cash.id)
        makeDefault(bank.id)

        assertEquals(listOf("Bank", "Atm", "Cash"), accounts.names())
        assertEquals(listOf(-1, 0, 0), accounts.observeAll().first().map { it.sortOrder })
    }

    @Test
    fun anArchivedAccountIsRefusedAndNothingChanges() = runTest {
        val archived = account(4, "Old", archived = true)
        val accounts = FakeAccountRepository(listOf(bank, cash, archived))
        val before = accounts.observeAll().first()

        val failure = runCatching { SetDefaultAccount(accounts)(archived.id) }.exceptionOrNull()

        assertTrue(failure is WalletException.AccountArchived)

        assertEquals(before, accounts.observeAll().first())
    }

    @Test
    fun anUnknownAccountIsRefusedAndNothingChanges() = runTest {
        val accounts = FakeAccountRepository(listOf(bank, cash, account(5, "Kept", sortOrder = -1)))
        val before = accounts.observeAll().first()

        val failure = runCatching { SetDefaultAccount(accounts)(99) }.exceptionOrNull()

        assertTrue(failure is WalletException.AccountNotFound)

        assertEquals(before, accounts.observeAll().first())
    }

    @Test
    fun onlyTheSortOrderChanges() = runTest {
        val accounts = FakeAccountRepository(listOf(bank, cash))

        SetDefaultAccount(accounts)(cash.id)

        assertEquals(cash.copy(sortOrder = -1), accounts.findById(cash.id))
        assertEquals(bank, accounts.findById(bank.id))
    }
}
