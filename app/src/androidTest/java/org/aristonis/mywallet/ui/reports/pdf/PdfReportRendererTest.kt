package org.aristonis.mywallet.ui.reports.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** Draws sample documents through the real PdfDocument, in both directions. */
@RunWith(AndroidJUnit4::class)
class PdfReportRendererTest {

    private fun render(blocks: List<ReportBlock>, isRtl: Boolean = false): Pair<Int, ByteArray> {
        val output = ByteArrayOutputStream()
        val pages = PdfReportRenderer(isRtl) { page, total -> "Page $page of $total" }.render(blocks, output)
        return pages to output.toByteArray()
    }

    private fun sample(categories: Int): List<ReportBlock> =
        listOf<ReportBlock>(ReportBlock.Title("MyWallet report"), ReportBlock.Heading("Expense by category")) +
            (1..categories).map { ReportBlock.Row("Category $it with a label long enough to wrap onto a second line when narrow", "$it USD") } +
            ReportBlock.Note("Balances are worked back from today's records.")

    @Test
    fun aShortReportIsOneValidPdfPage() {
        val (pages, bytes) = render(sample(3))

        assertEquals(1, pages)
        assertTrue(String(bytes, 0, 5, Charsets.US_ASCII) == "%PDF-")
    }

    @Test
    fun aLongCategoryListContinuesOnMorePages() {
        val (pages, bytes) = render(sample(120))

        assertTrue("expected more than one page, was $pages", pages > 1)
        assertTrue(bytes.isNotEmpty())
    }

    @Test
    fun aRightToLeftReportRendersToo() {
        val blocks = listOf(ReportBlock.Title("تقرير محفظتي"), ReportBlock.Row("نقد", "1,000 SYP", indent = 1))

        val (pages, _) = render(blocks, isRtl = true)

        assertTrue(pages > 0)
    }

    private fun table(accounts: Int): List<ReportBlock> =
        listOf<ReportBlock>(
            ReportBlock.Heading("Accounts"),
            ReportBlock.TableRow("Account", listOf("At start", "At end", "At end in USD"), ReportBlock.TableRow.Kind.HEADER),
        ) + (1..accounts).map {
            ReportBlock.TableRow(
                "Account number $it with a name long enough to wrap in its column",
                listOf("303,121,598 SYP", "1,303,121,598 SYP", "12,345,678.90 USD"),
                note = "Archived, not in total".takeIf { _ -> it % 5 == 0 },
            )
        } + ReportBlock.TableRow("Total in USD", listOf("1.00 USD", "", "2.00 USD"), ReportBlock.TableRow.Kind.TOTAL)

    @Test
    fun anAccountsTableOfFortyAccountsSpansMorePagesInBothDirections() {
        listOf(false, true).forEach { isRtl ->
            val (pages, bytes) = render(table(40), isRtl)

            assertTrue("expected more than one page (rtl=$isRtl), was $pages", pages > 1)
            assertTrue(bytes.isNotEmpty())
        }
    }

    @Test
    fun aRightToLeftReportWithAmountsAndATableRenders() {
        val blocks = listOf(
            ReportBlock.Title("تقرير محفظتي"),
            ReportBlock.Row("الغذاء", "15,351,716 SYP · 22.5%"),
            ReportBlock.Row("الفترة", "١ أكتوبر إلى ٣١ أكتوبر", isAmount = false),
        ) + table(3)

        val (pages, bytes) = render(blocks, isRtl = true)

        assertEquals(1, pages)
        assertTrue(String(bytes, 0, 5, Charsets.US_ASCII) == "%PDF-")
    }
}
