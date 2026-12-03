package org.aristonis.mywallet.ui.account

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Currency
import org.aristonis.mywallet.domain.port.AccountRepository
import org.aristonis.mywallet.domain.port.CurrencyRepository

/**
 * Reactive in-memory ports shared by the account view-model tests (both live in this package, so the
 * fakes are declared once here — top-level `private` copies in two files would collide). Read sides
 * are [MutableStateFlow]-backed so a write re-emits, like the real Room streams.
 */

internal class FakeAccountRepository(initial: List<Account> = emptyList()) : AccountRepository {
    private val items = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1

    /** Everything currently persisted, for assertions. */
    val upserted: List<Account> get() = items.value

    /** Ordered like the Room query: sortOrder, then name ignoring case. */
    override fun observeAll(): Flow<List<Account>> =
        items.map { rows -> rows.sortedWith(compareBy<Account> { it.sortOrder }.thenBy { it.name.lowercase() }) }
    /** The next this-many single-account reads fail, then reads serve again. */
    var failedReadsLeft = 0

    override suspend fun findById(id: Long): Account? {
        if (failedReadsLeft > 0) {
            failedReadsLeft--
            throw IllegalStateException("a stored row could not be read")
        }
        return items.value.firstOrNull { it.id == id }
    }
    override suspend fun upsert(account: Account): Long {
        val id = if (account.id == 0L) nextId++ else account.id
        items.value = items.value.filterNot { it.id == id } + account.copy(id = id)
        return id
    }
    override suspend fun delete(id: Long) { items.value = items.value.filterNot { it.id == id } }

    override suspend fun makeDefault(id: Long) {
        if (items.value.none { it.id == id && !it.archived }) return
        items.value = items.value.map { it.copy(sortOrder = if (it.id == id) -1 else 0) }
    }
}

internal class FakeCurrencyRepository(initial: List<Currency>) : CurrencyRepository {
    private val items = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<Currency>> = items
    override suspend fun findByCode(code: String): Currency? = items.value.firstOrNull { it.code == code }
}
