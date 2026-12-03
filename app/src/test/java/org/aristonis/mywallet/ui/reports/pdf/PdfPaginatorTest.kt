package org.aristonis.mywallet.ui.reports.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPaginatorTest {

    private fun row(n: Int) = ReportBlock.Row("row $n", "$n")
    private fun item(block: ReportBlock, height: Float = 10f) = PdfPaginator.Item(block, height)

    private fun labels(page: List<PdfPaginator.Placed>) = page.map { placed ->
        when (val b = placed.block) {
            is ReportBlock.Heading -> if (placed.isRepeat) "${b.text} (again)" else b.text
            is ReportBlock.Row -> b.label
            is ReportBlock.TableRow -> if (placed.isRepeat) "${b.label} (again)" else b.label
            else -> b.toString()
        }
    }

    @Test
    fun everythingThatFitsStaysOnOnePage() {
        val pages = PdfPaginator.paginate(listOf(item(ReportBlock.Heading("A")), item(row(1)), item(row(2))), 100f)

        assertEquals(listOf(listOf("A", "row 1", "row 2")), pages.map(::labels))
    }

    @Test
    fun aRowIsNeverSplitAndTheHeadingIsRepeatedOnTheNextPage() {
        val items = listOf(item(ReportBlock.Heading("A"))) + (1..5).map { item(row(it)) }

        val pages = PdfPaginator.paginate(items, 35f)

        assertEquals(
            listOf(
                listOf("A", "row 1", "row 2"),
                listOf("A (again)", "row 3", "row 4"),
                listOf("A (again)", "row 5"),
            ),
            pages.map(::labels),
        )
        assertTrue(pages.all { page -> page.sumOf { it.height.toDouble() } <= 35.0 })
    }

    @Test
    fun aHeadingIsNeverLeftAloneAtTheBottomOfAPage() {
        val items = listOf(item(row(1)), item(row(2)), item(ReportBlock.Heading("B")), item(row(3)))

        val pages = PdfPaginator.paginate(items, 30f)

        assertEquals(listOf(listOf("row 1", "row 2"), listOf("B", "row 3")), pages.map(::labels))
    }

    @Test
    fun aSpacerAtTheTopOfAPageIsDropped() {
        val items = listOf(item(row(1)), item(ReportBlock.Spacer, 10f), item(row(2)))

        val pages = PdfPaginator.paginate(items, 15f)

        assertEquals(listOf(listOf("row 1"), listOf("row 2")), pages.map(::labels))
    }

    @Test
    fun aBlockTallerThanAPageStillGetsAPageOfItsOwn() {
        val pages = PdfPaginator.paginate(listOf(item(row(1), 500f), item(row(2))), 100f)

        assertEquals(listOf(listOf("row 1"), listOf("row 2")), pages.map(::labels))
    }

    @Test
    fun noItemsStillMakeOnePage() {
        assertEquals(1, PdfPaginator.paginate(emptyList(), 100f).size)
    }

    private fun header() = ReportBlock.TableRow("Account", listOf("Start", "End"), ReportBlock.TableRow.Kind.HEADER)
    private fun account(n: Int) = ReportBlock.TableRow("acc $n", listOf("1", "2"))

    @Test
    fun theColumnHeadingsAreRepeatedAfterThePageBreakOfATable() {
        val items = listOf(item(ReportBlock.Heading("Accounts")), item(header())) + (1..5).map { item(account(it)) }

        val pages = PdfPaginator.paginate(items, 45f)

        assertEquals(
            listOf(
                listOf("Accounts", "Account", "acc 1", "acc 2"),
                listOf("Accounts (again)", "Account (again)", "acc 3", "acc 4"),
                listOf("Accounts (again)", "Account (again)", "acc 5"),
            ),
            pages.map(::labels),
        )
    }

    @Test
    fun aTallAccountRowMovesWholeToTheNextPage() {
        val items = listOf(item(ReportBlock.Heading("Accounts")), item(header()), item(account(1)), item(account(2), 40f))

        val pages = PdfPaginator.paginate(items, 60f)

        assertEquals(2, pages.size)
        assertTrue(pages[1].any { it.block == account(2) && it.height == 40f })
        assertTrue(pages[0].none { it.block == account(2) })
    }

    @Test
    fun aHeadingAndColumnHeadingsAreNeverLeftWithoutARow() {
        val items = listOf(item(row(1)), item(ReportBlock.Heading("Accounts")), item(header()), item(account(1)))

        val pages = PdfPaginator.paginate(items, 35f)

        assertEquals(listOf(listOf("row 1"), listOf("Accounts", "Account", "acc 1")), pages.map(::labels))
    }
}
