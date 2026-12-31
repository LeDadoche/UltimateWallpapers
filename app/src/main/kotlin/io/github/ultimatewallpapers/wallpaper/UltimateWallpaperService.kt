// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.MotionEvent
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import io.github.ultimatewallpapers.UltimateWallpapersApp
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.LockScreenRotationMode
import io.github.ultimatewallpapers.data.model.LongVideoBehavior
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.TransitionMode
import io.github.ultimatewallpapers.wallpaper.gl.PhotoDecoder
import io.github.ultimatewallpapers.wallpaper.gl.WallpaperGlRenderer
import io.github.ultimatewallpapers.wallpaper.video.WallpaperVideoPlayer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class UltimateWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = UltimateEngine()

    private inner class UltimateEngine : Engine() {
        private val app by lazy { applicationContext as UltimateWallpapersApp }
        private val repository by lazy { app.repository }
        private val commandBus by lazy { app.commandBus }
        private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }
        private val powerManager by lazy { getSystemService(PowerManager::class.java) }

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var loadJob: Job? = null

        /** Media whose picture the renderer holds. Differs from [currentMedia] while the next photo is decoded. */
        private var renderedMediaId: Long? = null

        private var settings: AppSettings = AppSettings()
        private var initialSettingsLoaded = false
        private val initialSettingsDeferred = CompletableDeferred<Unit>()
        private var currentMedia: MediaItemEntity? = null
        private var currentVisualConfig: EffectiveVisualConfig =
            EffectiveVisualConfig(settings.globalFraming, settings.globalFilters)

        private var surfaceWidth = 1080
        private var surfaceHeight = 2424
        private var surfaceReady = false
        private var consecutiveLoadErrors = 0
        private var receiverRegistered = false
        private var isVideoManuallyPaused = false
        private var isVideoSpeed2x = false
        private var startupReshuffleHandled = false
        private var isShowingLockScreenMedia = false
        private var currentHomeAlbumId: Long? = null
        private var savedHomeMediaId: Long? = null
        private var savedHomeVideoPosMs = 0L
        private var screenTransitionSeq = 0L
        private var lockTransitionJob: Job? = null
        private var isLockShowPending = false
        private var unlockWatchJob: Job? = null
        private var publishStatusJob: Job? = null

        /** Set by USER_PRESENT until the next SCREEN_OFF: isKeyguardLocked can lag behind the actual unlock. */
        private var userPresentSinceScreenOff = false

        private val tapDetector by lazy {
            HomeTapDetector(
                context = applicationContext,
                onSingleTap = {
                    if (!isPreview && !isShowingLockScreenMedia && isVisible && currentMedia?.mediaType == MediaType.VIDEO) {
                        val currentlyPaused = isVideoManuallyPaused || settings.isTimerPaused
                        if (currentlyPaused) {
                            // Resume cleanly in both service and global timer setting so app UI stays in sync
                            isVideoManuallyPaused = false
                            if (settings.isTimerPaused) {
                                settings = settings.copy(isTimerPaused = false)
                                engineScope.launch { repository.settingsRepository.setTimerPaused(false) }
                            }
                        } else {
                            isVideoManuallyPaused = true
                            videoPlayer.cancelFinishCurrentPass()
                        }
                        timerController.configure(
                            slotDurationMs = settings.timerIntervalSeconds * 1000L,
                            isPausedByUser = settings.isTimerPaused || isVideoManuallyPaused,
                            hasActiveMedia = currentMedia != null,
                        )
                        commandBus.updateStatus {
                            it.copy(
                                isTimerPaused = settings.isTimerPaused,
                                isVideoPaused = isVideoManuallyPaused,
                            )
                        }
                        updateVideoPlaybackForCurrentState()
                        publishRuntimeStatus()
                    }
                },
                onDoubleTap = {
                    if (!isPreview && !isShowingLockScreenMedia) {
                        engineScope.launch { switchToNextMedia() }
                    }
                },
                onTripleTap = {
                    if (!isPreview && !isShowingLockScreenMedia) {
                        engineScope.launch { switchToPreviousMedia() }
                    }
                },
                onEdgeHoldSpeedChanged = { active ->
                    if (!isPreview && !isShowingLockScreenMedia && currentMedia?.mediaType == MediaType.VIDEO) {
                        isVideoSpeed2x = active
                        videoPlayer.setPlaybackSpeed(if (active) 2.0f else 1.0f)
                        if (active) {
                            videoPlayer.setPlaying(true)
                        } else {
                            updateVideoPlaybackForCurrentState()
                        }
                        publishRuntimeStatus()
                    }
                },
            )
        }

        private val timerController = UnlockedTimerController(
            onSlotExpired = {
                if (!isPreview) {
                    handleTimerSlotExpired()
                }
            },
        )

        private val videoPlayer: WallpaperVideoPlayer by lazy {
            WallpaperVideoPlayer(
                context = applicationContext,
                onVideoSizeChanged = { width, height, unappliedRotation ->
                    renderer.onVideoSizeChanged(width, height, unappliedRotation)
                },
                onVideoFinishedNaturally = {
                    if (!isPreview && !isShowingLockScreenMedia && !settings.isTimerPaused && !isVideoManuallyPaused) {
                        engineScope.launch { switchToNextMedia(triggeredByTimer = true) }
                    }
                },
                onVideoError = { error ->
                    Log.w(TAG, "Video playback error, skipping media", error)
                    if (!isPreview) {
                        engineScope.launch { handleMediaFailure() }
                    }
                },
                onRenderedFirstFrame = {
                    renderer.onVideoFirstFrameRendered()
                },
            )
        }

        private val renderer: WallpaperGlRenderer by lazy {
            WallpaperGlRenderer(
                onVideoSurfaceReady = { surface ->
                    videoPlayer.attachSurface(surface)
                },
                onVideoSurfaceDestroyed = {
                    videoPlayer.detachSurface()
                },
            )
        }

        private val screenStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        tapDetector.reset()
                        timerController.onScreenOff()
                        if (!isShowingLockScreenMedia) {
                            pauseVideoAndPersistProgress()
                        } else if (currentMedia?.mediaType == MediaType.VIDEO) {
                            videoPlayer.setPlaybackSpeed(1.0f)
                            videoPlayer.setPlaying(false)
                        }
                        userPresentSinceScreenOff = false
                        syncWallpaperToLockState(advanceIfOnLock = true)
                        publishRuntimeStatus()
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        timerController.onScreenOn(isKeyguardLocked = isKeyguardLockedNow())
                        syncWallpaperToLockState()
                        publishRuntimeStatus()
                    }

                    Intent.ACTION_USER_PRESENT -> {
                        onDeviceUnlocked()
                    }
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(!isPreview)
            setOffsetNotificationsEnabled(true)

            if (!isPreview) {
                registerScreenReceiver()
                commandBus.updateStatus { it.copy(isServiceRunning = true) }
            }

            // Keep timer paused until the initial DataStore settings emission arrives
            timerController.configure(
                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                isPausedByUser = true,
                hasActiveMedia = false,
            )

            observeSettings()
            observeActiveAlbum()
            if (!isPreview) {
                observeCommands()
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
            renderer.onSurfaceCreated(holder)
            engineScope.launch {
                // A new surface starts with empty GL textures: always redraw, even if the media is unchanged
                restoreOrLoadInitialMedia(forceReload = true)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            val newW = width.coerceAtLeast(1)
            val newH = height.coerceAtLeast(1)
            val changed = newW != surfaceWidth || newH != surfaceHeight
            surfaceWidth = newW
            surfaceHeight = newH
            renderer.onSurfaceChanged(surfaceWidth, surfaceHeight)
            val media = currentMedia
            if (changed && media != null && media.mediaType == MediaType.PHOTO) {
                displayMedia(media, startVideoPositionMs = 0L, allowCrossfade = false)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            tapDetector.reset()
            pauseVideoAndPersistProgress()
            renderer.onSurfaceDestroyed()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            val screenOn = powerManager.isInteractive
            val locked = isKeyguardLockedNow()

            if (!visible) {
                tapDetector.reset()
                isVideoSpeed2x = false
                videoPlayer.setPlaybackSpeed(1.0f)
            }

            if (!isPreview) {
                val expiredWhileHidden = timerController.onVisibilityChanged(
                    visible = visible,
                    isScreenOnNow = screenOn,
                    isKeyguardLockedNow = locked,
                )

                if (visible) {
                    if (shouldShowLockScreenMedia() || isShowingLockScreenMedia || !expiredWhileHidden) {
                        syncWallpaperToLockState()
                    } else {
                        cancelPendingLockTransition()
                        handleTimerSlotExpired()
                    }
                } else {
                    pauseVideoAndPersistProgress()
                }
                publishRuntimeStatus()
            } else {
                videoPlayer.setPlaying(visible && currentMedia?.mediaType == MediaType.VIDEO)
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int,
        ) {
            renderer.updateParallaxOffset(xOffset)
        }

        override fun onCommand(
            action: String?,
            x: Int,
            y: Int,
            z: Int,
            extras: Bundle?,
            resultRequested: Boolean,
        ): Bundle? {
            if (!isPreview && action == COMMAND_KEYGUARD_GOING_AWAY) {
                onDeviceUnlocked()
            }
            if (!isPreview && action == WallpaperManager.COMMAND_TAP) {
                // Safety net: a tap on the home screen proves the lock screen media should be gone
                if (isShowingLockScreenMedia && !shouldShowLockScreenMedia()) {
                    syncWallpaperToLockState()
                }
                val isVideo = currentMedia?.mediaType == MediaType.VIDEO
                tapDetector.onWallpaperTapCommand(
                    x = x.toFloat(),
                    y = y.toFloat(),
                    surfaceHeight = surfaceHeight,
                    singleTapEnabled = isVideo && settings.singleTapPauseVideoEnabled,
                    doubleTapEnabled = settings.doubleTapNextEnabled,
                    tripleTapEnabled = settings.tripleTapPreviousEnabled,
                )
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (!isPreview) {
                val isVideo = currentMedia?.mediaType == MediaType.VIDEO
                tapDetector.onTouchEvent(
                    event = event,
                    surfaceWidth = surfaceWidth,
                    surfaceHeight = surfaceHeight,
                    singleTapEnabled = isVideo && settings.singleTapPauseVideoEnabled,
                    edgeHoldEnabled = isVideo && settings.edgeHoldSpeed2xEnabled,
                    doubleTapEnabled = settings.doubleTapNextEnabled,
                    tripleTapEnabled = settings.tripleTapPreviousEnabled,
                )
            }
            super.onTouchEvent(event)
        }

        /**
         * Deliberately returns null and never calls notifyColorsChanged() during rotations
         * so foreground apps never reload due to Material You palette broadcasts.
         */
        override fun onComputeColors(): WallpaperColors? = null

        override fun onDestroy() {
            tapDetector.reset()
            timerController.stop()
            if (receiverRegistered) {
                runCatching { unregisterReceiver(screenStateReceiver) }
                receiverRegistered = false
            }
            if (!isPreview) {
                pauseVideoAndPersistProgress()
                commandBus.updateStatus { it.copy(isServiceRunning = false, isVisible = false) }
            }
            loadJob?.cancel()
            videoPlayer.release()
            renderer.release()
            engineScope.cancel()
            super.onDestroy()
        }

        private fun registerScreenReceiver() {
            if (receiverRegistered) return
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            // Must be EXPORTED: USER_PRESENT is sent by SystemUI, not by the system server, so Android silently
            // drops it for non-exported receivers. Safe: all three are protected broadcasts apps cannot send.
            registerReceiver(screenStateReceiver, filter, Context.RECEIVER_EXPORTED)
            receiverRegistered = true
        }

        private fun effectiveLockAlbumId(): Long? {
            val lockId = settings.lockScreenAlbumId ?: return null
            val homeId = currentHomeAlbumId
            if (homeId != null && lockId == homeId) return null
            return lockId
        }

        private fun isKeyguardLockedNow(): Boolean =
            !userPresentSinceScreenOff && keyguardManager.isKeyguardLocked

        private fun shouldShowLockScreenMedia(): Boolean =
            effectiveLockAlbumId() != null && (!powerManager.isInteractive || isKeyguardLockedNow())

        private fun onDeviceUnlocked() {
            timerController.onUserUnlocked()
            userPresentSinceScreenOff = true
            syncWallpaperToLockState()
            publishRuntimeStatus()
        }

        /**
         * Fallback for devices that deliver no unlock signal: the wallpaper stays visible from the lock screen
         * to the home screen, so nothing else may tell us. Only runs while the lit lock screen is displayed.
         */
        private fun watchForUnlock() {
            if (unlockWatchJob?.isActive == true) return
            unlockWatchJob = engineScope.launch {
                while (isVisible && powerManager.isInteractive && shouldShowLockScreenMedia()) {
                    delay(UNLOCK_POLL_INTERVAL_MS)
                }
                if (isShowingLockScreenMedia && !shouldShowLockScreenMedia()) onDeviceUnlocked()
            }
        }

        private fun cancelPendingLockTransition() {
            lockTransitionJob?.cancel()
            isLockShowPending = false
        }

        /**
         * Single entry point for lock/unlock events. Always derives the wanted media from the current device
         * state and cancels the opposite transition, so a slow lock screen load can never land on the home screen.
         */
        private fun syncWallpaperToLockState(advanceIfOnLock: Boolean = false) {
            if (shouldShowLockScreenMedia()) {
                watchForUnlock()
                val alreadyPending = isLockShowPending && lockTransitionJob?.isActive == true
                if (!advanceIfOnLock && alreadyPending) return
                cancelPendingLockTransition()
                if (advanceIfOnLock || !isShowingLockScreenMedia) {
                    isLockShowPending = true
                    lockTransitionJob = engineScope.launch { showLockScreenMedia(advanceIfOnLock) }
                } else {
                    updateVideoPlaybackForCurrentState()
                }
            } else {
                cancelPendingLockTransition()
                if (isShowingLockScreenMedia) {
                    lockTransitionJob = engineScope.launch { restoreHomeMediaAfterUnlock() }
                } else {
                    updateVideoPlaybackForCurrentState()
                }
            }
        }

        private fun observeActiveAlbum() {
            engineScope.launch {
                repository.activeAlbumFlow.collectLatest { album ->
                    currentHomeAlbumId = album?.id
                }
            }
        }

        private fun observeSettings() {
            engineScope.launch {
                repository.settingsFlow.collectLatest { newSettings ->
                    settings = newSettings
                    if (!initialSettingsLoaded) {
                        initialSettingsLoaded = true
                        initialSettingsDeferred.complete(Unit)
                    }
                    if (!isPreview && isShowingLockScreenMedia && effectiveLockAlbumId() == null) {
                        restoreHomeMediaAfterUnlock()
                        return@collectLatest
                    }
                    if (newSettings.isTimerPaused) {
                        videoPlayer.cancelFinishCurrentPass()
                    }
                    timerController.configure(
                        slotDurationMs = newSettings.timerIntervalSeconds * 1000L,
                        isPausedByUser = newSettings.isTimerPaused || isVideoManuallyPaused,
                        hasActiveMedia = currentMedia != null,
                    )
                    val media = currentMedia
                    if (media != null) {
                        val config = repository.resolveVisualConfig(media, newSettings)
                        if (currentMedia?.id == media.id) applyVisualConfig(media, config)
                    } else {
                        currentVisualConfig = EffectiveVisualConfig(
                            newSettings.globalFraming,
                            newSettings.globalFilters,
                        )
                        renderer.clearToBackdrop(currentVisualConfig)
                    }
                    updateVideoPlaybackForCurrentState()
                    publishRuntimeStatus()
                }
            }
        }

        private fun observeCommands() {
            engineScope.launch {
                commandBus.commands.collect { command ->
                    when (command) {
                        WallpaperCommand.Next -> switchToNextMedia()
                        WallpaperCommand.Previous -> switchToPreviousMedia()
                        is WallpaperCommand.JumpToQueuePosition -> jumpToQueuePosition(command.position)
                        WallpaperCommand.ReloadActiveAlbum -> restoreOrLoadInitialMedia(forceReload = true)
                        WallpaperCommand.RefreshCurrentVisuals -> {
                            val media = currentMedia ?: return@collect
                            val freshMedia = repository.getMediaById(media.id) ?: media
                            val newConfig = repository.resolveVisualConfig(freshMedia, settings)
                            // The wallpaper may have changed meanwhile: the new one has its own settings
                            if (currentMedia?.id != media.id) return@collect
                            val prevFraming = currentVisualConfig.framing
                            currentMedia = freshMedia
                            applyVisualConfig(freshMedia, newConfig)
                            // If trim timestamps changed on the currently playing video, reload clip cleanly
                            if (freshMedia.mediaType == MediaType.VIDEO &&
                                (prevFraming.videoStartMs != newConfig.framing.videoStartMs ||
                                    prevFraming.videoEndMs != newConfig.framing.videoEndMs)
                            ) {
                                displayMedia(freshMedia, startVideoPositionMs = 0L, allowCrossfade = false)
                            }
                        }
                        is WallpaperCommand.SetTimerPaused -> {
                            settings = settings.copy(isTimerPaused = command.paused)
                            isVideoManuallyPaused = command.paused
                            if (command.paused) {
                                videoPlayer.cancelFinishCurrentPass()
                            }
                            timerController.configure(
                                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                                isPausedByUser = settings.isTimerPaused || isVideoManuallyPaused,
                                hasActiveMedia = currentMedia != null,
                            )
                            commandBus.updateStatus {
                                it.copy(
                                    isTimerPaused = settings.isTimerPaused,
                                    isVideoPaused = isVideoManuallyPaused,
                                )
                            }
                            updateVideoPlaybackForCurrentState()
                            publishRuntimeStatus()
                        }
                        is WallpaperCommand.SetVideoPaused -> {
                            isVideoManuallyPaused = command.paused
                            if (command.paused) {
                                videoPlayer.cancelFinishCurrentPass()
                            }
                            timerController.configure(
                                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                                isPausedByUser = settings.isTimerPaused || isVideoManuallyPaused,
                                hasActiveMedia = currentMedia != null,
                            )
                            commandBus.updateStatus {
                                it.copy(
                                    isTimerPaused = settings.isTimerPaused,
                                    isVideoPaused = isVideoManuallyPaused,
                                )
                            }
                            updateVideoPlaybackForCurrentState()
                            publishRuntimeStatus()
                        }
                        WallpaperCommand.ToggleVideoSpeed2x -> {
                            if (currentMedia?.mediaType == MediaType.VIDEO) {
                                isVideoSpeed2x = !isVideoSpeed2x
                                videoPlayer.setPlaybackSpeed(if (isVideoSpeed2x) 2.0f else 1.0f)
                                if (isVideoSpeed2x && isVideoManuallyPaused) {
                                    isVideoManuallyPaused = false
                                    updateVideoPlaybackForCurrentState()
                                }
                                publishRuntimeStatus()
                            }
                        }
                    }
                }
            }
        }

        private suspend fun restoreOrLoadInitialMedia(forceReload: Boolean = false) {
            initialSettingsDeferred.await()
            if (!surfaceReady) return
            val seq = ++screenTransitionSeq
            if (!isPreview && !startupReshuffleHandled) {
                startupReshuffleHandled = true
                if (settings.reshuffleOnServiceRestart) {
                    repository.getCurrentOrStartActiveMedia()
                    repository.reshuffleUpcomingActiveAlbum(forceFullCycle = false)
                }
            }
            val state = repository.getPlaybackState()
            val media = repository.getCurrentOrStartActiveMedia()
            if (seq != screenTransitionSeq || !surfaceReady) return
            currentHomeAlbumId = media?.albumId ?: repository.getActiveAlbumId()

            if (!isPreview && shouldShowLockScreenMedia()) {
                val lockAlbumId = effectiveLockAlbumId()
                if (lockAlbumId != null) {
                    val lockMedia = repository.getCurrentLockScreenMedia(lockAlbumId)
                    if (seq != screenTransitionSeq || !surfaceReady) return
                    // The device may have been unlocked while loading
                    if (lockMedia != null && shouldShowLockScreenMedia()) {
                        val restoredElapsed = if (media != null && state.currentMediaId == media.id) {
                            state.accumulatedUnlockedMs
                        } else {
                            0L
                        }
                        timerController.configure(
                            slotDurationMs = settings.timerIntervalSeconds * 1000L,
                            isPausedByUser = settings.isTimerPaused || isVideoManuallyPaused,
                            hasActiveMedia = media != null,
                        )
                        timerController.resetSlot(
                            initialAccumulatedMs = restoredElapsed,
                            hasActiveMedia = media != null,
                        )
                        if (!forceReload && isShowingLockScreenMedia && currentMedia?.id == lockMedia.id) {
                            return
                        }
                        isShowingLockScreenMedia = true
                        currentMedia = lockMedia
                        consecutiveLoadErrors = 0
                        displayMedia(lockMedia, startVideoPositionMs = 0L, allowCrossfade = false)
                        publishRuntimeStatus()
                        return
                    }
                }
            }

            val wasShowingLock = isShowingLockScreenMedia
            isShowingLockScreenMedia = false
            if (media == null) {
                currentMedia = null
                isVideoManuallyPaused = false
                videoPlayer.stopAndClear()
                renderer.clearToBackdrop(
                    EffectiveVisualConfig(settings.globalFraming, settings.globalFilters)
                )
                timerController.resetSlot(0L, hasActiveMedia = false)
                publishRuntimeStatus()
                return
            }

            if (!forceReload && !wasShowingLock && currentMedia?.id == media.id) {
                return
            }

            val restoredVideoPos = if (state.currentMediaId == media.id) state.currentVideoPositionMs else 0L
            val restoredElapsed = if (state.currentMediaId == media.id) state.accumulatedUnlockedMs else 0L

            currentMedia = media
            savedHomeMediaId = media.id
            savedHomeVideoPosMs = restoredVideoPos
            isVideoManuallyPaused = false
            consecutiveLoadErrors = 0
            timerController.configure(
                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                isPausedByUser = settings.isTimerPaused || isVideoManuallyPaused,
                hasActiveMedia = true,
            )
            timerController.resetSlot(
                initialAccumulatedMs = restoredElapsed,
                hasActiveMedia = true,
            )
            displayMedia(media, startVideoPositionMs = restoredVideoPos, allowCrossfade = false)
            publishRuntimeStatus()
        }

        private suspend fun showLockScreenMedia(advanceIfOnLock: Boolean) {
            if (isPreview || !surfaceReady) return
            val lockAlbumId = effectiveLockAlbumId() ?: return
            val lockMedia = if (advanceIfOnLock && settings.lockScreenRotationMode == LockScreenRotationMode.ON_LOCK) {
                repository.advanceLockScreenMedia(lockAlbumId)
            } else {
                repository.getCurrentLockScreenMedia(lockAlbumId)
            }
            isLockShowPending = false
            if (!surfaceReady || !shouldShowLockScreenMedia()) return
            if (lockMedia == null) return

            val alreadyShowingSame = isShowingLockScreenMedia && currentMedia?.id == lockMedia.id
            isShowingLockScreenMedia = true
            if (alreadyShowingSame) {
                updateVideoPlaybackForCurrentState()
                return
            }
            ++screenTransitionSeq // supersedes any home media load still in progress
            currentMedia = lockMedia
            consecutiveLoadErrors = 0
            displayMedia(lockMedia, startVideoPositionMs = 0L, allowCrossfade = false)
            publishRuntimeStatus()
        }

        /** @param evenIfLocked used when no lock screen media is playable, so home media is the fallback. */
        private suspend fun restoreHomeMediaAfterUnlock(evenIfLocked: Boolean = false) {
            if (isPreview || !surfaceReady) return
            val state = repository.getPlaybackState()
            val homeMedia = repository.getCurrentOrStartActiveMedia()
            if (!surfaceReady || (!evenIfLocked && shouldShowLockScreenMedia())) return
            ++screenTransitionSeq
            currentHomeAlbumId = homeMedia?.albumId ?: repository.getActiveAlbumId()
            isShowingLockScreenMedia = false

            if (homeMedia == null) {
                currentMedia = null
                isVideoManuallyPaused = false
                videoPlayer.stopAndClear()
                renderer.clearToBackdrop(
                    EffectiveVisualConfig(settings.globalFraming, settings.globalFilters)
                )
                timerController.resetSlot(0L, hasActiveMedia = false)
                publishRuntimeStatus()
                return
            }

            val restoredVideoPos = when {
                savedHomeMediaId == homeMedia.id -> savedHomeVideoPosMs
                state.currentMediaId == homeMedia.id -> state.currentVideoPositionMs
                else -> 0L
            }
            currentMedia = homeMedia
            consecutiveLoadErrors = 0
            timerController.configure(
                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                isPausedByUser = settings.isTimerPaused || isVideoManuallyPaused,
                hasActiveMedia = true,
            )
            displayMedia(homeMedia, startVideoPositionMs = restoredVideoPos, allowCrossfade = false)
            publishRuntimeStatus()
        }

        private suspend fun switchToNextMedia(
            triggeredByTimer: Boolean = false,
            afterFailure: Boolean = false,
        ) {
            if (triggeredByTimer && isShowingLockScreenMedia) return
            // Only back-to-back failures count: unrelated errors hours apart must not blank the wallpaper
            if (!afterFailure) consecutiveLoadErrors = 0
            val next = repository.advanceNext()
            if (triggeredByTimer && isShowingLockScreenMedia) {
                // Locked while advancing: the new home media is saved and will be shown on unlock
                timerController.resetSlot(0L, hasActiveMedia = next != null)
                return
            }
            isShowingLockScreenMedia = false
            if (next == null) {
                currentMedia = null
                isVideoManuallyPaused = false
                isVideoSpeed2x = false
                videoPlayer.stopAndClear()
                renderer.clearToBackdrop(
                    EffectiveVisualConfig(settings.globalFraming, settings.globalFilters)
                )
                timerController.resetSlot(0L, hasActiveMedia = false)
                publishRuntimeStatus()
                return
            }
            currentHomeAlbumId = next.albumId
            currentMedia = next
            savedHomeMediaId = next.id
            savedHomeVideoPosMs = 0L
            isVideoManuallyPaused = false
            isVideoSpeed2x = false
            timerController.configure(
                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                isPausedByUser = settings.isTimerPaused,
                hasActiveMedia = true,
            )
            timerController.resetSlot(0L, hasActiveMedia = true)
            displayMedia(next, startVideoPositionMs = 0L, allowCrossfade = true)
            publishRuntimeStatus()

            if (triggeredByTimer && settings.lockScreenRotationMode == LockScreenRotationMode.FOLLOW_TIMER) {
                val lockAlbumId = effectiveLockAlbumId()
                if (lockAlbumId != null) {
                    engineScope.launch {
                        repository.advanceLockScreenMedia(lockAlbumId)
                    }
                }
            }
        }

        private suspend fun jumpToQueuePosition(position: Int) {
            val target = repository.jumpToQueuePosition(position) ?: return
            isShowingLockScreenMedia = false
            currentHomeAlbumId = target.albumId
            currentMedia = target
            savedHomeMediaId = target.id
            savedHomeVideoPosMs = 0L
            isVideoManuallyPaused = false
            isVideoSpeed2x = false
            consecutiveLoadErrors = 0
            timerController.configure(
                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                isPausedByUser = settings.isTimerPaused,
                hasActiveMedia = true,
            )
            timerController.resetSlot(0L, hasActiveMedia = true)
            displayMedia(target, startVideoPositionMs = 0L, allowCrossfade = true)
            publishRuntimeStatus()
        }

        private suspend fun switchToPreviousMedia() {
            val prev = repository.goPrevious() ?: return
            isShowingLockScreenMedia = false
            currentHomeAlbumId = prev.albumId
            currentMedia = prev
            savedHomeMediaId = prev.id
            savedHomeVideoPosMs = 0L
            isVideoManuallyPaused = false
            isVideoSpeed2x = false
            consecutiveLoadErrors = 0
            timerController.configure(
                slotDurationMs = settings.timerIntervalSeconds * 1000L,
                isPausedByUser = settings.isTimerPaused,
                hasActiveMedia = true,
            )
            timerController.resetSlot(0L, hasActiveMedia = true)
            displayMedia(prev, startVideoPositionMs = 0L, allowCrossfade = true)
            publishRuntimeStatus()
        }

        private fun handleTimerSlotExpired() {
            if (!initialSettingsLoaded || isShowingLockScreenMedia || settings.isTimerPaused || isVideoManuallyPaused) return
            val media = currentMedia
            if (media == null) {
                engineScope.launch { switchToNextMedia(triggeredByTimer = true) }
                return
            }

            if (media.mediaType == MediaType.VIDEO &&
                settings.longVideoBehavior == LongVideoBehavior.LET_FINISH
            ) {
                // Both short and long videos finish their current playback pass cleanly before advancing
                videoPlayer.finishCurrentPassThenAdvance { willWaitForEnd ->
                    if (settings.isTimerPaused || isVideoManuallyPaused || isShowingLockScreenMedia) {
                        videoPlayer.cancelFinishCurrentPass()
                        return@finishCurrentPassThenAdvance
                    }
                    if (willWaitForEnd) {
                        isVideoManuallyPaused = false
                        updateVideoPlaybackForCurrentState()
                    } else {
                        engineScope.launch { switchToNextMedia(triggeredByTimer = true) }
                    }
                }
            } else {
                engineScope.launch { switchToNextMedia(triggeredByTimer = true) }
            }
        }

        /** Settings of the media still loading are only kept: they reach the renderer along with its picture. */
        private fun applyVisualConfig(media: MediaItemEntity, config: EffectiveVisualConfig) {
            currentVisualConfig = config
            if (renderedMediaId == media.id) renderer.updateVisualConfig(config)
        }

        private fun displayMedia(
            media: MediaItemEntity,
            startVideoPositionMs: Long,
            allowCrossfade: Boolean,
        ) {
            loadJob?.cancel()
            loadJob = engineScope.launch {
                val config = repository.resolveVisualConfig(media, settings)
                currentVisualConfig = config
                val uri = Uri.parse(media.documentUri)

                if (allowCrossfade &&
                    !isPreview &&
                    settings.transitionMode != TransitionMode.CUT
                ) {
                    renderer.armCrossfade(
                        durationMs = settings.transitionDurationMs,
                        transitionMode = settings.transitionMode,
                    )
                }

                when (media.mediaType) {
                    MediaType.PHOTO -> {
                        videoPlayer.stopAndClear()
                        val bitmap = PhotoDecoder.decodeForTexture(
                            context = applicationContext,
                            uri = uri,
                            surfaceWidth = surfaceWidth,
                            surfaceHeight = surfaceHeight,
                        )
                        if (bitmap != null) {
                            consecutiveLoadErrors = 0
                            // Not [config]: the settings may have been edited while the photo was decoded
                            renderer.showPhoto(bitmap, currentVisualConfig)
                            renderedMediaId = media.id
                        } else {
                            Log.w(TAG, "Failed to decode photo: ${media.displayName}")
                            handleMediaFailure()
                        }
                    }

                    MediaType.VIDEO -> {
                        renderer.prepareForVideo(config)
                        renderedMediaId = media.id
                        val shouldPlay = shouldPlayVideoNow()
                        videoPlayer.loadAndPlay(
                            uri = uri,
                            startPositionMs = startVideoPositionMs,
                            shouldPlayImmediately = shouldPlay,
                            clipStartMs = config.framing.videoStartMs,
                            clipEndMs = config.framing.videoEndMs,
                        )
                    }
                }
            }
        }

        private suspend fun handleMediaFailure() {
            if (isPreview) return // the picker preview must never advance the real queue
            consecutiveLoadErrors++
            if (consecutiveLoadErrors <= MAX_CONSECUTIVE_ERRORS) {
                if (isShowingLockScreenMedia) {
                    val lockAlbumId = effectiveLockAlbumId()
                    val nextLock = if (lockAlbumId != null) {
                        repository.advanceLockScreenMedia(lockAlbumId)
                    } else {
                        null
                    }
                    if (nextLock != null && nextLock.id != currentMedia?.id) {
                        currentMedia = nextLock
                        displayMedia(nextLock, startVideoPositionMs = 0L, allowCrossfade = false)
                    } else {
                        restoreHomeMediaAfterUnlock(evenIfLocked = true)
                    }
                } else {
                    switchToNextMedia(afterFailure = true)
                }
            } else {
                videoPlayer.stopAndClear()
                renderer.clearToBackdrop(
                    EffectiveVisualConfig(settings.globalFraming, settings.globalFilters)
                )
            }
        }

        private fun shouldPlayVideoNow(): Boolean {
            if (currentMedia?.mediaType != MediaType.VIDEO) return false
            if (!isVisible) return false
            if (isPreview) return true
            if (settings.isTimerPaused || isVideoManuallyPaused) return false
            if (!powerManager.isInteractive) return false
            return !isKeyguardLockedNow() || settings.playVideoOnLockScreen
        }

        private fun updateVideoPlaybackForCurrentState() {
            if (currentMedia?.mediaType == MediaType.VIDEO) {
                videoPlayer.setPlaying(shouldPlayVideoNow())
            }
        }

        private fun pauseVideoAndPersistProgress() {
            if (currentMedia?.mediaType == MediaType.VIDEO) {
                videoPlayer.setPlaybackSpeed(1.0f)
                videoPlayer.setPlaying(false)
            }
            if (isPreview || isShowingLockScreenMedia) return
            val mediaSnapshot = currentMedia
            val elapsed = timerController.currentElapsedMs()
            if (mediaSnapshot?.mediaType == MediaType.VIDEO) {
                videoPlayer.queryCurrentPosition { posMs ->
                    savedHomeMediaId = mediaSnapshot.id
                    savedHomeVideoPosMs = posMs.coerceAtLeast(0L)
                    engineScope.launch {
                        repository.savePlaybackProgress(
                            mediaId = mediaSnapshot.id,
                            videoPositionMs = posMs,
                            accumulatedUnlockedMs = elapsed,
                        )
                    }
                }
            } else if (mediaSnapshot != null) {
                savedHomeMediaId = mediaSnapshot.id
                savedHomeVideoPosMs = 0L
                engineScope.launch {
                    repository.savePlaybackProgress(
                        mediaId = mediaSnapshot.id,
                        videoPositionMs = 0L,
                        accumulatedUnlockedMs = elapsed,
                    )
                }
            }
        }

        private fun publishRuntimeStatus() {
            if (isPreview) return
            val media = currentMedia
            val showingLockMedia = isShowingLockScreenMedia
            // Drop older, slower publications so they cannot overwrite a newer status
            publishStatusJob?.cancel()
            publishStatusJob = engineScope.launch {
                if (showingLockMedia) {
                    // The app must keep seeing the HOME media: publishing the lock screen one made the editor
                    // select it, and "start from this wallpaper" then activated the lock screen album at home.
                    commandBus.updateStatus {
                        it.copy(
                            isServiceRunning = true,
                            isVisible = isVisible,
                            isDeviceUnlocked = timerController.isDeviceUnlocked,
                            isTimerPaused = settings.isTimerPaused,
                            isVideoPaused = isVideoManuallyPaused,
                        )
                    }
                    return@launch
                }
                val (played, total) = if (media != null) {
                    repository.getCycleProgress(media.albumId)
                } else {
                    0 to 0
                }
                commandBus.updateStatus {
                    it.copy(
                        isServiceRunning = true,
                        isVisible = isVisible,
                        isDeviceUnlocked = timerController.isDeviceUnlocked,
                        isTimerPaused = settings.isTimerPaused,
                        isVideoPaused = isVideoManuallyPaused,
                        isVideoSpeed2x = isVideoSpeed2x,
                        currentMediaId = media?.id,
                        currentMediaName = media?.displayName,
                        currentMediaType = media?.mediaType,
                        cyclePlayedCount = played,
                        cycleTotalCount = total,
                        elapsedInSlotMs = timerController.currentElapsedMs(),
                        slotDurationMs = settings.timerIntervalSeconds * 1000L,
                        elapsedReadAtMs = SystemClock.elapsedRealtime(),
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "UltimateWallpaperSvc"
        private const val MAX_CONSECUTIVE_ERRORS = 5
        private const val UNLOCK_POLL_INTERVAL_MS = 300L

        /** Hidden WallpaperManager constant, sent as soon as the lock screen starts to disappear. */
        private const val COMMAND_KEYGUARD_GOING_AWAY = "android.wallpaper.keyguardgoingaway"
    }
}
