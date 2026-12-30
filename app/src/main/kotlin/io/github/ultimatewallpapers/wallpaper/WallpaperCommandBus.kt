// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper

import io.github.ultimatewallpapers.data.model.MediaType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface WallpaperCommand {
    data object Next : WallpaperCommand
    data object Previous : WallpaperCommand
    data object ReloadActiveAlbum : WallpaperCommand
    data object RefreshCurrentVisuals : WallpaperCommand
    data class SetTimerPaused(val paused: Boolean) : WallpaperCommand
    data class SetVideoPaused(val paused: Boolean) : WallpaperCommand
    data object ToggleVideoSpeed2x : WallpaperCommand
    data class JumpToQueuePosition(val position: Int) : WallpaperCommand
}

data class WallpaperRuntimeStatus(
    val isServiceRunning: Boolean = false,
    val isVisible: Boolean = false,
    val isDeviceUnlocked: Boolean = true,
    val isTimerPaused: Boolean = false,
    val isVideoPaused: Boolean = false,
    val isVideoSpeed2x: Boolean = false,
    val currentMediaId: Long? = null,
    val currentMediaName: String? = null,
    val currentMediaType: MediaType? = null,
    val cyclePlayedCount: Int = 0,
    val cycleTotalCount: Int = 0,
    val elapsedInSlotMs: Long = 0L,
    val slotDurationMs: Long = 60_000L,
    /** Uptime clock (elapsedRealtime) at which [elapsedInSlotMs] was read. */
    val elapsedReadAtMs: Long = 0L,
) {
    /** Unified pause view so UI button, Quick Settings tile, and desktop single-tap stay 100% consistent. */
    val isEffectivelyPaused: Boolean
        get() = if (currentMediaType == MediaType.VIDEO) {
            isVideoPaused || isTimerPaused
        } else {
            isTimerPaused
        }
}

class WallpaperCommandBus {
    private val _commands = MutableSharedFlow<WallpaperCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<WallpaperCommand> = _commands.asSharedFlow()

    private val _status = MutableStateFlow(WallpaperRuntimeStatus())
    val status: StateFlow<WallpaperRuntimeStatus> = _status.asStateFlow()

    fun send(command: WallpaperCommand) {
        _commands.tryEmit(command)
    }

    fun updateStatus(transform: (WallpaperRuntimeStatus) -> WallpaperRuntimeStatus) {
        _status.update(transform)
    }
}
