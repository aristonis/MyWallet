package org.aristonis.mywallet.ui.debt

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.aristonis.mywallet.domain.model.Debt
import org.aristonis.mywallet.domain.model.DebtAmounts
import org.aristonis.mywallet.domain.model.DebtDetail
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.DebtSummary
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.ui.transaction.TransactionRowType
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import java.time.LocalDate

private val previewDay = LocalDate.of(2026, 10, 13)
private val previewDebt = Debt(1, "Alex", DebtSide.I_OWE, "USD", previewDay.minusDays(1))
private val previewSummary = DebtSummary(previewDebt, Money.of("350", "USD"), DebtState.OVERDUE)

private val previewRepayment = Transaction.Repayment(
    id = 5, side = DebtSide.I_OWE, accountId = 1, debtId = 1, accountAmount = Money.of("55", "USD"),
    principal = Money.of("50", "USD"), interest = Money.of("5", "USD"), date = previewDay.minusDays(2),
)

private val previewHistory = listOf(
    DebtHistoryItem(previewRepayment, 1, TransactionRowType.REPAYMENT_PAID, previewRepayment.date, "+50.00 USD", "5.00 USD"),
    DebtHistoryItem(Transaction.WriteOff(4, DebtSide.OWED_TO_ME, 3, Money.of("20", "USD"), 1, date = previewDay.minusDays(5)),
        3, TransactionRowType.WRITE_OFF_LOSS, previewDay.minusDays(5), "-20.00 USD", null),
    DebtHistoryItem(Transaction.OwedBefore(2, 2, DebtSide.I_OWE, Money.of("750000", "SYP"), previewDay.minusDays(30)),
        2, TransactionRowType.OWED_BEFORE, previewDay.minusDays(30), "-750,000.00 SYP", null),
)

private fun previewNet(text: String, tone: DebtTone) = PersonNet(listOf(DebtSignedText(text, tone)))

private val previewLines = listOf(
    DebtLineRow(2, "SYP", DebtSide.I_OWE, DebtSignedText("-500,000.00 SYP", DebtTone.NEGATIVE), "\u2248 38.46 USD",
        DebtState.OVERDUE),
    DebtLineRow(3, "USD", DebtSide.OWED_TO_ME, DebtSignedText("+100.00 USD", DebtTone.POSITIVE), null, DebtState.OPEN),
)

private val previewPerson = DebtPersonDetail(
    key = "alex", name = "Alex", net = previewNet("+61.54 USD", DebtTone.POSITIVE), lines = previewLines,
    entries = previewHistory, repayment = RepaymentAction.Choose(previewLines),
)

@Preview(name = "Debts light", showBackground = true, widthDp = 360)
@Preview(name = "Debts dark", showBackground = true, widthDp = 360,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Debts large text", showBackground = true, widthDp = 360, fontScale = 2f)
@Composable
private fun DebtsW2Preview() {
    MyWalletTheme(dynamicColor = false) {
        DebtsContent(DebtsUiState(
            totals = DebtTotalsText("100.00 USD", "88.46 USD", "+11.54 USD", listOf("EUR")),
            active = listOf(DebtPersonRow("alex", "Alex", previewNet("+61.54 USD", DebtTone.POSITIVE)),
                DebtPersonRow("sami", "Sami", PersonNet(listOf(DebtSignedText("-50.00 EUR", DebtTone.NEGATIVE))))),
            settled = listOf(DebtPersonRow("omar", "Omar", previewNet("0.00 USD", DebtTone.NEUTRAL))),
            isLoading = false),
            onDone = {}, onOpenPerson = {}, onManageRates = {}, onRetry = {}, onAddDebt = {})
    }
}

@Preview(name = "Debt person light", showBackground = true, widthDp = 360)
@Preview(name = "Debt person dark", showBackground = true, widthDp = 360,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Debt person large text", showBackground = true, widthDp = 360, fontScale = 2f)
@Composable
private fun DebtPersonPreview() {
    MyWalletTheme(dynamicColor = false) {
        DebtPersonContent(DebtPersonUiState(person = previewPerson, isLoading = false),
            onDone = {}, onOpenDebt = {}, onAddDebt = { _, _ -> }, onRecordRepayment = {}, onRetry = {}, onOpenEntry = {})
    }
}

@Preview(name = "Debt detail light", showBackground = true, widthDp = 360)
@Preview(name = "Debt detail dark", showBackground = true, widthDp = 360,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DebtDetailW2Preview() {
    MyWalletTheme(dynamicColor = false) {
        DebtDetailContent(DebtDetailUiState(detail = DebtDetail(previewSummary, emptyList(),
            DebtAmounts(Money.of("500", "USD"), Money.of("100", "USD"), Money.of("50", "USD"))),
            counterpartyInput = "Alex", dueDate = previewDebt.dueDate,
            originalDisplay = "500.00 USD", repaidDisplay = "100.00 USD", writtenOffDisplay = "50.00 USD",
            remainingDisplay = "350.00 USD",
            isLoading = false), onDone = {}, onEditEntry = {}, onCounterpartyChange = {}, onRename = {},
            onDueDateChange = {}, onNoteChange = {}, onSaveDetails = {}, onRetry = {}, today = { previewDay },
            onWriteOff = {}, onDeleteDebt = {}, onRecordRepayment = {}, onEditRepayment = { _, _ -> },
            snackbar = SnackbarHostState())
    }
}

@Preview(name = "Repayment light", showBackground = true, widthDp = 360)
@Preview(name = "Repayment dark", showBackground = true, widthDp = 360,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RepaymentW2Preview() {
    MyWalletTheme(dynamicColor = false) {
        RecordRepaymentContent(RecordRepaymentUiState(debt = DebtDetail(previewSummary, emptyList(),
            DebtAmounts(Money.of("350", "USD"), Money.zero("USD"), Money.zero("USD"))),
            date = previewDay, remainingDisplay = "350.00 USD", isLoading = false),
            onDone = {}, onOpenEntry = {}, onAccountSelected = {}, onPrincipalChanged = {},
            onAccountPrincipalChanged = {}, onInterestChanged = {}, onInterestCategorySelected = {},
            onPayRest = {}, onRateChanged = { _, _ -> }, onDateSelected = {}, onNoteChanged = {},
            onSubmit = {})
    }
}
