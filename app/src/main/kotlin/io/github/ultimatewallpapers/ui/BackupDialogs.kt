// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.backup.BackupDocument
import io.github.ultimatewallpapers.data.backup.BackupImportMode
import io.github.ultimatewallpapers.data.backup.BackupKind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupImportConfirmDialog(
    document: BackupDocument,
    onDismiss: () -> Unit,
    onConfirm: (importSettings: Boolean, importAlbums: Boolean, mode: BackupImportMode) -> Unit,
) {
    val hasSettings = document.settings != null
    val hasAlbums = document.albums.isNotEmpty()
    val totalSources = remember(document) { document.albums.sumOf { it.sources.size } }
    val totalOverrides = remember(document) { document.albums.sumOf { it.mediaOverrides.size } }
    val datePattern = stringResource(R.string.backup_date_pattern)
    val unknownDate = stringResource(R.string.backup_date_unknown)
    val dateLabel = remember(document.exportedAtEpochMs, datePattern, unknownDate) {
        if (document.exportedAtEpochMs > 0L) {
            SimpleDateFormat(datePattern, Locale.getDefault()).format(Date(document.exportedAtEpochMs))
        } else {
            unknownDate
        }
    }

    var importSettings by remember(document) { mutableStateOf(hasSettings) }
    var importAlbums by remember(document) { mutableStateOf(hasAlbums) }
    var mode by remember(document) {
        mutableStateOf(
            if (document.kind == BackupKind.ALBUM) BackupImportMode.COPY else BackupImportMode.MERGE
        )
    }

    val kindLabel = stringResource(
        if (document.kind == BackupKind.ALBUM) {
            R.string.backup_kind_album
        } else {
            R.string.backup_kind_full
        },
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_import_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (document.appVersion.isNotBlank()) {
                        stringResource(
                            R.string.backup_meta_line_versioned,
                            kindLabel,
                            dateLabel,
                            document.appVersion,
                        )
                    } else {
                        stringResource(R.string.backup_meta_line, kindLabel, dateLabel)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val summaryText = buildList {
                        if (hasSettings) add(stringResource(R.string.backup_summary_settings))
                        if (hasAlbums) {
                            add(
                                stringResource(
                                    R.string.backup_summary_albums,
                                    document.albums.size,
                                    totalSources,
                                ),
                            )
                            add(stringResource(R.string.backup_summary_overrides, totalOverrides))
                        }
                    }.joinToString("\n")
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                )

                if (hasSettings) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = importSettings,
                                role = Role.Checkbox,
                                onValueChange = { importSettings = it },
                            )
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Checkbox(checked = importSettings, onCheckedChange = null)
                        Text(
                            text = stringResource(R.string.backup_restore_settings),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                if (hasAlbums) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = importAlbums,
                                role = Role.Checkbox,
                                onValueChange = { importAlbums = it },
                            )
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Checkbox(checked = importAlbums, onCheckedChange = null)
                        Text(
                            text = stringResource(R.string.backup_import_albums),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    if (importAlbums) {
                        Column(
                            modifier = Modifier.padding(start = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ImportModeOption(
                                selected = mode == BackupImportMode.MERGE,
                                title = stringResource(R.string.backup_mode_merge_title),
                                subtitle = stringResource(R.string.backup_mode_merge_subtitle),
                                onClick = { mode = BackupImportMode.MERGE },
                            )
                            ImportModeOption(
                                selected = mode == BackupImportMode.COPY,
                                title = stringResource(R.string.backup_mode_copy_title),
                                subtitle = stringResource(R.string.backup_mode_copy_subtitle),
                                onClick = { mode = BackupImportMode.COPY },
                            )
                            if (document.kind == BackupKind.FULL) {
                                ImportModeOption(
                                    selected = mode == BackupImportMode.REPLACE_ALL,
                                    title = stringResource(R.string.backup_mode_replace_title),
                                    subtitle = stringResource(R.string.backup_mode_replace_subtitle),
                                    onClick = { mode = BackupImportMode.REPLACE_ALL },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(importSettings, importAlbums, mode) },
                enabled = (importSettings && hasSettings) || (importAlbums && hasAlbums),
            ) {
                Text(stringResource(R.string.action_import))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ImportModeOption(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun BackupFeedbackDialog(
    state: BackupFeedbackDialogState,
    onDismiss: () -> Unit,
    onGoToAlbums: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(state.title) },
        text = { Text(state.message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (state.showGoToAlbumsAction) {
                Button(
                    onClick = {
                        onDismiss()
                        onGoToAlbums()
                    },
                ) {
                    Text(stringResource(R.string.action_view_albums))
                }
            } else {
                Button(onClick = onDismiss) {
                    Text(stringResource(R.string.action_ok))
                }
            }
        },
        dismissButton = if (state.showGoToAlbumsAction) {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            }
        } else {
            null
        },
    )
}
