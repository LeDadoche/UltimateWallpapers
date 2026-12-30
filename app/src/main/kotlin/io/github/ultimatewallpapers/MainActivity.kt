// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ultimatewallpapers.data.model.AppThemeMode
import io.github.ultimatewallpapers.ui.MainViewModel
import io.github.ultimatewallpapers.ui.UltimateWallpapersScreen
import io.github.ultimatewallpapers.ui.theme.UltimateWallpapersTheme
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (handleShortcutIntent(intent)) {
            finish()
            return
        }

        // Let Android's native LTPO adaptive refresh rate manage display frequency smoothly
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isDark = when (settings.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.AMOLED -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            DisposableEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
                onDispose {}
            }

            UltimateWallpapersTheme(
                themeMode = settings.themeMode,
                useDynamicColor = settings.useDynamicColor,
                colorPalette = settings.colorPalette,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    UltimateWallpapersScreen(viewModel = viewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as UltimateWallpapersApp).albumAutoSync.onAppVisible()
    }

    override fun onStop() {
        (application as UltimateWallpapersApp).albumAutoSync.onAppHidden()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (handleShortcutIntent(intent)) {
            finish()
        }
    }

    private fun handleShortcutIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        val app = application as UltimateWallpapersApp
        return when (action) {
            ACTION_SHORTCUT_NEXT -> {
                app.commandBus.send(WallpaperCommand.Next)
                true
            }

            ACTION_SHORTCUT_TOGGLE_PAUSE -> {
                val status = app.commandBus.status.value
                val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                if (status.isServiceRunning) {
                    val targetPaused = !status.isEffectivelyPaused
                    app.commandBus.updateStatus {
                        it.copy(
                            isTimerPaused = targetPaused,
                            isVideoPaused = targetPaused,
                        )
                    }
                    app.commandBus.send(WallpaperCommand.SetTimerPaused(targetPaused))
                    persistScope.launch {
                        app.settingsRepository.setTimerPaused(targetPaused)
                    }
                } else {
                    persistScope.launch {
                        val settings = app.settingsRepository.settingsFlow.first()
                        val currentlyPaused = status.isEffectivelyPaused || settings.isTimerPaused
                        val targetPaused = !currentlyPaused
                        app.commandBus.updateStatus {
                            it.copy(
                                isTimerPaused = targetPaused,
                                isVideoPaused = targetPaused,
                            )
                        }
                        app.commandBus.send(WallpaperCommand.SetTimerPaused(targetPaused))
                        app.settingsRepository.setTimerPaused(targetPaused)
                    }
                }
                true
            }

            else -> false
        }
    }

    companion object {
        const val ACTION_SHORTCUT_NEXT = "io.github.ultimatewallpapers.action.SHORTCUT_NEXT"
        const val ACTION_SHORTCUT_TOGGLE_PAUSE = "io.github.ultimatewallpapers.action.SHORTCUT_TOGGLE_PAUSE"
    }
}
