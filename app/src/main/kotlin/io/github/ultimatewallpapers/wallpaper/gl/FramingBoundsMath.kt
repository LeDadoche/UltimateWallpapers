// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper.gl

import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class OffsetBounds(
    val maxOffsetX: Float,
    val maxOffsetY: Float,
)

data class BaseHalfExtents(
    val halfW: Float,
    val halfH: Float,
    val rotatedHalfW: Float,
    val rotatedHalfH: Float,
)

data class SnapFeedback(
    val snappedX: Boolean = false,
    val snappedY: Boolean = false,
    val snappedRotation: Boolean = false,
)

/**
 * Shared isotropic geometry helpers for both WallpaperGlRenderer and the live Preview editor:
 * - Mode Restreint (constrainToBounds = true): prevents dragging media past its own edges or outside screen bounds.
 * - Magnetic Snapping: gently snaps near center (X=0, Y=0), neutral zoom (1.0x), and cardinal angles (0/±90/180°).
 */
object FramingBoundsMath {
    private const val SNAP_OFFSET_THRESHOLD = 0.032f
    private const val SNAP_ZOOM_THRESHOLD = 0.03f
    private const val SNAP_ROTATION_THRESHOLD = 4.0f
    private val CARDINAL_ANGLES = floatArrayOf(-180f, -90f, 0f, 90f, 180f)

    /**
     * Computes the isotropic base half-extents (in logical media axes, BEFORE user rotation)
     * so that AFTER applying [FramingConfig.rotationDegrees]:
     * - [FitMode.CROP] fills the screen cleanly (matching top=top and bottom=bottom of screen
     *   for all standard landscape/portrait ratios even after ±90° rotation, with zero black bars).
     * - [FitMode.FIT] fits the entire rotated media cleanly inside the screen.
     * - [FitMode.STRETCH] fills screen width/height cleanly across cardinal rotations.
     */
    fun computeBaseHalfExtents(
        framing: FramingConfig,
        surfaceWidth: Int,
        surfaceHeight: Int,
        logicalMediaWidth: Int,
        logicalMediaHeight: Int,
    ): BaseHalfExtents {
        val surfaceAspect = surfaceWidth.coerceAtLeast(1).toFloat() / surfaceHeight.coerceAtLeast(1).toFloat()
        val mediaAspect = logicalMediaWidth.coerceAtLeast(1).toFloat() / logicalMediaHeight.coerceAtLeast(1).toFloat()

        val rad = Math.toRadians(framing.rotationDegrees.toDouble())
        val cosA = abs(cos(rad)).toFloat()
        val sinA = abs(sin(rad)).toFloat()

        val halfW: Float
        val halfH: Float
        if (!framing.fitAfterRotation) {
            // Exact legacy pre-rotation FitMode math so previously saved rotated customizations never shift
            when (framing.fitMode) {
                FitMode.CROP -> {
                    if (mediaAspect > surfaceAspect) {
                        halfH = 1f
                        halfW = mediaAspect
                    } else {
                        halfW = surfaceAspect
                        halfH = surfaceAspect / mediaAspect
                    }
                }
                FitMode.FIT -> {
                    if (mediaAspect > surfaceAspect) {
                        halfW = surfaceAspect
                        halfH = surfaceAspect / mediaAspect
                    } else {
                        halfH = 1f
                        halfW = mediaAspect
                    }
                }
                FitMode.STRETCH -> {
                    halfW = surfaceAspect
                    halfH = 1f
                }
            }
        } else {
            // Unit-aspect rectangle preserving exact media proportions, fitted AFTER rotation
            val unitW = mediaAspect
            val unitH = 1f
            val bboxW = (unitW * cosA + unitH * sinA).coerceAtLeast(0.0001f)
            val bboxH = (unitW * sinA + unitH * cosA).coerceAtLeast(0.0001f)

            when (framing.fitMode) {
                FitMode.CROP -> {
                    val scale = maxOf(surfaceAspect / bboxW, 1f / bboxH)
                    halfW = unitW * scale
                    halfH = unitH * scale
                }
                FitMode.FIT -> {
                    val scale = minOf(surfaceAspect / bboxW, 1f / bboxH)
                    halfW = unitW * scale
                    halfH = unitH * scale
                }
                FitMode.STRETCH -> {
                    val cos2 = cosA * cosA
                    val sin2 = sinA * sinA
                    halfW = surfaceAspect * cos2 + 1f * sin2
                    halfH = 1f * cos2 + surfaceAspect * sin2
                }
            }
        }

        val rotHalfW = halfW * cosA + halfH * sinA
        val rotHalfH = halfW * sinA + halfH * cosA
        return BaseHalfExtents(
            halfW = halfW,
            halfH = halfH,
            rotatedHalfW = rotHalfW,
            rotatedHalfH = rotHalfH,
        )
    }

