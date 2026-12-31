// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.backup.BackupAlbum
import io.github.ultimatewallpapers.data.backup.BackupAlbumSource
import io.github.ultimatewallpapers.data.backup.BackupDocument
import io.github.ultimatewallpapers.data.backup.BackupKind
import io.github.ultimatewallpapers.data.backup.BackupMediaMatcher
import io.github.ultimatewallpapers.data.backup.BackupMediaOverride
import io.github.ultimatewallpapers.data.backup.BackupSerializer
import io.github.ultimatewallpapers.data.backup.BackupSettings
import io.github.ultimatewallpapers.data.model.AppColorPalette
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.AppThemeMode
import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.DEFAULT_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.LockScreenRotationMode
import io.github.ultimatewallpapers.data.model.LongVideoBehavior
import io.github.ultimatewallpapers.data.model.MAX_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.model.TransitionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupEngineTest {

    @Test
    fun fullBackupRoundTripPreservesSettingsAlbumsAndVideoTrim() {
        val original = BackupDocument(
            appVersion = "1.3.0",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(
                    timerIntervalSeconds = 120,
                    longVideoBehavior = LongVideoBehavior.CUT_AT_TIMER,
                    transitionMode = TransitionMode.CROSSFADE,
                    transitionDurationMs = 450,
                    playVideoOnLockScreen = false,
                    singleTapPauseVideoEnabled = true,
                    edgeHoldSpeed2xEnabled = false,
                    doubleTapNextEnabled = true,
                    tripleTapPreviousEnabled = true,
                    isTimerPaused = false,
                    globalFraming = FramingConfig(
                        fitMode = FitMode.FIT,
                        zoom = 1.25f,
                        constrainToBounds = true,
                        backdropMode = BackdropMode.AMBIENT_BLUR,
                        ambientBlurStrength = 0.7f,
                    ),
                    globalFilters = FilterConfig(brightness = 0.1f, contrast = 1.15f),
                )
            ),
            albums = listOf(
                BackupAlbum(
                    name = "Favoris Pixel",
                    isActive = true,
                    framingOverride = FramingConfig(zoom = 1.4f, parallaxEnabled = true),
                    sources = listOf(
                        BackupAlbumSource(
                            uri = "content://com.android.externalstorage.documents/tree/primary%3APictures%2FWallpapers",
                            sourceType = SourceType.FOLDER,
                            includeSubfolders = true,
                            displayName = "Wallpapers",
                        )
                    ),
                    mediaOverrides = listOf(
                        BackupMediaOverride(
                            documentUri = "content://com.android.externalstorage.documents/tree/primary%3APictures%2FWallpapers/document/primary%3APictures%2FWallpapers%2Fclip.mp4",
                            displayName = "clip.mp4",
                            mediaType = MediaType.VIDEO,
                            sizeBytes = 12_345_678L,
                            relativePathHint = "pictures/wallpapers/clip.mp4",
                            framingOverride = FramingConfig(
                                zoom = 1.8f,
                                offsetX = -0.2f,
                                offsetY = 0.15f,
                                rotationDegrees = 90f,
                                videoStartMs = 2_500L,
                                videoEndMs = 14_200L,
                            ),
                            filterOverride = FilterConfig(saturation = 1.2f, vignetteStrength = 0.35f),
                        )
                    ),
                )
            ),
        )

        val encoded = BackupSerializer.encode(original)
        val decoded = BackupSerializer.decode(encoded).getOrThrow()

        assertEquals(original, decoded)
        assertEquals(2_500L, decoded.albums.first().mediaOverrides.first().framingOverride?.videoStartMs)
        assertEquals(14_200L, decoded.albums.first().mediaOverrides.first().framingOverride?.videoEndMs)
    }

    @Test
    fun decodeRejectsUnrelatedJsonAndFutureSchema() {
        val wrongFormat = """{"format":"other-app","schemaVersion":1}"""
        assertTrue(BackupSerializer.decode(wrongFormat).isFailure)

        val futureSchema = """{"format":"ultimatewallpapers-backup","schemaVersion":99,"albums":[]}"""
        assertTrue(BackupSerializer.decode(futureSchema).isFailure)
    }

    @Test
    fun extractRelativePathHintHandlesSafLocalAndSmbUris() {
        val localUri =
            "content://com.android.externalstorage.documents/tree/primary%3APictures%2FAnime/document/primary%3APictures%2FAnime%2FSub%2F01.mp4"
        assertEquals("pictures/anime/sub/01.mp4", BackupMediaMatcher.extractRelativePathHint(localUri))

        val smbUri =
            "content://com.wa2c.android.cifsdocumentsprovider.documents/tree/smb%3A%2F%2F192.168.1.20%2Fmedia/document/smb%3A%2F%2F192.168.1.20%2Fmedia%2Fwalls%2Fsky.jpg"
        assertEquals("media/walls/sky.jpg", BackupMediaMatcher.extractRelativePathHint(smbUri))
    }

    @Test
    fun matcherRestoresAcrossChangedUrisAndAvoidsAmbiguousNames() {
        val scanned = listOf(
            // Exact URI match
            BackupMediaMatcher.MediaCandidate(
                id = 10L,
                documentUri = "content://provider/document/primary%3AFolderA%2Fa.jpg",
                displayName = "a.jpg",
                mediaType = MediaType.PHOTO,
                sizeBytes = 500_000L,
            ),
            // New SMB IP (URI changed, relative path matches!)
            BackupMediaMatcher.MediaCandidate(
                id = 20L,
                documentUri = "content://cifs/document/smb%3A%2F%2F10.0.0.5%2Fshare%2Fclips%2Fintro.mp4",
                displayName = "intro.mp4",
                mediaType = MediaType.VIDEO,
                sizeBytes = 9_999_000L,
            ),
            // Moved to another folder, unique (displayName + sizeBytes) match
            BackupMediaMatcher.MediaCandidate(
                id = 30L,
                documentUri = "content://provider/document/primary%3ANewDir%2Fsunset.png",
                displayName = "sunset.png",
                mediaType = MediaType.PHOTO,
                sizeBytes = 777_777L,
            ),
            // Ambiguous duplicate names with different sizes -> should NOT be guessed when size=0
            BackupMediaMatcher.MediaCandidate(
                id = 40L,
                documentUri = "content://provider/document/primary%3ADir1%2Fdup.jpg",
                displayName = "dup.jpg",
                mediaType = MediaType.PHOTO,
                sizeBytes = 100L,
            ),
            BackupMediaMatcher.MediaCandidate(
                id = 41L,
                documentUri = "content://provider/document/primary%3ADir2%2Fdup.jpg",
                displayName = "dup.jpg",
                mediaType = MediaType.PHOTO,
                sizeBytes = 200L,
            ),
        )

        val pending = listOf(
            BackupMediaMatcher.PendingRule(
                pendingId = 1L,
                documentUri = "content://provider/document/primary%3AFolderA%2Fa.jpg",
                displayName = "a.jpg",
                mediaType = MediaType.PHOTO,
                sizeBytes = 500_000L,
                relativePathHint = "foldera/a.jpg",
            ),
            BackupMediaMatcher.PendingRule(
                pendingId = 2L,
                documentUri = "content://cifs/document/smb%3A%2F%2F192.168.1.99%2Fshare%2Fclips%2Fintro.mp4",
                displayName = "intro.mp4",
                mediaType = MediaType.VIDEO,
                sizeBytes = 9_999_000L,
                relativePathHint = "share/clips/intro.mp4",
            ),
            BackupMediaMatcher.PendingRule(
                pendingId = 3L,
                documentUri = "content://provider/document/primary%3AOldDir%2Fsunset.png",
                displayName = "sunset.png",
                mediaType = MediaType.PHOTO,
                sizeBytes = 777_777L,
                relativePathHint = "olddir/sunset.png",
            ),
            BackupMediaMatcher.PendingRule(
                pendingId = 4L,
                documentUri = "content://provider/document/primary%3AOther%2Fdup.jpg",
                displayName = "dup.jpg",
                mediaType = MediaType.PHOTO,
                sizeBytes = 0L,
                relativePathHint = "other/dup.jpg",
            ),
        )

        val matched = BackupMediaMatcher.matchOverrides(scanned, pending)
        assertEquals(mapOf(10L to 1L, 20L to 2L, 30L to 3L), matched)
    }

    @Test
    fun edgeFeatherStrengthBackwardCompatibilityAndRoundTrip() {
        val baseDoc = BackupDocument(
            appVersion = "1.3.0",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(
                    globalFraming = FramingConfig(
                        fitMode = FitMode.FIT,
                        backdropMode = BackdropMode.AMBIENT_BLUR,
                        ambientBlurStrength = 0.6f,
                        edgeFeatherStrength = 0.45f,
                    )
                )
            ),
            albums = listOf(
                BackupAlbum(
                    name = "Edge Feather Test",
                    isActive = true,
                    framingOverride = FramingConfig(edgeFeatherStrength = 0.45f),
                )
            ),
        )

        // 1. Round-trip preserves non-zero edgeFeatherStrength (0.45f)
        val encoded = BackupSerializer.encode(baseDoc)
        val roundTripped = BackupSerializer.decode(encoded).getOrThrow()
        assertEquals(0.45f, roundTripped.settings!!.globalFraming.edgeFeatherStrength, 1e-6f)
        assertEquals(0.45f, roundTripped.albums.first().framingOverride!!.edgeFeatherStrength, 1e-6f)

        // 2. Legacy JSON without edgeFeatherStrength decodes cleanly with default 0f
        val legacyJson = encoded
            .replace(Regex(""",\s*"edgeFeatherStrength"\s*:\s*[0-9.eE+-]+"""), "")
            .replace(Regex(""""edgeFeatherStrength"\s*:\s*[0-9.eE+-]+\s*,\s*"""), "")
            .replace(Regex(""""edgeFeatherStrength"\s*:\s*[0-9.eE+-]+"""), "")
        assertTrue(!legacyJson.contains("edgeFeatherStrength"))

        val decodedLegacy = BackupSerializer.decode(legacyJson).getOrThrow()
        assertEquals(0f, decodedLegacy.settings!!.globalFraming.edgeFeatherStrength, 1e-6f)
        assertEquals(0f, decodedLegacy.albums.first().framingOverride!!.edgeFeatherStrength, 1e-6f)
    }

    @Test
    fun themeSettingsBackwardCompatibilityAndAmoledRoundTrip() {
        val amoledDoc = BackupDocument(
            appVersion = "1.3.4",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(
                    themeMode = AppThemeMode.AMOLED,
                    useDynamicColor = true,
                )
            ),
        )

        // 1. Round-trip preserves AMOLED + useDynamicColor = true
        val encoded = BackupSerializer.encode(amoledDoc)
        val roundTripped = BackupSerializer.decode(encoded).getOrThrow()
        val roundTrippedSettings = requireNotNull(roundTripped.settings)
        val restoredSettings = roundTrippedSettings.toAppSettings()
        assertEquals(AppThemeMode.AMOLED, roundTrippedSettings.themeMode)
        assertEquals(true, roundTrippedSettings.useDynamicColor)
        assertEquals(AppThemeMode.AMOLED, restoredSettings.themeMode)
        assertEquals(true, restoredSettings.useDynamicColor)

        // 2. Legacy JSON without themeMode / useDynamicColor decodes cleanly with defaults
        val legacyJson = encoded
            .replace(Regex(""",\s*"themeMode"\s*:\s*"[^"]+""""), "")
            .replace(Regex(""""themeMode"\s*:\s*"[^"]+"\s*,\s*"""), "")
            .replace(Regex(""",\s*"useDynamicColor"\s*:\s*(true|false)"""), "")
            .replace(Regex(""""useDynamicColor"\s*:\s*(true|false)\s*,\s*"""), "")
        assertTrue(!legacyJson.contains("themeMode"))
        assertTrue(!legacyJson.contains("useDynamicColor"))

        val decodedLegacy = BackupSerializer.decode(legacyJson).getOrThrow()
        val decodedLegacySettings = requireNotNull(decodedLegacy.settings)
        val legacySettings = decodedLegacySettings.toAppSettings()
        assertEquals(AppThemeMode.SYSTEM, decodedLegacySettings.themeMode)
        assertEquals(false, decodedLegacySettings.useDynamicColor)
        assertEquals(AppThemeMode.SYSTEM, legacySettings.themeMode)
        assertEquals(false, legacySettings.useDynamicColor)
        assertEquals(AppColorPalette.CYAN_NIGHT, decodedLegacySettings.colorPalette)
        assertEquals(AppColorPalette.CYAN_NIGHT, legacySettings.colorPalette)
    }

    @Test
    fun colorPaletteBackwardCompatibilityAndRoundTrip() {
        val emeraldDoc = BackupDocument(
            appVersion = "1.3.5",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(
                    themeMode = AppThemeMode.DARK,
                    useDynamicColor = false,
                    colorPalette = AppColorPalette.EMERALD_MINT,
                )
            ),
        )

        // 1. Round-trip preserves EMERALD_MINT
        val encoded = BackupSerializer.encode(emeraldDoc)
        val roundTripped = BackupSerializer.decode(encoded).getOrThrow()
        val roundTrippedSettings = requireNotNull(roundTripped.settings)
        assertEquals(AppColorPalette.EMERALD_MINT, roundTrippedSettings.colorPalette)
        assertEquals(AppColorPalette.EMERALD_MINT, roundTrippedSettings.toAppSettings().colorPalette)

        // 2. Legacy JSON without colorPalette decodes cleanly with CYAN_NIGHT default
        val legacyJson = encoded
            .replace(Regex(""",\s*"colorPalette"\s*:\s*"[^"]+""""), "")
            .replace(Regex(""""colorPalette"\s*:\s*"[^"]+"\s*,\s*"""), "")
        assertTrue(!legacyJson.contains("colorPalette"))

        val decodedLegacy = BackupSerializer.decode(legacyJson).getOrThrow()
        val decodedLegacySettings = requireNotNull(decodedLegacy.settings)
        assertEquals(AppColorPalette.CYAN_NIGHT, decodedLegacySettings.colorPalette)
        assertEquals(AppColorPalette.CYAN_NIGHT, decodedLegacySettings.toAppSettings().colorPalette)
    }

    @Test
    fun newTransitionModesRoundTripPreservesModeAndDuration() {
        val modesToTest = listOf(
            TransitionMode.CUT,
            TransitionMode.CROSSFADE,
            TransitionMode.FADE_BLACK,
            TransitionMode.ZOOM_FADE,
            TransitionMode.SLIDE,
            TransitionMode.RANDOM,
        )

        modesToTest.forEach { mode ->
            val doc = BackupDocument(
                appVersion = "1.3.6",
                exportedAtEpochMs = 1_766_350_000_000L,
                kind = BackupKind.FULL,
                settings = BackupSettings.fromAppSettings(
                    AppSettings(
                        transitionMode = mode,
                        transitionDurationMs = 520,
                    )
                ),
            )

            val encoded = BackupSerializer.encode(doc)
            val decoded = BackupSerializer.decode(encoded).getOrThrow()
            val decodedSettings = requireNotNull(decoded.settings)
            assertEquals(mode, decodedSettings.transitionMode)
            assertEquals(mode, decodedSettings.toAppSettings().transitionMode)
            assertEquals(520, decodedSettings.transitionDurationMs)
            assertEquals(520, decodedSettings.toAppSettings().transitionDurationMs)
        }
    }

    @Test
    fun reshuffleOnServiceRestartBackwardCompatibilityAndRoundTrip() {
        val doc = BackupDocument(
            appVersion = "1.3.7",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(
                    reshuffleOnServiceRestart = true,
                )
            ),
        )

        // 1. Round-trip preserves reshuffleOnServiceRestart = true
        val encoded = BackupSerializer.encode(doc)
        val decoded = BackupSerializer.decode(encoded).getOrThrow()
        val decodedSettings = requireNotNull(decoded.settings)
        assertEquals(true, decodedSettings.reshuffleOnServiceRestart)
        assertEquals(true, decodedSettings.toAppSettings().reshuffleOnServiceRestart)

        // 2. Legacy JSON without reshuffleOnServiceRestart decodes cleanly to false
        val legacyJson = encoded
            .replace(Regex(""",\s*"reshuffleOnServiceRestart"\s*:\s*(true|false)"""), "")
            .replace(Regex(""""reshuffleOnServiceRestart"\s*:\s*(true|false)\s*,\s*"""), "")
        assertTrue(!legacyJson.contains("reshuffleOnServiceRestart"))

        val decodedLegacy = BackupSerializer.decode(legacyJson).getOrThrow()
        val decodedLegacySettings = requireNotNull(decodedLegacy.settings)
        assertEquals(false, decodedLegacySettings.reshuffleOnServiceRestart)
        assertEquals(false, decodedLegacySettings.toAppSettings().reshuffleOnServiceRestart)
    }

    @Test
    fun lockScreenAlbumAndRotationModeBackwardCompatibilityAndRoundTrip() {
        val doc = BackupDocument(
            appVersion = "1.3.8",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(
                    lockScreenRotationMode = LockScreenRotationMode.FIXED,
                )
            ),
            albums = listOf(
                BackupAlbum(
                    name = "Home Album",
                    isActive = true,
                    isLockScreenAlbum = false,
                ),
                BackupAlbum(
                    name = "Lock Screen Album",
                    isActive = false,
                    isLockScreenAlbum = true,
                ),
            ),
        )

        // 1. Round-trip preserves isLockScreenAlbum = true and LockScreenRotationMode.FIXED
        val encoded = BackupSerializer.encode(doc)
        val decoded = BackupSerializer.decode(encoded).getOrThrow()
        val decodedSettings = requireNotNull(decoded.settings)
        assertEquals(LockScreenRotationMode.FIXED, decodedSettings.lockScreenRotationMode)
        assertEquals(LockScreenRotationMode.FIXED, decodedSettings.toAppSettings().lockScreenRotationMode)
        assertEquals(false, decoded.albums[0].isLockScreenAlbum)
        assertEquals(true, decoded.albums[1].isLockScreenAlbum)

        // 2. Legacy JSON without lockScreenRotationMode / isLockScreenAlbum decodes cleanly with defaults
        val legacyJson = encoded
            .replace(Regex(""",\s*"lockScreenRotationMode"\s*:\s*"[^"]+""""), "")
            .replace(Regex(""""lockScreenRotationMode"\s*:\s*"[^"]+"\s*,\s*"""), "")
            .replace(Regex(""",\s*"isLockScreenAlbum"\s*:\s*(true|false)"""), "")
            .replace(Regex(""""isLockScreenAlbum"\s*:\s*(true|false)\s*,\s*"""), "")
        assertTrue(!legacyJson.contains("lockScreenRotationMode"))
        assertTrue(!legacyJson.contains("isLockScreenAlbum"))

        val decodedLegacy = BackupSerializer.decode(legacyJson).getOrThrow()
        val decodedLegacySettings = requireNotNull(decodedLegacy.settings)
        assertEquals(LockScreenRotationMode.ON_LOCK, decodedLegacySettings.lockScreenRotationMode)
        assertEquals(LockScreenRotationMode.ON_LOCK, decodedLegacySettings.toAppSettings().lockScreenRotationMode)
        assertTrue(decodedLegacy.albums.all { !it.isLockScreenAlbum })
    }

    @Test
    fun cropMarginsBackwardCompatibilityAndRoundTrip() {
        val doc = BackupDocument(
            appVersion = "1.3.9",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(
                    globalFraming = FramingConfig(
                        fitMode = FitMode.CROP,
                        cropLeft = 0.12f,
                        cropTop = 0.08f,
                        cropRight = 0.18f,
                        cropBottom = 0.05f,
                    )
                )
            ),
            albums = listOf(
                BackupAlbum(
                    name = "Cropped Album",
                    isActive = true,
                    framingOverride = FramingConfig(
                        cropLeft = 0.05f,
                        cropTop = 0.15f,
                        cropRight = 0.10f,
                        cropBottom = 0.20f,
                    ),
                    mediaOverrides = listOf(
                        BackupMediaOverride(
                            documentUri = "content://provider/document/primary%3APictures%2Fphoto.jpg",
                            displayName = "photo.jpg",
                            mediaType = MediaType.PHOTO,
                            sizeBytes = 420_000L,
                            relativePathHint = "pictures/photo.jpg",
                            framingOverride = FramingConfig(
                                cropLeft = 0.22f,
                                cropTop = 0.11f,
                                cropRight = 0.09f,
                                cropBottom = 0.31f,
                            ),
                        )
                    ),
                )
            ),
        )

        // 1. Round-trip preserves all 4 crop margins at global, album, and media levels
        val encoded = BackupSerializer.encode(doc)
        val decoded = BackupSerializer.decode(encoded).getOrThrow()

        val globalFraming = requireNotNull(decoded.settings).globalFraming
        assertEquals(0.12f, globalFraming.cropLeft, 1e-6f)
        assertEquals(0.08f, globalFraming.cropTop, 1e-6f)
        assertEquals(0.18f, globalFraming.cropRight, 1e-6f)
        assertEquals(0.05f, globalFraming.cropBottom, 1e-6f)

        val albumFraming = requireNotNull(decoded.albums.first().framingOverride)
        assertEquals(0.05f, albumFraming.cropLeft, 1e-6f)
        assertEquals(0.15f, albumFraming.cropTop, 1e-6f)
        assertEquals(0.10f, albumFraming.cropRight, 1e-6f)
        assertEquals(0.20f, albumFraming.cropBottom, 1e-6f)

        val mediaFraming = requireNotNull(decoded.albums.first().mediaOverrides.first().framingOverride)
        assertEquals(0.22f, mediaFraming.cropLeft, 1e-6f)
        assertEquals(0.11f, mediaFraming.cropTop, 1e-6f)
        assertEquals(0.09f, mediaFraming.cropRight, 1e-6f)
        assertEquals(0.31f, mediaFraming.cropBottom, 1e-6f)

        // 2. Legacy JSON without any crop fields decodes cleanly with 0f defaults
        var legacyJson = encoded
        listOf("cropLeft", "cropTop", "cropRight", "cropBottom").forEach { key ->
            legacyJson = legacyJson
                .replace(Regex(""",\s*"$key"\s*:\s*[0-9.eE+-]+"""), "")
                .replace(Regex(""""$key"\s*:\s*[0-9.eE+-]+\s*,\s*"""), "")
                .replace(Regex(""""$key"\s*:\s*[0-9.eE+-]+"""), "")
            assertTrue(!legacyJson.contains(key))
        }

        val decodedLegacy = BackupSerializer.decode(legacyJson).getOrThrow()
        val legacyGlobal = requireNotNull(decodedLegacy.settings).globalFraming
        assertEquals(0f, legacyGlobal.cropLeft, 1e-6f)
        assertEquals(0f, legacyGlobal.cropTop, 1e-6f)
        assertEquals(0f, legacyGlobal.cropRight, 1e-6f)
        assertEquals(0f, legacyGlobal.cropBottom, 1e-6f)

        val legacyMedia = requireNotNull(decodedLegacy.albums.first().mediaOverrides.first().framingOverride)
        assertEquals(0f, legacyMedia.cropLeft, 1e-6f)
        assertEquals(0f, legacyMedia.cropTop, 1e-6f)
        assertEquals(0f, legacyMedia.cropRight, 1e-6f)
        assertEquals(0f, legacyMedia.cropBottom, 1e-6f)
    }

    @Test
    fun favoritesBackwardCompatibilityAndRoundTrip() {
        val doc = BackupDocument(
            appVersion = "1.4.0",
            exportedAtEpochMs = 1_766_350_000_000L,
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(
                AppSettings(favoriteWeight = 4)
            ),
            albums = listOf(
                BackupAlbum(
                    name = "Favorites Album",
                    isActive = true,
                    mediaOverrides = listOf(
                        // Favorite media with NO framing/filter visual override
                        BackupMediaOverride(
                            documentUri = "content://provider/document/primary%3APictures%2Fstar.jpg",
                            displayName = "star.jpg",
                            mediaType = MediaType.PHOTO,
                            sizeBytes = 250_000L,
                            relativePathHint = "pictures/star.jpg",
                            framingOverride = null,
                            filterOverride = null,
                            isFavorite = true,
                        ),
                    ),
                )
            ),
        )

        // 1. Round-trip preserves favoriteWeight = 4 and favorite-only media override
        val encoded = BackupSerializer.encode(doc)
        val decoded = BackupSerializer.decode(encoded).getOrThrow()
        val decodedSettings = requireNotNull(decoded.settings)
        assertEquals(4, decodedSettings.favoriteWeight)
        assertEquals(4, decodedSettings.toAppSettings().favoriteWeight)
        val decodedOverride = decoded.albums.first().mediaOverrides.first()
        assertEquals(true, decodedOverride.isFavorite)
        assertEquals(null, decodedOverride.framingOverride)
        assertEquals(null, decodedOverride.filterOverride)

        // 2. Legacy JSON without favoriteWeight / isFavorite decodes cleanly to defaults
        val legacyJson = encoded
            .replace(Regex(""",\s*"favoriteWeight"\s*:\s*(\d+|null)"""), "")
            .replace(Regex(""""favoriteWeight"\s*:\s*(\d+|null)\s*,\s*"""), "")
            .replace(Regex(""",\s*"isFavorite"\s*:\s*(true|false)"""), "")
            .replace(Regex(""""isFavorite"\s*:\s*(true|false)\s*,\s*"""), "")
        assertTrue(!legacyJson.contains("favoriteWeight"))
        assertTrue(!legacyJson.contains("isFavorite"))

        val decodedLegacy = BackupSerializer.decode(legacyJson).getOrThrow()
        val legacySettings = requireNotNull(decodedLegacy.settings)
        assertEquals(DEFAULT_FAVORITE_WEIGHT, legacySettings.favoriteWeight)
        assertEquals(DEFAULT_FAVORITE_WEIGHT, legacySettings.toAppSettings().favoriteWeight)
        assertEquals(false, decodedLegacy.albums.first().mediaOverrides.first().isFavorite)
    }

    @Test
    fun favoriteWeightIsReadPerAlbum() {
        // A 1.5.2 backup only knows one weight for the whole app
        val old = """
            {"format": "ultimatewallpapers-backup", "schemaVersion": 1, "appVersion": "1.5.2",
             "settings": {"favoriteWeight": 5}, "albums": [{"name": "A"}, {"name": "B"}]}
        """
        val oldDoc = BackupSerializer.decode(old).getOrThrow()
        assertEquals(listOf(5, 5), oldDoc.albums.map { oldDoc.favoriteWeightOf(it) })

        // An album exported alone by 1.5.2 has no weight at all
        val alone = oldDoc.copy(settings = null)
        assertEquals(null, alone.favoriteWeightOf(alone.albums.first()))

        val doc = oldDoc.copy(
            albums = listOf(BackupAlbum(name = "A", favoriteWeight = 2), BackupAlbum(name = "B", favoriteWeight = 99)),
        )
        val decoded = BackupSerializer.decode(BackupSerializer.encode(doc)).getOrThrow()
        assertEquals(listOf(2, MAX_FAVORITE_WEIGHT), decoded.albums.map { decoded.favoriteWeightOf(it) })
    }
}
