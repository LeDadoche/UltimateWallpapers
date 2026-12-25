// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.wallpaper.TimerScheduler
import io.github.ultimatewallpapers.wallpaper.UnlockedTimerController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockedTimerControllerTest {
    private class FakeScheduler : TimerScheduler {
        var lastDelayMs: Long? = null
        var scheduledAction: Runnable? = null

        override fun schedule(delayMs: Long, action: Runnable) {
            lastDelayMs = delayMs
            scheduledAction = action
        }

        override fun cancel(action: Runnable) {
            if (scheduledAction === action) {
                scheduledAction = null
                lastDelayMs = null
            }
        }
    }

    @Test
    fun freezesWhenScreenOffAndResumesOnUnlock() {
        var now = 1_000L
        var expiredCount = 0
        val scheduler = FakeScheduler()
        val controller = UnlockedTimerController(
            clockMs = { now },
            scheduler = scheduler,
            onSlotExpired = { expiredCount++ },
        )

        controller.configure(slotDurationMs = 60_000L, isPausedByUser = false, hasActiveMedia = true)
        controller.onVisibilityChanged(visible = true, isScreenOnNow = true, isKeyguardLockedNow = false)
        assertEquals(60_000L, scheduler.lastDelayMs)

        // 25s pass unlocked on home screen
        now += 25_000L
        controller.onScreenOff()
        assertEquals(25_000L, controller.currentElapsedMs())
        assertEquals(null, scheduler.scheduledAction)

        // 10 minutes pass while screen is OFF -> timer must NOT advance
        now += 600_000L
        assertEquals(25_000L, controller.currentElapsedMs())

        // Screen turns on to lock screen (still locked) -> timer stays frozen
        controller.onScreenOn(isKeyguardLocked = true)
        now += 15_000L
        assertEquals(25_000L, controller.currentElapsedMs())

        // User unlocks -> timer resumes with 35s remaining
        controller.onUserUnlocked()
        assertEquals(35_000L, scheduler.lastDelayMs)
        assertEquals(0, expiredCount)
    }

    @Test
    fun keepsCountingWhileInAppAndSwitchesImmediatelyOnReturnToHome() {
        var now = 5_000L
        val scheduler = FakeScheduler()
        val controller = UnlockedTimerController(
            clockMs = { now },
            scheduler = scheduler,
            onSlotExpired = {},
        )

        controller.configure(slotDurationMs = 60_000L, isPausedByUser = false, hasActiveMedia = true)
        controller.onVisibilityChanged(visible = true, isScreenOnNow = true, isKeyguardLockedNow = false)

        // User opens an app after 20s
        now += 20_000L
        val expiredOnHide = controller.onVisibilityChanged(
            visible = false,
            isScreenOnNow = true,
            isKeyguardLockedNow = false,
        )
        assertFalse(expiredOnHide)
        // Zero CPU wakeups scheduled while hidden inside app
        assertEquals(null, scheduler.scheduledAction)

        // User stays unlocked inside the app for 50s (total 70s >= 60s)
        now += 50_000L
        assertEquals(70_000L, controller.currentElapsedMs())

        // User returns to home screen -> must report expired immediately
        val expiredOnReturn = controller.onVisibilityChanged(
            visible = true,
            isScreenOnNow = true,
            isKeyguardLockedNow = false,
        )
        assertTrue(expiredOnReturn)
    }

    @Test
    fun pausingWhileHiddenAfterSlotExpiredPreventsSwitchOnReturnToHome() {
        var now = 10_000L
        var expiredCount = 0
        val scheduler = FakeScheduler()
        val controller = UnlockedTimerController(
            clockMs = { now },
            scheduler = scheduler,
            onSlotExpired = { expiredCount++ },
        )

        controller.configure(slotDurationMs = 60_000L, isPausedByUser = false, hasActiveMedia = true)
        controller.onVisibilityChanged(visible = true, isScreenOnNow = true, isKeyguardLockedNow = false)

        // User opens the app after 20s
        now += 20_000L
        val expiredOnHide = controller.onVisibilityChanged(
            visible = false,
            isScreenOnNow = true,
            isKeyguardLockedNow = false,
        )
        assertFalse(expiredOnHide)

        // Timer slot expires while wallpaper is hidden inside the app (total 70s >= 60s)
        now += 50_000L
        assertEquals(70_000L, controller.currentElapsedMs())

        // User pauses before returning to the home screen
        controller.configure(slotDurationMs = 60_000L, isPausedByUser = true, hasActiveMedia = true)

        // Returning to home screen must return false and must NOT trigger a media switch
        val expiredOnReturn = controller.onVisibilityChanged(
            visible = true,
            isScreenOnNow = true,
            isKeyguardLockedNow = false,
        )
        assertFalse(expiredOnReturn)
        assertEquals(0, expiredCount)
        assertEquals(null, scheduler.scheduledAction)
    }

    @Test
    fun enforcesMin15SecondsAndMax24HoursBounds() {
        var now = 0L
        val scheduler = FakeScheduler()
        val controller = UnlockedTimerController(
            clockMs = { now },
            scheduler = scheduler,
            onSlotExpired = {},
        )

        // Exact minimum (15 s)
        controller.configure(slotDurationMs = 15_000L, isPausedByUser = false, hasActiveMedia = true)
        assertEquals(15_000L, controller.slotDurationMs)

        // Below minimum is clamped to 15 s
        controller.configure(slotDurationMs = 5_000L, isPausedByUser = false, hasActiveMedia = true)
        assertEquals(15_000L, controller.slotDurationMs)

        // Exact maximum (24 h = 86_400 s)
        controller.configure(slotDurationMs = 86_400_000L, isPausedByUser = false, hasActiveMedia = true)
        assertEquals(86_400_000L, controller.slotDurationMs)

        // Above maximum is clamped to 24 h
        controller.configure(slotDurationMs = 100_000_000L, isPausedByUser = false, hasActiveMedia = true)
        assertEquals(86_400_000L, controller.slotDurationMs)
    }
}
