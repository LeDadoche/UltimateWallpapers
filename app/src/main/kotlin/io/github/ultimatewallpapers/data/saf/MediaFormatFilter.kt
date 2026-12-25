// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.saf

import io.github.ultimatewallpapers.data.model.MediaType

/**
 * Supported media formats per specification:
 * - Static images: JPG/JPEG, PNG, HEIC/HEIF, AVIF (GIF and WebP intentionally excluded).
 * - Videos: MP4/M4V, MKV, WEBM.
 */
object MediaFormatFilter {
    private val PHOTO_EXTENSIONS = setOf("jpg", "jpeg", "png", "heic", "heif", "avif")
    private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mkv", "webm")
    private val EXCLUDED_EXTENSIONS = setOf("gif", "webp")

    private val PHOTO_MIMES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/heic",
        "image/heif",
        "image/avif",
    )

    private val VIDEO_MIMES = setOf(
        "video/mp4",
        "video/x-matroska",
        "video/webm",
    )

    private val EXCLUDED_MIMES = setOf(
        "image/gif",
        "image/webp",
    )

    fun classify(displayName: String?, mimeType: String?): MediaType? {
        val lowerMime = mimeType?.lowercase()?.trim()
        val ext = displayName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()

        if (lowerMime in EXCLUDED_MIMES || ext in EXCLUDED_EXTENSIONS) {
            return null
        }

        if (lowerMime in PHOTO_MIMES) return MediaType.PHOTO
        if (lowerMime in VIDEO_MIMES) return MediaType.VIDEO

        return when (ext) {
            in PHOTO_EXTENSIONS -> MediaType.PHOTO
            in VIDEO_EXTENSIONS -> MediaType.VIDEO
            else -> null
        }
    }
}
