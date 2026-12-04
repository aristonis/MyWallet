package org.aristonis.mywallet.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.aristonis.mywallet.R
import org.aristonis.mywallet.domain.error.WalletException
import org.aristonis.mywallet.ui.account.EditAccountScreen
import org.aristonis.mywallet.ui.account.ManageAccountsContent
import org.aristonis.mywallet.ui.category.ManageCategoriesContent
import org.aristonis.mywallet.ui.debt.DebtPersonContent
import org.aristonis.mywallet.ui.debt.DebtPersonViewModel
import org.aristonis.mywallet.ui.debt.DebtsContent
import org.aristonis.mywallet.ui.debt.DebtsTestTags
import org.aristonis.mywallet.ui.debt.DebtsViewModel
import org.aristonis.mywallet.ui.home.HomeContent
import org.aristonis.mywallet.ui.reports.ReportsExportState
import org.aristonis.mywallet.ui.reports.ReportsContent
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import org.aristonis.mywallet.ui.transaction.TransactionsListContent
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Stored unreadable kinds reach every affected screen, and Retry reads the repaired Room row. The Debts
 * screen is the exception: it keeps its list and only withholds the history it cannot decode.
 */
@RunWith(AndroidJUnit4::class)
class UnreadableRowScreensTest {
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()
    private var database: UnreadableScreenDatabase? = null
    private enum class Screen { HOME, TRANSACTIONS, TRACKING, CATEGORIES, ACCOUNT_EDIT, ACCOUNT_DELETE }

    @After fun tearDown() {
        compose.runOnIdle { store.clear() }
        database?.close()
    }

    @Test fun unknownKindOnHome() = verify(Screen.HOME, "FROM_THE_FUTURE")
    @Test fun unknownKindOnTransactions() = verify(Screen.TRANSACTIONS, "FROM_THE_FUTURE")
    @Test fun unknownKindOnTracking() = verify(Screen.TRACKING, "FROM_THE_FUTURE")
    @Test fun unknownKindOnCategories() = verify(Screen.CATEGORIES, "FROM_THE_FUTURE")
    @Test fun unknownKindOnAccountEdit() = verify(Screen.ACCOUNT_EDIT, "FROM_THE_FUTURE")
    @Test fun unknownKindOnAccountDelete() = verify(Screen.ACCOUNT_DELETE, "FROM_THE_FUTURE")
    @Test fun legacyUnreadableOnHome() = verify(Screen.HOME, "LEGACY_UNREADABLE")
    @Test fun legacyUnreadableOnTransactions() = verify(Screen.TRANSACTIONS, "LEGACY_UNREADABLE")
    @Test fun legacyUnreadableOnTracking() = verify(Screen.TRACKING, "LEGACY_UNREADABLE")
    @Test fun legacyUnreadableOnCategories() = verify(Screen.CATEGORIES, "LEGACY_UNREADABLE")
    @Test fun legacyUnreadableOnAccountEdit() = verify(Screen.ACCOUNT_EDIT, "LEGACY_UNREADABLE")
    @Test fun legacyUnreadableOnAccountDelete() = verify(Screen.ACCOUNT_DELETE, "LEGACY_UNREADABLE")

    @Test fun anUnknownKindOnADebtKeepsTheDebtsListAndOnlyThatPersonLosesTheHistory() =
        verifyDebtsStayReadable("FROM_THE_FUTURE")
    @Test fun aLegacyUnreadableEntryOnADebtKeepsTheDebtsListAndOnlyThatPersonLosesTheHistory() =
        verifyDebtsStayReadable("LEGACY_UNREADABLE")

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun verify(screen: Screen, kind: String) {
        val room = UnreadableScreenDatabase(kind).also { database = it }
        lateinit var failed: () -> Boolean
        lateinit var recovered: () -> Boolean
        lateinit var content: @Composable () -> Unit
        compose.runOnIdle {
            val binding = bind(screen, room)
            store.put("screen", binding.model)
            failed = binding.failed
            recovered = binding.recovered
            content = binding.content
        }
        compose.setContent { MyWalletTheme(dynamicColor = false) { content() } }
        compose.waitUntil(TIMEOUT_MS) { failed() }
        val message = when (screen) {
            Screen.HOME -> R.string.home_data_unreadable
            Screen.TRANSACTIONS -> R.string.transactions_data_unreadable
            Screen.TRACKING -> R.string.tracking_data_unreadable
            else -> R.string.msg_data_unreadable
        }
        compose.onNodeWithText(text(message)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_retry)).assertIsDisplayed()
        assertTrue(room.reported.any { it is WalletException.UnreadableRow && it.id == 7L && it.kind == kind })

