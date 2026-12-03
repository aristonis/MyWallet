package org.aristonis.mywallet.ui.home

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.aristonis.mywallet.R
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/** The Home report card names the month and routes its three controls to their callbacks. */
@RunWith(AndroidJUnit4::class)
class ReportCardTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private class Calls {
        var view = 0
        var share = 0
        var dismiss = 0
    }

    private fun show(calls: Calls, fontScale: Float = 1f, isSharing: Boolean = false) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MyWalletTheme(dynamicColor = false) {
                    ReportCard(
                        state = ReportCardState(YearMonth.of(2026, 3), isSharing = isSharing),
                        onView = { calls.view++ },
                        onShare = { calls.share++ },
                        onDismiss = { calls.dismiss++ },
                    )
                }
            }
        }
    }

    /** The title is the string with its month filled in, so the test matches on the fixed part only. */
    private fun titleNode() = compose.onNodeWithText(
        text(R.string.report_card_title).substringBefore("%1\$s").ifBlank { text(R.string.report_card_title).substringAfter("%1\$s") }.trim(),
        substring = true,
        useUnmergedTree = true,
    )

    @Test
    fun theCardShowsTheLocalizedTitleForTheMonth() {
        show(Calls())

        titleNode().assertIsDisplayed()
    }

    @Test
    fun viewAndShareCallTheirCallbacks() {
        val calls = Calls()
        show(calls)

        compose.onNodeWithText(text(R.string.report_card_view), useUnmergedTree = true).performClick()
        compose.onNodeWithText(text(R.string.report_card_share), useUnmergedTree = true).performClick()

        compose.runOnIdle {
            assertEquals(1, calls.view)
            assertEquals(1, calls.share)
            assertEquals(0, calls.dismiss)
        }
    }

    @Test
    fun theDismissButtonCallsDismiss() {
        val calls = Calls()
        show(calls)

        compose.onNodeWithContentDescription(text(R.string.report_card_dismiss), useUnmergedTree = true).performClick()

        compose.runOnIdle { assertEquals(1, calls.dismiss) }
    }

    @Test
    fun atTwiceTheFontSizeTheTitleAndBothActionsAreStillDisplayed() {
        show(Calls(), fontScale = 2f)

        titleNode().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.report_card_view), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.report_card_share), useUnmergedTree = true).assertIsDisplayed()
    }
}
