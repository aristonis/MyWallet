package org.aristonis.mywallet.domain.usecase

import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.domain.port.AccountRepository

/**
 * Makes an account the default: it moves to the front of the account list, and forms that pre-select
 * an account pick the first active one. Only the list order changes, never a balance or a transaction.
 * An unknown account fails with [WalletException.AccountNotFound] and an archived one with
 * [WalletException.AccountArchived], since an archived account cannot take new transactions.
 */
class SetDefaultAccount(
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(id: Long) {
        val account = accounts.findById(id) ?: throw WalletException.AccountNotFound(id)
        if (account.archived) throw WalletException.AccountArchived(id)
        accounts.makeDefault(id)
    }
}
