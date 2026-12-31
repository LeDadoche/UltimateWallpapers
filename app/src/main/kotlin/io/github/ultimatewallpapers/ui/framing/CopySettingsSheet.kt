// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import java.text.NumberFormat

/**
 * Reuses all the settings of a photo: taken from another one, or given to several.
 * Opens on the folder of the current photo; the whole album stays one tap away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CopySettingsSheet(
    media: List<MediaItemEntity>,
    currentMediaId: Long,
    previousMediaId: Long?,
    onDismiss: () -> Unit,
    onCopyFrom: (MediaItemEntity) -> Unit,
    onCopyTo: (Set<Long>) -> Unit,
) {
    val folder = remember(currentMediaId) {
        media.firstOrNull { it.id == currentMediaId }?.let { MediaFolder.of(it.documentUri) }
    }
    // Numbered by their place in the album, whatever is shown
    val album = remember(media) { media.withIndex().toList() }
    val folderMedia = remember(album, folder) {
        album.filter { folder != null && MediaFolder.of(it.value.documentUri).key == folder.key }
    }
    // Pointless when the album is a single folder, or when the photo is alone in its own
    val canChooseFolder = folderMedia.size in 2 until album.size
    var isFolderOnly by remember { mutableStateOf(true) }
    val shown = if (canChooseFolder && isFolderOnly) folderMedia else album
    // The photo edited just before, or else the one before it
    val suggestedId = remember(shown, currentMediaId) {
        shown.firstOrNull { it.value.id == previousMediaId && it.value.id != currentMediaId }?.value?.id
            ?: shown.getOrNull(shown.indexOfFirst { it.value.id == currentMediaId } - 1)?.value?.id
    }
    var isGiving by remember { mutableStateOf(false) }
    var pickedSourceId by remember { mutableStateOf<Long?>(null) }
    // Never take the settings of a photo that is not in sight
    val sourceId = pickedSourceId?.takeIf { id -> shown.any { it.value.id == id } } ?: suggestedId
    var receiverIds by remember { mutableStateOf(emptySet<Long>()) }
    val gridState = key(shown === folderMedia) {
        rememberLazyGridState(
            initialFirstVisibleItemIndex = shown.indexOfFirst { it.value.id == suggestedId }.coerceAtLeast(0),
        )
    }
    val numbers = remember { NumberFormat.getIntegerInstance() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight(0.8f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.copy_settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(R.string.copy_settings_from, R.string.copy_settings_to).forEachIndexed { index, labelRes ->
                    SegmentedButton(
                        selected = isGiving == (index == 1),
                        onClick = { isGiving = index == 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                        label = { Text(stringResource(labelRes), maxLines = 1) },
                    )
                }
            }
            Text(
                text = stringResource(if (isGiving) R.string.copy_settings_to_hint else R.string.copy_settings_from_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (canChooseFolder) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val folderName = folder?.encodedName?.let(Uri::decode)
                    FilterChip(
                        selected = isFolderOnly,
                        onClick = { isFolderOnly = true },
                        label = {
                            Text(
                                text = if (folderName != null) {
                                    stringResource(R.string.copy_settings_folder, folderName)
                                } else {
                                    stringResource(R.string.copy_settings_same_folder)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                    FilterChip(
                        selected = !isFolderOnly,
                        onClick = { isFolderOnly = false },
                        label = { Text(stringResource(R.string.copy_settings_whole_album), maxLines = 1) },
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(shown, key = { it.value.id }) { (index, item) ->
                    val isCurrent = item.id == currentMediaId
                    val isSelected = if (isGiving) item.id in receiverIds else item.id == sourceId
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        modifier = Modifier
                            .clip(shape)
                            .selectable(selected = isSelected, enabled = !isCurrent) {
                                if (isGiving) {
                                    receiverIds = if (isSelected) receiverIds - item.id else receiverIds + item.id
                                } else {
                                    pickedSourceId = item.id
                                }
                            }
                            .then(
                                if (isSelected) {
                                    Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(6.dp)
                            .alpha(if (isCurrent) 0.45f else 1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(modifier = Modifier.aspectRatio(0.8f)) {
                            MediaThumbnailBox(media = item, modifier = Modifier.fillMaxSize())
                            if (item.framingOverrideJson != null || item.filterOverrideJson != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Tune,
                                        contentDescription = stringResource(R.string.media_badge_custom),
                                        modifier = Modifier
                                            .padding(3.dp)
                                            .size(14.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = when (item.id) {
                                currentMediaId -> stringResource(R.string.copy_settings_this_one)
                                suggestedId -> stringResource(R.string.copy_settings_previous)
                                else -> numbers.format(index + 1)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
            Button(
                onClick = {
                    if (isGiving) {
                        onCopyTo(receiverIds)
                    } else {
                        media.firstOrNull { it.id == sourceId }?.let(onCopyFrom)
                    }
                },
                enabled = if (isGiving) receiverIds.isNotEmpty() else sourceId != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp),
            ) {
                Text(
                    if (isGiving) {
                        pluralStringResource(R.plurals.copy_settings_apply_to, receiverIds.size, receiverIds.size)
                    } else {
                        stringResource(R.string.copy_settings_take)
                    },
                )
            }
        }
    }
}
