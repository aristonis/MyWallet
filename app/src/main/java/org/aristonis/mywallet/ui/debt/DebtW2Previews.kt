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

private fun previewFigure(amount: String, hint: String? = null) = DebtFigure(amount, hint)

private val previewRepayment = Transaction.Repayment(
    id = 5, side = DebtSide.I_OWE, accountId = 1, debtId = 1, accountAmount = Money.of("55", "USD"),
    principal = Money.of("50", "USD"), interest = Money.of("5", "USD"), date = previewDay.minusDays(2),
)

private val previewHistory = listOf(
    DebtHistoryItem(previewRepayment, 1, TransactionRowType.REPAYMENT_PAID, previewRepayment.date,
        "50.00 USD", null, "5.00 USD"),
    DebtHistoryItem(Transaction.WriteOff(4, DebtSide.OWED_TO_ME, 3, Money.of("20", "USD"), 1, date = previewDay.minusDays(5)),
        3, TransactionRowType.WRITE_OFF_LOSS, previewDay.minusDays(5), "20.00 USD", null, null),
    DebtHistoryItem(Transaction.OwedBefore(2, 2, DebtSide.I_OWE, Money.of("750000", "SYP"), previewDay.minusDays(30)),
        2, TransactionRowType.OWED_BEFORE, previewDay.minusDays(30), "750,000.00 SYP", "\u2248 57.69 USD", null),
    DebtHistoryItem(Transaction.OwedBefore(1, 1, DebtSide.I_OWE, Money.of("100", "USD"), previewDay.minusDays(40)),
        1, TransactionRowType.OWED_BEFORE, previewDay.minusDays(40), "100.00 USD", null, null),
)

// A person in two currencies with both sides, a repayment and a write-off.
private val previewPerson = DebtPersonCard(
    key = "alex",
    name = "Alex",
    lines = listOf(
        DebtCurrencyLine("SYP",
            iOwe = DebtSideLine(2, "500,000.00 SYP", "\u2248 38.46 USD", DebtState.OVERDUE,
                overview = DebtOverviewText(previewFigure("750,000.00 SYP", "\u2248 57.69 USD"),
                    previewFigure("250,000.00 SYP", "\u2248 19.23 USD"), null)),
            owedToMe = null, netDisplay = null),
        DebtCurrencyLine("USD",
            iOwe = DebtSideLine(1, "50.00 USD", null, DebtState.OPEN,
                overview = DebtOverviewText(previewFigure("100.00 USD"), previewFigure("50.00 USD"), null)),
            owedToMe = DebtSideLine(3, "100.00 USD", null, DebtState.OPEN,
                overview = DebtOverviewText(previewFigure("150.00 USD"), previewFigure("30.00 USD"),
                    previewFigure("20.00 USD"))),
            netDisplay = "+50.00 USD"),
    ),
    totals = DebtTotalsText("100.00 USD", "88.46 USD", "+11.54 USD"),
    history = previewHistory,
)

@Preview(name = "Debts light", showBackground = true, widthDp = 360)
@Preview(name = "Debts dark", showBackground = true, widthDp = 360,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Debts large text", showBackground = true, widthDp = 360, fontScale = 2f)
@Composable
private fun DebtsW2Preview() = DebtsPreview(previewPerson)

@Preview(name = "Debts history open", showBackground = true, widthDp = 360)
@Preview(name = "Debts history open large text", showBackground = true, widthDp = 360, fontScale = 2f)
@Composable
private fun DebtsHistoryOpenPreview() = DebtsPreview(previewPerson.copy(isHistoryExpanded = true))

@Composable
private fun DebtsPreview(person: DebtPersonCard) {
    MyWalletTheme(dynamicColor = false) {
        DebtsContent(DebtsUiState(
            totals = DebtTotalsText("100.00 USD", "88.46 USD", "+11.54 USD", listOf("EUR")),
            active = listOf(person), isLoading = false),
            onDone = {}, onOpenDebt = {}, onManageRates = {}, onRetry = {}, onAddDebt = {})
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
