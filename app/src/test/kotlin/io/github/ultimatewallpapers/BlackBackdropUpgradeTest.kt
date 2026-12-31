// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.repository.BlackBackdropUpgrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlackBackdropUpgradeTest {
    @Test
    fun `plain black becomes blurred and everything else is kept`() {
        val edited = FramingConfig(
            fitMode = FitMode.FIT,
            zoom = 0.8f,
            offsetY = 0.2f,
            cropTop = 0.1f,
            backdropMode = BackdropMode.SOLID_COLOR,
        )
        assertEquals(edited.copy(backdropMode = BackdropMode.AMBIENT_BLUR), BlackBackdropUpgrade.blurred(edited))
    }

    @Test
    fun `a chosen color stays`() {
        val white = FramingConfig(backdropMode = BackdropMode.SOLID_COLOR, backdropColorArgb = 0xFFFFFFFFL)
        assertNull(BlackBackdropUpgrade.blurred(white))
    }

    @Test
    fun `a blurred backdrop is left alone`() {
        assertNull(BlackBackdropUpgrade.blurred(FramingConfig(backdropMode = BackdropMode.AMBIENT_BLUR)))
    }
}
