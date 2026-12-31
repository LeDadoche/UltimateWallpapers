// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.ui.framing.LiveGlPreviewSurface
import io.github.ultimatewallpapers.ui.framing.MediaThumbnailCache
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.delay

@Composable
internal fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = if (onBack == null) 20.dp else 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (onBack != null) BackButton(onBack)
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
    }
}

/** Message shown over a screen, in the colors of the app rather than the reversed ones of Material. */
@Composable
internal fun AppSnackbar(data: SnackbarData) {
    val shape = RoundedCornerShape(20.dp)
    Snackbar(
        modifier = Modifier
            .padding(12.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        action = data.visuals.actionLabel?.let { label ->
            { TextButton(onClick = { data.performAction() }) { Text(label) } }
        },
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        actionContentColor = MaterialTheme.colorScheme.primary,
    ) {
        Text(data.visuals.message)
    }
}

/** "48 photos", or "48 photos · 3 videos". */
@Composable
internal fun albumCountLabel(album: AlbumSummary): String = listOfNotNull(
    if (album.photoCount > 0 || album.videoCount == 0) {
        pluralStringResource(R.plurals.photo_count, album.photoCount, album.photoCount)
    } else {
        null
    },
    if (album.videoCount > 0) {
        pluralStringResource(R.plurals.video_count, album.videoCount, album.videoCount)
    } else {
        null
    },
).joinToString(" · ")

/** A small phone showing [preview] exactly as the wallpaper draws it, with the clock or the icons of that screen. */
@Composable
internal fun PhonePreview(
    preview: ScreenPreview?,
    target: WallpaperTarget,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalContext.current.resources.displayMetrics
    val aspect = (metrics.widthPixels.toFloat() / metrics.heightPixels.coerceAtLeast(1)).coerceIn(0.35f, 0.85f)
    val shape = RoundedCornerShape(22.dp)

    Box(modifier = modifier.aspectRatio(aspect).clip(shape)) {
        when {
            preview == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, shape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.AddPhotoAlternate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }

            // A still picture is enough here, and spares one video decoder per phone
            preview.media.mediaType == MediaType.VIDEO -> LargeThumbnail(
                media = preview.media,
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            )

            else -> LiveGlPreviewSurface(
                media = preview.media,
                visualConfig = preview.config,
                parallaxPreviewOffset = 0.5f,
                gesturesEnabled = false,
                onTransformGesture = { _, _, _, _ -> },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (preview != null) {
            when (target) {
                WallpaperTarget.HOME -> Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.85f)),
                        )
                    }
                }

                WallpaperTarget.LOCK -> Text(
                    text = rememberClockText(),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 10f),
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 36.dp),
                )
            }
        }

        // On top of everything so that the whole phone answers to the tap
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClickLabel = contentDescription, onClick = onClick),
        )
    }
}

@Composable
private fun rememberClockText(): String {
    val context = LocalContext.current
    val text by produceState(initialValue = clockText(context)) {
        while (true) {
            delay(5_000L)
            value = clockText(context)
        }
    }
    return text
}

/** Like the lock screen of a phone, without AM or PM: "12:16 PM" would not fit in the small phone. */
private fun clockText(context: Context): String {
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    val locale = context.resources.configuration.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton).replace("a", "").trim()
    return SimpleDateFormat(pattern, locale).format(Date())
}

@Composable
private fun LargeThumbnail(media: MediaItemEntity, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(media.id) { mutableStateOf(MediaThumbnailCache.getCachedSmall(media.id)) }
    LaunchedEffect(media.id) {
        MediaThumbnailCache.loadLarge(context, media)?.let { bitmap = it }
    }
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
