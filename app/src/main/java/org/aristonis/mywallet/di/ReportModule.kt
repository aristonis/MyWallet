package org.aristonis.mywallet.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.aristonis.mywallet.ui.home.ReportCardPreferences
import org.aristonis.mywallet.ui.home.SharedPreferencesReportCardPreferences
import org.aristonis.mywallet.ui.reports.pdf.PdfReportMaker
import org.aristonis.mywallet.ui.reports.pdf.PeriodPdfReportMaker
import org.aristonis.mywallet.ui.reports.pdf.ReportShareFiles
import java.io.File
import javax.inject.Singleton

/** The PDF report's collaborators: how it is made, where a shared copy waits, and the Home card's dismissal. */
@Module
@InstallIn(SingletonComponent::class)
object ReportModule {

    @Provides
    fun providePdfReportMaker(maker: PeriodPdfReportMaker): PdfReportMaker = maker

    @Provides @Singleton
    fun provideReportShareFiles(@ApplicationContext context: Context): ReportShareFiles =
        ReportShareFiles(File(context.cacheDir, ReportShareFiles.FOLDER))

    @Provides @Singleton
    fun provideReportCardPreferences(@ApplicationContext context: Context): ReportCardPreferences =
        SharedPreferencesReportCardPreferences(context)
}
