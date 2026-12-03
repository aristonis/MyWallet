package org.aristonis.mywallet.ui.settings

import android.content.ActivityNotFoundException
import androidx.compose.ui.platform.UriHandler

/**
 * The app's privacy policy and open-source licences live on aristonis.org, so a policy fix ships
 * without an app release. The page picks English or Arabic from the request's language.
 */
internal object LegalLinks {
    private const val PRODUCT_PAGE = "https://aristonis.org/products/mywallet"
    const val PRIVACY = "$PRODUCT_PAGE/privacy"
    const val LICENCE = "$PRODUCT_PAGE/licence"
}

/**
 * Opens [url] in the browser, so the app needs no INTERNET permission. With no app to open it,
 * shows the bundled offline page instead of a dead tap.
 */
internal fun openLegalPage(uriHandler: UriHandler, url: String, offlineFallback: () -> Unit) {
    try {
        uriHandler.openUri(url)
    } catch (e: IllegalArgumentException) {
        offlineFallback()
    } catch (e: ActivityNotFoundException) {
        offlineFallback()
    }
}
