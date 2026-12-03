package org.aristonis.mywallet.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.aristonis.mywallet.domain.port.AccountRepository
import org.aristonis.mywallet.domain.port.BackupRepository
import org.aristonis.mywallet.domain.port.CategoryRepository
import org.aristonis.mywallet.domain.port.CategoryRoleRepository
import org.aristonis.mywallet.domain.port.CurrencyRepository
import org.aristonis.mywallet.domain.port.DebtRepository
import org.aristonis.mywallet.domain.port.FxRepository
import org.aristonis.mywallet.domain.port.LedgerQueries
import org.aristonis.mywallet.domain.port.NetWorthLegReader
import org.aristonis.mywallet.domain.port.RateRepository
import org.aristonis.mywallet.domain.port.SettingsRepository
import org.aristonis.mywallet.domain.port.TransactionRunner
import org.aristonis.mywallet.domain.usecase.BuildPeriodReport
import org.aristonis.mywallet.domain.usecase.ComputeCategoryBreakdown
import org.aristonis.mywallet.domain.usecase.ComputeHomeSummary
import org.aristonis.mywallet.domain.usecase.ComputeNetWorthSeries
import org.aristonis.mywallet.domain.usecase.CreateAccount
import org.aristonis.mywallet.domain.usecase.DeleteAccount
import org.aristonis.mywallet.domain.usecase.ExportBackup
import org.aristonis.mywallet.domain.usecase.GetAccountBalances
import org.aristonis.mywallet.domain.usecase.GetAccountBalancesInBase
import org.aristonis.mywallet.domain.usecase.ObserveCategoryUsage
import org.aristonis.mywallet.domain.usecase.ObserveLedgerHealth
import org.aristonis.mywallet.domain.usecase.RestoreBackup
import org.aristonis.mywallet.domain.usecase.SetAccountArchived
import org.aristonis.mywallet.domain.usecase.SetBaseCurrency
import org.aristonis.mywallet.domain.usecase.SetDefaultAccount
import org.aristonis.mywallet.domain.usecase.SetExchangeRate
import org.aristonis.mywallet.domain.usecase.SetSaveTransactionRates
import org.aristonis.mywallet.domain.usecase.SetTheme
import org.aristonis.mywallet.domain.usecase.UpdateAccount
import javax.inject.Singleton
import org.aristonis.mywallet.domain.usecase.RenameCategory
import org.aristonis.mywallet.domain.usecase.DeleteCategory
import org.aristonis.mywallet.domain.usecase.CreateCategory
import org.aristonis.mywallet.domain.usecase.ChangeBaseCurrency
import org.aristonis.mywallet.domain.port.BaseCurrencyRepository

/**
 * Provides domain use-cases to the app. Use-cases are plain `:domain` classes (no Hilt annotations —
 * the domain never depends on Android/Hilt), so the app assembles them here from the ports that
 * [RepositoryModule] already binds. Grown as ViewModels need more use-cases (YAGNI).
 */
