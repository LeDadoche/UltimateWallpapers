// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.backup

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
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.model.TransitionMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

@Serializable
enum class BackupKind {
    FULL,
    ALBUM,
}

@Serializable
data class BackupDocument(
    val format: String = BACKUP_FORMAT_ID,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appVersion: String = "",
    val exportedAtEpochMs: Long = 0L,
    val kind: BackupKind = BackupKind.FULL,
    val settings: BackupSettings? = null,
    val albums: List<BackupAlbum> = emptyList(),
) {
    /** Backups made up to 1.5.2 only hold one weight for the whole app. Null when the file has none. */
    fun favoriteWeightOf(album: BackupAlbum): Int? =
        (album.favoriteWeight ?: settings?.favoriteWeight)
            ?.coerceIn(MIN_FAVORITE_WEIGHT, MAX_FAVORITE_WEIGHT)

    companion object {
        const val BACKUP_FORMAT_ID = "ultimatewallpapers-backup"
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

@Serializable
data class BackupSettings(
    val timerIntervalSeconds: Int = 60,
    val longVideoBehavior: LongVideoBehavior = LongVideoBehavior.LET_FINISH,
    val transitionMode: TransitionMode = TransitionMode.CUT,
    val transitionDurationMs: Int = 350,
    val playVideoOnLockScreen: Boolean = true,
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
    val favoriteWeight: Int = DEFAULT_FAVORITE_WEIGHT,
) {
    fun toAppSettings(): AppSettings = AppSettings(
        timerIntervalSeconds = timerIntervalSeconds.coerceIn(
            MIN_ROTATION_INTERVAL_SECONDS,
            MAX_ROTATION_INTERVAL_SECONDS,
        ),
        longVideoBehavior = longVideoBehavior,
        transitionMode = transitionMode,
        transitionDurationMs = transitionDurationMs.coerceIn(100, 1500),
        playVideoOnLockScreen = playVideoOnLockScreen,
        lockScreenRotationMode = lockScreenRotationMode,
        singleTapPauseVideoEnabled = singleTapPauseVideoEnabled,
        edgeHoldSpeed2xEnabled = edgeHoldSpeed2xEnabled,
        doubleTapNextEnabled = doubleTapNextEnabled,
        tripleTapPreviousEnabled = tripleTapPreviousEnabled,
        reshuffleOnServiceRestart = reshuffleOnServiceRestart,
        isTimerPaused = isTimerPaused,
        globalFraming = globalFraming,
        globalFilters = globalFilters,
        themeMode = themeMode,
        useDynamicColor = useDynamicColor,
        colorPalette = colorPalette,
        favoriteWeight = favoriteWeight.coerceIn(MIN_FAVORITE_WEIGHT, MAX_FAVORITE_WEIGHT),
    )

    companion object {
        fun fromAppSettings(s: AppSettings): BackupSettings = BackupSettings(
            timerIntervalSeconds = s.timerIntervalSeconds,
            longVideoBehavior = s.longVideoBehavior,
            transitionMode = s.transitionMode,
            transitionDurationMs = s.transitionDurationMs,
            playVideoOnLockScreen = s.playVideoOnLockScreen,
            lockScreenRotationMode = s.lockScreenRotationMode,
            singleTapPauseVideoEnabled = s.singleTapPauseVideoEnabled,
            edgeHoldSpeed2xEnabled = s.edgeHoldSpeed2xEnabled,
            doubleTapNextEnabled = s.doubleTapNextEnabled,
            tripleTapPreviousEnabled = s.tripleTapPreviousEnabled,
            reshuffleOnServiceRestart = s.reshuffleOnServiceRestart,
            isTimerPaused = s.isTimerPaused,
            globalFraming = s.globalFraming,
            globalFilters = s.globalFilters,
            themeMode = s.themeMode,
            useDynamicColor = s.useDynamicColor,
            colorPalette = s.colorPalette,
            favoriteWeight = s.favoriteWeight.coerceIn(MIN_FAVORITE_WEIGHT, MAX_FAVORITE_WEIGHT),
        )
    }
}

@Serializable
data class BackupAlbum(
    val name: String,
    val isActive: Boolean = false,
    val isLockScreenAlbum: Boolean = false,
    val framingOverride: FramingConfig? = null,
    val filterOverride: FilterConfig? = null,
    val favoriteWeight: Int? = null,
    val sources: List<BackupAlbumSource> = emptyList(),
    val mediaOverrides: List<BackupMediaOverride> = emptyList(),
)

@Serializable
data class BackupAlbumSource(
    val uri: String,
    val sourceType: SourceType,
    val includeSubfolders: Boolean = true,
    val displayName: String,
)

@Serializable
data class BackupMediaOverride(
    val documentUri: String,
    val displayName: String,
    val mediaType: MediaType,
    val sizeBytes: Long = 0L,
    val relativePathHint: String? = null,
    val framingOverride: FramingConfig? = null,
    val filterOverride: FilterConfig? = null,
    val isFavorite: Boolean = false,
)

enum class BackupImportMode {
    /** Merge/update albums matching by name and add new ones without removing other albums. */
    MERGE,
    /** Always create imported albums as new copies so existing setup stays untouched. */
    COPY,
    /** Replace all existing albums with those in the backup (FULL backups). */
    REPLACE_ALL,
}

data class BackupImportResult(
    val restoredSettings: Boolean,
    val importedAlbumCount: Int,
    val appliedOverridesNow: Int,
    val pendingOverridesCount: Int,
    val sourcesNeedingReauth: Int,
    val primaryAlbumId: Long?,
)

object BackupSerializer {
    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(doc: BackupDocument): String = prettyJson.encodeToString(doc)

    fun decode(rawJson: String): Result<BackupDocument> = runCatching {
        val doc = prettyJson.decodeFromString<BackupDocument>(rawJson.trim())
        require(doc.format == BackupDocument.BACKUP_FORMAT_ID) {
            "Format de fichier non reconnu (${doc.format})."
        }
        require(doc.schemaVersion <= BackupDocument.CURRENT_SCHEMA_VERSION) {
            "Sauvegarde créée par une version plus récente (schéma v${doc.schemaVersion})."
        }
        require(doc.settings != null || doc.albums.isNotEmpty()) {
            "La sauvegarde ne contient ni paramètres ni albums."
        }
        doc
    }
}

/**
 * Pure-JVM helpers for extracting portable relative paths from Android SAF URIs
 * and matching imported per-media overrides even across reinstalls or new devices.
 */
object BackupMediaMatcher {
    data class MediaCandidate(
        val id: Long,
        val documentUri: String,
        val displayName: String,
        val mediaType: MediaType,
        val sizeBytes: Long,
    )

    data class PendingRule(
        val pendingId: Long,
        val documentUri: String,
        val displayName: String,
        val mediaType: MediaType,
        val sizeBytes: Long,
        val relativePathHint: String?,
    )

    /**
     * Extracts a lowercase normalized relative path from typical SAF URIs:
     * - content://com.android.externalstorage.documents/tree/primary%3APictures/document/primary%3APictures%2FSub%2Fa.mp4
     *   -> "pictures/sub/a.mp4"
     * - content://com.wa2c.android.cifsdocumentsprovider.documents/tree/.../document/smb%3A%2F%2Fserver%2Fshare%2Fdir%2Fa.jpg
     *   -> "share/dir/a.jpg"
     */
    fun extractRelativePathHint(documentUri: String): String? {
        val afterDoc = documentUri.substringAfter("/document/", missingDelimiterValue = "")
            .ifBlank { documentUri.substringAfter("/tree/", missingDelimiterValue = "") }
            .ifBlank { return null }
            .substringBefore('?')

        val decoded = runCatching {
            URLDecoder.decode(afterDoc, StandardCharsets.UTF_8.name())
        }.getOrDefault(afterDoc)

        val cleaned = when {
            decoded.startsWith("smb://", ignoreCase = true) -> {
                // Drop "smb://host/" prefix so LAN IP/hostname changes still match!
                decoded.removePrefix("smb://").removePrefix("SMB://").substringAfter('/', "")
            }
            ':' in decoded -> decoded.substringAfter(':')
            else -> decoded
        }

        return cleaned
            .replace('\\', '/')
            .trim('/')
            .lowercase()
            .takeIf { it.isNotBlank() }
    }

    /**
     * Matches pending override rules to scanned media items without duplicates.
     * Priority:
     * 1. Exact documentUri
     * 2. Normalized relativePathHint + mediaType
     * 3. Lowercase displayName + non-zero sizeBytes + mediaType
     * 4. Unique lowercase displayName + mediaType within the album
     *
     * Returns map of `mediaId -> pendingId`.
     */
    fun matchOverrides(
        mediaList: List<MediaCandidate>,
        pendingRules: List<PendingRule>,
    ): Map<Long, Long> {
        if (mediaList.isEmpty() || pendingRules.isEmpty()) return emptyMap()

        val matchedMediaIds = HashSet<Long>()
        val matchedPendingIds = HashSet<Long>()
        val result = LinkedHashMap<Long, Long>()

        val mediaByUri = mediaList.associateBy { it.documentUri }
        val mediaByPathKey = mediaList.mapNotNull { m ->
            val hint = extractRelativePathHint(m.documentUri) ?: return@mapNotNull null
            (hint to m.mediaType) to m
        }.groupBy({ it.first }, { it.second })

        val mediaByNameSizeKey = mediaList
            .filter { it.sizeBytes > 0L }
            .groupBy { Triple(it.displayName.lowercase(), it.sizeBytes, it.mediaType) }

        val mediaByNameKey = mediaList.groupBy { it.displayName.lowercase() to it.mediaType }

        fun claim(media: MediaCandidate, pending: PendingRule): Boolean {
            if (media.id in matchedMediaIds || pending.pendingId in matchedPendingIds) return false
            matchedMediaIds.add(media.id)
            matchedPendingIds.add(pending.pendingId)
            result[media.id] = pending.pendingId
            return true
        }

        // Pass 1: exact documentUri
        for (p in pendingRules) {
            val exact = mediaByUri[p.documentUri] ?: continue
            claim(exact, p)
        }

        // Pass 2: normalized relative path + mediaType
        for (p in pendingRules) {
            if (p.pendingId in matchedPendingIds) continue
            val hint = p.relativePathHint?.lowercase()?.takeIf { it.isNotBlank() }
                ?: extractRelativePathHint(p.documentUri)
                ?: continue
            val candidates = mediaByPathKey[hint to p.mediaType].orEmpty()
                .filter { it.id !in matchedMediaIds }
            if (candidates.size == 1) {
                claim(candidates[0], p)
            }
        }

        // Pass 3: displayName + sizeBytes + mediaType
        for (p in pendingRules) {
            if (p.pendingId in matchedPendingIds || p.sizeBytes <= 0L) continue
            val candidates = mediaByNameSizeKey[Triple(p.displayName.lowercase(), p.sizeBytes, p.mediaType)].orEmpty()
                .filter { it.id !in matchedMediaIds }
            if (candidates.size == 1) {
                claim(candidates[0], p)
            }
        }

        // Pass 4: unambiguous displayName + mediaType
        for (p in pendingRules) {
            if (p.pendingId in matchedPendingIds) continue
            val candidates = mediaByNameKey[p.displayName.lowercase() to p.mediaType].orEmpty()
                .filter { it.id !in matchedMediaIds }
            if (candidates.size == 1) {
                claim(candidates[0], p)
            }
        }

        return result
    }
}
