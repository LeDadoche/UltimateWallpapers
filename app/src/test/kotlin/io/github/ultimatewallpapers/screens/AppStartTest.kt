// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.screens

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.ultimatewallpapers.MainActivity
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.UltimateWallpapersApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Closes the whole app and opens it again. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class AppStartTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun string(id: Int) = ApplicationProvider.getApplicationContext<UltimateWallpapersApp>().getString(id)

    private fun waitForText(id: Int) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(string(id))).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForHome() = compose.waitUntil(10_000) {
        compose.onAllNodes(hasContentDescription(string(R.string.nav_settings))).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun reopensOnTheLastScreenButNotInTheSettings() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForHome()
            compose.onNodeWithContentDescription(string(R.string.nav_settings)).performClick()
            compose.onNodeWithText(string(R.string.albums_section_title)).performClick()
            waitForText(R.string.albums_new_button)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(R.string.albums_new_button)
            compose.onNodeWithContentDescription(string(R.string.cd_back)).performClick()
            waitForText(R.string.albums_section_title)
        }
        ActivityScenario.launch(MainActivity::class.java).use { waitForHome() }
    }
}
