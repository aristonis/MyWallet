package org.aristonis.mywallet.ui.reports.pdf

import java.util.Locale

/** The footer text, with its numbers written in the digits of the locale it is given. */
object ReportPageLabel {
    /**
     * Fills [template] (`%1$d` for the page, `%2$d` for the page count) using [locale]. The app passes
     * its own locale, which asks for Latin digits, so Arabic pages do not switch to Arabic-Indic ones.
     */
    fun of(template: String, locale: Locale, page: Int, pages: Int): String = String.format(locale, template, page, pages)
}
