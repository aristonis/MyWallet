package org.aristonis.mywallet.ui.reports.pdf

/**
 * Splits measured blocks into pages. Pure arithmetic on heights, so the rules are testable without
 * a PDF: a row is never split, a heading is never left alone at the bottom of a page, and when a
 * section continues on a new page its heading (and a table's column headings) are drawn there again
 * so the page reads on its own.
 */
object PdfPaginator {

    /** A block and the height it needs. */
    data class Item(val block: ReportBlock, val height: Float)

    /** A block on a page; [isRepeat] marks a heading drawn again for a continued section. */
    data class Placed(val block: ReportBlock, val height: Float, val isRepeat: Boolean = false)

    fun paginate(items: List<Item>, pageHeight: Float): List<List<Placed>> {
        val pages = mutableListOf<MutableList<Placed>>()
        var page = mutableListOf<Placed>()
        var used = 0f
        var heading: Item? = null
        var columns: Item? = null

        fun startPage() {
            if (page.isNotEmpty()) pages += page
            page = mutableListOf()
            used = 0f
        }

        items.forEachIndexed { index, item ->
            val block = item.block
            if (block is ReportBlock.Spacer) {
                // Blank space never forces a page, and never opens one.
                if (page.isNotEmpty() && used + item.height <= pageHeight) {
                    page += Placed(block, item.height)
                    used += item.height
                }
                return@forEachIndexed
            }
            if (page.isNotEmpty() && used + needed(items, index) > pageHeight) startPage()
            if (page.isEmpty() && (block is ReportBlock.Row || block.isBodyRow())) {
                listOfNotNull(heading, columns.takeIf { block.isBodyRow() }).forEach {
                    page += Placed(it.block, it.height, isRepeat = true)
                    used += it.height
                }
            }
            if (block is ReportBlock.Heading) {
                heading = item
                columns = null
            }
            if (block.isColumnHeader()) columns = item
            page += Placed(block, item.height)
            used += item.height
        }
        if (page.isNotEmpty() || pages.isEmpty()) pages += page
        return pages
    }

    private fun ReportBlock.isColumnHeader() = this is ReportBlock.TableRow && kind == ReportBlock.TableRow.Kind.HEADER
    private fun ReportBlock.isBodyRow() = this is ReportBlock.TableRow && kind != ReportBlock.TableRow.Kind.HEADER

    /** A heading travels with the block after it, and column headings with the first row under them. */
    private fun needed(items: List<Item>, index: Int): Float {
        val item = items[index]
        val next = items.getOrNull(index + 1) ?: return item.height
        return when {
            item.block is ReportBlock.Heading && next.block.isColumnHeader() ->
                item.height + next.height + (items.getOrNull(index + 2)?.height ?: 0f)
            item.block is ReportBlock.Heading || item.block.isColumnHeader() -> item.height + next.height
            else -> item.height
        }
    }
}