@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {

    @Provides @Singleton
    fun provideSetBaseCurrency(
        currencies: CurrencyRepository,
        settings: SettingsRepository,
    ): SetBaseCurrency = SetBaseCurrency(currencies, settings)

    @Provides @Singleton
    fun provideChangeBaseCurrency(
        currencies: CurrencyRepository,
        rates: RateRepository,
        settings: SettingsRepository,
        baseCurrency: BaseCurrencyRepository,
        ledger: LedgerQueries,
        runner: TransactionRunner,
    ): ChangeBaseCurrency = ChangeBaseCurrency(currencies, rates, settings, baseCurrency, ledger, runner)

    @Provides @Singleton
    fun provideSetTheme(settings: SettingsRepository): SetTheme = SetTheme(settings)

    @Provides @Singleton
    fun provideSetSaveTransactionRates(settings: SettingsRepository): SetSaveTransactionRates =
        SetSaveTransactionRates(settings)

    @Provides @Singleton
    fun provideCreateAccount(
        currencies: CurrencyRepository,
        accounts: AccountRepository,
    ): CreateAccount = CreateAccount(currencies, accounts)

    @Provides @Singleton
    fun provideSetAccountArchived(accounts: AccountRepository): SetAccountArchived = SetAccountArchived(accounts)

    @Provides @Singleton
    fun provideSetDefaultAccount(accounts: AccountRepository): SetDefaultAccount = SetDefaultAccount(accounts)

    @Provides @Singleton
    fun provideCreateCategory(
        categories: CategoryRepository,
        roles: CategoryRoleRepository,
        runner: TransactionRunner,
    ): CreateCategory = CreateCategory(categories, roles, runner)

    @Provides @Singleton
    fun provideRenameCategory(categories: CategoryRepository): RenameCategory = RenameCategory(categories)

    @Provides @Singleton
    fun provideDeleteCategory(categories: CategoryRepository): DeleteCategory = DeleteCategory(categories)

    @Provides @Singleton
    fun provideDeleteAccount(
        accounts: AccountRepository,
        ledger: LedgerQueries,
    ): DeleteAccount = DeleteAccount(accounts, ledger)

    @Provides @Singleton
    fun provideUpdateAccount(
        currencies: CurrencyRepository,
        accounts: AccountRepository,
        ledger: LedgerQueries,
    ): UpdateAccount = UpdateAccount(currencies, accounts, ledger)

    @Provides @Singleton
    fun provideSetExchangeRate(
        currencies: CurrencyRepository,
        rates: RateRepository,
        ledger: LedgerQueries,
        runner: TransactionRunner,
        settings: SettingsRepository,
    ): SetExchangeRate = SetExchangeRate(currencies, rates, ledger, runner, settings)

    @Provides @Singleton
    fun provideGetAccountBalances(
        accounts: AccountRepository,
        ledger: LedgerQueries,
    ): GetAccountBalances = GetAccountBalances(accounts, ledger)

    @Provides @Singleton
    fun provideComputeHomeSummary(
        ledger: LedgerQueries,
        fx: FxRepository,
    ): ComputeHomeSummary = ComputeHomeSummary(ledger, fx)

    @Provides @Singleton
    fun provideGetAccountBalancesInBase(
        fx: FxRepository,
    ): GetAccountBalancesInBase = GetAccountBalancesInBase(fx)

    @Provides @Singleton
    fun provideComputeCategoryBreakdown(
        ledger: LedgerQueries,
        fx: FxRepository,
    ): ComputeCategoryBreakdown = ComputeCategoryBreakdown(ledger, fx)

    @Provides @Singleton
    fun provideBuildPeriodReport(
        breakdown: ComputeCategoryBreakdown,
        balances: GetAccountBalances,
        ledger: LedgerQueries,
        legs: NetWorthLegReader,
        debts: DebtRepository,
        categories: CategoryRepository,
        fx: FxRepository,
        today: TodayProvider,
    ): BuildPeriodReport = BuildPeriodReport(breakdown, balances, ledger, legs, debts, categories, fx, today::today)

    @Provides @Singleton
    fun provideComputeNetWorthSeries(
        ledger: LedgerQueries,
        legs: NetWorthLegReader,
        fx: FxRepository,
    ): ComputeNetWorthSeries = ComputeNetWorthSeries(ledger, legs, fx)

    @Provides @Singleton
    fun provideObserveLedgerHealth(ledger: LedgerQueries): ObserveLedgerHealth = ObserveLedgerHealth(ledger)

    @Provides @Singleton
    fun provideObserveCategoryUsage(ledger: LedgerQueries): ObserveCategoryUsage = ObserveCategoryUsage(ledger)

    @Provides @Singleton
    fun provideExportBackup(backups: BackupRepository): ExportBackup = ExportBackup(backups)

    @Provides @Singleton
    fun provideRestoreBackup(backups: BackupRepository): RestoreBackup = RestoreBackup(backups)
}
