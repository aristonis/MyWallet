package org.aristonis.mywallet.ui.account

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.model.Account
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Manage accounts marks the default account and offers Make default on the others. */
@RunWith(AndroidJUnit4::class)
class ManageAccountsDefaultTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val makeDefaultText get() = context.getString(R.string.action_make_default)

    private fun row(id: Long, name: String, defaultId: Long, archived: Boolean = false, activeCount: Int = 2) =
        ManageAccountRow(
            Account(id, name, "bank", "USD", Money.zero("USD"), archived = archived),
            hasTransactions = true,
            balance = Money.zero("USD"),
            balanceDisplay = "0.00 USD",
            isDefault = activeCount >= 2 && id == defaultId,
            canMakeDefault = !archived && id != defaultId,
        )

    private fun rowsFor(defaultId: Long) = listOf(
        row(1, "Bank", defaultId), row(2, "Cash", defaultId), row(3, "Old", defaultId, archived = true),
    )

    /** A list long enough to scroll, ordered like the database: the default first, then by name. */
    private fun longRowsFor(defaultId: Long) = (1L..LONG_LIST_SIZE).map { row(it, "Account $it", defaultId) }
        .sortedWith(compareBy({ it.account.id != defaultId }, { it.account.id }))

    // The row card merges its children for TalkBack, so the label is only addressable in the unmerged tree.
    private fun label(id: Long) = compose.onNodeWithTag("account-default-label-$id", useUnmergedTree = true)

    private fun setScreen(
        fontScale: Float? = null,
        onMakeDefault: (Long) -> Unit = {},
        initial: Long = 1,
        rows: (Long) -> List<ManageAccountRow> = ::rowsFor,
    ) {
        compose.setContent {
            var defaultId by remember { mutableLongStateOf(initial) }
            val density = LocalDensity.current
            val provided = fontScale?.let { Density(density.density, it) } ?: density
            CompositionLocalProvider(LocalDensity provides provided) {
                MyWalletTheme(dynamicColor = false) {
                    Box(Modifier.width(360.dp).height(640.dp)) {
                        ManageAccountsContent(
                            state = ManageAccountsUiState(rows = rows(defaultId), isLoading = false),
                            onArchive = {}, onUnarchive = {}, onDelete = {}, onEdit = {},
                            onAddAccount = {}, onDone = {}, onRetry = {},
                            onMakeDefault = { id -> defaultId = id; onMakeDefault(id) },
                        )
                    }
                }
            }
        }
    }

    private fun openMenu(name: String) {
        compose.onNodeWithContentDescription(context.getString(R.string.cd_row_actions, name)).performClick()
    }

    @Test fun makeDefaultMovesTheDefaultLabelToTheChosenRow() {
        var chosen: Long? = null
        setScreen(onMakeDefault = { chosen = it })
        label(1).assertIsDisplayed()
        label(2).assertDoesNotExist()

        openMenu("Cash")
        compose.onNodeWithText(makeDefaultText).performClick()

        compose.runOnIdle { assertEquals(2L, chosen) }
        label(2).assertIsDisplayed()
        label(1).assertDoesNotExist()
    }

    @Test fun makeDefaultFromFarDownTheListShowsTheNewDefaultAtTheTop() {
        setScreen(rows = ::longRowsFor)
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(LONG_LIST_SIZE.toInt() - 1)

        openMenu("Account $LONG_LIST_SIZE")
        compose.onNodeWithText(makeDefaultText).performClick()

        label(LONG_LIST_SIZE).assertIsDisplayed()
    }

    @Test fun theDefaultRowDoesNotOfferMakeDefault() {
        setScreen()

        openMenu("Bank")
        compose.onAllNodesWithText(makeDefaultText).assertCountEquals(0)
    }

    @Test fun anArchivedRowDoesNotOfferMakeDefault() {
        setScreen()

        openMenu("Old")
        compose.onAllNodesWithText(makeDefaultText).assertCountEquals(0)
    }

    @Test fun theDefaultLabelIsDisplayedAtTwoHundredPercentText() {
        setScreen(fontScale = 2f)

        label(1).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.account_default), useUnmergedTree = true).assertIsDisplayed()
    }

    private companion object { const val LONG_LIST_SIZE = 12L }
}
