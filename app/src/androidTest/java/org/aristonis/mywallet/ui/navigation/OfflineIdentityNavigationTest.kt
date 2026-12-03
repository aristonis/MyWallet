package org.aristonis.mywallet.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.aristonis.mywallet.ui.settings.NoBrowserUriHandler
import org.aristonis.mywallet.ui.theme.MyWalletTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineIdentityNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<IdentityNavigationHostActivity>()
    private lateinit var nav: NavHostController

    @Test
    fun settingsOpensPrivacyAndSupportAndBackReturnsToSettings() {
        compose.setContent {
            // Privacy opens the site in the browser; with no browser it falls back to the offline page
            // this test walks through.
            CompositionLocalProvider(LocalUriHandler provides NoBrowserUriHandler) {
                MyWalletTheme(dynamicColor = false) {
                    nav = rememberNavController()
                    WalletNavHost(navController = nav)
                }
            }
        }

        compose.onNodeWithText("Settings").performClick()
        compose.onNode(hasText("About MyWallet") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Privacy information").performScrollTo().performClick()
        compose.onNodeWithText("Records on your device").assertIsDisplayed()
        pressBack()
        assertRoute(WalletTab.SETTINGS.child(Leaf.ABOUT))

        compose.onNodeWithText("Support and FAQ").performScrollTo().performClick()
        compose.onNodeWithText("Getting started").assertIsDisplayed()
        pressBack()
        assertRoute(WalletTab.SETTINGS.child(Leaf.ABOUT))

        pressBack()
        assertRoute(WalletTab.SETTINGS.rootRoute)
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun assertRoute(route: String) {
        compose.runOnUiThread {
            assertEquals(route, nav.currentDestination?.route)
        }
    }
}
