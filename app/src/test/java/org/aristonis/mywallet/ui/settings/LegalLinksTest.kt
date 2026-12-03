package org.aristonis.mywallet.ui.settings

import android.content.ActivityNotFoundException
import androidx.compose.ui.platform.UriHandler
import org.junit.Assert.assertEquals
import org.junit.Test

class LegalLinksTest {
    private class FakeUriHandler(private val failure: Exception? = null) : UriHandler {
        val opened = mutableListOf<String>()

        override fun openUri(uri: String) {
            opened.add(uri)
            failure?.let { throw it }
        }
    }

    @Test
    fun `pages point at the product routes on the site`() {
        assertEquals("https://aristonis.org/products/mywallet/privacy", LegalLinks.PRIVACY)
        assertEquals("https://aristonis.org/products/mywallet/licence", LegalLinks.LICENCE)
    }

    @Test
    fun `opens the url and skips the offline page when a browser handles it`() {
        val handler = FakeUriHandler()
        var fallbacks = 0

        openLegalPage(handler, LegalLinks.PRIVACY) { fallbacks++ }

        assertEquals(listOf(LegalLinks.PRIVACY), handler.opened)
        assertEquals(0, fallbacks)
    }

    @Test
    fun `falls back to the offline page when no app can open the link`() {
        val handler = FakeUriHandler(ActivityNotFoundException("no browser"))
        var fallbacks = 0

        openLegalPage(handler, LegalLinks.LICENCE) { fallbacks++ }

        assertEquals(listOf(LegalLinks.LICENCE), handler.opened)
        assertEquals(1, fallbacks)
    }

    @Test
    fun `falls back to the offline page when the link is rejected`() {
        val handler = FakeUriHandler(IllegalArgumentException("bad uri"))
        var fallbacks = 0

        openLegalPage(handler, LegalLinks.PRIVACY) { fallbacks++ }

        assertEquals(1, fallbacks)
    }
}
