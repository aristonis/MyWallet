package org.aristonis.mywallet.ui.reports.pdf

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.aristonis.mywallet.di.DefaultDispatcher
import org.aristonis.mywallet.domain.model.DateRange
import org.aristonis.mywallet.domain.usecase.BuildPeriodReport
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/** A finished PDF: the name it is saved or shared under and its bytes. */
class PdfReport(val fileName: String, val bytes: ByteArray)

/**
 * Builds and renders the report for a window in one step, so a screen holds finished bytes before it
 * asks the user for a destination: everything that can fail happens before a document is touched.
 */
fun interface PdfReportMaker {
    suspend fun make(range: DateRange): PdfReport
}

/**
 * Report built from the ledger and drawn by [PeriodReportPdfWriter]; a report is a few pages, so it is
 * kept in memory. The build parses and sums every leg after the period's start, which on a long
 * history is too much work for the main thread the screens call from.
 */
class PeriodPdfReportMaker @Inject constructor(
    private val build: BuildPeriodReport,
    private val writer: PeriodReportPdfWriter,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : PdfReportMaker {
    override suspend fun make(range: DateRange): PdfReport {
        val report = withContext(dispatcher) { build(range) }
        val output = ByteArrayOutputStream()
        writer.write(report, output)
        return PdfReport(ReportFileName.of(range), output.toByteArray())
    }
}
