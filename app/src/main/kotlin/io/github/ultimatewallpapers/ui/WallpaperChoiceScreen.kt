// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.LockScreenRotationMode
import io.github.ultimatewallpapers.ui.framing.MediaThumbnailBox

/** Chooses what one of the two screens of the phone shows. Everything applies at once. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun WallpaperChoiceScreen(
    target: WallpaperTarget,
    albums: List<AlbumSummary>,
    albumCovers: Map<Long, MediaItemEntity>,
    preview: ScreenPreview?,
    settings: AppSettings,
    isServiceRunning: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onFrame: () -> Unit,
    onFollowHomeChanged: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onUseAlbum: (Long) -> Unit,
    onCreateAlbum: () -> Unit,
    onRotationEnabledChanged: (Boolean) -> Unit,
    onIntervalSelected: (Int) -> Unit,
    onLockRotationModeSelected: (LockScreenRotationMode) -> Unit,
    onApplyLiveWallpaper: () -> Unit,
) {
    val isLock = target == WallpaperTarget.LOCK
    val followsHome = isLock && settings.lockScreenAlbumId == null
    val homeAlbum = albums.firstOrNull { it.isActive }
    val usedAlbum = if (isLock && !followsHome) albums.firstOrNull { it.id == settings.lockScreenAlbumId } else homeAlbum
    var showSourceSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
    ) {
        ScreenHeader(
            title = stringResource(if (isLock) R.string.album_use_on_lock else R.string.album_use_on_home),
            onBack = onBack,
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                PhonePreview(
                    preview = preview,
                    target = target,
                    contentDescription = stringResource(R.string.choice_frame),
                    onClick = { if (preview != null) onFrame() else showSourceSheet = true },
                    modifier = Modifier.width(112.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.choice_shown_now),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = usedAlbum?.name.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = onFrame,
                        enabled = preview != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.choice_frame))
                    }
                }
            }

            NotAppliedNotice(isServiceRunning = isServiceRunning, onApplyLiveWallpaper = onApplyLiveWallpaper)

            if (isLock) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .toggleable(value = followsHome, role = Role.Switch, onValueChange = onFollowHomeChanged)
                            .heightIn(min = 60.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.choice_same_as_home),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = followsHome, onCheckedChange = null)
                    }
                }
            }

            Button(
                onClick = { showSourceSheet = true },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(stringResource(R.string.choice_pick_photos))
            }

            SectionTitle(stringResource(R.string.choice_or_album))
        }

        LazyRow(
            modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.id }) { album ->
                AlbumTile(
                    name = album.name,
                    count = albumCountLabel(album),
                    isUsed = !followsHome && album.id == usedAlbum?.id,
                    onClick = { onUseAlbum(album.id) },
                ) {
                    val cover = albumCovers[album.id]
                    if (cover != null) {
                        MediaThumbnailBox(media = cover, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Default.Image, contentDescription = null)
                    }
                }
            }
            item {
                AlbumTile(
                    name = stringResource(R.string.choice_new_album),
                    count = "",
                    isUsed = false,
                    onClick = onCreateAlbum,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                }
            }
        }

        if (!followsHome) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionTitle(stringResource(R.string.choice_rotation_title))
                if (isLock) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            LockScreenRotationMode.FIXED to R.string.rotation_never,
                            LockScreenRotationMode.ON_LOCK to R.string.settings_lockscreen_rotation_on_lock,
                            LockScreenRotationMode.FOLLOW_TIMER to R.string.rotation_with_home,
                        ).forEach { (mode, labelRes) ->
                            FilterChip(
                                selected = settings.lockScreenRotationMode == mode,
                                onClick = { onLockRotationModeSelected(mode) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                } else {
                    HomeRotationChoice(settings, onRotationEnabledChanged, onIntervalSelected)
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showSourceSheet) {
        ModalBottomSheet(onDismissRequest = { showSourceSheet = false }) {
            SourceOption(Icons.Default.Folder, R.string.choice_source_folder, R.string.choice_source_folder_desc) {
                showSourceSheet = false
                onPickFolder()
            }
            SourceOption(Icons.Default.Image, R.string.choice_source_files, R.string.choice_source_files_desc) {
                showSourceSheet = false
                onPickFiles()
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SourceOption(
    icon: ImageVector,
    titleRes: Int,
    descriptionRes: Int,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(stringResource(titleRes)) },
        supportingContent = { Text(stringResource(descriptionRes)) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeRotationChoice(
    settings: AppSettings,
    onRotationEnabledChanged: (Boolean) -> Unit,
    onIntervalSelected: (Int) -> Unit,
) {
    val seconds = settings.timerIntervalSeconds
    val isPreset = seconds == ONE_HOUR_SECONDS || seconds == ONE_DAY_SECONDS
    var isCustomOpen by remember { mutableStateOf(false) }
    val isCustom = !settings.isTimerPaused && (isCustomOpen || !isPreset)

    fun choose(interval: Int) {
        isCustomOpen = false
        onIntervalSelected(interval)
        if (settings.isTimerPaused) onRotationEnabledChanged(true)
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = settings.isTimerPaused,
            onClick = {
                isCustomOpen = false
                onRotationEnabledChanged(false)
            },
            label = { Text(stringResource(R.string.rotation_never)) },
        )
        FilterChip(
            selected = !settings.isTimerPaused && !isCustom && seconds == ONE_HOUR_SECONDS,
            onClick = { choose(ONE_HOUR_SECONDS) },
            label = { Text(stringResource(R.string.rotation_hourly)) },
        )
        FilterChip(
            selected = !settings.isTimerPaused && !isCustom && seconds == ONE_DAY_SECONDS,
            onClick = { choose(ONE_DAY_SECONDS) },
            label = { Text(stringResource(R.string.rotation_daily)) },
        )
        FilterChip(
            selected = isCustom,
            onClick = {
                isCustomOpen = true
                if (settings.isTimerPaused) onRotationEnabledChanged(true)
            },
            label = {
                Text(
                    if (isCustom) {
                        stringResource(R.string.rotation_other_value, formatRotationDuration(seconds))
                    } else {
                        stringResource(R.string.rotation_other)
                    },
                )
            },
        )
    }
    if (isCustom) {
        CustomDurationPicker(
            seconds = seconds,
            onSecondsSelected = {
                isCustomOpen = true
                onIntervalSelected(it)
            },
        )
        if (seconds < 30) {
            Text(
                text = stringResource(R.string.timer_battery_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Text(
        text = stringResource(R.string.timer_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun AlbumTile(
    name: String,
    count: String,
    isUsed: Boolean,
    onClick: () -> Unit,
    picture: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .width(104.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(104.dp)
                .then(if (isUsed) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                .padding(if (isUsed) 6.dp else 0.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { picture() }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp),
        )
        Text(
            text = count,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            // Room at the bottom, or the rounded corner of the tile would cut the first digit
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        )
    }
}