        room.repair()
        compose.waitForIdle()
        compose.onNodeWithText(text(message)).assertIsDisplayed()
        val readsBeforeRetry = room.healthReads.get()
        compose.onNodeWithText(text(R.string.action_retry)).performClick()
        compose.waitUntil(TIMEOUT_MS) { recovered() && room.healthReads.get() > readsBeforeRetry }
        compose.onNodeWithText(text(message)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.action_retry)).assertDoesNotExist()
        if (screen == Screen.ACCOUNT_DELETE) deleteUnusedAccount(room)
    }

    /** Balances read debt legs, so one entry the app cannot decode costs only that person's history. */
    private fun verifyDebtsStayReadable(kind: String) {
        val room = UnreadableScreenDatabase(kind).also { database = it }
        room.putUnreadableEntryOnADebt()
        lateinit var vm: DebtsViewModel
        lateinit var person: DebtPersonViewModel
        compose.runOnIdle {
            vm = room.debts()
            person = room.debtPerson()
            store.put("screen", vm)
            store.put("person", person)
        }
        var isPersonOpen by mutableStateOf(false)
        compose.setContent {
            MyWalletTheme(dynamicColor = false) {
                val state by vm.state.collectAsState()
                val personState by person.state.collectAsState()
                if (isPersonOpen) {
                    DebtPersonContent(personState, {}, {}, { _, _ -> }, {}, person::retry, {})
                } else {
                    DebtsContent(state, {}, {}, {}, vm::retry, {})
                }
            }
        }
        compose.waitUntil(TIMEOUT_MS) { !vm.state.value.isLoading }
        compose.onNodeWithText("Ali", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Omar", substring = true).assertIsDisplayed()
        compose.onNodeWithTag(DebtsTestTags.UNCHECKED_BALANCE).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_retry)).assertDoesNotExist()
        assertTrue(room.reported.any { it is WalletException.UnreadableRow && it.id == 7L && it.kind == kind })

        // The person page keeps the balances and names the missing history only for the person it touches.
        compose.runOnIdle { person.load("ali"); isPersonOpen = true }
        compose.waitUntil(TIMEOUT_MS) { person.state.value.person?.key == "ali" }
        compose.onNodeWithTag(DebtsTestTags.HISTORY_UNAVAILABLE).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debts_history_unavailable)).assertIsDisplayed()
        compose.runOnIdle { person.load("omar") }
        compose.waitUntil(TIMEOUT_MS) { person.state.value.person?.key == "omar" }
        compose.onNodeWithTag(DebtsTestTags.HISTORY_UNAVAILABLE).assertDoesNotExist()
    }

    private fun deleteUnusedAccount(room: UnreadableScreenDatabase) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithContentDescription(context.getString(R.string.cd_row_actions, "Unused")).performClick()
        compose.onNodeWithText(text(R.string.action_delete)).performClick()
        compose.onNodeWithText(text(R.string.action_delete)).performClick()
        compose.waitUntil(TIMEOUT_MS) { !room.unusedAccountExists() }
        // The row leaves the screen when the next read arrives, a moment after the stored row is gone.
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodesWithText("Unused").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Unused").assertDoesNotExist()
    }

    private data class Binding(
        val model: ViewModel,
        val failed: () -> Boolean,
        val recovered: () -> Boolean,
        val content: @Composable () -> Unit,
    )

    private fun bind(screen: Screen, room: UnreadableScreenDatabase): Binding = when (screen) {
        Screen.HOME -> bindHome(room)
        Screen.TRANSACTIONS -> bindTransactions(room)
        Screen.TRACKING -> bindTracking(room)
        Screen.CATEGORIES -> bindCategories(room)
        Screen.ACCOUNT_EDIT -> bindAccountEdit(room)
        Screen.ACCOUNT_DELETE -> bindAccountDelete(room)
    }

    private fun bindHome(room: UnreadableScreenDatabase): Binding {
        val vm = room.home()
        return Binding(vm, { vm.state.value.loadFailed }, { !vm.state.value.isLoading && !vm.state.value.loadFailed }) {
            val state by vm.state.collectAsState()
            HomeContent(state, {}, {}, {}, {}, {}, {}, vm::retry)
        }
    }

    private fun bindTransactions(room: UnreadableScreenDatabase): Binding {
        val vm = room.transactions()
        return Binding(vm, { vm.state.value.loadFailed }, { !vm.state.value.isLoading && !vm.state.value.loadFailed }) {
            val state by vm.state.collectAsState()
            TransactionsListContent(state, vm.windowActions, {}, {}, {}, {}, vm::retry)
        }
    }

    private fun bindTracking(room: UnreadableScreenDatabase): Binding {
        val vm = room.tracking()
        return Binding(vm, { vm.state.value.loadFailed }, { !vm.state.value.loadFailed &&
            vm.state.value.data !is org.aristonis.mywallet.ui.reports.ReportsData.Loading }) {
            val state by vm.state.collectAsState()
            ReportsContent(state, vm.windowActions, vm::retry, {}, ReportsExportState.Idle, {}, {})
        }
    }

    private fun bindCategories(room: UnreadableScreenDatabase): Binding {
        val vm = room.categories()
        return Binding(vm, { vm.state.value.loadFailed }, { !vm.state.value.isLoading && !vm.state.value.loadFailed }) {
            val state by vm.state.collectAsState()
            ManageCategoriesContent(state, vm::create, vm::rename, vm::delete, vm::acknowledge,
                vm::affectedBy, {}, vm::retry)
        }
    }

    private fun bindAccountEdit(room: UnreadableScreenDatabase): Binding {
        val vm = room.editAccount()
        return Binding(vm, { vm.state.value.loadFailed }, { vm.state.value.loaded?.id == 1L }) {
            EditAccountScreen(1, {}, vm)
        }
    }

    private fun bindAccountDelete(room: UnreadableScreenDatabase): Binding {
        val vm = room.deleteAccount()
        return Binding(vm, { vm.state.value.loadFailed }, { !vm.state.value.isLoading && !vm.state.value.loadFailed }) {
            val state by vm.state.collectAsState()
            ManageAccountsContent(state, vm::archive, vm::unarchive, vm::delete, {}, {}, {}, vm::retry)
        }
    }

    private companion object { const val TIMEOUT_MS = 10_000L }
}
