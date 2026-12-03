package org.aristonis.mywallet.ui.reports.pdf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** The share sheet for a stored report; kept apart from the files so only this touches the Activity. */
internal object ReportShare {
    private const val PDF_MIME = "application/pdf"

    /** The FileProvider authority declared in the manifest. */
    fun authority(context: Context): String = "${context.packageName}.reports"

    /** A chooser that lets the picked app read [file] and nothing else of the app. */
    fun chooser(context: Context, file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, authority(context), file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = PDF_MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    /** Opens the chooser for [file] from an Activity context. */
    fun launch(context: Context, file: File, title: String) = context.startActivity(chooser(context, file, title))
}
