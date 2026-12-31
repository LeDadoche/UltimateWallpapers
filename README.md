# UltimateWallpapers

> [!NOTE]
> **AI Disclosure:** The codebase, UI, and documentation of this project were generated with AI assistance (directed, tested, and configured by the repository maintainer).

Open-source Android Live Wallpaper for dynamic photo and video albums, with per-media framing, visual effects, and zero network permissions.

UltimateWallpapers (v1.5.2) targets Android 14+ (`minSdk 34`) and keeps everything local on your device. It pairs a battery-conscious OpenGL ES 3.0 renderer with Material 3 theming, granular framing controls, and folder-based albums managed exclusively through Android's Storage Access Framework (SAF).

<!--
## Screenshots

Place screenshots under `docs/screenshots/` and uncomment this block:

| Albums & Library | Framing Editor | Appearance & Controls |
| :---: | :---: | :---: |
| ![Albums screen](docs/screenshots/albums.png) | ![Editor screen](docs/screenshots/editor.png) | ![Settings screen](docs/screenshots/settings.png) |
-->

## Features

### Privacy & Local Storage
- **100% local, zero network permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `MANAGE_EXTERNAL_STORAGE`, and `WAKE_LOCK` are explicitly removed from the merged manifest (`tools:node="remove"` in [AndroidManifest.xml](app/src/main/AndroidManifest.xml)).
- **SAF-only media access:** Folders and files are granted strictly through Android's system Storage Access Framework picker.
- **No telemetry or cloud dependencies:** The app never sends data anywhere; optional SMB/network shares can still be used indirectly if mounted through a third-party SAF document provider.
- **Excluded from Android cloud backup:** Albums, settings, and per-media edits are never uploaded to the Google account backup (see [data_extraction_rules.xml](app/src/main/res/xml/data_extraction_rules.xml)). A direct device-to-device transfer to a new phone still carries them over; folders and files must then be re-authorized, because SAF permissions do not follow.
- **Local backup & restore:** Full JSON export and import covering both settings and albums.

### Rendering Engine
- **OpenGL ES 3.0 + Media3 (ExoPlayer):** Unified hardware-accelerated pipeline for photos and videos.
- **Battery-conscious idle behavior:** Static photos only redraw on demand, keeping idle battery usage near zero.

### Visual Effects & Transitions
- **Ambient backdrops:** Multi-pass Dual-Kawase blur (default) or solid color backdrops.
- **Image adjustments:** Isotropic edge fade and color filters.
- **6 transition modes:** None (Cut), Crossfade, Fade to black, Zoom-fade, Slide, and Random.

### Framing & Customization Editor
- **Real-time preview:** Touch zoom and pan directly on the preview surface.
- **Fine positioning:** `±1%` X/Y offset steppers for precise framing.
- **Video trimming:** Built-in trim controls for video wallpapers.
- **Mirror & quarter turns:** Flip a photo horizontally or vertically, or rotate it by 90°.
- **Copy settings:** Reuse the framing, crop and effects of another photo, or give them to several at once.
- **Undo / Redo history:** Revert or reapply edits without losing progress.
- **Flexible viewing modes:** Floating preview and fullscreen editing modes.
- **3-tier settings hierarchy:** `per-media > per-album > global` overrides so broad defaults and one-off tweaks coexist cleanly. Per-media edits follow the file across all albums.

### Albums & Daily Controls
- **Dynamic albums:** Folder-backed albums that update by themselves when files are added or deleted, with folder re-authorization support.
- **Safe sync:** If an SD card or network share is temporarily unreachable, its media, favorites, and framing are kept.
- **Favorites:** Favorite media come back more often in each shuffle cycle (weight adjustable per album).
- **Non-repeating shuffle queue:** Cycles through the album without repeating items, with hold-to-peek preview.
- **Rotation timer:** Unit selector and slider ranging from 15 seconds to 24 hours.
- **Dedicated lock screen album:** Optionally show a different album on the lock screen, with its own rotation mode.
- **Lock screen video handling:** Configurable behavior including natural end-of-playback.
- **Quick controls:** Home screen gestures, Quick Settings tiles (`Next` and `Pause`), a `2x` speed home screen widget, and app shortcuts.

### Material 3 & Localization
- **Themes:** System, Light, Dark, and pure black AMOLED modes.
- **Color palettes:** Android Dynamic Color plus 5 built-in color palettes.
- **Adaptive icon:** 100% native vector adaptive icon with a themed monochrome layer.
- **Languages:** English (default) and French, with Android 14+ per-app language support.

## Requirements

- Android 14+ (`minSdk 34`, `targetSdk 36`)
- Device supporting OpenGL ES 3.0 and Android Live Wallpapers (`android.software.live_wallpaper`)

## Building from Source

### Prerequisites
- JDK 17 (configured in [app/build.gradle.kts](app/build.gradle.kts))
- Android SDK with API 36 (`compileSdk 36`)

On Windows PowerShell, replace `./gradlew` with `.\gradlew.bat` in the commands below.

### Debug Build
```bash
./gradlew assembleDebug
```
The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Unit Tests
```bash
./gradlew testDebugUnitTest
```

The tests also draw the main screens without a device (Robolectric), in English and French, and fail when a text is cut. The first run downloads the Android runtime used for that. To keep the pictures in `app/build/screens`:
```bash
./gradlew testDebugUnitTest -PrecordScreens
```
The OpenGL preview stays empty in these pictures; only a real device shows it.

### Signed Release Build
Release builds enable R8 minification, resource shrinking, and APK Signature Scheme v2/v3/v4 (v1 is disabled).

1. Generate a local PKCS12 keystore outside the repository if you do not have one:
   ```bash
   keytool -genkeypair -v -keystore ~/.ultimatewallpapers/release.jks -storetype PKCS12 \
     -alias ultimatewallpapers -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Copy [keystore.properties.example](keystore.properties.example) to `keystore.properties` (ignored by Git) and fill in `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. Use forward slashes in `storeFile`, even on Windows.
3. Build the release APK:
   ```bash
   ./gradlew assembleRelease
   ```
   The APK is written to `app/build/outputs/apk/release/app-release.apk`.

To install on a connected device via `adb`:
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

Keep a backup of your keystore and `keystore.properties` so future builds can update the app in place without losing local data.

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **Rendering & Media:** OpenGL ES 3.0, AndroidX Media3 (ExoPlayer)
- **Persistence:** Room (SQLite via KSP), DataStore Preferences, `kotlinx.serialization` (JSON)
- **Testing:** JUnit, `kotlinx-coroutines-test`, Robolectric, Roborazzi

## Contributing

Bug reports, translation improvements, and pull requests are welcome. Because the app intentionally ships without network permissions or telemetry, please keep changes strictly offline and verify unit tests with `./gradlew testDebugUnitTest` before submitting.

## License

Licensed under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)**. See [LICENSE](LICENSE) for the full text.
