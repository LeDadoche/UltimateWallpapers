// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.media3.common.util.UnstableApi
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.wallpaper.video.WallpaperVideoPlayer
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.hypot

/**
 * Custom gesture modifier for Instagram/Peek-and-Pop interaction inside scrollable lists:
 * - Quick tap (< 280 ms, within touchSlop) -> onTap()
 * - Vertical drag -> passes through cleanly to LazyColumn scroll
 * - Press & hold (>= 280 ms without dragging) -> onPeekStart(), tracks finger continuously,
 *   and immediately invokes onPeekEnd() the instant the finger is released.
 */
fun Modifier.holdToPeekGesture(
    key: Any?,
    onTap: () -> Unit,
    onPeekStart: () -> Unit,
    onPeekEnd: () -> Unit,
): Modifier = composed {
    val latestTap by rememberUpdatedState(onTap)
    val latestPeekStart by rememberUpdatedState(onPeekStart)
    val latestPeekEnd by rememberUpdatedState(onPeekEnd)

    pointerInput(key) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val downPos = down.position
            var cancelledByDrag = false
            var liftedEarly = false

            withTimeoutOrNull(280L) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null) {
                        cancelledByDrag = true
                        break
                    }
                    if (change.isConsumed || hypot(change.position.x - downPos.x, change.position.y - downPos.y) > touchSlop) {
                        cancelledByDrag = true
                        break
                    }
                    if (!change.pressed) {
                        liftedEarly = true
                        break
                    }
                }
            }

            if (cancelledByDrag) {
                return@awaitEachGesture
            }

            if (liftedEarly) {
                latestTap()
                return@awaitEachGesture
            }

            // Finger held stationary for >= 280 ms -> open Peek overlay until finger releases
            latestPeekStart()
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) {
                        break
                    }
                }
            } finally {
                latestPeekEnd()
            }
        }
    }
}

