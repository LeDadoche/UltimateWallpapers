// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper.gl

import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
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

data class SanitizedCrop(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    val widthFraction: Float get() = (1f - left - right).coerceAtLeast(FramingBoundsMath.MIN_CROP_SPAN)
    val heightFraction: Float get() = (1f - top - bottom).coerceAtLeast(FramingBoundsMath.MIN_CROP_SPAN)
    val hasCrop: Boolean get() = left > 0.0001f || top > 0.0001f || right > 0.0001f || bottom > 0.0001f
}

data class QuadCropRect(
    val uMin: Float = 0f,
    val vMin: Float = 0f,
    val uMax: Float = 1f,
    val vMax: Float = 1f,
)

/**
 * Shared isotropic geometry helpers for both WallpaperGlRenderer and the live Preview editor:
 * - Mode Restreint (constrainToBounds = true): prevents dragging media past its own edges or outside screen bounds.
 * - Magnetic Snapping: gently snaps near center (X=0, Y=0), neutral zoom (1.0x), and cardinal angles (0/±90/180°).
 * - Non-destructive GPU crop: sanitizes margins (0..0.90f, min 10% kept) and computes exact cropped aspect & quad UVs.
 */
object FramingBoundsMath {
    const val MAX_CROP_MARGIN = 0.90f
    const val MIN_CROP_SPAN = 0.10f

    private const val SNAP_OFFSET_THRESHOLD = 0.032f
    private const val SNAP_ZOOM_THRESHOLD = 0.03f
    private const val SNAP_ROTATION_THRESHOLD = 4.0f
    private val CARDINAL_ANGLES = floatArrayOf(-180f, -90f, 0f, 90f, 180f)

    /** At a quarter turn, the photo's own width lies along the screen's height. */
    private fun isQuarterTurned(framing: FramingConfig): Boolean =
        (framing.rotationDegrees / 90f).roundToInt() % 2 != 0

    /** Whether the photo appears mirrored along the given screen direction. */
    fun isMirroredOnScreen(framing: FramingConfig, horizontal: Boolean): Boolean =
        if (horizontal != isQuarterTurned(framing)) framing.flipHorizontal else framing.flipVertical

    /** Mirrors the photo left/right or top/bottom as seen on screen, whatever its rotation. */
    fun toggleMirrorOnScreen(framing: FramingConfig, horizontal: Boolean): FramingConfig =
        if (horizontal != isQuarterTurned(framing)) {
            framing.copy(flipHorizontal = !framing.flipHorizontal)
        } else {
            framing.copy(flipVertical = !framing.flipVertical)
        }

    /** Turns the photo a quarter clockwise, refitting it to the screen as soon as it leaves 0°. */
    fun rotateQuarterTurn(framing: FramingConfig): FramingConfig {
        val turned = framing.rotationDegrees + 90f
        val normalized = if (turned > 180f) turned - 360f else turned
        return framing.copy(
            rotationDegrees = normalized,
            fitAfterRotation = when {
                abs(normalized) < 0.01f -> false
                abs(framing.rotationDegrees) < 0.01f -> true
                else -> framing.fitAfterRotation
            },
        )
    }

    fun sanitizeCrop(framing: FramingConfig): SanitizedCrop {
        val cL = framing.cropLeft.coerceIn(0f, MAX_CROP_MARGIN)
        val cR = framing.cropRight.coerceIn(0f, (MAX_CROP_MARGIN - cL).coerceAtLeast(0f))
        val cT = framing.cropTop.coerceIn(0f, MAX_CROP_MARGIN)
        val cB = framing.cropBottom.coerceIn(0f, (MAX_CROP_MARGIN - cT).coerceAtLeast(0f))
        return SanitizedCrop(left = cL, top = cT, right = cR, bottom = cB)
    }

    /**
     * Returns the effective aspect ratio (width / height) of the media AFTER applying non-destructive
     * crop margins, safely clamped so at least 10% of both width and height are preserved.
     */
    fun effectiveCroppedAspect(
        framing: FramingConfig,
        logicalMediaWidth: Int,
        logicalMediaHeight: Int,
    ): Float {
        val crop = sanitizeCrop(framing)
        val effW = logicalMediaWidth.coerceAtLeast(1).toFloat() * crop.widthFraction
        val effH = logicalMediaHeight.coerceAtLeast(1).toFloat() * crop.heightFraction
        return (effW / effH).coerceAtLeast(1e-4f)
    }

    /**
     * Maps visual crop margins (Left/Top/Right/Bottom in user-perceived upright orientation) into
     * unrotated quad UV bounds (x: 0..1 left->right, y: 0..1 bottom->top) accounting for video
     * [unappliedRotationDegrees] (0 / 90 / 180 / 270° clockwise).
     */
    fun computeQuadCropRect(
        framing: FramingConfig,
        unappliedRotationDegrees: Int = 0,
    ): QuadCropRect {
        val c = sanitizeCrop(framing)
        val rot = ((unappliedRotationDegrees % 360) + 360) % 360
        return when (rot) {
            90 -> QuadCropRect(uMin = c.top, vMin = c.left, uMax = 1f - c.bottom, vMax = 1f - c.right)
            180 -> QuadCropRect(uMin = c.right, vMin = c.top, uMax = 1f - c.left, vMax = 1f - c.bottom)
            270 -> QuadCropRect(uMin = c.bottom, vMin = c.right, uMax = 1f - c.top, vMax = 1f - c.left)
            else -> QuadCropRect(uMin = c.left, vMin = c.bottom, uMax = 1f - c.right, vMax = 1f - c.top)
        }
    }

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
        val mediaAspect = effectiveCroppedAspect(framing, logicalMediaWidth, logicalMediaHeight)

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
