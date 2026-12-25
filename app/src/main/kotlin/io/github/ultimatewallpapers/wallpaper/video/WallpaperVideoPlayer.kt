// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper.video

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Offline-only, always-muted Media3 ExoPlayer wrapper bound to our OpenGL SurfaceTexture.
 * - Uses ContentDataSource only (no network stack).
 * - Disables audio track decoding and audio focus completely.
 * - Supports hardware-exact per-video trim via MediaItem.ClippingConfiguration (no re-encoding).
 * - Supports fast live frame scrubbing & duration reporting for the preview editor.
 */
@UnstableApi
class WallpaperVideoPlayer(
    context: Context,
    private val onVideoSizeChanged: (width: Int, height: Int, unappliedRotationDegrees: Int) -> Unit,
    private val onVideoFinishedNaturally: () -> Unit,
    private val onVideoError: (Throwable) -> Unit,
    private val onDurationKnown: (durationMs: Long) -> Unit = {},
    private val onRenderedFirstFrame: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var player: ExoPlayer? = null
    private var boundSurface: Surface? = null
    private var waitingForNaturalEnd = false
    private var currentUri: Uri? = null

    private fun reportVideoSize(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
            val adjustedWidth = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
            @Suppress("DEPRECATION")
            val unappliedRotation = videoSize.unappliedRotationDegrees
            onVideoSizeChanged(adjustedWidth, videoSize.height, unappliedRotation)
        }
    }

    private val listener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            reportVideoSize(videoSize)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                val dur = player?.duration ?: C.TIME_UNSET
                if (dur != C.TIME_UNSET && dur > 0L) {
                    onDurationKnown(dur)
                }
            }
            if (playbackState == Player.STATE_ENDED && waitingForNaturalEnd) {
                waitingForNaturalEnd = false
                onVideoFinishedNaturally()
            }
        }

        override fun onRenderedFirstFrame() {
            // Re-emit videoSize in case consecutive videos share identical dimensions
            // (ExoPlayer suppresses duplicate onVideoSizeChanged callbacks when size is unchanged).
            player?.videoSize?.let { reportVideoSize(it) }
            this@WallpaperVideoPlayer.onRenderedFirstFrame()
        }

        override fun onPlayerError(error: PlaybackException) {
            waitingForNaturalEnd = false
            onVideoError(error)
        }
    }

    private fun ensurePlayerOnMain(): ExoPlayer {
        player?.let { return it }

        val contentDataSourceFactory = DataSource.Factory { ContentDataSource(appContext) }
        val mediaSourceFactory = DefaultMediaSourceFactory(contentDataSourceFactory)
        // Low-latency local/LAN buffer targets (default ExoPlayer waits 2500ms for HTTP streaming)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 3_000,
                /* maxBufferMs = */ 12_000,
                /* bufferForPlaybackMs = */ 150,
                /* bufferForPlaybackAfterRebufferMs = */ 500,
            )
            .build()

        val exo = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                addListener(listener)
                boundSurface?.let { setVideoSurface(it) }
            }

        player = exo
        return exo
    }

    fun attachSurface(surface: Surface) {
        runOnMain {
            boundSurface = surface
            player?.setVideoSurface(surface)
        }
    }

    fun detachSurface() {
        runOnMain {
            boundSurface = null
            player?.clearVideoSurface()
        }
    }

    fun loadAndPlay(
        uri: Uri,
        startPositionMs: Long,
        shouldPlayImmediately: Boolean,
        clipStartMs: Long = 0L,
        clipEndMs: Long? = null,
    ) {
        runOnMain {
            val exo = ensurePlayerOnMain()
            waitingForNaturalEnd = false
            currentUri = uri
            exo.setSeekParameters(SeekParameters.DEFAULT)
            exo.playbackParameters = PlaybackParameters(1.0f)
            exo.repeatMode = Player.REPEAT_MODE_ONE

            val safeStart = clipStartMs.coerceAtLeast(0L)
            val safeEnd = clipEndMs?.takeIf { it > safeStart + 200L }
            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
            if (safeStart > 0L || safeEnd != null) {
                val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(safeStart)
                if (safeEnd != null) {
                    clipBuilder.setEndPositionMs(safeEnd)
                }
                mediaItemBuilder.setClippingConfiguration(clipBuilder.build())
            }

            exo.setMediaItem(mediaItemBuilder.build())
            val maxResumePos = if (safeEnd != null) (safeEnd - safeStart - 100L).coerceAtLeast(0L) else Long.MAX_VALUE
            val safeResume = startPositionMs.coerceIn(0L, maxResumePos)
            if (safeResume > 0L) {
                exo.seekTo(safeResume)
            }
            exo.prepare()
            exo.playWhenReady = shouldPlayImmediately
        }
    }

    fun setPlaying(playing: Boolean) {
        runOnMain {
            val exo = player ?: return@runOnMain
            if (currentUri == null) return@runOnMain
            if (playing) {
                if (exo.playbackState == Player.STATE_IDLE) {
                    exo.prepare()
                }
                exo.playWhenReady = true
            } else {
                exo.playWhenReady = false
            }
        }
    }

    /**
     * Seeks smoothly for live scrubbing in the preview trimmer.
     * Uses exact seeking when [exact] is true, or fast sync seeking while dragging rapidly.
     */
    fun seekTo(positionMs: Long, exact: Boolean = false) {
        runOnMain {
            val exo = player ?: return@runOnMain
            if (currentUri == null) return@runOnMain
            exo.setSeekParameters(if (exact) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)
            exo.seekTo(positionMs.coerceAtLeast(0L))
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        runOnMain {
            val exo = player ?: return@runOnMain
            if (currentUri == null) return@runOnMain
            val clamped = speed.coerceIn(0.25f, 4.0f)
            if (exo.playbackParameters.speed != clamped) {
                exo.playbackParameters = PlaybackParameters(clamped)
            }
        }
    }

    /**
     * Called when the timer slot expires during ANY video (short or long) in LET_FINISH mode.
     * Switches repeatMode to OFF so the video cleanly finishes its current pass/loop before advancing.
     */
    fun finishCurrentPassThenAdvance(onResult: (willWaitForEnd: Boolean) -> Unit) {
        runOnMain {
            val exo = player
            if (exo == null || currentUri == null) {
                onResult(false)
                return@runOnMain
            }
            if (exo.playbackState != Player.STATE_ENDED) {
                waitingForNaturalEnd = true
                exo.repeatMode = Player.REPEAT_MODE_OFF
                onResult(true)
            } else {
                waitingForNaturalEnd = false
                onResult(false)
            }
        }
    }

    /**
     * Cancels a pending LET_FINISH natural-end advance (e.g. when the user pauses playback)
     * and restores looping so the video does not advance to the next media.
     */
    fun cancelFinishCurrentPass() {
        runOnMain {
            waitingForNaturalEnd = false
            player?.repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    fun stopAndClear() {
        runOnMain {
            waitingForNaturalEnd = false
            currentUri = null
            player?.apply {
                playbackParameters = PlaybackParameters(1.0f)
                playWhenReady = false
                stop()
                clearMediaItems()
            }
        }
    }

    fun queryCurrentPosition(callback: (Long) -> Unit) {
        runOnMain {
            callback(player?.currentPosition?.coerceAtLeast(0L) ?: 0L)
        }
    }

    fun release() {
        runOnMain {
            waitingForNaturalEnd = false
            currentUri = null
            boundSurface = null
            player?.removeListener(listener)
            player?.release()
            player = null
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
