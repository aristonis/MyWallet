package org.aristonis.mywallet.ui.reports.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ReportShareFilesTest {
    @get:Rule val folder = TemporaryFolder()

    private val directory: File get() = File(folder.root, "reports")

    private fun pdf(name: String, vararg bytes: Byte) = PdfReport(name, bytes)

    @Test
    fun storingCreatesTheFolderAndWritesTheReportUnderItsName() {
        val files = ReportShareFiles(directory)

        val stored = files.store(pdf("mywallet-report-2026-03.pdf", 1, 2, 3))

        assertEquals(File(directory, "mywallet-report-2026-03.pdf"), stored)
        assertArrayEquals(byteArrayOf(1, 2, 3), stored.readBytes())
    }

    @Test
    fun aReportWithTheSameNameReplacesTheOlderOne() {
        val files = ReportShareFiles(directory)
        files.store(pdf("a.pdf", 1))

        val stored = files.store(pdf("a.pdf", 9, 9))

        assertArrayEquals(byteArrayOf(9, 9), stored.readBytes())
        assertEquals(listOf("a.pdf"), directory.list()!!.toList())
    }

    @Test
    fun olderReportsAreClearedSoTheCacheKeepsOneFile() {
        val files = ReportShareFiles(directory)
        files.store(pdf("march.pdf", 1))

        files.store(pdf("april.pdf", 2))

        assertEquals(listOf("april.pdf"), directory.list()!!.toList())
    }
}
