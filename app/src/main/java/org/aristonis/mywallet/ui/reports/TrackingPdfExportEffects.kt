package org.aristonis.mywallet.ui.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.aristonis.mywallet.R
import org.aristonis.mywallet.ui.reports.pdf.ReportShare
import kotlin.coroutines.cancellation.CancellationException

/**
 * The Activity side of the PDF export: opens the system document picker when a save is ready and the
 * share sheet when a share is. Both hand their outcome back to [viewModel], which owns the state.
 */
@Composable
internal fun PdfExportEffects(state: ReportsExportState, viewModel: ReportsViewModel) {
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.report_share_chooser)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        viewModel.completePdfSave(it)
    }
    LaunchedEffect(state) {
        try {
            when (state) {
                is ReportsExportState.Ready -> {
                    viewModel.onPdfPickerLaunched()
                    launcher.launch(state.fileName)
                }
                is ReportsExportState.ShareReady -> {
                    ReportShare.launch(context, state.file, chooserTitle)
                    viewModel.onPdfShareHandedOver()
                }
                else -> Unit
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (state is ReportsExportState.ShareReady) viewModel.onPdfShareFailed(error)
            else viewModel.onPdfPickerFailed(error)
        }
    }
}
