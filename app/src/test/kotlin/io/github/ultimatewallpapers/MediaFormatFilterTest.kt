// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.saf.MediaFormatFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaFormatFilterTest {
    @Test
    fun acceptsSupportedPhotoFormats() {
        assertEquals(MediaType.PHOTO, MediaFormatFilter.classify("sunset.jpg", "image/jpeg"))
        assertEquals(MediaType.PHOTO, MediaFormatFilter.classify("IMG_001.JPEG", null))
        assertEquals(MediaType.PHOTO, MediaFormatFilter.classify("wall.png", "image/png"))
        assertEquals(MediaType.PHOTO, MediaFormatFilter.classify("pixel.heic", "image/heic"))
        assertEquals(MediaType.PHOTO, MediaFormatFilter.classify("photo.heif", "image/heif"))
        assertEquals(MediaType.PHOTO, MediaFormatFilter.classify("hdr.avif", "image/avif"))
    }

    @Test
    fun rejectsGifAndWebpExplicitly() {
        assertNull(MediaFormatFilter.classify("anim.gif", "image/gif"))
        assertNull(MediaFormatFilter.classify("anim.gif", null))
        assertNull(MediaFormatFilter.classify("pic.webp", "image/webp"))
        assertNull(MediaFormatFilter.classify("pic.WEBP", "application/octet-stream"))
    }

    @Test
    fun acceptsSupportedVideoFormats() {
        assertEquals(MediaType.VIDEO, MediaFormatFilter.classify("clip.mp4", "video/mp4"))
        assertEquals(MediaType.VIDEO, MediaFormatFilter.classify("movie.mkv", "video/x-matroska"))
        assertEquals(MediaType.VIDEO, MediaFormatFilter.classify("loop.webm", "video/webm"))
    }
}
