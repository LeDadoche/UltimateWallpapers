// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.wallpaper.gl.FramingBoundsMath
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
}
