package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
import org.aristonis.mywallet.ui.format.bidiIsolate
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import org.aristonis.mywallet.ui.transaction.TransactionRowType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Texts are read from string resources and nodes found by tag, so the checks hold in any device language. */
@RunWith(AndroidJUnit4::class)
class DebtPersonScreenTest {
    @get:Rule val compose = createComposeRule()
    private val day = LocalDate.of(2026, 10, 12)

    private fun text(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun line(id: Long, code: String, side: DebtSide, amount: String, tone: DebtTone, hint: String? = null) =
        DebtLineRow(id, code, side, DebtSignedText(amount, tone), hint, DebtState.OPEN)

    private val usdOwesYou = line(2, "USD", DebtSide.OWED_TO_ME, "+100.00 USD", DebtTone.POSITIVE)
    private val sypYouOwe = line(1, "SYP", DebtSide.I_OWE, "-500,000.00 SYP", DebtTone.NEGATIVE, "≈ 38.46 USD")

    private fun entry(id: Long, debtId: Long, amount: String, kind: TransactionRowType = TransactionRowType.OWED_BEFORE,
        interest: String? = null) = DebtHistoryItem(
        Transaction.OwedBefore(id, debtId, DebtSide.I_OWE, Money.of("10", "USD"), day), debtId, kind, day, amount, interest)

    private fun detail(
        lines: List<DebtLineRow> = listOf(sypYouOwe, usdOwesYou),
        repayment: RepaymentAction = RepaymentAction.Choose(lines),
        entries: List<DebtHistoryItem> = listOf(entry(5, 2, "+100.00 USD"), entry(4, 1, "-500,000.00 SYP")),
        net: PersonNet = PersonNet(listOf(DebtSignedText("+61.54 USD", DebtTone.POSITIVE))),
        isHistoryUnavailable: Boolean = false,
    ) = DebtPersonDetail("ali", "Ali", net, lines, entries, repayment, isHistoryUnavailable)

    private fun show(
        state: DebtPersonUiState,
        onOpenDebt: (Long) -> Unit = {},
        onAddDebt: (DebtSide, String) -> Unit = { _, _ -> },
        onRecordRepayment: (Long) -> Unit = {},
        onOpenEntry: (DebtHistoryItem) -> Unit = {},
    ) = compose.setContent {
        MyWalletTheme(dynamicColor = false) {
            DebtPersonContent(state, onDone = {}, onOpenDebt = onOpenDebt, onAddDebt = onAddDebt,
                onRecordRepayment = onRecordRepayment, onRetry = {}, onOpenEntry = onOpenEntry)
        }
    }

    private fun ready(person: DebtPersonDetail) = DebtPersonUiState(person = person, isLoading = false)

    private fun reach(tag: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))

