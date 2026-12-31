// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.FramingConfig

/**
 * Any edit, even of the brightness alone, stores the whole framing of a photo, backdrop included. Photos edited
 * while plain black was the default therefore kept black bars, whatever was chosen later for their album.
 */
object BlackBackdropUpgrade {
    /** [framing] with the ambient blur instead of plain black, or null if its backdrop is anything else. */
    fun blurred(framing: FramingConfig): FramingConfig? {
        val isPlainBlack = framing.backdropMode == BackdropMode.SOLID_COLOR &&
            (framing.backdropColorArgb and 0xFFFFFFL) == 0L
        return if (isPlainBlack) framing.copy(backdropMode = BackdropMode.AMBIENT_BLUR) else null
    }
}
