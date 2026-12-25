// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.ultimatewallpapers.data.model.MAX_ROTATION_INTERVAL_SECONDS
import io.github.ultimatewallpapers.data.model.MIN_ROTATION_INTERVAL_SECONDS

interface TimerScheduler {
    fun schedule(delayMs: Long, action: Runnable)
    fun cancel(action: Runnable)
}

class AndroidMainTimerScheduler : TimerScheduler {
    private val handler = Handler(Looper.getMainLooper())
    override fun schedule(delayMs: Long, action: Runnable) {
        handler.postDelayed(action, delayMs)
    }

    override fun cancel(action: Runnable) {
        handler.removeCallbacks(action)
    }
}

/**
 * Monotonic 1-minute (configurable) timer controller with zero WorkManager / AlarmManager wakeups:
 * - Frozen completely when screen is OFF or Keyguard is locked.
 * - Accumulates unlocked time both on Home Screen and while inside other apps.
 * - Fires on-time when Home Screen is visible; defers switch until returning to Home Screen when hidden
 *   to avoid background GPU/CPU work and Material You app reloads.
 */
class UnlockedTimerController(
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val scheduler: TimerScheduler = AndroidMainTimerScheduler(),
    private val onSlotExpired: () -> Unit,
) {
    var slotDurationMs: Long = 60_000L
        private set

    var isScreenOn: Boolean = true
        private set

    var isDeviceUnlocked: Boolean = true
        private set

    var isVisible: Boolean = false
        private set

    var isPausedByUser: Boolean = false
        private set

    private var hasActiveMedia: Boolean = false
    private var accumulatedMs: Long = 0L
    private var runningSinceMs: Long? = null

    private val dueRunnable = Runnable {
        if (shouldTick() && isVisible && currentElapsedMs() >= slotDurationMs) {
            pauseClock()
            onSlotExpired()
        } else {
            rescheduleHandler()
        }
    }

    fun configure(
        slotDurationMs: Long,
        isPausedByUser: Boolean,
        hasActiveMedia: Boolean,
    ) {
        this.slotDurationMs = slotDurationMs.coerceIn(
            MIN_ROTATION_INTERVAL_SECONDS * 1_000L,
            MAX_ROTATION_INTERVAL_SECONDS * 1_000L,
        )
        this.isPausedByUser = isPausedByUser
        this.hasActiveMedia = hasActiveMedia
        reconcileState()
    }

    fun resetSlot(initialAccumulatedMs: Long = 0L, hasActiveMedia: Boolean = true) {
        scheduler.cancel(dueRunnable)
        this.hasActiveMedia = hasActiveMedia
        this.accumulatedMs = initialAccumulatedMs.coerceAtLeast(0L)
        this.runningSinceMs = null
        reconcileState()
    }

    fun onScreenOff() {
        isScreenOn = false
        isDeviceUnlocked = false
        pauseClock()
    }

    fun onScreenOn(isKeyguardLocked: Boolean) {
        isScreenOn = true
        isDeviceUnlocked = !isKeyguardLocked
        reconcileState()
    }

    fun onUserUnlocked() {
        isScreenOn = true
        isDeviceUnlocked = true
        reconcileState()
    }

    /**
     * Returns true if the slot expired while the wallpaper was hidden inside an app
     * and should switch immediately now that the home screen is visible.
     */
    fun onVisibilityChanged(visible: Boolean, isScreenOnNow: Boolean, isKeyguardLockedNow: Boolean): Boolean {
        isVisible = visible
        isScreenOn = isScreenOnNow
        isDeviceUnlocked = isScreenOnNow && !isKeyguardLockedNow

        reconcileState()

        if (visible && shouldTick() && currentElapsedMs() >= slotDurationMs) {
            pauseClock()
            return true
        }
        return false
    }

    fun currentElapsedMs(): Long {
        val startedAt = runningSinceMs
        return if (startedAt != null) {
            accumulatedMs + (clockMs() - startedAt).coerceAtLeast(0L)
        } else {
            accumulatedMs
        }
    }

    fun stop() {
        pauseClock()
    }

    private fun shouldTick(): Boolean =
        isScreenOn && isDeviceUnlocked && !isPausedByUser && hasActiveMedia

    private fun reconcileState() {
        if (shouldTick()) {
            if (runningSinceMs == null) {
                runningSinceMs = clockMs()
            }
            rescheduleHandler()
        } else {
            pauseClock()
        }
    }

    private fun pauseClock() {
        scheduler.cancel(dueRunnable)
        val startedAt = runningSinceMs
        if (startedAt != null) {
            accumulatedMs += (clockMs() - startedAt).coerceAtLeast(0L)
            runningSinceMs = null
        }
    }

    private fun rescheduleHandler() {
        scheduler.cancel(dueRunnable)
        if (!shouldTick() || !isVisible) {
            // While inside an app (not visible), do not wake the CPU — monotonic clock tracks elapsed time.
            return
        }
        val remaining = (slotDurationMs - currentElapsedMs()).coerceAtLeast(0L)
        scheduler.schedule(remaining, dueRunnable)
    }
}
