// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.repository.QueueSnapshot
import io.github.ultimatewallpapers.data.repository.QueueWindowItem
import io.github.ultimatewallpapers.ui.framing.LivePeekOverlay
import io.github.ultimatewallpapers.ui.framing.MediaThumbnailBox
import io.github.ultimatewallpapers.ui.framing.holdToPeekGesture

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    snapshot: QueueSnapshot?,
    onDismiss: () -> Unit,
    onJumpToPosition: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReshuffleUpcoming: () -> Unit,
) {
    var peekingMedia by remember { mutableStateOf<MediaItemEntity?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 650.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.queue_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val progressText = if (snapshot != null && snapshot.totalCount > 0) {
                            stringResource(
                                R.string.queue_position_summary,
                                snapshot.currentPosition + 1,
                                snapshot.totalCount,
                            )
                        } else {
                            stringResource(R.string.queue_empty_subtitle)
                        }
                        Text(
                            text = progressText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onReshuffleUpcoming,
                        enabled = snapshot != null && snapshot.totalCount > 2,
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.queue_reshuffle), maxLines = 1, softWrap = false)
                    }
                }

                Text(
                    text = stringResource(R.string.queue_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (snapshot == null || snapshot.totalCount == 0) {
                    Text(
                        text = stringResource(R.string.queue_empty_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (snapshot.previousItems.isNotEmpty()) {
                            item {
                                Text(
                                    text = stringResource(
                                        R.string.queue_previous_section,
                                        snapshot.previousItems.size,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                                )
                            }
                            items(snapshot.previousItems, key = { "prev_${it.position}_${it.media.id}" }) { item ->
                                QueueRow(
                                    item = item,
                                    totalCount = snapshot.totalCount,
                                    isPrevious = true,
                                    onTap = { onJumpToPosition(item.position) },
                                    onPeekStart = { peekingMedia = item.media },
                                    onPeekEnd = {
                                        if (peekingMedia?.id == item.media.id) peekingMedia = null
                                    },
                                )
                            }
                        }

                        snapshot.currentItem?.let { current ->
                            item {
                                Text(
                                    text = stringResource(R.string.queue_current_section),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
                                )
                            }
                            item(key = "cur_${current.position}_${current.media.id}") {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 60.dp)
                                            .holdToPeekGesture(
                                                key = "cur_peek_${current.media.id}",
                                                onTap = {},
                                                onPeekStart = { peekingMedia = current.media },
                                                onPeekEnd = {
                                                    if (peekingMedia?.id == current.media.id) peekingMedia = null
                                                },
                                            )
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        MediaThumbnailBox(media = current.media, modifier = Modifier.size(48.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = current.media.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val type = stringResource(
                                                if (current.media.mediaType == MediaType.VIDEO) {
                                                    R.string.media_type_video
                                                } else {
                                                    R.string.media_type_photo
                                                },
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.queue_item_meta_current,
                                                    current.position + 1,
                                                    type,
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                        IconButton(
                                            onClick = onPrevious,
                                            enabled = snapshot.currentPosition > 0,
                                            colors = IconButtonDefaults.iconButtonColors(
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            ),
                                        ) {
                                            Icon(
                                                Icons.Default.SkipPrevious,
                                                contentDescription = stringResource(R.string.cd_previous),
                                            )
                                        }
                                        IconButton(
                                            onClick = onNext,
                                            colors = IconButtonDefaults.iconButtonColors(
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            ),
                                        ) {
                                            Icon(
                                                Icons.Default.SkipNext,
                                                contentDescription = stringResource(R.string.cd_next),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (snapshot.upcomingItems.isNotEmpty()) {
                            item {
                                val remaining = snapshot.totalCount - snapshot.currentPosition - 1
                                Text(
                                    text = stringResource(R.string.queue_upcoming_section, remaining),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
                                )
                            }
                            items(snapshot.upcomingItems, key = { "next_${it.position}_${it.media.id}" }) { item ->
                                QueueRow(
                                    item = item,
                                    totalCount = snapshot.totalCount,
                                    isPrevious = false,
                                    onTap = { onJumpToPosition(item.position) },
                                    onPeekStart = { peekingMedia = item.media },
                                    onPeekEnd = {
                                        if (peekingMedia?.id == item.media.id) peekingMedia = null
                                    },
                                )
                            }
                        }

                        item { Spacer(modifier = Modifier.height(20.dp)) }
                    }
                }
            }

            peekingMedia?.let { peek ->
                LivePeekOverlay(media = peek)
            }
        }
    }
}

@Composable
private fun QueueRow(
    item: QueueWindowItem,
    totalCount: Int,
    isPrevious: Boolean,
    onTap: () -> Unit,
    onPeekStart: () -> Unit,
    onPeekEnd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .holdToPeekGesture(
                key = "q_${item.position}_${item.media.id}",
                onTap = onTap,
                onPeekStart = onPeekStart,
                onPeekEnd = onPeekEnd,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnailBox(media = item.media, modifier = Modifier.size(44.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.media.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isPrevious) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val type = stringResource(
                if (item.media.mediaType == MediaType.VIDEO) {
                    R.string.media_type_video
                } else {
                    R.string.media_type_photo
                },
            )
            Text(
                text = stringResource(R.string.queue_item_meta, item.position + 1, totalCount, type),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Default.PlayArrow,
            contentDescription = stringResource(R.string.cd_show_wallpaper),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