    fun computeOffsetBounds(
        framing: FramingConfig,
        surfaceWidth: Int,
        surfaceHeight: Int,
        logicalMediaWidth: Int,
        logicalMediaHeight: Int,
    ): OffsetBounds {
        if (surfaceWidth <= 0 || surfaceHeight <= 0 || logicalMediaWidth <= 0 || logicalMediaHeight <= 0) {
            return OffsetBounds(1.5f, 1.5f)
        }
        val surfaceAspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        val base = computeBaseHalfExtents(
            framing = framing,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            logicalMediaWidth = logicalMediaWidth,
            logicalMediaHeight = logicalMediaHeight,
        )

        val zoom = framing.zoom.coerceIn(0.25f, 5.0f)
        val rotHalfW = base.rotatedHalfW * zoom
        val rotHalfH = base.rotatedHalfH * zoom

        val maxIsoX = abs(rotHalfW - surfaceAspect)
        val maxIsoY = abs(rotHalfH - 1f)

        return OffsetBounds(
            maxOffsetX = (maxIsoX / surfaceAspect).coerceIn(0f, 4.0f),
            maxOffsetY = maxIsoY.coerceIn(0f, 4.0f),
        )
    }

    fun clampOffsetsIfRestricted(
        framing: FramingConfig,
        surfaceWidth: Int,
        surfaceHeight: Int,
        logicalMediaWidth: Int,
        logicalMediaHeight: Int,
    ): FramingConfig {
        if (!framing.constrainToBounds) return framing
        val bounds = computeOffsetBounds(
            framing = framing,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            logicalMediaWidth = logicalMediaWidth,
            logicalMediaHeight = logicalMediaHeight,
        )
        return framing.copy(
            offsetX = framing.offsetX.coerceIn(-bounds.maxOffsetX, bounds.maxOffsetX),
            offsetY = framing.offsetY.coerceIn(-bounds.maxOffsetY, bounds.maxOffsetY),
        )
    }

    fun snapOffsetX(rawX: Float): Pair<Float, Boolean> =
        if (abs(rawX) <= SNAP_OFFSET_THRESHOLD) 0f to true else rawX to false

    fun snapOffsetY(rawY: Float): Pair<Float, Boolean> =
        if (abs(rawY) <= SNAP_OFFSET_THRESHOLD) 0f to true else rawY to false

    fun snapZoom(rawZoom: Float): Float =
        if (abs(rawZoom - 1.0f) <= SNAP_ZOOM_THRESHOLD) 1.0f else rawZoom

    fun snapRotation(rawDeg: Float): Pair<Float, Boolean> {
        val normalized = ((rawDeg + 180f) % 360f + 360f) % 360f - 180f
        for (cardinal in CARDINAL_ANGLES) {
            if (abs(normalized - cardinal) <= SNAP_ROTATION_THRESHOLD) {
                val clean = if (cardinal == -180f) 180f else cardinal
                return clean to true
            }
        }
        return normalized to false
    }
}
