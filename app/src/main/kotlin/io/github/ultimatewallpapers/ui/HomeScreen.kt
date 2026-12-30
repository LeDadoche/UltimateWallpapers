// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.wallpaper.WallpaperRuntimeStatus
import kotlinx.coroutines.delay

/** What the phone shows at the moment, and the way to change it. */
@Composable
internal fun HomeScreen(
    homeAlbum: AlbumSummary?,
    lockAlbum: AlbumSummary?,
    homePreview: ScreenPreview?,
    lockPreview: ScreenPreview?,
    settings: AppSettings,
    status: WallpaperRuntimeStatus,
    onOpenSettings: () -> Unit,
    onCustomize: (WallpaperTarget) -> Unit,
    onChange: (WallpaperTarget) -> Unit,
    onApplyLiveWallpaper: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
    ) {
        ScreenHeader(title = stringResource(R.string.home_title), onBack = null) {
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.nav_settings))
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NotAppliedNotice(isServiceRunning = status.isServiceRunning, onApplyLiveWallpaper = onApplyLiveWallpaper)

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PhoneColumn(
                    target = WallpaperTarget.HOME,
                    preview = homePreview,
                    subtitle = homeAlbum?.let { "${it.name} · ${albumCountLabel(it)}" }.orEmpty(),
                    onCustomize = onCustomize,
                    onChange = onChange,
                )
                PhoneColumn(
                    target = WallpaperTarget.LOCK,
                    preview = lockPreview ?: homePreview,
                    subtitle = lockAlbum?.let { "${it.name} · ${albumCountLabel(it)}" }
                        ?: stringResource(R.string.album_use_on_same_as_home),
                    onCustomize = onCustomize,
                    onChange = onChange,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (status.isServiceRunning) {
                NextPhotoCard(settings = settings, status = status, onClick = { onChange(WallpaperTarget.HOME) })
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalIconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = stringResource(R.string.cd_previous))
                    }
                    FilledTonalButton(
                        onClick = onNext,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.home_next_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalIconButton(onClick = onTogglePause, modifier = Modifier.size(52.dp)) {
                        Icon(
                            if (status.isEffectivelyPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = stringResource(
                                if (status.isEffectivelyPaused) R.string.action_resume else R.string.action_pause,
                            ),
                        )
                    }
                }
            }
            TextButton(onClick = onOpenQueue, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Icon(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_view_queue))
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

/** Shown only while Android does not use the app on both screens. */
@Composable
internal fun NotAppliedNotice(isServiceRunning: Boolean, onApplyLiveWallpaper: () -> Unit) {
    val context = LocalContext.current
    var isPartlyApplied by remember { mutableStateOf(false) }
    // Refreshed on resume, i.e. also when coming back from the Android wallpaper picker
    LifecycleResumeEffect(context) {
        isPartlyApplied = isLiveWallpaperOnOneScreenOnly(context)
        onPauseOrDispose {}
    }
    if (isServiceRunning && !isPartlyApplied) return

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(
                    if (isServiceRunning) R.string.wallpaper_partly_applied else R.string.home_not_applied,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onApplyLiveWallpaper, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_set_live_wallpaper))
            }
        }
    }
}

@Composable
private fun RowScope.PhoneColumn(
    target: WallpaperTarget,
    preview: ScreenPreview?,
    subtitle: String,
    onCustomize: (WallpaperTarget) -> Unit,
    onChange: (WallpaperTarget) -> Unit,
) {
    val title = stringResource(if (target == WallpaperTarget.HOME) R.string.home_phone_home else R.string.home_phone_lock)
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PhonePreview(
            preview = preview,
            target = target,
            contentDescription = stringResource(if (preview != null) R.string.choice_frame else R.string.home_change),
            onClick = { if (preview != null) onCustomize(target) else onChange(target) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Button(
            onClick = { onCustomize(target) },
            enabled = preview != null,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.choice_frame), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(
            onClick = { onChange(target) },
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.home_change), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NextPhotoCard(settings: AppSettings, status: WallpaperRuntimeStatus, onClick: () -> Unit) {
    val isPaused = settings.isTimerPaused || status.isEffectivelyPaused
    val remainingMs by produceState(status.slotDurationMs - status.elapsedInSlotMs, status, isPaused) {
        while (true) {
            val sinceRead = if (status.elapsedReadAtMs == 0L || !status.isDeviceUnlocked) {
                0L
            } else {
                SystemClock.elapsedRealtime() - status.elapsedReadAtMs
            }
            value = status.slotDurationMs - status.elapsedInSlotMs - sinceRead
            delay(1_000L)
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                val remainingSeconds = (remainingMs / 1_000L).toInt()
                Text(
                    text = when {
                        isPaused -> stringResource(R.string.home_rotation_paused)
                        remainingSeconds <= 0 -> stringResource(R.string.home_next_on_return)
                        else -> stringResource(
                            R.string.home_next_in,
                            // Beyond a minute, the seconds would only distract
                            formatRotationDuration(
                                if (remainingSeconds < 60) remainingSeconds else (remainingSeconds + 59) / 60 * 60,
                            ),
                        )
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(
                        R.string.home_rotation_summary,
                        if (isPaused) {
                            stringResource(R.string.rotation_never_summary)
                        } else {
                            formatRotationFrequency(settings.timerIntervalSeconds)
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}
