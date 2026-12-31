// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class FitMode {
    CROP,
    FIT,
    STRETCH,
}

@Serializable
enum class BackdropMode {
    SOLID_COLOR,
    AMBIENT_BLUR,
}

@Serializable
enum class TransitionMode {
    CUT,
    CROSSFADE,
    FADE_BLACK,
    ZOOM_FADE,
    SLIDE,
    RANDOM,
}

@Serializable
enum class LongVideoBehavior {
    /** Finishes the current video / current loop cleanly after timer expires (default). */
    LET_FINISH,
    /** Cuts strictly when the timer expires. */
    CUT_AT_TIMER,
}

@Serializable
enum class LockScreenRotationMode {
    ON_LOCK,
    FOLLOW_TIMER,
    FIXED,
}

@Serializable
enum class MediaType {
    PHOTO,
    VIDEO,
}

@Serializable
enum class SourceType {
    FOLDER,
    FILE,
}

@Serializable
enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

@Serializable
enum class AppColorPalette {
    CYAN_NIGHT,
    CORAL_PEACH,
    EMERALD_MINT,
    INDIGO_LAVENDER,
    AMBER_SLATE,
}

@Serializable
data class FramingConfig(
    val fitMode: FitMode = FitMode.CROP,
    val zoom: Float = 1.0f,
    val offsetX: Float = 0.0f,
    val offsetY: Float = 0.0f,
    val rotationDegrees: Float = 0.0f,
    /** False = free placement (default); True = constrained within screen/media limits. */
    val constrainToBounds: Boolean = false,
    /** Off by default: static wallpaper across all home screen pages. */
    val parallaxEnabled: Boolean = false,
    /**
     * Only applies where nothing was ever saved: settings are always stored with all their fields, so a solid
     * color chosen earlier (or saved while it was the default) stays.
     */
    val backdropMode: BackdropMode = BackdropMode.AMBIENT_BLUR,
    /** Used with [BackdropMode.SOLID_COLOR]. Pure OLED black (#FF000000) by default. */
    val backdropColorArgb: Long = 0xFF000000L,
    val ambientBlurStrength: Float = 0.55f,
    /** Optional per-video trim start in milliseconds (0 = from beginning). */
    val videoStartMs: Long = 0L,
    /** Optional per-video trim end in milliseconds (null = play until end). */
    val videoEndMs: Long? = null,
    /**
     * False (legacy default): FitMode is applied before rotation (preserves 100% of existing saved rotated edits).
     * True (auto-enabled on new rotations from 0°): recalculates FitMode after rotation so top/bottom match screen height at zoom 1.0x.
     */
    val fitAfterRotation: Boolean = false,
    /** Progressive isotropic edge feathering on the foreground media (0.0f = crisp edges, up to 1.0f = wide soft fade). */
    val edgeFeatherStrength: Float = 0.0f,
    /** Non-destructive GPU crop margins (normalized 0.0f..0.90f; left+right <= 0.90f and top+bottom <= 0.90f). */
    val cropLeft: Float = 0.0f,
    val cropTop: Float = 0.0f,
    val cropRight: Float = 0.0f,
    val cropBottom: Float = 0.0f,
    /** Mirrors the photo itself (before rotation). */
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    /** These settings on another media: the start and end of a video only make sense for that video. */
    fun withTrimmingOf(own: FramingConfig): FramingConfig =
        copy(videoStartMs = own.videoStartMs, videoEndMs = own.videoEndMs)
}

@Serializable
data class FilterConfig(
    val brightness: Float = 0.0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val blurStrength: Float = 0.0f,
    val vignetteStrength: Float = 0.0f,
)

enum class ConfigOrigin {
    GLOBAL,
    ALBUM,
    MEDIA,
}

data class EffectiveVisualConfig(
    val framing: FramingConfig,
    val filters: FilterConfig,
    val framingOrigin: ConfigOrigin = ConfigOrigin.GLOBAL,
    val filterOrigin: ConfigOrigin = ConfigOrigin.GLOBAL,
)

const val MIN_ROTATION_INTERVAL_SECONDS = 15
const val MAX_ROTATION_INTERVAL_SECONDS = 86_400

const val MIN_FAVORITE_WEIGHT = 2
const val MAX_FAVORITE_WEIGHT = 10
const val DEFAULT_FAVORITE_WEIGHT = 3

/** The choices offered for an album. */
val FAVORITE_WEIGHT_OPTIONS = listOf(MIN_FAVORITE_WEIGHT, 3, 4, 5, MAX_FAVORITE_WEIGHT)

/** How many times a favorite appears per cycle of an album that may not have its own choice yet. */
fun resolveFavoriteWeight(albumWeight: Int?, defaultWeight: Int): Int =
    (albumWeight ?: defaultWeight).coerceIn(MIN_FAVORITE_WEIGHT, MAX_FAVORITE_WEIGHT)

data class AppSettings(
    val timerIntervalSeconds: Int = 60,
    val longVideoBehavior: LongVideoBehavior = LongVideoBehavior.LET_FINISH,
    val transitionMode: TransitionMode = TransitionMode.CUT,
    val transitionDurationMs: Int = 350,
    val playVideoOnLockScreen: Boolean = true,
    val lockScreenAlbumId: Long? = null,
    val lockScreenRotationMode: LockScreenRotationMode = LockScreenRotationMode.ON_LOCK,
    val singleTapPauseVideoEnabled: Boolean = true,
    val edgeHoldSpeed2xEnabled: Boolean = true,
    val doubleTapNextEnabled: Boolean = true,
    val tripleTapPreviousEnabled: Boolean = true,
    val reshuffleOnServiceRestart: Boolean = false,
    val isTimerPaused: Boolean = false,
    val globalFraming: FramingConfig = FramingConfig(),
    val globalFilters: FilterConfig = FilterConfig(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val colorPalette: AppColorPalette = AppColorPalette.CYAN_NIGHT,
    /** Used by albums without their own weight. Was the single app-wide choice up to 1.5.2. */
    val favoriteWeight: Int = DEFAULT_FAVORITE_WEIGHT,
)

data class SyncResult(
    val albumId: Long,
    val addedPhotos: Int,
    val addedVideos: Int,
    val removedCount: Int,
    val totalCount: Int,
    /** Sources that could not be (fully) read; their known media were kept untouched. */
    val unavailableSourceCount: Int = 0,
) {
    val totalAdded: Int get() = addedPhotos + addedVideos
}
