// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.hypot

/**
 * Home screen gesture detector designed specifically for Android / GrapheneOS Launcher3:
 * - Single-tap (video pause/resume) is triggered EXCLUSIVELY via WallpaperManager.COMMAND_TAP
 *   (sent by Launcher3 only on empty workspace background — NEVER on app icons or Recents swipes).
 * - Double-tap (Next) and Triple-tap (Previous) work via both COMMAND_TAP and raw touch events
 *   (deduplicated so a single tap never double-counts).
 * - Left/right edge press-and-hold (video 2x speed) ignores system navigation/status bar bands
 *   and never leaks into a tap on release.
 */
class HomeTapDetector(
    context: Context,
    private val onSingleTap: () -> Unit,
    private val onDoubleTap: () -> Unit,
    private val onTripleTap: () -> Unit,
    private val onEdgeHoldSpeedChanged: (active: Boolean) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val doubleTapSlop = ViewConfiguration.get(context).scaledDoubleTapSlop.toFloat()

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var movedTooMuch = false
    private var edgeHoldActive = false
    private var edgeHoldTriggeredThisGesture = false

    // Tap counting state (shared + deduplicated between COMMAND_TAP and raw touch)
    private var tapCount = 0
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var lastTapUptimeMs = 0L
    private var lastTapConfirmedByCommand = false

    private val commitSingleTapRunnable = Runnable {
        if (tapCount == 1 && lastTapConfirmedByCommand) {
            tapCount = 0
            lastTapConfirmedByCommand = false
            onSingleTap()
        } else {
            tapCount = 0
            lastTapConfirmedByCommand = false
        }
    }

    private val commitDoubleTapRunnable = Runnable {
        if (tapCount == 2) {
            tapCount = 0
            lastTapConfirmedByCommand = false
            onDoubleTap()
        }
    }

    private val activateEdgeHoldRunnable = Runnable {
        if (!movedTooMuch && !edgeHoldActive) {
            edgeHoldActive = true
            edgeHoldTriggeredThisGesture = true
            cancelPendingTaps()
            onEdgeHoldSpeedChanged(true)
        }
    }

    /**
     * Called from WallpaperService.Engine.onCommand when action == WallpaperManager.COMMAND_TAP.
     * Launcher3 only dispatches this on empty desktop background (not app icons, widgets, or Recents).
     */
    fun onWallpaperTapCommand(
        x: Float,
        y: Float,
        surfaceHeight: Int,
        singleTapEnabled: Boolean,
        doubleTapEnabled: Boolean,
        tripleTapEnabled: Boolean,
    ) {
        if (edgeHoldActive || edgeHoldTriggeredThisGesture) return
        if (isInsideSystemGestureBand(y, surfaceHeight)) return

        val now = SystemClock.uptimeMillis()
        // If raw ACTION_UP already recorded this exact same tap within 80 ms, upgrade it to command-confirmed
        val isDuplicateOfRecentRawTap =
            !lastTapConfirmedByCommand &&
                tapCount > 0 &&
                (now - lastTapUptimeMs) <= DEDUP_WINDOW_MS &&
                hypot(x - lastTapX, y - lastTapY) <= doubleTapSlop

        if (isDuplicateOfRecentRawTap) {
            lastTapConfirmedByCommand = true
            if (tapCount == 1 && singleTapEnabled) {
                handler.removeCallbacks(commitSingleTapRunnable)
                if (doubleTapEnabled || tripleTapEnabled) {
                    handler.postDelayed(commitSingleTapRunnable, MULTI_TAP_WAIT_MS)
                } else {
                    tapCount = 0
                    lastTapConfirmedByCommand = false
                    onSingleTap()
                }
            }
            return
        }

        registerTap(
            x = x,
            y = y,
            nowMs = now,
            fromCommandTap = true,
            singleTapEnabled = singleTapEnabled,
            doubleTapEnabled = doubleTapEnabled,
            tripleTapEnabled = tripleTapEnabled,
        )
    }

    fun onTouchEvent(
        event: MotionEvent,
        surfaceWidth: Int,
        surfaceHeight: Int,
        singleTapEnabled: Boolean,
        edgeHoldEnabled: Boolean,
        doubleTapEnabled: Boolean,
        tripleTapEnabled: Boolean,
    ) {
        if (!singleTapEnabled && !edgeHoldEnabled && !doubleTapEnabled && !tripleTapEnabled) {
            reset()
            return
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downTime = event.eventTime
                movedTooMuch = false
                edgeHoldTriggeredThisGesture = false
                endEdgeHoldIfActive()

                if (edgeHoldEnabled && surfaceWidth > 0 && !isInsideSystemGestureBand(downY, surfaceHeight)) {
                    val leftEdge = surfaceWidth * EDGE_ZONE_FRACTION
                    val rightEdge = surfaceWidth * (1f - EDGE_ZONE_FRACTION)
                    if (downX <= leftEdge || downX >= rightEdge) {
                        handler.postDelayed(activateEdgeHoldRunnable, EDGE_HOLD_TRIGGER_MS)
                    }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val dist = hypot(event.x - downX, event.y - downY)
                if (!edgeHoldActive && dist > touchSlop) {
                    movedTooMuch = true
                    handler.removeCallbacks(activateEdgeHoldRunnable)
                } else if (edgeHoldActive && dist > touchSlop * 4f) {
                    endEdgeHoldIfActive()
                }
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(activateEdgeHoldRunnable)
                val wasEdgeHold = edgeHoldActive || edgeHoldTriggeredThisGesture
                if (edgeHoldActive) {
                    endEdgeHoldIfActive()
                }
                edgeHoldTriggeredThisGesture = false
                if (wasEdgeHold) {
                    cancelPendingTaps()
                    return
                }

                val pressDuration = event.eventTime - downTime
                if (movedTooMuch || pressDuration > MAX_SINGLE_TAP_MS || isInsideSystemGestureBand(event.y, surfaceHeight)) {
                    cancelPendingTaps()
                    return
                }

                // Deduplicate if COMMAND_TAP already arrived slightly before ACTION_UP
                val now = SystemClock.uptimeMillis()
                if (lastTapConfirmedByCommand &&
                    (now - lastTapUptimeMs) <= DEDUP_WINDOW_MS &&
                    hypot(event.x - lastTapX, event.y - lastTapY) <= doubleTapSlop
                ) {
                    return
                }

                // Raw touch only participates in double-tap / triple-tap; NEVER fires single-tap pause
                // (app icons & Recents send raw touch without COMMAND_TAP).
                if (doubleTapEnabled || tripleTapEnabled) {
                    registerTap(
                        x = event.x,
                        y = event.y,
                        nowMs = now,
                        fromCommandTap = false,
                        singleTapEnabled = false,
                        doubleTapEnabled = doubleTapEnabled,
                        tripleTapEnabled = tripleTapEnabled,
                    )
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(activateEdgeHoldRunnable)
                endEdgeHoldIfActive()
                edgeHoldTriggeredThisGesture = false
                cancelPendingTaps()
            }
        }
    }

    private fun registerTap(
        x: Float,
        y: Float,
        nowMs: Long,
        fromCommandTap: Boolean,
        singleTapEnabled: Boolean,
        doubleTapEnabled: Boolean,
        tripleTapEnabled: Boolean,
    ) {
        val withinWindow = (nowMs - lastTapUptimeMs) <= MULTI_TAP_WINDOW_MS &&
            hypot(x - lastTapX, y - lastTapY) <= doubleTapSlop

        tapCount = if (withinWindow) tapCount + 1 else 1
        lastTapX = x
        lastTapY = y
        lastTapUptimeMs = nowMs
        lastTapConfirmedByCommand = fromCommandTap

        handler.removeCallbacks(commitSingleTapRunnable)
        handler.removeCallbacks(commitDoubleTapRunnable)

        when (tapCount) {
            1 -> {
                if (fromCommandTap && singleTapEnabled) {
                    if (doubleTapEnabled || tripleTapEnabled) {
                        handler.postDelayed(commitSingleTapRunnable, MULTI_TAP_WAIT_MS)
                    } else {
                        tapCount = 0
                        lastTapConfirmedByCommand = false
                        onSingleTap()
                    }
                }
            }

            2 -> {
                if (tripleTapEnabled) {
                    if (doubleTapEnabled) {
                        handler.postDelayed(commitDoubleTapRunnable, MULTI_TAP_WAIT_MS)
                    }
                } else if (doubleTapEnabled) {
                    tapCount = 0
                    lastTapConfirmedByCommand = false
                    onDoubleTap()
                }
            }

            3 -> {
                tapCount = 0
                lastTapConfirmedByCommand = false
                if (tripleTapEnabled) {
                    onTripleTap()
                }
            }
        }
    }

    private fun isInsideSystemGestureBand(y: Float, surfaceHeight: Int): Boolean {
        if (surfaceHeight <= 0) return false
        val topBand = surfaceHeight * 0.06f
        val bottomBand = surfaceHeight * 0.88f
        return y < topBand || y > bottomBand
    }

    fun reset() {
        handler.removeCallbacks(activateEdgeHoldRunnable)
        endEdgeHoldIfActive()
        edgeHoldTriggeredThisGesture = false
        cancelPendingTaps()
    }

    private fun cancelPendingTaps() {
        handler.removeCallbacks(commitSingleTapRunnable)
        handler.removeCallbacks(commitDoubleTapRunnable)
        tapCount = 0
        lastTapConfirmedByCommand = false
    }

    private fun endEdgeHoldIfActive() {
        if (edgeHoldActive) {
            edgeHoldActive = false
            onEdgeHoldSpeedChanged(false)
        }
    }

    companion object {
        private const val EDGE_ZONE_FRACTION = 0.28f
        private const val EDGE_HOLD_TRIGGER_MS = 150L
        private const val MAX_SINGLE_TAP_MS = 200L
        private const val DEDUP_WINDOW_MS = 90L
        private const val MULTI_TAP_WINDOW_MS = 340L
        private const val MULTI_TAP_WAIT_MS = 270L
    }
}
