// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.wallpaper.gl.FramingBoundsMath
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramingBoundsMathTest {

    @Test
    fun freeModeDoesNotClampOffsets() {
        val framing = FramingConfig(
            fitMode = FitMode.CROP,
            zoom = 1.0f,
            offsetX = 1.2f,
            offsetY = -0.9f,
            constrainToBounds = false,
        )
        val result = FramingBoundsMath.clampOffsetsIfRestricted(
            framing = framing,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1080,
            logicalMediaHeight = 2424,
        )
        assertEquals(1.2f, result.offsetX, 0.0001f)
        assertEquals(-0.9f, result.offsetY, 0.0001f)
    }

    @Test
    fun restrictedModeLocksExactScreenRatioCropAtCenter() {
        val framing = FramingConfig(
            fitMode = FitMode.CROP,
            zoom = 1.0f,
            offsetX = 0.8f,
            offsetY = -0.5f,
            constrainToBounds = true,
        )
        val result = FramingBoundsMath.clampOffsetsIfRestricted(
            framing = framing,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1080,
            logicalMediaHeight = 2424,
        )
        assertEquals(0f, result.offsetX, 0.001f)
        assertEquals(0f, result.offsetY, 0.001f)
    }

    @Test
    fun restrictedModeAllowsHorizontalPanOnLandscapeCropWithoutVerticalGap() {
        val framing = FramingConfig(
            fitMode = FitMode.CROP,
            zoom = 1.0f,
            offsetX = 10f,
            offsetY = 0.5f,
            constrainToBounds = true,
        )
        val result = FramingBoundsMath.clampOffsetsIfRestricted(
            framing = framing,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1920,
            logicalMediaHeight = 1080,
        )
        assertTrue(result.offsetX > 2.5f && result.offsetX < 3.5f)
        assertEquals(0f, result.offsetY, 0.001f)
    }

    @Test
    fun magneticSnappingAlignsCenterZoomAndCardinalAngles() {
        assertEquals(0f to true, FramingBoundsMath.snapOffsetX(0.02f))
        assertEquals(0f to true, FramingBoundsMath.snapOffsetY(-0.025f))
        assertEquals(1.0f, FramingBoundsMath.snapZoom(1.02f), 0.0001f)
        assertEquals(90f to true, FramingBoundsMath.snapRotation(87.5f))
        assertEquals(0f to true, FramingBoundsMath.snapRotation(-3.0f))
        assertEquals(180f to true, FramingBoundsMath.snapRotation(-178.0f))
    }

    @Test
    fun legacyRotatedConfigPreservesExactPreRotationScale() {
        // Legacy saved config (fitAfterRotation = false by default) must never shift!
        val legacy = FramingConfig(
            fitMode = FitMode.CROP,
            zoom = 1.0f,
            rotationDegrees = 90f,
        )
        val ext = FramingBoundsMath.computeBaseHalfExtents(
            framing = legacy,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1920,
            logicalMediaHeight = 1080,
        )
        assertEquals(1920f / 1080f, ext.halfW, 0.001f)
        assertEquals(1.0f, ext.halfH, 0.001f)
    }

    @Test
    fun rotated90LandscapeVideoFitsExactScreenHeightInCropMode() {
        val framing = FramingConfig(
            fitMode = FitMode.CROP,
            zoom = 1.0f,
            rotationDegrees = 90f,
            constrainToBounds = true,
            fitAfterRotation = true,
        )
        val ext = FramingBoundsMath.computeBaseHalfExtents(
            framing = framing,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1920,
            logicalMediaHeight = 1080,
        )
        // Rotated 16:9 becomes 9:16 (aspect 0.5625 > screen 0.4455):
        // Top of video = top of screen, bottom = bottom (rotatedHalfH == 1.0)
        assertEquals(1.0f, ext.rotatedHalfH, 0.001f)
        assertEquals(1080f / 1920f, ext.rotatedHalfW, 0.001f)

        val bounds = FramingBoundsMath.computeOffsetBounds(
            framing = framing,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1920,
            logicalMediaHeight = 1080,
        )
        assertEquals(0f, bounds.maxOffsetY, 0.001f)
        assertTrue(bounds.maxOffsetX > 0.2f && bounds.maxOffsetX < 0.35f)
    }

    @Test
    fun rotated90PortraitVideoFillsScreenHeightWithoutTopBottomBars() {
        val framing = FramingConfig(
            fitMode = FitMode.CROP,
            zoom = 1.0f,
            rotationDegrees = -90f,
            fitAfterRotation = true,
        )
        val ext = FramingBoundsMath.computeBaseHalfExtents(
            framing = framing,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1080,
            logicalMediaHeight = 1920,
        )
        // Rotated 9:16 becomes 16:9: fills exact screen height (rotatedHalfH == 1.0) with no black bars
        assertEquals(1.0f, ext.rotatedHalfH, 0.001f)
        assertEquals(1920f / 1080f, ext.rotatedHalfW, 0.001f)
    }

    @Test
    fun effectiveCroppedAspectReflectsMarginsAndEnforcesMinimumTenPercentSpan() {
        val uncropped = FramingConfig()
        assertEquals(
            1920f / 1080f,
            FramingBoundsMath.effectiveCroppedAspect(uncropped, 1920, 1080),
            0.0001f,
        )

        val symmetricHorizontal = FramingConfig(cropLeft = 0.25f, cropRight = 0.25f)
        assertEquals(
            (1920f * 0.50f) / 1080f,
            FramingBoundsMath.effectiveCroppedAspect(symmetricHorizontal, 1920, 1080),
            0.0001f,
        )

        val asymmetric = FramingConfig(
            cropLeft = 0.10f,
            cropRight = 0.30f,
            cropTop = 0.20f,
            cropBottom = 0.10f,
        )
        assertEquals(
            (1920f * 0.60f) / (1080f * 0.70f),
            FramingBoundsMath.effectiveCroppedAspect(asymmetric, 1920, 1080),
            0.0001f,
        )

        // Exceeding 90% combined crop must clamp strictly to preserve >= 10% width and height
        val overCropped = FramingConfig(
            cropLeft = 0.75f,
            cropRight = 0.60f,
            cropTop = 0.95f,
            cropBottom = 0.50f,
        )
        val sanitized = FramingBoundsMath.sanitizeCrop(overCropped)
        assertEquals(0.75f, sanitized.left, 0.0001f)
        assertEquals(0.15f, sanitized.right, 0.0001f)
        assertEquals(0.90f, sanitized.top, 0.0001f)
        assertEquals(0.0f, sanitized.bottom, 0.0001f)
        assertEquals(0.10f, sanitized.widthFraction, 0.0001f)
        assertEquals(0.10f, sanitized.heightFraction, 0.0001f)
        assertEquals(
            (1920f * 0.10f) / (1080f * 0.10f),
            FramingBoundsMath.effectiveCroppedAspect(overCropped, 1920, 1080),
            0.0001f,
        )
    }

    @Test
    fun croppedExtentsAndOffsetBoundsMatchCroppedProportionsWithoutStretch() {
        // 1920x1080 cropped 30% left and 30% right -> effective 768x1080 (aspect 0.7111 > 1080/2424 = 0.4455)
        val cropped = FramingConfig(
            fitMode = FitMode.CROP,
            zoom = 1.0f,
            constrainToBounds = true,
            cropLeft = 0.30f,
            cropRight = 0.30f,
        )
        val expectedAspect = (1920f * 0.40f) / 1080f
        val surfaceAspect = 1080f / 2424f

        val cropExt = FramingBoundsMath.computeBaseHalfExtents(
            framing = cropped,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1920,
            logicalMediaHeight = 1080,
        )
        assertEquals(1.0f, cropExt.halfH, 0.001f)
        assertEquals(expectedAspect, cropExt.halfW, 0.001f)

        val bounds = FramingBoundsMath.computeOffsetBounds(
            framing = cropped,
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1920,
            logicalMediaHeight = 1080,
        )
        assertEquals(0f, bounds.maxOffsetY, 0.001f)
        assertEquals((expectedAspect - surfaceAspect) / surfaceAspect, bounds.maxOffsetX, 0.001f)

        // In FIT mode, the drawn quad must preserve exact cropped aspect ratio
        val fitExt = FramingBoundsMath.computeBaseHalfExtents(
            framing = cropped.copy(fitMode = FitMode.FIT),
            surfaceWidth = 1080,
            surfaceHeight = 2424,
            logicalMediaWidth = 1920,
            logicalMediaHeight = 1080,
        )
        assertEquals(surfaceAspect, fitExt.halfW, 0.001f)
        assertEquals(surfaceAspect / expectedAspect, fitExt.halfH, 0.001f)
        assertEquals(expectedAspect, fitExt.halfW / fitExt.halfH, 0.001f)
    }

    @Test
    fun quadCropRectMapsVisualMarginsAcrossVideoRotations() {
        val framing = FramingConfig(
            cropLeft = 0.10f,
            cropTop = 0.20f,
            cropRight = 0.30f,
            cropBottom = 0.05f,
        )

        val r0 = FramingBoundsMath.computeQuadCropRect(framing, 0)
        assertEquals(0.10f, r0.uMin, 0.0001f)
        assertEquals(0.05f, r0.vMin, 0.0001f)
        assertEquals(0.70f, r0.uMax, 0.0001f)
        assertEquals(0.80f, r0.vMax, 0.0001f)

        val r90 = FramingBoundsMath.computeQuadCropRect(framing, 90)
        assertEquals(0.20f, r90.uMin, 0.0001f)
        assertEquals(0.10f, r90.vMin, 0.0001f)
        assertEquals(0.95f, r90.uMax, 0.0001f)
        assertEquals(0.70f, r90.vMax, 0.0001f)

        val r180 = FramingBoundsMath.computeQuadCropRect(framing, 180)
        assertEquals(0.30f, r180.uMin, 0.0001f)
        assertEquals(0.20f, r180.vMin, 0.0001f)
        assertEquals(0.90f, r180.uMax, 0.0001f)
        assertEquals(0.95f, r180.vMax, 0.0001f)

        val r270 = FramingBoundsMath.computeQuadCropRect(framing, 270)
        assertEquals(0.05f, r270.uMin, 0.0001f)
        assertEquals(0.30f, r270.vMin, 0.0001f)
        assertEquals(0.80f, r270.uMax, 0.0001f)
        assertEquals(0.90f, r270.vMax, 0.0001f)
    }

    @Test
    fun mirrorFollowsTheScreenWhateverTheRotation() {
        val upright = FramingBoundsMath.toggleMirrorOnScreen(FramingConfig(), horizontal = true)
        assertTrue(upright.flipHorizontal)
        assertTrue(FramingBoundsMath.isMirroredOnScreen(upright, horizontal = true))

        val lying = FramingBoundsMath.toggleMirrorOnScreen(FramingConfig(rotationDegrees = 90f), horizontal = true)
        assertTrue(lying.flipVertical)
        assertTrue(FramingBoundsMath.isMirroredOnScreen(lying, horizontal = true))

        assertEquals(FramingConfig(), FramingBoundsMath.toggleMirrorOnScreen(upright, horizontal = true))
    }

    @Test
    fun fourQuarterTurnsComeBackToTheStart() {
        val first = FramingBoundsMath.rotateQuarterTurn(FramingConfig())
        assertEquals(90f, first.rotationDegrees, 0.001f)
        assertTrue(first.fitAfterRotation)
        val full = (1..3).fold(first) { framing, _ -> FramingBoundsMath.rotateQuarterTurn(framing) }
        assertEquals(FramingConfig(), full)
    }

    @Test
    fun framingSavedBeforeMirrorsExistedIsStillRead() {
        val json = Json { ignoreUnknownKeys = true }
        val framing = json.decodeFromString<FramingConfig>("""{"zoom":1.5,"offsetX":0.2}""")
        assertEquals(FramingConfig(zoom = 1.5f, offsetX = 0.2f), framing)
    }

    @Test
    fun `a solid backdrop saved while it was the default stays solid`() {
        val json = Json { encodeDefaults = true }
        val stored = json.encodeToString(FramingConfig(backdropMode = BackdropMode.SOLID_COLOR))
        assertEquals(BackdropMode.SOLID_COLOR, json.decodeFromString<FramingConfig>(stored).backdropMode)
        assertEquals(BackdropMode.AMBIENT_BLUR, FramingConfig().backdropMode)
    }

    @Test
    fun `copied settings keep the trimming of the video that receives them`() {
        val source = FramingConfig(zoom = 2f, cropTop = 0.1f, videoStartMs = 5_000L, videoEndMs = 9_000L)
        val own = FramingConfig(zoom = 0.5f, videoStartMs = 100L)
        assertEquals(
            FramingConfig(zoom = 2f, cropTop = 0.1f, videoStartMs = 100L),
            source.withTrimmingOf(own),
        )
    }
}
