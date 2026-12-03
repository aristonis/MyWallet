package org.aristonis.mywallet.ui.reports.pdf

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.OutputStream

/**
 * Draws [ReportBlock]s onto A4 pages with [PdfDocument]. Text goes through [StaticLayout] so long
 * labels wrap; each row puts its label at the start edge and its value at the end edge, and in a
 * right-to-left language the whole page mirrors. Amounts are the exception: they are laid out left to
 * right even on a mirrored page, so "1,000 SYP" is never reordered by the bidi algorithm; only their
 * position (and a table's column order) mirrors. Blocks are measured first, [PdfPaginator] decides
 * the pages, and only then is anything drawn, so the footer can say "page n of m".
 *
 * [pageLabel] turns a page number and the page count into the footer text.
 */
class PdfReportRenderer(
    private val isRtl: Boolean,
    private val pageLabel: (page: Int, pages: Int) -> String,
) {
    private val titlePaint = paint(TITLE_SIZE, isBold = true)
    private val headingPaint = paint(HEADING_SIZE, isBold = true)
    private val rowPaint = paint(ROW_SIZE)
    private val emphasisPaint = paint(ROW_SIZE, isBold = true)
    private val notePaint = paint(NOTE_SIZE)
    private val cellPaint = paint(CELL_SIZE)
    private val cellBoldPaint = paint(CELL_SIZE, isBold = true)
    private val footerPaint = paint(NOTE_SIZE)
    private val rulePaint = Paint().apply { strokeWidth = RULE_WIDTH; color = RULE_COLOR }

    private val contentWidth = PAGE_WIDTH - 2 * MARGIN
    private val pageHeight = PAGE_HEIGHT - MARGIN - BOTTOM_MARGIN

    /** Writes the PDF to [output] and returns how many pages it has. */
    fun render(blocks: List<ReportBlock>, output: OutputStream): Int {
        val measured = blocks.map { measure(it) }
        val pages = PdfPaginator.paginate(measured.map { PdfPaginator.Item(it.block, it.height) }, pageHeight)
        val byBlock = measured.associateBy { it.block }
        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, placed ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH.toInt(), PAGE_HEIGHT.toInt(), index + 1).create())
                drawPage(page.canvas, placed, byBlock)
                drawFooter(page.canvas, index + 1, pages.size)
                document.finishPage(page)
            }
            document.writeTo(output)
            return pages.size
        } finally {
            document.close()
        }
    }

    private class Measured(
        val block: ReportBlock,
        val height: Float,
        val label: StaticLayout?,
        val value: StaticLayout?,
        val cells: List<StaticLayout> = emptyList(),
        val note: StaticLayout? = null,
    )

    private fun measure(block: ReportBlock): Measured = when (block) {
        is ReportBlock.Title -> text(block, block.text, titlePaint, contentWidth, GAP_TITLE)
        is ReportBlock.Heading -> text(block, block.text, headingPaint, contentWidth, GAP_HEADING)
        is ReportBlock.Note -> text(block, block.text, notePaint, contentWidth, GAP_ROW)
        ReportBlock.Spacer -> Measured(block, SPACER_HEIGHT, null, null)
        is ReportBlock.Row -> measureRow(block)
        is ReportBlock.TableRow -> measureTableRow(block)
    }

    private fun text(block: ReportBlock, text: String, paint: TextPaint, width: Float, gap: Float): Measured {
        val layout = layout(text, paint, width, Layout.Alignment.ALIGN_NORMAL)
        return Measured(block, layout.height + gap, layout, null)
    }

    private fun measureRow(row: ReportBlock.Row): Measured {
        val paint = if (row.isEmphasis) emphasisPaint else rowPaint
        val value = row.value?.let { valueLayout(it, paint, row.isAmount) }
        val label = layout(row.label, paint, labelWidth(row), Layout.Alignment.ALIGN_NORMAL)
        return Measured(row, maxOf(label.height, value?.height ?: 0) + GAP_ROW, label, value)
    }

    /** An amount is left to right and sits at the end edge: on the right normally, on the left when mirrored. */
    private fun valueLayout(text: String, paint: TextPaint, isAmount: Boolean): StaticLayout = when {
        !isAmount -> layout(text, paint, valueWidth(), Layout.Alignment.ALIGN_OPPOSITE)
        isRtl -> layout(text, paint, valueWidth(), Layout.Alignment.ALIGN_NORMAL, isRtl = false)
        else -> layout(text, paint, valueWidth(), Layout.Alignment.ALIGN_OPPOSITE, isRtl = false)
    }

    private fun measureTableRow(row: ReportBlock.TableRow): Measured {
        val isHeader = row.kind == ReportBlock.TableRow.Kind.HEADER
        val paint = if (row.kind == ReportBlock.TableRow.Kind.BODY) cellPaint else cellBoldPaint
        val label = layout(row.label, paint, nameColumn - 2 * CELL_PADDING, Layout.Alignment.ALIGN_NORMAL)
        val note = row.note?.let { layout(it, notePaint, nameColumn - 2 * CELL_PADDING, Layout.Alignment.ALIGN_NORMAL) }
        // Column headings are words and follow the page; the cells below them are amounts. Both sit against
        // the right edge of their column so the figures line up.
        val cells = row.values.map { value ->
            if (isHeader) {
                val alignment = if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
                layout(value, paint, valueColumn - 2 * CELL_PADDING, alignment)
            } else {
                layout(value, paint, valueColumn - 2 * CELL_PADDING, Layout.Alignment.ALIGN_OPPOSITE, isRtl = false)
            }
        }
        val first = label.height + (note?.height ?: 0)
        val tallest = maxOf(first, cells.maxOfOrNull { it.height } ?: 0)
        return Measured(row, tallest + GAP_ROW + 2 * CELL_PADDING, label, null, cells, note)
    }

    private val nameColumn = contentWidth * NAME_SHARE
    private val valueColumn = (contentWidth - nameColumn) / VALUE_COLUMNS

    private fun valueWidth() = contentWidth * VALUE_SHARE
    private fun labelWidth(row: ReportBlock.Row) = contentWidth - valueWidth() - GAP_COLUMNS - row.indent * INDENT_STEP

    private fun layout(
        text: String,
        paint: TextPaint,
        width: Float,
        alignment: Layout.Alignment,
        isRtl: Boolean = this.isRtl,
    ): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
            .setAlignment(alignment)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .build()

    private fun drawPage(canvas: Canvas, placed: List<PdfPaginator.Placed>, byBlock: Map<ReportBlock, Measured>) {
        var y = MARGIN
        placed.forEach { item ->
            val measured = byBlock.getValue(item.block)
            when (val block = item.block) {
                is ReportBlock.Row -> drawRow(canvas, block, measured, y)
                is ReportBlock.Heading -> drawHeading(canvas, measured, y)
                is ReportBlock.TableRow -> drawTableRow(canvas, block, measured, y)
                ReportBlock.Spacer -> Unit
                else -> draw(canvas, measured.label, MARGIN, y)
            }
            y += item.height
        }
    }

    private fun drawHeading(canvas: Canvas, measured: Measured, y: Float) {
        draw(canvas, measured.label, MARGIN, y)
        val ruleY = y + (measured.label?.height ?: 0) + RULE_GAP
        canvas.drawLine(MARGIN, ruleY, MARGIN + contentWidth, ruleY, rulePaint)
    }

    /** The label starts at the start edge, indented; the value ends at the end edge. */
    private fun drawRow(canvas: Canvas, row: ReportBlock.Row, measured: Measured, y: Float) {
        val indent = row.indent * INDENT_STEP
        val labelX = if (isRtl) MARGIN + contentWidth - indent - labelWidth(row) else MARGIN + indent
        val valueX = if (isRtl) MARGIN else MARGIN + contentWidth - valueWidth()
        draw(canvas, measured.label, labelX, y)
        draw(canvas, measured.value, valueX, y)
    }

    /** Columns run from the start edge: the name first, then the three value columns; a mirrored page reverses them. */
    private fun drawTableRow(canvas: Canvas, row: ReportBlock.TableRow, measured: Measured, y: Float) {
        val top = y + CELL_PADDING
        draw(canvas, measured.label, columnX(0) + CELL_PADDING, top)
        measured.note?.let { draw(canvas, it, columnX(0) + CELL_PADDING, top + (measured.label?.height ?: 0)) }
        measured.cells.forEachIndexed { index, cell -> draw(canvas, cell, columnX(index + 1) + CELL_PADDING, top) }
        val ruleY = when (row.kind) {
            ReportBlock.TableRow.Kind.TOTAL -> y
            ReportBlock.TableRow.Kind.HEADER -> y + measured.height - GAP_ROW
            ReportBlock.TableRow.Kind.BODY -> null
        }
        ruleY?.let { canvas.drawLine(MARGIN, it, MARGIN + contentWidth, it, rulePaint) }
    }

    private fun columnX(column: Int): Float {
        val offset = if (column == 0) 0f else nameColumn + (column - 1) * valueColumn
        val width = if (column == 0) nameColumn else valueColumn
        return if (isRtl) MARGIN + contentWidth - offset - width else MARGIN + offset
    }

    private fun drawFooter(canvas: Canvas, page: Int, pages: Int) {
        val layout = layout(pageLabel(page, pages), footerPaint, contentWidth, Layout.Alignment.ALIGN_CENTER)
        draw(canvas, layout, MARGIN, PAGE_HEIGHT - FOOTER_OFFSET)
    }

    private fun draw(canvas: Canvas, layout: StaticLayout?, x: Float, y: Float) {
        if (layout == null) return
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun paint(size: Float, isBold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = TEXT_COLOR
        typeface = if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private companion object {
        // A4 in PostScript points, as PdfDocument counts them.
        const val PAGE_WIDTH = 595f
        const val PAGE_HEIGHT = 842f
        const val MARGIN = 40f
        const val BOTTOM_MARGIN = 56f
        const val FOOTER_OFFSET = 32f
        const val TITLE_SIZE = 20f
        const val HEADING_SIZE = 14f
        const val ROW_SIZE = 11f
        const val CELL_SIZE = 9.5f
        const val NOTE_SIZE = 9f
        const val GAP_TITLE = 10f
        const val GAP_HEADING = 10f
        const val GAP_ROW = 5f
        const val GAP_COLUMNS = 12f
        const val SPACER_HEIGHT = 10f
        const val INDENT_STEP = 16f
        const val VALUE_SHARE = 0.4f
        // The name column takes a third; the three amount columns share the rest, wide enough for an 18-character amount.
        const val NAME_SHARE = 0.34f
        const val VALUE_COLUMNS = 3
        const val CELL_PADDING = 3f
        const val RULE_GAP = 2f
        const val RULE_WIDTH = 0.5f
        const val RULE_COLOR = 0xFF888888.toInt()
        const val TEXT_COLOR = 0xFF000000.toInt()
    }
}