    @Test fun theHeroNamesThePersonAndShowsTheNetInItsTone() {
        show(ready(detail()))

        compose.onNodeWithText(text(R.string.debts_net_with, bidiIsolate("Ali")), substring = true).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.PERSON_NET, useUnmergedTree = true).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(DebtTonesKey, listOf(DebtTone.POSITIVE)))
        compose.onNodeWithText("+61.54 USD").assertIsDisplayed()
    }

    @Test fun oneLinePerDebtNamesItsSideAndTappingItOpensTheSingleDebtPage() {
        var opened: Long? = null
        show(ready(detail()), onOpenDebt = { opened = it })

        compose.onNodeWithText(text(R.string.debts_by_currency)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_line_label, "SYP", text(R.string.debts_you_owe))).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_line_label, "USD", text(R.string.debts_owes_you))).assertIsDisplayed()
        compose.onNodeWithText("≈ 38.46 USD").assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.line(1)).performClick()
        compose.runOnIdle { assertEquals(1L, opened) }
    }

    @Test fun everyEntryAcrossCurrenciesIsListedWithItsCountAndOpensOnTap() {
        var edited: DebtHistoryItem? = null
        val entries = listOf(entry(5, 2, "+100.00 USD"), entry(4, 1, "-500,000.00 SYP", interest = "5.00 SYP"))
        show(ready(detail(entries = entries)), onOpenEntry = { edited = it })

        reach(DebtsTestTags.entry(4, 1))
        compose.onNodeWithText(text(R.string.debts_all_entries, 2)).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.entry(5, 2)).assertIsDisplayed()
        // The SYP debt line shows the same figure, so look for it inside the entry row.
        compose.onNodeWithTag(DebtsTestTags.entry(4, 1)).assert(hasText("-500,000.00 SYP", substring = true))
        compose.onNodeWithText(text(R.string.debts_history_interest, bidiIsolate("5.00 SYP"))).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.entry(4, 1)).performClick()
        compose.runOnIdle { assertEquals(4L, edited?.entry?.id) }
    }

    @Test fun lendAndBorrowCarryTheirSideAndThePersonsName() {
        val asked = mutableListOf<Pair<DebtSide, String>>()
        show(ready(detail()), onAddDebt = { side, name -> asked += side to name })

        compose.onNodeWithTag(DebtsTestTags.ACTION_LEND).performClick()
        compose.onNodeWithTag(DebtsTestTags.ACTION_BORROW).performClick()

        compose.runOnIdle { assertEquals(listOf(DebtSide.OWED_TO_ME to "Ali", DebtSide.I_OWE to "Ali"), asked) }
    }

    @Test fun withOneOpenDebtRepaymentGoesStraightToItsForm() {
        var repaid: Long? = null
        show(ready(detail(lines = listOf(usdOwesYou), repayment = RepaymentAction.Direct(2))),
            onRecordRepayment = { repaid = it })

        compose.onNodeWithTag(DebtsTestTags.ACTION_REPAYMENT).performClick()

        compose.runOnIdle { assertEquals(2L, repaid) }
        compose.onNodeWithTag(DebtsTestTags.REPAYMENT_CHOOSER).assertDoesNotExist()
    }

    @Test fun withSeveralOpenDebtsRepaymentAsksWhichOneAndOpensTheChosenForm() {
        var repaid: Long? = null
        show(ready(detail()), onRecordRepayment = { repaid = it })
        compose.onNodeWithTag(DebtsTestTags.REPAYMENT_CHOOSER).assertDoesNotExist()

        compose.onNodeWithTag(DebtsTestTags.ACTION_REPAYMENT).performClick()

        compose.onNodeWithTag(DebtsTestTags.REPAYMENT_CHOOSER).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_choose_debt)).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.chooserOption(2)).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.chooserOption(1)).performClick()
        compose.runOnIdle { assertEquals(1L, repaid) }
        compose.onNodeWithTag(DebtsTestTags.REPAYMENT_CHOOSER).assertDoesNotExist()
    }

    @Test fun withNothingOpenThereIsNoRepaymentAction() {
        show(ready(detail(repayment = RepaymentAction.None)))

        compose.onNodeWithTag(DebtsTestTags.ACTION_LEND).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.ACTION_REPAYMENT).assertDoesNotExist()
    }

    @Test fun unreadableHistoryShowsTheShortLineInsteadOfTheEntriesAndKeepsTheLines() {
        show(ready(detail(entries = emptyList(), isHistoryUnavailable = true)))

        reach(DebtsTestTags.HISTORY_UNAVAILABLE)
        compose.onNodeWithTag(DebtsTestTags.HISTORY_UNAVAILABLE).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_history_unavailable)).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.line(1)).assertExists()
    }

    @Test fun aPersonWhoIsGoneShowsTheNotFoundLine() {
        show(DebtPersonUiState(isLoading = false))

        compose.onNodeWithTag(DebtsTestTags.NOT_FOUND).assertIsDisplayed()
    }

    @Test fun aSettledPersonShowsAMutedZero() {
        val settled = detail(lines = emptyList(), repayment = RepaymentAction.None, entries = emptyList(),
            net = PersonNet(listOf(DebtSignedText("0.00 USD", DebtTone.NEUTRAL))))
        show(ready(settled))

        compose.onNodeWithTag(DebtsTestTags.PERSON_NET, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(DebtTonesKey, listOf(DebtTone.NEUTRAL)))
        compose.onNodeWithText("0.00 USD").assertIsDisplayed()
    }

    @Test fun theHeroAndTheThreeActionsFitAtTwoHundredPercentFont() {
        val netParts = PersonNet(listOf(DebtSignedText("-1234567890.00 EUR", DebtTone.NEGATIVE),
            DebtSignedText("+1234567895.00 USD", DebtTone.POSITIVE)))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                MyWalletTheme(darkTheme = true, dynamicColor = false) {
                    Box(Modifier.width(NARROW_WIDTH).fillMaxHeight()) {
                        DebtPersonContent(ready(detail(net = netParts)), onDone = {}, onOpenDebt = {},
                            onAddDebt = { _, _ -> }, onRecordRepayment = {}, onRetry = {}, onOpenEntry = {})
                    }
                }
            }
        }

        val list = compose.onNode(hasScrollToNodeAction())
        compose.onNodeWithTag(DebtsTestTags.PERSON_NET, useUnmergedTree = true).assertIsDisplayed().assertFitsIn(list)
        listOf(DebtsTestTags.ACTION_LEND, DebtsTestTags.ACTION_BORROW, DebtsTestTags.ACTION_REPAYMENT).forEach { tag ->
            compose.onNodeWithTag(tag).assertIsDisplayed().assertFitsIn(list)
        }
    }

    /** The node sits wholly inside the list: nothing is cut off at either edge. */
    private fun SemanticsNodeInteraction.assertFitsIn(container: SemanticsNodeInteraction) {
        val inner = getUnclippedBoundsInRoot()
        val outer = container.getUnclippedBoundsInRoot()
        assertTrue("left edge is clipped", inner.left >= outer.left)
        assertTrue("right edge is clipped", inner.right <= outer.right)
        assertTrue("top edge is clipped", inner.top >= outer.top)
        assertTrue("bottom edge is clipped", inner.bottom <= outer.bottom)
    }

    private companion object { val NARROW_WIDTH = 360.dp }
}
