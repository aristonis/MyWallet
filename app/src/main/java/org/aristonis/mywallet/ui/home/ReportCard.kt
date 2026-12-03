package org.aristonis.mywallet.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.TrackingPeriod
import org.aristonis.mywallet.domain.model.TrackingWindow
import org.aristonis.mywallet.ui.format.bidiIsolate
import org.aristonis.mywallet.ui.format.rememberWindowLabel
import org.aristonis.mywallet.ui.icons.WalletIcons
import org.aristonis.mywallet.ui.message.UiMessage
import org.aristonis.mywallet.ui.reports.pdf.ReportShare
import org.aristonis.mywallet.ui.theme.WalletTheme
import kotlin.coroutines.cancellation.CancellationException

/**
 * Last month's report on Home: open it in Tracking, share it as a PDF, or close it for that month.
 * The month is named the way Tracking's date bar names it, so View lands on the words the card used.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportCard(
    state: ReportCardState,
    onView: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensions = WalletTheme.dimensions
    val month = rememberWindowLabel(TrackingWindow.Period(TrackingPeriod.MONTH, state.month.atDay(1))).orEmpty()
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(start = dimensions.cardPadding, top = dimensions.relatedGap, bottom = dimensions.relatedGap)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.report_card_title, bidiIsolate(month)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(WalletIcons.Close, contentDescription = stringResource(R.string.report_card_dismiss))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(dimensions.relatedGap)) {
                TextButton(onClick = onView) { Text(stringResource(R.string.report_card_view)) }
                TextButton(onClick = onShare, enabled = !state.isSharing) {
                    Text(stringResource(R.string.report_card_share))
                }
            }
        }
    }
}

/**
 * Opens the share sheet for each PDF the card builds, and returns the message to show when sharing
 * fails. Launching needs an Activity context, so it stays here and not in the view model.
 */
@Composable
internal fun rememberReportShareMessage(viewModel: ReportCardViewModel): MutableState<UiMessage?> {
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.report_share_chooser)
    val message = remember { mutableStateOf<UiMessage?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ReportCardEvent.Share -> try {
                    ReportShare.launch(context, event.file, chooserTitle)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    viewModel.onShareLaunchFailed(error)
                }
                is ReportCardEvent.Failed -> message.value = event.message
            }
        }
    }
    return message
}
