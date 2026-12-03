package org.aristonis.mywallet.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.aristonis.mywallet.domain.port.AccountRepository
import org.aristonis.mywallet.domain.port.DebtRepository
import org.aristonis.mywallet.domain.port.EntryRepository
import org.aristonis.mywallet.domain.port.FxRepository
import org.aristonis.mywallet.domain.port.LedgerQueries
import org.aristonis.mywallet.domain.port.TransactionRunner
import org.aristonis.mywallet.domain.usecase.DeleteDebt
import org.aristonis.mywallet.domain.usecase.ObserveDebt
import org.aristonis.mywallet.domain.usecase.ObserveDebts
import org.aristonis.mywallet.domain.usecase.PreviewDebtDeletion
import org.aristonis.mywallet.domain.usecase.RecordRepayment
import org.aristonis.mywallet.domain.usecase.RenameDebt
import org.aristonis.mywallet.domain.usecase.SaveEntry
import org.aristonis.mywallet.domain.usecase.SuggestCounterparties
import org.aristonis.mywallet.domain.usecase.UpdateDebtDetails
import org.aristonis.mywallet.domain.usecase.WriteOffDebt
import org.aristonis.mywallet.ui.debt.TodaySource
import java.text.Collator
import java.util.Locale
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DebtUseCaseModule {
    /** People are ordered the way the device language sorts names, not by raw code points. */
    private fun nameOrder(): Comparator<String> {
        val collator = Collator.getInstance(Locale.getDefault())
        return Comparator { first, second -> collator.compare(first, second) }
    }

    @Provides @Singleton
    fun provideObserveDebts(
        debts: DebtRepository,
        ledger: LedgerQueries,
        fx: FxRepository,
        entries: EntryRepository,
        today: TodaySource,
    ): ObserveDebts = ObserveDebts(debts, ledger, fx, entries, today.dates, nameOrder())

    @Provides @Singleton
    fun provideObserveDebt(
        debts: DebtRepository,
        ledger: LedgerQueries,
        entries: EntryRepository,
        today: TodaySource,
    ): ObserveDebt = ObserveDebt(debts, ledger, entries, today.dates)

    @Provides @Singleton
    fun provideRenameDebt(runner: TransactionRunner, debts: DebtRepository): RenameDebt =
        RenameDebt(runner, debts)

    @Provides @Singleton
    fun provideUpdateDebtDetails(runner: TransactionRunner, debts: DebtRepository): UpdateDebtDetails =
        UpdateDebtDetails(runner, debts)

    @Provides @Singleton
    fun provideWriteOffDebt(runner: TransactionRunner, debts: DebtRepository,
        ledger: LedgerQueries, saveEntry: SaveEntry): WriteOffDebt = WriteOffDebt(runner, debts, ledger, saveEntry)

    @Provides @Singleton
    fun provideRecordRepayment(
        runner: TransactionRunner,
        debts: DebtRepository,
        ledger: LedgerQueries,
        entries: EntryRepository,
        accounts: AccountRepository,
        fx: FxRepository,
        saveEntry: SaveEntry,
    ): RecordRepayment = RecordRepayment(runner, debts, ledger, entries, accounts, fx, saveEntry)

    @Provides @Singleton
    fun providePreviewDebtDeletion(runner: TransactionRunner, debts: DebtRepository,
        entries: EntryRepository, ledger: LedgerQueries): PreviewDebtDeletion =
        PreviewDebtDeletion(runner, debts, entries, ledger)

    @Provides @Singleton
    fun provideDeleteDebt(runner: TransactionRunner, debts: DebtRepository,
        entries: EntryRepository, ledger: LedgerQueries): DeleteDebt = DeleteDebt(runner, debts, entries, ledger)

    @Provides @Singleton
    fun provideSuggestCounterparties(debts: DebtRepository): SuggestCounterparties =
        SuggestCounterparties(debts)
}
