// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.ui.AppScreen
import io.github.ultimatewallpapers.ui.AppScreen.ALBUMS
import io.github.ultimatewallpapers.ui.AppScreen.EDITOR
import io.github.ultimatewallpapers.ui.AppScreen.HOME
import io.github.ultimatewallpapers.ui.AppScreen.SETTINGS
import io.github.ultimatewallpapers.ui.AppScreen.SETTINGS_VIDEO
import org.junit.Assert.assertEquals
import org.junit.Test

class AppScreenTest {
    private fun reopen(vararg screens: AppScreen) = AppScreen.toReopen(screens.map { it.name })

    @Test
    fun reopensWhereTheUserWas() {
        assertEquals(listOf(HOME, EDITOR), reopen(HOME, EDITOR))
        // "My albums" is reached through the settings, and going back still leads there
        assertEquals(listOf(HOME, SETTINGS, ALBUMS), reopen(HOME, SETTINGS, ALBUMS))
    }

    @Test
    fun neverReopensInTheSettings() {
        assertEquals(listOf(HOME), reopen(HOME, SETTINGS))
        assertEquals(listOf(HOME), reopen(HOME, SETTINGS, SETTINGS_VIDEO))
    }

    @Test
    fun startsOnTheHomeScreenWhenThePlaceIsUnknown() {
        assertEquals(listOf(HOME), AppScreen.toReopen(emptyList()))
        assertEquals(listOf(HOME), AppScreen.toReopen(listOf("")))
        assertEquals(listOf(HOME), AppScreen.toReopen(listOf("HOME", "REMOVED_SCREEN")))
        assertEquals(listOf(HOME), reopen(EDITOR))
    }
}
