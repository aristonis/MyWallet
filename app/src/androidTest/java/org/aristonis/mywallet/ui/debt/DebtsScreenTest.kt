package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.domain.model.DebtState
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.Transaction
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
class DebtsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val day = LocalDate.of(2026, 10, 12)

    private fun text(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun overview(original: String, paid: String = "0.00 USD") =
        DebtOverviewText(DebtFigure(original, null), DebtFigure(paid, null), null)

    private fun side(id: Long, remaining: String, state: DebtState = DebtState.OPEN, overview: DebtOverviewText? = null,
        dueDate: LocalDate? = null, isBelowZero: Boolean = false) =
        DebtSideLine(id, remaining, null, state, dueDate, isBelowZero, overview)

    private fun totals(owed: String = "0.00 USD", owe: String = "0.00 USD", net: String = "0.00 USD",
        missing: List<String> = emptyList()) = DebtTotalsText(owed, owe, net, missing)

    private fun single(id: Long, name: String, remaining: String = "10.00 USD", state: DebtState = DebtState.OPEN,
        dueDate: LocalDate? = null) = DebtPersonCard("$name$id", name,
        listOf(DebtCurrencyLine("USD", side(id, remaining, state, dueDate = dueDate), null, null)),
        totals(remaining, remaining, remaining))

    private fun entry(id: Long, debtId: Long, amount: String = "10") =
        Transaction.OwedBefore(id, debtId, DebtSide.I_OWE, Money.of(amount, "USD"), day)

    private fun historyItem(id: Long, debtId: Long, amount: String = "10.00 USD") = DebtHistoryItem(
        entry(id, debtId), debtId, TransactionRowType.OWED_BEFORE, day, amount, null, null)

    /** Ali owes in USD and EUR and is owed in USD, so the USD line has both sides and a net. */
    private val ali = DebtPersonCard(
        key = "ali", name = "Ali",
        lines = listOf(
            DebtCurrencyLine("EUR", side(3, "8.00 EUR", overview = overview("8.00 EUR")), null, null),
            DebtCurrencyLine("USD", side(1, "10.00 USD", overview = overview("10.00 USD")),
                side(2, "30.00 USD", overview = overview("30.00 USD")), "+20.00 USD"),
        ),
        totals = totals("30.00 USD", "20.00 USD", "+10.00 USD"),
        history = listOf(historyItem(5, 2, "30.00 USD"), historyItem(4, 1)),
    )

    private fun show(
        state: DebtsUiState,
        onOpenDebt: (Long) -> Unit = {},
        onManageRates: () -> Unit = {},
        onAddDebt: (DebtSide) -> Unit = {},
        onToggleHistory: (String) -> Unit = {},
        onEditEntry: (Long) -> Unit = {},
    ) = compose.setContent {
        MyWalletTheme(dynamicColor = false) {
            DebtsContent(state, onDone = {}, onOpenDebt = onOpenDebt, onManageRates = onManageRates, onRetry = {},
                onAddDebt = onAddDebt, onToggleHistory = onToggleHistory, onEditEntry = onEditEntry)
        }
    }

    @Test fun onePersonWithTwoCurrenciesAndBothSidesIsOneCardWithBothBlocksAndThePerCurrencyNet() {
        var opened: Long? = null
        show(DebtsUiState(active = listOf(ali), isLoading = false), onOpenDebt = { opened = it })

        assertEquals(1, compose.onAllNodesWithTag(DebtsTestTags.person("ali")).fetchSemanticsNodes().size)
        listOf(1L, 2L, 3L).forEach { compose.onNodeWithTag(DebtsTestTags.side(it)).assertIsDisplayed() }
        compose.onNodeWithText(text(R.string.debts_net_in_currency, "USD")).assertIsDisplayed()
        compose.onNodeWithText("+20.00 USD").assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.side(2)).performClick()
        compose.runOnIdle { assertEquals(2L, opened) }
        compose.onNodeWithTag(DebtsTestTags.side(3)).performClick()
        compose.runOnIdle { assertEquals(3L, opened) }
    }

    @Test fun eachSideNamesItsFiguresInTheSingleDebtPagesWords() {
        show(DebtsUiState(active = listOf(ali), isLoading = false))

        val block = hasAnyAncestor(hasTestTag(DebtsTestTags.side(1)))
        listOf(R.string.debts_i_owe, R.string.debt_original_w2, R.string.debt_repaid_w2, R.string.debt_remaining_w2)
            .forEach { compose.onNode(hasText(text(it)) and block, useUnmergedTree = true).assertExists() }
        compose.onNode(hasText(text(R.string.debts_owed_to_me)) and hasAnyAncestor(hasTestTag(DebtsTestTags.side(2))),
            useUnmergedTree = true).assertExists()
    }

    @Test fun historyIsClosedByDefaultOpensOnTapClosesAgainAndARowOpensItsEntry() {
        var edited: Long? = null
        compose.setContent {
            var person by remember { mutableStateOf(ali) }
            MyWalletTheme(dynamicColor = false) {
                DebtsContent(DebtsUiState(active = listOf(person), isLoading = false), onDone = {}, onOpenDebt = {},
                    onManageRates = {}, onRetry = {}, onAddDebt = {},
                    onToggleHistory = { person = person.copy(isHistoryExpanded = !person.isHistoryExpanded) },
                    onEditEntry = { edited = it })
            }
        }
        compose.onNodeWithTag(DebtsTestTags.historyRow(5, 2)).assertDoesNotExist()

        // The card is taller than the test window, so bring each target into view before tapping it.
        compose.onNodeWithTag(DebtsTestTags.historyToggle("ali")).performScrollTo().performClick()
        compose.onNodeWithTag(DebtsTestTags.historyRow(5, 2)).assertExists()
        compose.onNodeWithTag(DebtsTestTags.historyRow(4, 1)).performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(4L, edited) }

        compose.onNodeWithTag(DebtsTestTags.historyToggle("ali")).performScrollTo().performClick()
        compose.onNodeWithTag(DebtsTestTags.historyRow(5, 2)).assertDoesNotExist()
    }

    @Test fun overdueSideShowsItsLabel() {
        show(DebtsUiState(active = listOf(single(1, "Ali", state = DebtState.OVERDUE)), isLoading = false))

        compose.onNodeWithText(text(R.string.debts_overdue)).assertIsDisplayed()
    }

    @Test fun aSettledPersonSitsUnderTheSettledSectionAndStillShowsItsZeroRemaining() {
        var opened: Long? = null
        show(
            DebtsUiState(active = listOf(single(1, "Ali")),
                settled = listOf(single(2, "Sara", "0.00 USD", DebtState.SETTLED)), isLoading = false),
            onOpenDebt = { opened = it },
        )

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(DebtsTestTags.person("Sara2")))
        val header = compose.onNodeWithTag(DebtsTestTags.SETTLED_HEADER).assertIsDisplayed()
        val card = compose.onNodeWithTag(DebtsTestTags.person("Sara2")).assertIsDisplayed()
        assertTrue(header.getUnclippedBoundsInRoot().top < card.getUnclippedBoundsInRoot().top)
        compose.onNode(hasText("0.00 USD") and hasAnyAncestor(hasTestTag(DebtsTestTags.side(2))), useUnmergedTree = true)
            .assertExists()
        compose.onNodeWithTag(DebtsTestTags.side(2)).performClick()
        compose.runOnIdle { assertEquals(2L, opened) }
    }

    @Test fun anEmptyListOffersBothAddActionsAndEachCarriesItsSide() {
        val requested = mutableListOf<DebtSide>()
        show(DebtsUiState(isLoading = false), onAddDebt = { requested += it })

        compose.onNodeWithTag(DebtsTestTags.EMPTY).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.ADD_I_OWE).assertIsDisplayed().performClick()
        compose.onNodeWithTag(DebtsTestTags.ADD_OWED_TO_ME).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(DebtSide.I_OWE, DebtSide.OWED_TO_ME), requested) }
    }

    @Test fun aMissingRateShowsTheNotIncludedLineAndTheManageRatesAction() {
        var managed = false
        show(
            DebtsUiState(active = listOf(single(1, "Ali")), totals = totals(missing = listOf("EUR")), isLoading = false),
            onManageRates = { managed = true },
        )

        compose.onNodeWithTag(DebtsTestTags.NOT_INCLUDED).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_not_included, "EUR")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_manage_rates)).performClick()
        compose.runOnIdle { assertEquals(true, managed) }
    }

    @Test fun aPersonWithUnreadableHistoryShowsTheShortLineInsteadOfTheHistory() {
        show(DebtsUiState(totals = totals().copy(includesUncheckedBalance = true),
            active = listOf(single(1, "Ali").copy(isHistoryUnavailable = true)), isLoading = false))

        compose.onNodeWithTag(DebtsTestTags.historyUnavailable("Ali1")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_history_unavailable)).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.historyToggle("Ali1")).assertDoesNotExist()
        compose.onNodeWithTag(DebtsTestTags.side(1)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_unchecked_balance)).assertIsDisplayed()
    }

    @Test fun theLastAmountAndBothAddButtonsStayReachableAndUnclippedInRtlAtTwoHundredPercentFont() {
        val lastAmount = "-1234567890.00 USD"
        val people = (1L..11L).map { single(it, "Person $it") } + DebtPersonCard(
            "last", "Person 12 with a long counterparty name",
            listOf(DebtCurrencyLine("USD",
                side(12, lastAmount, overview = overview("1234567890.00 USD", "2469135780.00 USD"),
                    dueDate = LocalDate.of(2037, 4, 15), isBelowZero = true),
                side(13, "5.00 USD", overview = overview("5.00 USD")), "+1234567895.00 USD")),
            totals(lastAmount, lastAmount, lastAmount),
        )
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density.density, 2f)) {
                MyWalletTheme(darkTheme = true, dynamicColor = false) {
                    Box(Modifier.width(NARROW_WIDTH).fillMaxHeight()) {
                        DebtsContent(DebtsUiState(active = people, isLoading = false), onDone = {}, onOpenDebt = {},
                            onManageRates = {}, onRetry = {}, onAddDebt = {})
                    }
                }
            }
        }

        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasTestTag(DebtsTestTags.side(12)))
        val amount = compose.onNode(hasText(lastAmount) and hasAnyAncestor(hasTestTag(DebtsTestTags.side(12))),
            useUnmergedTree = true)
        amount.assertIsDisplayed().assertFitsIn(list)

        listOf(DebtsTestTags.ADD_I_OWE, DebtsTestTags.ADD_OWED_TO_ME).forEach { tag ->
            list.performScrollToNode(hasTestTag(tag))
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
