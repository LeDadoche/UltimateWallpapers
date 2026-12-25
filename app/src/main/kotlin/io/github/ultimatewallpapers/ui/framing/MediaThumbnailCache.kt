// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Point
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Lightweight, 100% offline in-memory LRU thumbnail loader for SAF photos and videos.
 * Uses a bounded IO parallelism of 3 so scrolling through 3,700+ media stays at 120 Hz.
 */
object MediaThumbnailCache {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(3)

    private val smallCache = LruCache<Long, ImageBitmap>(140)
    private val largeCache = LruCache<Long, ImageBitmap>(12)

    fun getCachedSmall(mediaId: Long): ImageBitmap? = smallCache.get(mediaId)

    suspend fun loadSmall(context: Context, media: MediaItemEntity): ImageBitmap? {
        smallCache.get(media.id)?.let { return it }
        return withContext(decodeDispatcher) {
            smallCache.get(media.id)?.let { return@withContext it }
            val bmp = decodeThumbnail(context.applicationContext, media, targetSizePx = 160)
                ?: return@withContext null
            val imageBitmap = bmp.asImageBitmap()
            smallCache.put(media.id, imageBitmap)
            imageBitmap
        }
    }

    suspend fun loadLarge(context: Context, media: MediaItemEntity): ImageBitmap? {
        largeCache.get(media.id)?.let { return it }
        return withContext(decodeDispatcher) {
            largeCache.get(media.id)?.let { return@withContext it }
            val bmp = decodeThumbnail(context.applicationContext, media, targetSizePx = 720)
                ?: return@withContext null
            val imageBitmap = bmp.asImageBitmap()
            largeCache.put(media.id, imageBitmap)
            imageBitmap
        }
    }

    private fun decodeThumbnail(
        context: Context,
        media: MediaItemEntity,
        targetSizePx: Int,
    ): Bitmap? {
        val uri = Uri.parse(media.documentUri)

        // Fast path: native SAF provider thumbnail (fast & cached by MediaProvider)
        if (targetSizePx <= 256) {
            runCatching {
                DocumentsContract.getDocumentThumbnail(
                    context.contentResolver,
                    uri,
                    Point(targetSizePx, targetSizePx),
                    null,
                )
            }.getOrNull()?.let { return it }
        }

        return when (media.mediaType) {
            MediaType.PHOTO -> decodePhotoThumb(context, uri, targetSizePx)
            MediaType.VIDEO -> decodeVideoThumb(context, uri, targetSizePx)
        }
    }

    private fun decodePhotoThumb(context: Context, uri: Uri, targetSizePx: Int): Bitmap? {
        return runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val maxDim = max(w, h)
                if (maxDim > targetSizePx && w > 0 && h > 0) {
                    val scale = targetSizePx.toFloat() / maxDim.toFloat()
                    decoder.setTargetSize(
                        max(1, (w * scale).roundToInt()),
                        max(1, (h * scale).roundToInt()),
                    )
                }
            }
        }.getOrNull()
    }

    private fun decodeVideoThumb(context: Context, uri: Uri, targetSizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getScaledFrameAtTime(
                -1L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetSizePx,
                targetSizePx,
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
