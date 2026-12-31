// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.screens

import android.app.Application
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.AppThemeMode
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.ui.AppSnackbar
import io.github.ultimatewallpapers.ui.FavoriteFrequencyCard
import io.github.ultimatewallpapers.ui.HomeScreen
import io.github.ultimatewallpapers.ui.ScreenPreview
import io.github.ultimatewallpapers.ui.SettingsHome
import io.github.ultimatewallpapers.ui.SettingsPage
import io.github.ultimatewallpapers.ui.SettingsPageScreen
import io.github.ultimatewallpapers.ui.WallpaperChoiceScreen
import io.github.ultimatewallpapers.ui.WallpaperTarget
import io.github.ultimatewallpapers.ui.framing.FramingEditorTab
import io.github.ultimatewallpapers.ui.theme.UltimateWallpapersTheme
import io.github.ultimatewallpapers.wallpaper.WallpaperRuntimeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.text.NumberFormat

/**
 * Draws the screens without a phone, and fails when a text is cut.
 * The OpenGL preview stays empty here: only a real device can show it.
 *
 * `./gradlew testDebugUnitTest -PrecordScreens` also writes the pictures to `app/build/screens`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ScreenRenderTest(private val variant: Variant) {

    data class Variant(
        val language: String,
        val isDark: Boolean,
        val size: String = "w411dp-h914dp",
        val fontScale: Float = 1f,
    ) {
        val label = listOfNotNull(
            language,
            if (isDark) "dark" else "light",
            size.takeIf { it != "w411dp-h914dp" }?.replace("dp", ""),
            fontScale.takeIf { it != 1f }?.let { "font$it" },
        ).joinToString("_")

        override fun toString() = label
    }

    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain
        .outerRule(object : ExternalResource() {
            override fun before() {
                val night = if (variant.isDark) "night" else "notnight"
                RuntimeEnvironment.setQualifiers("${variant.language}-${variant.size}-$night-420dpi")
                RuntimeEnvironment.setFontScale(variant.fontScale)
                // Robolectric leaves these constants empty, and the renderer reads them when it is created
                fillEglConstant("EGL_NO_DISPLAY", EGLDisplay::class.java)
                fillEglConstant("EGL_NO_CONTEXT", EGLContext::class.java)
                fillEglConstant("EGL_NO_SURFACE", EGLSurface::class.java)
            }
        })
        .around(compose)

    private fun fillEglConstant(name: String, type: Class<*>) {
        if (ReflectionHelpers.getStaticField<Any?>(EGL14::class.java, name) != null) return
        val none = ReflectionHelpers.callConstructor(type, ClassParameter.from(Long::class.javaPrimitiveType, 0L))
        ReflectionHelpers.setStaticField(EGL14::class.java, name, none)
    }

    private val french get() = variant.language.startsWith("fr")
    private fun string(id: Int) = compose.activity.getString(id)

    private fun media(id: Long, type: MediaType = MediaType.PHOTO) = MediaItemEntity(
        id = id,
        albumId = 1L,
        sourceId = 1L,
        documentUri = "content://test/$id",
        displayName = "IMG_$id.jpg",
        mediaType = type,
        mimeType = if (type == MediaType.PHOTO) "image/jpeg" else "video/mp4",
        isFavorite = id == 1L,
    )

    private val photos = (1L..3_748L).map { media(it) }
    private val albums = listOf(
        AlbumSummary(1L, if (french) "Paysages de montagne" else "Mountain landscapes", true, 0L, 3_748, 12, 2),
        AlbumSummary(2L, if (french) "Famille" else "Family", false, 0L, 215, 0, 1),
        AlbumSummary(3L, if (french) "Vidéos" else "Videos", false, 0L, 0, 34, 1),
    )
    private val config = EffectiveVisualConfig(FramingConfig(), FilterConfig())
    private val preview = ScreenPreview(media(1L), config)
    private val running = WallpaperRuntimeStatus(isServiceRunning = true, currentMediaId = 1L, slotDurationMs = 300_000L)
    private val settings = AppSettings(timerIntervalSeconds = 300)

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            UltimateWallpapersTheme(themeMode = AppThemeMode.SYSTEM) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(modifier = Modifier.fillMaxSize()) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun check(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screens/${variant.label}/$name.png")
        assertNoCutText(name)
    }

    /** Names of albums may be shortened, since they can be of any length. Everything else must be readable. */
    private fun assertNoCutText(name: String) {
        val albumNames = albums.map { it.name }
        val cutTexts = compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { node -> layoutOf(node)?.let(::isCut) == true }
            .mapNotNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } }
            .filterNot { it in albumNames }
        assertEquals("Cut texts on ${variant.label}/$name", emptyList<String>(), cutTexts)
    }

    // hasVisualOverflow alone is also true for texts that fit, because of rounding
    private fun isCut(layout: TextLayoutResult): Boolean {
        val lines = 0 until layout.lineCount
        return lines.any { layout.isLineEllipsized(it) } ||
            layout.multiParagraph.didExceedMaxLines ||
            layout.multiParagraph.height > layout.size.height + 1f ||
            lines.any { layout.getLineRight(it) - layout.getLineLeft(it) > layout.size.width + 1f }
    }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()
    }

    @Composable
    private fun Home(status: WallpaperRuntimeStatus, hasPreview: Boolean = true) = HomeScreen(
        homeAlbum = albums[0].takeIf { hasPreview },
        lockAlbum = null,
        homePreview = preview.takeIf { hasPreview },
        lockPreview = null,
        settings = settings,
        status = status,
        onOpenSettings = {},
        onCustomize = {},
        onChange = {},
        onApplyLiveWallpaper = {},
        onPrevious = {},
        onNext = {},
        onTogglePause = {},
        onOpenQueue = {},
    )

    @Test
    fun home() {
        show { Home(running) }
        check("home")
    }

    @Test
    fun homeNotApplied() {
        show { Home(WallpaperRuntimeStatus()) }
        check("home_not_applied")
    }

    @Test
    fun homeEmpty() {
        show { Home(WallpaperRuntimeStatus(), hasPreview = false) }
        check("home_empty")
    }

    private fun showChoice(target: WallpaperTarget, settings: AppSettings) = show {
        WallpaperChoiceScreen(
            target = target,
            albums = albums,
            albumCovers = emptyMap(),
            preview = preview,
            settings = settings,
            isServiceRunning = true,
            isBusy = false,
            onBack = {},
            onFrame = {},
            onFollowHomeChanged = {},
            onPickFolder = {},
            onPickFiles = {},
            onUseAlbum = {},
            onCreateAlbum = {},
            onRotationEnabledChanged = {},
            onIntervalSelected = {},
            onLockRotationModeSelected = {},
            onApplyLiveWallpaper = {},
        )
    }

    @Test
    fun choiceHome() {
        showChoice(WallpaperTarget.HOME, settings)
        check("choice_home")
        compose.onNodeWithText(string(R.string.timer_desc)).performScrollTo()
        check("choice_home_bottom")
    }

    @Test
    fun choiceLock() {
        showChoice(WallpaperTarget.LOCK, settings.copy(lockScreenAlbumId = 2L))
        check("choice_lock")
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun choiceSource() {
        showChoice(WallpaperTarget.HOME, settings)
        compose.onNodeWithText(string(R.string.choice_pick_photos)).performClick()
        compose.waitForIdle()
        captureScreenRoboImage("build/screens/${variant.label}/choice_source.png")
    }

    @Test
    fun settingsHome() {
        show { SettingsHome(onBack = {}, onOpenAlbums = {}, onOpenPage = {}) }
        check("settings")
    }

    private fun checkPage(page: SettingsPage) {
        show {
            SettingsPageScreen(
                page = page,
                settings = settings,
                isBackupBusy = false,
                onBack = {},
                onThemeModeSelected = {},
                onUseDynamicColorChanged = {},
                onColorPaletteSelected = {},
                onLongVideoBehaviorSelected = {},
                onPlayVideoOnLockScreenChanged = {},
                onReshuffleOnServiceRestartChanged = {},
                onTransitionModeSelected = {},
                onTransitionDurationChanged = {},
                onSingleTapPauseChanged = {},
                onEdgeHold2xChanged = {},
                onDoubleTapChanged = {},
                onTripleTapChanged = {},
                onOpenQueue = {},
                onExportFullBackup = {},
                onImportBackup = {},
                onApplyLiveWallpaper = {},
            )
        }
        check("settings_${page.name.lowercase()}")
    }

    @Test fun settingsVideo() = checkPage(SettingsPage.VIDEO)
    @Test fun settingsGestures() = checkPage(SettingsPage.GESTURES)
    @Test fun settingsAppearance() = checkPage(SettingsPage.APPEARANCE)
    @Test fun settingsBackup() = checkPage(SettingsPage.BACKUP)
    @Test fun settingsAdvanced() = checkPage(SettingsPage.ADVANCED)

    @Test
    fun albumFavoriteFrequency() {
        show { FavoriteFrequencyCard(weight = 3, onWeightSelected = {}) }
        check("album_favorite_frequency")
    }

    private fun showEditor(
        framing: FramingConfig = FramingConfig(),
        filters: FilterConfig = FilterConfig(),
        albumMedia: List<MediaItemEntity> = photos.take(30),
        canReturn: Boolean = false,
        onCopySettingsFrom: (MediaItemEntity) -> Unit = {},
        onCopySettingsTo: (Set<Long>) -> Unit = {},
    ) = show {
        var draft by remember { mutableStateOf(EffectiveVisualConfig(framing, filters)) }
        FramingEditorTab(
            albumName = albums[0].name,
            albumMedia = albumMedia,
            queue = photos,
            queueAnchor = 1_233,
            editingMedia = photos[1_233],
            previousMediaId = null,
            liveMediaId = 1L,
            draftConfig = draft,
            isSaving = false,
            onlyUnframed = false,
            undoCount = 2,
            redoCount = 1,
            settings = settings,
            onBack = {},
            onGoToNeighbor = {},
            onOnlyUnframedChanged = {},
            onSelectMediaToEdit = {},
            onSelectCurrentLiveMedia = {},
            canReturnToLeftMedia = canReturn,
            onReturnToLeftMedia = {},
            onUpdateDraftFraming = { updated, _ -> draft = draft.copy(framing = updated) },
            onUpdateDraftFilters = { updated, _ -> draft = draft.copy(filters = updated) },
            onUndoLastEdit = {},
            onRedoLastEdit = {},
            onResetAll = {},
            onCopySettingsFrom = onCopySettingsFrom,
            onCopySettingsTo = onCopySettingsTo,
            onTransitionModeSelected = {},
            onTransitionDurationChanged = {},
            onStartFromThisWallpaper = {},
            onResetMediaOverride = {},
            onApplyToAlbum = {},
            onSaveGlobalDefault = {},
            onToggleFavorite = {},
        )
    }

    private val editedFraming =
        FramingConfig(zoom = 1.25f, offsetX = -0.12f, offsetY = 0.08f, rotationDegrees = -135f, cropTop = 0.12f, cropLeft = 0.1f)
    private val editedFilters =
        FilterConfig(brightness = -0.25f, contrast = 1.35f, saturation = 1.8f, blurStrength = 1f, vignetteStrength = 0.4f)

    @Test
    fun editorFraming() {
        showEditor()
        check("editor_framing")
        compose.onAllNodesWithText(string(R.string.editor_mirror))[0].performScrollTo()
        check("editor_framing_bottom")
    }

    @Test
    fun editorFramingEdited() {
        showEditor(editedFraming, editedFilters)
        check("editor_framing_edited")
        compose.onNodeWithText(string(R.string.framing_fit_after_rotation)).performScrollTo()
        check("editor_framing_edited_bottom")
    }

    @Test
    fun editorEffects() {
        showEditor(editedFraming, editedFilters)
        compose.onNodeWithText(string(R.string.editor_tab_effects)).performClick()
        check("editor_effects")
    }

    /** Two folders whose photos alternate in the album, the edited photo (1 234) being in "Summer". */
    private val twoFolders = photos.subList(1_213, 1_243).map {
        val folder = if (it.id % 2 == 0L) "Summer" else "Winter"
        val tree = "content://com.android.externalstorage.documents/tree/primary%3APictures"
        it.copy(documentUri = "$tree/document/primary%3APictures%2F$folder%2F${it.displayName}")
    }

    private fun openCopySheet() {
        compose.onNodeWithText(string(R.string.editor_copy)).performClick()
        compose.waitForIdle()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun checkCopySheet(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/screens/${variant.label}/$name.png")
        assertNoCutText(name)
    }

    private fun numberOf(id: Long) = NumberFormat.getIntegerInstance()
        .format(twoFolders.indexOfFirst { it.id == id } + 1)

    @Test
    fun editorCopyOpensOnTheFolder() {
        var source: MediaItemEntity? = null
        showEditor(albumMedia = twoFolders, onCopySettingsFrom = { source = it })
        openCopySheet()
        checkCopySheet("editor_copy_folder")
        compose.onNodeWithText(numberOf(1_231L)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.copy_settings_take)).performClick()
        assertEquals("The photo before it in the same folder", 1_232L, source?.id)
    }

    @Test
    fun editorCopyShowsTheWholeAlbum() {
        var receivers = emptySet<Long>()
        showEditor(albumMedia = twoFolders, onCopySettingsTo = { receivers = it })
        openCopySheet()
        compose.onNodeWithText(string(R.string.copy_settings_whole_album)).performClick()
        compose.onNodeWithText(string(R.string.copy_settings_to)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(numberOf(1_235L)).performClick()
        checkCopySheet("editor_copy_album")
        compose.onNodeWithText(
            compose.activity.resources.getQuantityString(R.plurals.copy_settings_apply_to, 1, 1),
        ).performClick()
        assertEquals(setOf(1_235L), receivers)
    }

    @Test
    fun editorCrop() {
        showEditor(editedFraming, editedFilters)
        compose.onNodeWithText(string(R.string.editor_tab_crop)).performClick()
        check("editor_crop")
    }

    @Test
    fun editorMore() {
        showEditor()
        compose.onNodeWithText(string(R.string.editor_tab_more)).performClick()
        check("editor_more")
        compose.onNodeWithText(string(R.string.more_this_photo)).performClick()
        check("editor_more_open")
        compose.onNodeWithText(string(R.string.more_floating_preview)).performScrollTo().performClick()
        check("editor_floating")
        fun boundsOf(id: Int) = compose.onNodeWithContentDescription(string(id)).getBoundsInRoot()
        assertTrue(
            "The floating window hides the arrows",
            boundsOf(R.string.cd_framing_drag_preview).top > boundsOf(R.string.cd_editor_next_photo).bottom,
        )
        val before = boundsOf(R.string.cd_framing_drag_preview)
        compose.onNodeWithContentDescription(string(R.string.cd_framing_drag_preview)).performTouchInput {
            swipe(center, center + Offset(-100.dp.toPx(), -100.dp.toPx()))
        }
        compose.waitForIdle()
        val after = boundsOf(R.string.cd_framing_drag_preview)
        // The start of the gesture only serves to recognize it
        assertTrue("The floating window does not follow the finger", before.left - after.left in 75.dp..101.dp)
        assertTrue("The floating window does not follow the finger", before.top - after.top in 75.dp..101.dp)
    }

    @Test
    fun editorFullscreen() {
        showEditor()
        compose.onNode(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf(string(R.string.cd_framing_expand_fullscreen)),
            ),
        ).performClick()
        check("editor_fullscreen")
    }

    @Test
    fun editorAfterFollowingTheWallpaper() {
        showEditor(canReturn = true)
        compose.onNodeWithText(string(R.string.editor_return)).assertIsDisplayed()
        check("editor_return")
    }

    @Test
    fun message() {
        show {
            val host = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                host.showSnackbar(string(R.string.snackbar_folder_deleted).format("Photos"), string(R.string.action_undo))
            }
            SnackbarHost(host) { AppSnackbar(it) }
        }
        compose.onNodeWithText(string(R.string.action_undo)).assertIsDisplayed()
        check("message")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun variants(): List<Array<Any>> = listOf(
            Variant("fr-rFR", isDark = false),
            Variant("fr-rFR", isDark = true),
            Variant("en-rUS", isDark = false),
            Variant("en-rUS", isDark = true),
            Variant("fr-rFR", isDark = false, size = "w360dp-h640dp"),
            Variant("en-rUS", isDark = false, size = "w360dp-h640dp"),
            Variant("fr-rFR", isDark = false, fontScale = 1.3f),
            Variant("en-rUS", isDark = false, fontScale = 1.3f),
        ).map { arrayOf(it) }
    }
}
