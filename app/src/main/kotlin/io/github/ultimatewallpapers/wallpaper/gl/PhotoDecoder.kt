// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decodes static images (JPG, PNG, HEIC/HEIF, AVIF) off-screen via ImageDecoder,
 * handling EXIF orientation natively and capping dimensions to avoid GPU memory bloat.
 */
object PhotoDecoder {
    private const val MAX_TEXTURE_DIM = 4096

    suspend fun decodeForTexture(
        context: Context,
        uri: Uri,
        surfaceWidth: Int,
        surfaceHeight: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val targetMax = (max(surfaceWidth, surfaceHeight).coerceAtLeast(1080) * 2)
                .coerceAtMost(MAX_TEXTURE_DIM)

            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                // GLUtils.texImage2D requires a software-backed Bitmap
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false

                val srcW = info.size.width
                val srcH = info.size.height
                val maxSrc = max(srcW, srcH)
                if (maxSrc > targetMax && srcW > 0 && srcH > 0) {
                    val scale = targetMax.toFloat() / maxSrc.toFloat()
                    val dstW = max(1, (srcW * scale).roundToInt())
                    val dstH = max(1, (srcH * scale).roundToInt())
                    decoder.setTargetSize(min(dstW, MAX_TEXTURE_DIM), min(dstH, MAX_TEXTURE_DIM))
                }
            }
        }.getOrNull()
    }
}