@Composable
fun MediaThumbnailBox(
    media: MediaItemEntity,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var thumb by remember(media.id) { mutableStateOf(MediaThumbnailCache.getCachedSmall(media.id)) }

    LaunchedEffect(media.id) {
        if (thumb == null) {
            thumb = MediaThumbnailCache.loadSmall(context, media)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val currentThumb = thumb
        if (currentThumb != null) {
            Image(
                bitmap = currentThumb,
                contentDescription = media.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = if (media.mediaType == MediaType.VIDEO) Icons.Default.Movie else Icons.Default.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }

        if (media.mediaType == MediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(2.dp),
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.media_type_video),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

private val FullscreenPopupPositionProvider = object : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

/**
 * Full-screen non-focusable Popup Peek overlay rendered over the entire window (even over a
 * half-expanded ModalBottomSheet) without stealing touch focus or cancelling the ongoing
 * pointerInput stream of holdToPeekGesture.
 * - Photos show a crisp high-res image.
 * - Videos start playing immediately (muted) while the finger is held down, and stop on release.
 */
@OptIn(UnstableApi::class)
@Composable
fun LivePeekOverlay(
    media: MediaItemEntity,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext

    Popup(
        popupPositionProvider = FullscreenPopupPositionProvider,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            clippingEnabled = false,
        ),
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = media.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (media.mediaType == MediaType.VIDEO) {
                                    R.string.media_peek_video_label
                                } else {
                                    R.string.media_type_photo
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 440.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (media.mediaType) {
                            MediaType.PHOTO -> {
                                var largeThumb by remember(media.id) { mutableStateOf<ImageBitmap?>(null) }
                                var loading by remember(media.id) { mutableStateOf(true) }
                                LaunchedEffect(media.id) {
                                    loading = true
                                    largeThumb = MediaThumbnailCache.loadLarge(appContext, media)
                                    loading = false
                                }
                                when {
                                    loading -> CircularProgressIndicator()
                                    largeThumb != null -> Image(
                                        bitmap = largeThumb!!,
                                        contentDescription = media.displayName,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    else -> Text(stringResource(R.string.media_peek_unavailable), color = Color.White)
                                }
                            }

                            MediaType.VIDEO -> {
                                PeekLiveVideoPlayer(media = media)
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.media_peek_release_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PeekLiveVideoPlayer(media: MediaItemEntity) {
    val appContext = LocalContext.current.applicationContext
    var videoAspect by remember(media.id) { mutableFloatStateOf(9f / 16f) }
    var surfaceReady by remember(media.id) { mutableStateOf(false) }

    val holder = remember(media.id) {
        val player = WallpaperVideoPlayer(
            context = appContext,
            onVideoSizeChanged = { w, h, rot ->
                val swapped = (rot % 180) != 0
                val lw = (if (swapped) h else w).coerceAtLeast(1).toFloat()
                val lh = (if (swapped) w else h).coerceAtLeast(1).toFloat()
                videoAspect = (lw / lh).coerceIn(0.35f, 2.5f)
            },
            onVideoFinishedNaturally = {},
            onVideoError = {},
        )
        PeekVideoHolder(player = player)
    }

    DisposableEffect(holder) {
        onDispose {
            holder.player.release()
            holder.surface?.release()
            holder.surface = null
        }
    }

    LaunchedEffect(media.id, surfaceReady) {
        if (surfaceReady) {
            holder.player.loadAndPlay(
                uri = Uri.parse(media.documentUri),
                startPositionMs = 0L,
                shouldPlayImmediately = true,
            )
        }
    }

    AndroidView(
        modifier = Modifier
            .heightIn(max = 420.dp)
            .aspectRatio(videoAspect, matchHeightConstraintsFirst = true),
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        holder.surface?.release()
                        val surf = Surface(st)
                        holder.surface = surf
                        holder.player.attachSurface(surf)
                        surfaceReady = true
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        surfaceReady = false
                        holder.player.detachSurface()
                        holder.surface?.release()
                        holder.surface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
    )
}

@OptIn(UnstableApi::class)
private class PeekVideoHolder(
    val player: WallpaperVideoPlayer,
    var surface: Surface? = null,
)

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPickerBottomSheet(
    title: String,
    mediaList: List<MediaItemEntity>,
    selectedMediaId: Long?,
    onDismiss: () -> Unit,
    onPick: (MediaItemEntity) -> Unit,
    onToggleFavorite: (Long) -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Photos, 2=Videos, 3=Customized, 4=Favorites
    var peekingItem by remember { mutableStateOf<MediaItemEntity?>(null) }

    val filtered = remember(mediaList, query, filterMode) {
        val q = query.trim().lowercase(Locale.ROOT)
        mediaList.filter { item ->
            val matchesFilter = when (filterMode) {
                1 -> item.mediaType == MediaType.PHOTO
                2 -> item.mediaType == MediaType.VIDEO
                3 -> item.framingOverrideJson != null || item.filterOverrideJson != null
                4 -> item.isFavorite
                else -> true
            }
            val matchesQuery = q.isEmpty() || item.displayName.lowercase(Locale.ROOT).contains(q)
            matchesFilter && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 640.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.media_picker_title_with_count, title, filtered.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.media_picker_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.media_picker_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                val filterOptions = listOf(
                    0 to R.string.media_filter_all,
                    4 to R.string.media_filter_favorites,
                    1 to R.string.media_filter_photos,
                    2 to R.string.media_filter_videos,
                    3 to R.string.media_filter_custom,
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filterOptions, key = { it.first }) { (mode, labelRes) ->
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val isSelected = item.id == selectedMediaId
                        val isCustom = item.framingOverrideJson != null || item.filterOverrideJson != null
                        val rowTitleColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val rowSubtitleColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLow
                                )
                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .holdToPeekGesture(
                                        key = item.id,
                                        onTap = { onPick(item) },
                                        onPeekStart = { peekingItem = item },
                                        onPeekEnd = {
                                            if (peekingItem?.id == item.id) {
                                                peekingItem = null
                                            }
                                        },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MediaThumbnailBox(media = item, modifier = Modifier.size(48.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = rowTitleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(
                                            if (item.mediaType == MediaType.VIDEO) {
                                                R.string.media_type_video
                                            } else {
                                                R.string.media_type_photo
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = rowSubtitleColor,
                                    )
                                }
                                if (isCustom) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.media_badge_custom),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onToggleFavorite(item.id) },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = stringResource(
                                        if (item.isFavorite) R.string.cd_remove_favorite else R.string.cd_add_favorite,
                                    ),
                                    tint = if (item.isFavorite) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // In-sheet Peek overlay: opens on hold, plays video live, disappears immediately on finger lift
            peekingItem?.let { currentPeek ->
                LivePeekOverlay(media = currentPeek)
            }
        }
    }
}
