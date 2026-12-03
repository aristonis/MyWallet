package org.aristonis.mywallet.ui.reports.pdf

import java.io.File
import java.io.IOException

/**
 * Where a report waits to be shared: one folder inside the app's cache, so the system can reclaim it
 * and nothing about it is part of a backup. Only the latest report is kept; the recipient of an older
 * one already has its own copy.
 */
class ReportShareFiles(private val directory: File) {

    /** Writes [report] under its own name, replacing a file of that name and clearing older reports. */
    fun store(report: PdfReport): File {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Could not create the report share folder")
        }
        directory.listFiles()?.filter { it.isFile && it.name != report.fileName }?.forEach { it.delete() }
        // Written beside the target and renamed over it, so an app still reading the previous copy
        // never sees a half-written file.
        val target = File(directory, report.fileName)
        val partial = File(directory, report.fileName + PARTIAL_SUFFIX).apply { writeBytes(report.bytes) }
        if (!partial.renameTo(target)) {
            partial.delete()
            throw IOException("Could not save the report for sharing")
        }
        return target
    }

    companion object {
        /** Matches the `reports/` path the FileProvider exposes. */
        const val FOLDER = "reports"
        private const val PARTIAL_SUFFIX = ".partial"
    }
}
