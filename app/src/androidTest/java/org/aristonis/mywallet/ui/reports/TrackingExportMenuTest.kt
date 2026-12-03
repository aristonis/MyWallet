package org.aristonis.mywallet.ui.reports

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.aristonis.mywallet.R
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The overflow offers an explicit CSV action and cannot start it while export is unavailable. */
class TrackingExportMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun exportCsvFromTheOverflowStartsOneRequest() {
        var requests = 0
        compose.setContent {
            MyWalletTheme(dynamicColor = false) { TrackingExportMenu(enabled = true, onExport = { requests++ }) }
        }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Export these dates (CSV)").performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun unavailableExportDisablesTheOverflow() {
        compose.setContent {
            MyWalletTheme(dynamicColor = false) { TrackingExportMenu(enabled = false, onExport = {}) }
        }
        compose.onNodeWithContentDescription("More options").assertIsNotEnabled()
    }

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun savePdfAndSharePdfAreOfferedAndEachCallsItsOwnCallback() {
        var saves = 0
        var shares = 0
        compose.setContent {
            MyWalletTheme(dynamicColor = false) {
                TrackingExportMenu(enabled = true, onExport = {}, onSavePdf = { saves++ }, onSharePdf = { shares++ })
            }
        }
        compose.onNodeWithContentDescription(text(R.string.tracking_more_options)).performClick()
        compose.onNodeWithText(text(R.string.tracking_export_pdf_save)).assertIsDisplayed().assertIsEnabled().performClick()
        compose.onNodeWithContentDescription(text(R.string.tracking_more_options)).performClick()
        compose.onNodeWithText(text(R.string.tracking_export_pdf_share)).assertIsDisplayed().assertIsEnabled().performClick()

        compose.runOnIdle {
            assertEquals(1, saves)
            assertEquals(1, shares)
        }
    }

    @Test
    fun pdfItemsAreDisabledWhileTheMenuIsDisabled() {
        compose.setContent {
            MyWalletTheme(dynamicColor = false) { TrackingExportMenu(enabled = false, onExport = {}) }
        }

        compose.onNodeWithContentDescription(text(R.string.tracking_more_options)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.tracking_export_pdf_save)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_export_pdf_share)).assertDoesNotExist()
    }
}
