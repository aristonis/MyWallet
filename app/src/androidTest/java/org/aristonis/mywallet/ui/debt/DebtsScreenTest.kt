package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.DebtSide
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Texts are read from string resources and nodes found by tag, so the checks hold in any device language. */
@RunWith(AndroidJUnit4::class)
class DebtsScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun text(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun net(text: String, tone: DebtTone) = PersonNet(listOf(DebtSignedText(text, tone)))

    private fun person(key: String, name: String, net: PersonNet) = DebtPersonRow(key, name, net)

    private fun totals(missing: List<String> = emptyList()) =
        DebtTotalsText("0.00 USD", "0.00 USD", "0.00 USD", missing)

    private fun show(
        state: DebtsUiState,
        onOpenPerson: (String) -> Unit = {},
        onManageRates: () -> Unit = {},
        onAddDebt: (DebtSide) -> Unit = {},
    ) = compose.setContent {
        MyWalletTheme(dynamicColor = false) {
            DebtsContent(state, onDone = {}, onOpenPerson = onOpenPerson, onManageRates = onManageRates, onRetry = {},
                onAddDebt = onAddDebt)
        }
    }

    private fun tones(vararg tone: DebtTone) = SemanticsMatcher.expectValue(DebtTonesKey, tone.toList())

    private fun netOf(key: String) = compose.onNodeWithTag(DebtsTestTags.personNet(key), useUnmergedTree = true)

    @Test fun eachPersonRowShowsOnlyTheirNetInTheToneOfItsSign() {
        show(DebtsUiState(isLoading = false, active = listOf(
            person("ali", "Ali", net("+800,000 SYP", DebtTone.POSITIVE)),
            person("omar", "Omar", net("-750,000 SYP", DebtTone.NEGATIVE)),
        ), settled = listOf(person("sara", "Sara", net("0.00 USD", DebtTone.NEUTRAL)))))

        netOf("ali").assertIsDisplayed().assert(tones(DebtTone.POSITIVE))
        netOf("omar").assertIsDisplayed().assert(tones(DebtTone.NEGATIVE))
        netOf("sara").assertIsDisplayed().assert(tones(DebtTone.NEUTRAL))
        compose.onNodeWithText("+800,000 SYP").assertIsDisplayed()
        compose.onNodeWithText("-750,000 SYP").assertIsDisplayed()
    }

    @Test fun aPersonWithoutARateShowsEachOwnCurrencyNetInItsOwnTone() {
        show(DebtsUiState(isLoading = false, active = listOf(person("ali", "Ali",
            PersonNet(listOf(DebtSignedText("-8.00 EUR", DebtTone.NEGATIVE), DebtSignedText("+30.00 USD", DebtTone.POSITIVE)))))))

        netOf("ali").assert(tones(DebtTone.NEGATIVE, DebtTone.POSITIVE))
        compose.onNodeWithText("-8.00 EUR · +30.00 USD").assertIsDisplayed()
    }

    @Test fun tappingARowOpensThatPersonByKey() {
        var opened: String? = null
        show(DebtsUiState(isLoading = false, active = listOf(person("ali", "Ali", net("+1.00 USD", DebtTone.POSITIVE)))),
            onOpenPerson = { opened = it })

        compose.onNodeWithTag(DebtsTestTags.person("ali")).performClick()

        compose.runOnIdle { assertEquals("ali", opened) }
    }

    @Test fun peopleComeFirstAndSettledPeopleSitUnderTheirOwnHeader() {
        show(DebtsUiState(isLoading = false,
            active = listOf(person("ali", "Ali", net("+1.00 USD", DebtTone.POSITIVE))),
            settled = listOf(person("sara", "Sara", net("0.00 USD", DebtTone.NEUTRAL)))))

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(DebtsTestTags.person("sara")))
        compose.onNodeWithText(text(R.string.debts_people)).assertIsDisplayed()
        val header = compose.onNodeWithTag(DebtsTestTags.SETTLED_HEADER).assertIsDisplayed()
        val row = compose.onNodeWithTag(DebtsTestTags.person("sara")).assertIsDisplayed()
        assertTrue(header.getUnclippedBoundsInRoot().top < row.getUnclippedBoundsInRoot().top)
    }

    @Test fun anEmptyListOffersBothAddActionsAndEachCarriesItsSide() {
        val requested = mutableListOf<DebtSide>()
        show(DebtsUiState(isLoading = false), onAddDebt = { requested += it })

        compose.onNodeWithTag(DebtsTestTags.EMPTY).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.ADD_I_OWE).assertIsDisplayed().performClick()
        compose.onNodeWithTag(DebtsTestTags.ADD_OWED_TO_ME).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(DebtSide.I_OWE, DebtSide.OWED_TO_ME), requested) }
    }

    @Test fun theTotalsStripKeepsItsThreeFigures() {
        show(DebtsUiState(isLoading = false, totals = DebtTotalsText("30.00 USD", "20.00 USD", "+10.00 USD")))

        compose.onNodeWithText(text(R.string.debts_owed_to_me)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_i_owe)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_net)).assertIsDisplayed()
        compose.onNodeWithText("+10.00 USD").assertIsDisplayed()
    }

    @Test fun aMissingRateShowsTheNotIncludedLineAndTheManageRatesAction() {
        var managed = false
        show(DebtsUiState(totals = totals(missing = listOf("EUR")), isLoading = false), onManageRates = { managed = true })

        compose.onNodeWithTag(DebtsTestTags.NOT_INCLUDED).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_not_included, "EUR")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_manage_rates)).performClick()
        compose.runOnIdle { assertEquals(true, managed) }
    }

    @Test fun anUncheckedBalanceShowsItsWarningWhileEveryRowStaysListed() {
        show(DebtsUiState(totals = totals().copy(includesUncheckedBalance = true), isLoading = false,
            active = listOf(person("ali", "Ali", net("-10.00 USD", DebtTone.NEGATIVE)))))

        compose.onNodeWithText(text(R.string.debts_unchecked_balance)).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.person("ali")).assertIsDisplayed()
    }

    @Test fun aRowWithALongNameAndTwoCurrencyNetsFitsInRtlAtTwoHundredPercentFont() {
        val long = person("last", "Person 12 with a long counterparty name", PersonNet(listOf(
            DebtSignedText("-1234567890.00 EUR", DebtTone.NEGATIVE), DebtSignedText("+1234567895.00 USD", DebtTone.POSITIVE))))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density.density, 2f)) {
                MyWalletTheme(darkTheme = true, dynamicColor = false) {
                    Box(Modifier.width(NARROW_WIDTH).fillMaxHeight()) {
                        DebtsContent(DebtsUiState(active = listOf(long), isLoading = false), onDone = {},
                            onOpenPerson = {}, onManageRates = {}, onRetry = {}, onAddDebt = {})
                    }
                }
            }
        }

        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasTestTag(DebtsTestTags.person("last")))
        compose.onNodeWithTag(DebtsTestTags.person("last")).assertIsDisplayed().assertFitsIn(list)
        netOf("last").assertIsDisplayed()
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
