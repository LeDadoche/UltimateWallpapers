// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R

internal const val ONE_HOUR_SECONDS = 3_600
internal const val ONE_DAY_SECONDS = 86_400

internal enum class TimerUnit(
    val labelRes: Int,
    val min: Int,
    val max: Int,
    val defaultValue: Int,
    val secondsPerUnit: Int,
) {
    SECONDS(R.string.timer_unit_seconds, 15, 59, 30, 1),
    MINUTES(R.string.timer_unit_minutes, 1, 59, 1, 60),
    HOURS(R.string.timer_unit_hours, 1, 24, 1, ONE_HOUR_SECONDS);

    fun toSeconds(value: Int): Int = value.coerceIn(min, max) * secondsPerUnit
}

internal fun rotationUnitAndValue(totalSeconds: Int): Pair<TimerUnit, Int> = when {
    totalSeconds < 60 -> TimerUnit.SECONDS to totalSeconds.coerceIn(15, 59)
    totalSeconds >= ONE_HOUR_SECONDS && totalSeconds % ONE_HOUR_SECONDS == 0 ->
        TimerUnit.HOURS to (totalSeconds / ONE_HOUR_SECONDS).coerceIn(1, 24)
    else -> TimerUnit.MINUTES to (totalSeconds / 60).coerceIn(1, 59)
}

@Composable
internal fun formatRotationDuration(totalSeconds: Int): String {
    val hours = totalSeconds / ONE_HOUR_SECONDS
    val minutes = totalSeconds % ONE_HOUR_SECONDS / 60
    val seconds = totalSeconds % 60
    return listOfNotNull(
        if (hours > 0) stringResource(R.string.timer_unit_hours_short, hours) else null,
        if (minutes > 0) stringResource(R.string.timer_unit_minutes_short, minutes) else null,
        if (seconds > 0 || totalSeconds == 0) stringResource(R.string.timer_unit_seconds_short, seconds) else null,
    ).joinToString(" ")
}

/** "every hour", "once a day", "every 5 min"... */
@Composable
internal fun formatRotationFrequency(totalSeconds: Int): String = when (totalSeconds) {
    60 -> stringResource(R.string.rotation_every_minute)
    ONE_HOUR_SECONDS -> stringResource(R.string.rotation_every_hour)
    ONE_DAY_SECONDS -> stringResource(R.string.rotation_every_day)
    else -> stringResource(R.string.rotation_every_duration, formatRotationDuration(totalSeconds))
}

/** Any duration from 15 s to 24 h: typed, or one step at a time. Applied at once. */
@Composable
internal fun CustomDurationPicker(
    seconds: Int,
    onSecondsSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (unit, value) = rotationUnitAndValue(seconds)
    var typed by remember(seconds) { mutableStateOf(value.toString()) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        // The units go under the value when a narrow screen or large texts leave them no room
        FlowRow(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = { onSecondsSelected(unit.toSeconds(value - 1)) },
                    enabled = value > unit.min,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.cd_decrease))
                }
                OutlinedTextField(
                    value = typed,
                    onValueChange = { raw ->
                        typed = raw.filter { it.isDigit() }.take(2)
                        typed.toIntOrNull()?.takeIf { it in unit.min..unit.max }
                            ?.let { onSecondsSelected(unit.toSeconds(it)) }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(64.dp),
                )
                FilledTonalIconButton(
                    onClick = { onSecondsSelected(unit.toSeconds(value + 1)) },
                    enabled = value < unit.max,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_increase))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TimerUnit.entries.forEach { candidate ->
                    FilterChip(
                        selected = candidate == unit,
                        onClick = {
                            if (candidate != unit) onSecondsSelected(candidate.toSeconds(candidate.defaultValue))
                        },
                        label = { Text(stringResource(candidate.labelRes)) },
                    )
                }
            }
        }
    }
}
