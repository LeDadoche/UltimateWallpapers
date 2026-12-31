// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

internal enum class AppScreen(val isSettings: Boolean = false) {
    HOME,
    CHOOSE_HOME,
    CHOOSE_LOCK,
    EDITOR,
    ALBUMS,
    SETTINGS(isSettings = true),
    SETTINGS_VIDEO(isSettings = true),
    SETTINGS_GESTURES(isSettings = true),
    SETTINGS_APPEARANCE(isSettings = true),
    SETTINGS_BACKUP(isSettings = true),
    SETTINGS_ADVANCED(isSettings = true),
    ;

    companion object {
        /**
         * Screens to open one over the other when the app starts, from the names of those left open last time.
         * The app never starts in the settings, nor on a screen that this version does not know.
         */
        fun toReopen(saved: List<String>): List<AppScreen> {
            val screens = saved.map { name -> entries.find { it.name == name } ?: return listOf(HOME) }
            if (screens.firstOrNull() != HOME || screens.last().isSettings) return listOf(HOME)
            return screens
        }
    }
}
