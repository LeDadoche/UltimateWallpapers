// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.tiles

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.UltimateWallpapersApp
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PauseWallpaperTileService : TileService() {
    private var tileScope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        tileScope = scope
        scope.launch {
            refreshTileUi()
        }
    }

    override fun onStopListening() {
        tileScope?.cancel()
        tileScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as UltimateWallpapersApp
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
            applyTileState(isPaused = targetPaused)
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
                applyTileState(isPaused = targetPaused)
                app.settingsRepository.setTimerPaused(targetPaused)
            }
        }
    }

    private suspend fun refreshTileUi() {
        val app = applicationContext as UltimateWallpapersApp
        val status = app.commandBus.status.value
        val isPaused = if (status.isServiceRunning) {
            status.isEffectivelyPaused
        } else {
            val settings = app.settingsRepository.settingsFlow.first()
            status.isEffectivelyPaused || settings.isTimerPaused
        }
        applyTileState(isPaused = isPaused)
    }

    private fun applyTileState(isPaused: Boolean) {
        qsTile?.apply {
            state = if (isPaused) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = getString(if (isPaused) R.string.tile_paused_label else R.string.tile_pause_label)
            subtitle = getString(
                if (isPaused) R.string.tile_pause_subtitle_resume else R.string.tile_pause_subtitle_active,
            )
            icon = Icon.createWithResource(
                this@PauseWallpaperTileService,
                if (isPaused) R.drawable.ic_tile_play else R.drawable.ic_tile_pause,
            )
            updateTile()
        }
    }
}
