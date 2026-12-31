// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.ultimatewallpapers.data.model.AppColorPalette
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.AppThemeMode
import io.github.ultimatewallpapers.data.model.DEFAULT_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.LockScreenRotationMode
import io.github.ultimatewallpapers.data.model.LongVideoBehavior
import io.github.ultimatewallpapers.data.model.MAX_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MAX_ROTATION_INTERVAL_SECONDS
import io.github.ultimatewallpapers.data.model.MIN_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MIN_ROTATION_INTERVAL_SECONDS
import io.github.ultimatewallpapers.data.model.TransitionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class LockScreenPlaybackCursor(
    val albumId: Long?,
    val queuePosition: Int,
    val mediaId: Long?,
)

/** Where the user was in the app, to open it there again. */
data class LastPlace(
    /** Names of the screens opened one over the other. */
    val screens: List<String> = emptyList(),
    /** Photo to open again in the editor, null for the current wallpaper. */
    val editedMediaId: Long? = null,
    /** Album opened in "My albums". */
    val albumId: Long? = null,
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ultimate_wallpapers_settings",
)

class SettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val TIMER_INTERVAL_SECONDS = intPreferencesKey("timer_interval_seconds")
        val LONG_VIDEO_BEHAVIOR = stringPreferencesKey("long_video_behavior")
        val TRANSITION_MODE = stringPreferencesKey("transition_mode")
        val TRANSITION_DURATION_MS = intPreferencesKey("transition_duration_ms")
        val PLAY_VIDEO_ON_LOCK_SCREEN = booleanPreferencesKey("play_video_on_lock_screen")
        val LOCK_SCREEN_ALBUM_ID = longPreferencesKey("lock_screen_album_id")
        val LOCK_SCREEN_ROTATION_MODE = stringPreferencesKey("lock_screen_rotation_mode")
        val LOCK_SCREEN_QUEUE_POS = intPreferencesKey("lock_screen_queue_pos")
        val LOCK_SCREEN_MEDIA_ID = longPreferencesKey("lock_screen_media_id")
        val SINGLE_TAP_PAUSE_VIDEO = booleanPreferencesKey("single_tap_pause_video")
        val EDGE_HOLD_SPEED_2X = booleanPreferencesKey("edge_hold_speed_2x")
        val DOUBLE_TAP_NEXT = booleanPreferencesKey("double_tap_next")
        val TRIPLE_TAP_PREVIOUS = booleanPreferencesKey("triple_tap_previous")
        val RESHUFFLE_ON_SERVICE_RESTART = booleanPreferencesKey("reshuffle_on_service_restart")
        val TIMER_PAUSED = booleanPreferencesKey("timer_paused")
        val GLOBAL_FRAMING_JSON = stringPreferencesKey("global_framing_json")
        val GLOBAL_FILTERS_JSON = stringPreferencesKey("global_filters_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val COLOR_PALETTE = stringPreferencesKey("color_palette")
        val FAVORITE_WEIGHT = intPreferencesKey("favorite_weight")
        val CUSTOMIZATIONS_UNIFIED = booleanPreferencesKey("customizations_unified")
        val BLACK_BACKDROPS_BLURRED = booleanPreferencesKey("black_backdrops_blurred")
        val LAST_SCREENS = stringPreferencesKey("last_screens")
        val LAST_EDITED_MEDIA_ID = longPreferencesKey("last_edited_media_id")
        val LAST_ALBUM_ID = longPreferencesKey("last_album_id")
    }

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        val framing = prefs[Keys.GLOBAL_FRAMING_JSON]?.let {
            runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
        } ?: FramingConfig()
        val filters = prefs[Keys.GLOBAL_FILTERS_JSON]?.let {
            runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
        } ?: FilterConfig()

        AppSettings(
            timerIntervalSeconds = (prefs[Keys.TIMER_INTERVAL_SECONDS] ?: 60)
                .coerceIn(MIN_ROTATION_INTERVAL_SECONDS, MAX_ROTATION_INTERVAL_SECONDS),
            longVideoBehavior = prefs[Keys.LONG_VIDEO_BEHAVIOR]?.let {
                runCatching { LongVideoBehavior.valueOf(it) }.getOrNull()
            } ?: LongVideoBehavior.LET_FINISH,
            transitionMode = prefs[Keys.TRANSITION_MODE]?.let {
                runCatching { TransitionMode.valueOf(it) }.getOrNull()
            } ?: TransitionMode.CUT,
            transitionDurationMs = (prefs[Keys.TRANSITION_DURATION_MS] ?: 350).coerceIn(100, 1500),
            playVideoOnLockScreen = prefs[Keys.PLAY_VIDEO_ON_LOCK_SCREEN] ?: true,
            lockScreenAlbumId = prefs[Keys.LOCK_SCREEN_ALBUM_ID],
            lockScreenRotationMode = prefs[Keys.LOCK_SCREEN_ROTATION_MODE]?.let {
                runCatching { LockScreenRotationMode.valueOf(it) }.getOrNull()
            } ?: LockScreenRotationMode.ON_LOCK,
            singleTapPauseVideoEnabled = prefs[Keys.SINGLE_TAP_PAUSE_VIDEO] ?: true,
            edgeHoldSpeed2xEnabled = prefs[Keys.EDGE_HOLD_SPEED_2X] ?: true,
            doubleTapNextEnabled = prefs[Keys.DOUBLE_TAP_NEXT] ?: true,
            tripleTapPreviousEnabled = prefs[Keys.TRIPLE_TAP_PREVIOUS] ?: true,
            reshuffleOnServiceRestart = prefs[Keys.RESHUFFLE_ON_SERVICE_RESTART] ?: false,
            isTimerPaused = prefs[Keys.TIMER_PAUSED] ?: false,
            globalFraming = framing,
            globalFilters = filters,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            colorPalette = prefs[Keys.COLOR_PALETTE]?.let {
                runCatching { AppColorPalette.valueOf(it) }.getOrNull()
            } ?: AppColorPalette.CYAN_NIGHT,
            favoriteWeight = (prefs[Keys.FAVORITE_WEIGHT] ?: DEFAULT_FAVORITE_WEIGHT)
                .coerceIn(MIN_FAVORITE_WEIGHT, MAX_FAVORITE_WEIGHT),
        )
    }.distinctUntilChanged() // the lock screen cursor and the last place share this store

    suspend fun areCustomizationsUnified(): Boolean =
        dataStore.data.first()[Keys.CUSTOMIZATIONS_UNIFIED] ?: false

    suspend fun markCustomizationsUnified() {
        dataStore.edit { it[Keys.CUSTOMIZATIONS_UNIFIED] = true }
    }

    suspend fun areBlackBackdropsBlurred(): Boolean =
        dataStore.data.first()[Keys.BLACK_BACKDROPS_BLURRED] ?: false

    suspend fun markBlackBackdropsBlurred() {
        dataStore.edit { it[Keys.BLACK_BACKDROPS_BLURRED] = true }
    }

    suspend fun getLastPlace(): LastPlace {
        val prefs = dataStore.data.first()
        return LastPlace(
            screens = prefs[Keys.LAST_SCREENS]?.split(',').orEmpty(),
            editedMediaId = prefs[Keys.LAST_EDITED_MEDIA_ID],
            albumId = prefs[Keys.LAST_ALBUM_ID],
        )
    }

    suspend fun saveLastPlace(place: LastPlace) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SCREENS] = place.screens.joinToString(",")
            if (place.editedMediaId == null) {
                prefs.remove(Keys.LAST_EDITED_MEDIA_ID)
            } else {
                prefs[Keys.LAST_EDITED_MEDIA_ID] = place.editedMediaId
            }
            if (place.albumId == null) {
                prefs.remove(Keys.LAST_ALBUM_ID)
            } else {
                prefs[Keys.LAST_ALBUM_ID] = place.albumId
            }
        }
    }

    suspend fun setTimerIntervalSeconds(seconds: Int) {
        dataStore.edit {
            it[Keys.TIMER_INTERVAL_SECONDS] = seconds.coerceIn(
                MIN_ROTATION_INTERVAL_SECONDS,
                MAX_ROTATION_INTERVAL_SECONDS,
            )
        }
    }

    suspend fun setLongVideoBehavior(behavior: LongVideoBehavior) {
        dataStore.edit { it[Keys.LONG_VIDEO_BEHAVIOR] = behavior.name }
    }

    suspend fun setTransitionMode(mode: TransitionMode) {
        dataStore.edit { it[Keys.TRANSITION_MODE] = mode.name }
    }

    suspend fun setTransitionDurationMs(durationMs: Int) {
        dataStore.edit { it[Keys.TRANSITION_DURATION_MS] = durationMs.coerceIn(100, 1500) }
    }

    suspend fun setPlayVideoOnLockScreen(enabled: Boolean) {
        dataStore.edit { it[Keys.PLAY_VIDEO_ON_LOCK_SCREEN] = enabled }
    }

    suspend fun setLockScreenAlbumId(albumId: Long?) {
        dataStore.edit { prefs ->
            val previous = prefs[Keys.LOCK_SCREEN_ALBUM_ID]
            if (albumId == null) {
                prefs.remove(Keys.LOCK_SCREEN_ALBUM_ID)
            } else {
                prefs[Keys.LOCK_SCREEN_ALBUM_ID] = albumId
            }
            if (previous != albumId) {
                prefs.remove(Keys.LOCK_SCREEN_QUEUE_POS)
                prefs.remove(Keys.LOCK_SCREEN_MEDIA_ID)
            }
        }
    }

    suspend fun setLockScreenRotationMode(mode: LockScreenRotationMode) {
        dataStore.edit { it[Keys.LOCK_SCREEN_ROTATION_MODE] = mode.name }
    }

    suspend fun getLockScreenPlaybackCursor(): LockScreenPlaybackCursor {
        val prefs = dataStore.data.first()
        return LockScreenPlaybackCursor(
            albumId = prefs[Keys.LOCK_SCREEN_ALBUM_ID],
            queuePosition = prefs[Keys.LOCK_SCREEN_QUEUE_POS] ?: 0,
            mediaId = prefs[Keys.LOCK_SCREEN_MEDIA_ID],
        )
    }

    suspend fun saveLockScreenPlaybackCursor(albumId: Long, position: Int, mediaId: Long?) {
        dataStore.edit { prefs ->
            if (prefs[Keys.LOCK_SCREEN_ALBUM_ID] != albumId) return@edit
            prefs[Keys.LOCK_SCREEN_QUEUE_POS] = position.coerceAtLeast(0)
            if (mediaId == null) {
                prefs.remove(Keys.LOCK_SCREEN_MEDIA_ID)
            } else {
                prefs[Keys.LOCK_SCREEN_MEDIA_ID] = mediaId
            }
        }
    }

    suspend fun setSingleTapPauseVideo(enabled: Boolean) {
        dataStore.edit { it[Keys.SINGLE_TAP_PAUSE_VIDEO] = enabled }
    }

    suspend fun setEdgeHoldSpeed2x(enabled: Boolean) {
        dataStore.edit { it[Keys.EDGE_HOLD_SPEED_2X] = enabled }
    }

    suspend fun setTimerPaused(paused: Boolean) {
        dataStore.edit { it[Keys.TIMER_PAUSED] = paused }
    }

    suspend fun setDoubleTapNext(enabled: Boolean) {
        dataStore.edit { it[Keys.DOUBLE_TAP_NEXT] = enabled }
    }

    suspend fun setTripleTapPrevious(enabled: Boolean) {
        dataStore.edit { it[Keys.TRIPLE_TAP_PREVIOUS] = enabled }
    }

    suspend fun setReshuffleOnServiceRestart(enabled: Boolean) {
        dataStore.edit { it[Keys.RESHUFFLE_ON_SERVICE_RESTART] = enabled }
    }

    suspend fun updateGlobalFraming(framing: FramingConfig) {
        dataStore.edit { it[Keys.GLOBAL_FRAMING_JSON] = json.encodeToString(framing) }
    }

    suspend fun updateGlobalFilters(filters: FilterConfig) {
        dataStore.edit { it[Keys.GLOBAL_FILTERS_JSON] = json.encodeToString(filters) }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setColorPalette(palette: AppColorPalette) {
        dataStore.edit { it[Keys.COLOR_PALETTE] = palette.name }
    }

    suspend fun replaceAllSettings(settings: AppSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.TIMER_INTERVAL_SECONDS] = settings.timerIntervalSeconds.coerceIn(
                MIN_ROTATION_INTERVAL_SECONDS,
                MAX_ROTATION_INTERVAL_SECONDS,
            )
            prefs[Keys.LONG_VIDEO_BEHAVIOR] = settings.longVideoBehavior.name
            prefs[Keys.TRANSITION_MODE] = settings.transitionMode.name
            prefs[Keys.TRANSITION_DURATION_MS] = settings.transitionDurationMs.coerceIn(100, 1500)
            prefs[Keys.PLAY_VIDEO_ON_LOCK_SCREEN] = settings.playVideoOnLockScreen
            prefs[Keys.LOCK_SCREEN_ROTATION_MODE] = settings.lockScreenRotationMode.name
            if (settings.lockScreenAlbumId != null) {
                val previous = prefs[Keys.LOCK_SCREEN_ALBUM_ID]
                prefs[Keys.LOCK_SCREEN_ALBUM_ID] = settings.lockScreenAlbumId
                if (previous != settings.lockScreenAlbumId) {
                    prefs.remove(Keys.LOCK_SCREEN_QUEUE_POS)
                    prefs.remove(Keys.LOCK_SCREEN_MEDIA_ID)
                }
            }
            prefs[Keys.SINGLE_TAP_PAUSE_VIDEO] = settings.singleTapPauseVideoEnabled
            prefs[Keys.EDGE_HOLD_SPEED_2X] = settings.edgeHoldSpeed2xEnabled
            prefs[Keys.DOUBLE_TAP_NEXT] = settings.doubleTapNextEnabled
            prefs[Keys.TRIPLE_TAP_PREVIOUS] = settings.tripleTapPreviousEnabled
            prefs[Keys.RESHUFFLE_ON_SERVICE_RESTART] = settings.reshuffleOnServiceRestart
            prefs[Keys.TIMER_PAUSED] = settings.isTimerPaused
            prefs[Keys.GLOBAL_FRAMING_JSON] = json.encodeToString(settings.globalFraming)
            prefs[Keys.GLOBAL_FILTERS_JSON] = json.encodeToString(settings.globalFilters)
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.USE_DYNAMIC_COLOR] = settings.useDynamicColor
            prefs[Keys.COLOR_PALETTE] = settings.colorPalette.name
            prefs[Keys.FAVORITE_WEIGHT] = settings.favoriteWeight.coerceIn(
                MIN_FAVORITE_WEIGHT,
                MAX_FAVORITE_WEIGHT,
            )
        }
    }
}
