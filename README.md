<div align="center">

<img src="docs/logo.png" width="120" alt="HK Player logo" />

# HK Player

A native Android video player built with Kotlin, Jetpack Compose and Material 3,
backed by Media3 ExoPlayer with a libmpv fallback.

[Download the latest release](https://github.com/Hackneyed-Arena/HKPlayer/releases/latest) •
[Third-party notices](THIRD_PARTY_NOTICES.md) •
[GPL-3.0-or-later](LICENSE)

</div>

---

<div align="center">
  <img src="docs/screenshots/ui-preview-gradient.png" alt="HK Player preview" width="820" />
</div>

---

## About

HK Player is a local and network video player for Android. It reads the device
media library through MediaStore, plays almost anything through ExoPlayer or
libmpv, and stays out of the way while watching: gestures, a tap-to-hide HUD,
resume positions, background audio and a full set of audio/subtitle controls.

- **Package**: `com.hackneyed.hkplayer`
- **Minimum Android**: 12 (API 32) - target/compile SDK 37
- **Engines**: Media3 ExoPlayer (default) with automatic libmpv fallback
- **Theming**: Material You (Monet) dynamic colors

## Features

**Library**
- One UI style collapsible header, folders with video counts and sizes, NEW badges
- Global search across folders and files, sorting, pull-to-refresh
- Optional continue-watching shelf, folder hiding (restore from Settings)
- Thumbnail regeneration

**Browsing**
- List or grid view, filters (Unwatched / In progress / 4K / HDR)
- Codec, container and HDR badges, watched-progress bars
- Multi-select batch actions: share, delete (via MediaStore), mark watched/unwatched

**Player**
- ExoPlayer default, libmpv fallback for unseekable or unsupported media
- Hardware decoding, software audio decoding (Dolby, DTS, ...) via FFmpeg
- Embedded and external subtitles, audio/subtitle track selection
- Tap-to-toggle HUD, ±10 s, scrubber, speed 0.75-2x
- Aspect presets (Fit / Fill / 16:9 / 4:3 / 1:1), rotate, auto-orientation
- PiP (manual and automatic), A-B repeat, hold-to-2x, double-tap seek
- Swipe gestures for brightness, volume and seek; pinch-to-zoom and pan
- Frame stepping, keyboard shortcuts, lock mode
- Resume positions, remaining-time toggle, next-video autoplay
- Background audio-only mode with media-session notification

**Audio & subtitles**
- Volume boost above 100% (200% on ExoPlayer, 150% on libmpv)
- Subtitle size/position/outline, subtitle and audio delay, in-player sync sheet
- Dialogue normalization and sidecar subtitle auto-matching (libmpv)

**Network**
- Paste a URL, M3U8 or RTSP stream; recent streams and bookmarks
- Stream telemetry (network, engine, codecs, HDR, position)
- WebDAV share browsing with Keystore-encrypted credentials

**Platform**
- ACTION_VIEW deep links ("Open with HK Player")
- PIN + biometric app lock with recovery code
- SD card / USB OTG volumes, partial-access banner
- Edge-to-edge UI, immersive player, audio focus handling

**Updater**
- In-app update checks against this repository's GitHub releases
- Downloads the matching ABI APK, verifies its signature and hands it to the
  system installer - no browser needed

## Downloads

APKs are published on the [Releases](https://github.com/Hackneyed-Arena/HKPlayer/releases/latest)
page. Each release contains one APK per ABI:

| APK | Devices |
| --- | --- |
| `app-arm64-v8a-release.apk` | Most modern phones and tablets |
| `app-armeabi-v7a-release.apk` | Older 32-bit ARM devices |
| `app-x86_64-release.apk` | x86_64 emulators / ChromeOS |
| `app-x86-release.apk` | x86 emulators |

The app can also update itself: release notes are read from the GitHub release
body and the APK matching the device ABI is downloaded in-app.

## Building

Requirements: JDK 17+, Android SDK 37. Android Studio is optional.

```bash
git clone https://github.com/Hackneyed-Arena/HKPlayer.git
cd HKPlayer

./gradlew assembleDebug        # debuggable build
./gradlew assembleBenchmark    # non-debuggable, debug-signed: judge real performance
./gradlew assembleRelease      # signed release (needs keystore.properties)
./gradlew testDebugUnitTest    # JVM unit tests
```

Install on a connected device (ABI splits are enabled, so pick the APK for the
device):

```bash
adb install -r app/build/outputs/apk/benchmark/HKPlayer-1.0-arm64-v8a.apk
```

> Use the `benchmark` variant when judging UI performance: debug builds run
> interpreted on ART and make long lists stutter.

### Release signing

`assembleRelease` reads `keystore.properties` from the repository root (it is
git-ignored):

```properties
storeFile=/path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without that file the release APKs are unsigned.

### Rebuilding libmpv (optional)

A normal build works without this. Rebuild libmpv only if you want the extra
audio features on the libmpv engine:

The published `dev.jdtech.mpv:libmpv` AAR ships a minimal FFmpeg whose
libavfilter has no `alimiter`/`dynaudnorm` (or `aresample`) filters. Without
them the libmpv engine cannot limit boosted audio or even out dialogue, so:

| Feature | With the published AAR | With a rebuilt AAR |
| --- | --- | --- |
| Volume boost on libmpv | silently unavailable | up to 200% through a lookahead limiter |
| Dialogue normalization | does nothing | works |

ExoPlayer is unaffected - it uses Android's own audio effects.

```bash
tools/libmpv/build-libmpv.sh      # first run needs network + NDK
```

It installs `app/libs/libmpv-local.aar` (git-ignored); Gradle picks it up
automatically and falls back to the published artifact otherwise. See
[tools/libmpv](tools/libmpv) for details.

## Architecture

```
app/src/main/java/com/hackneyed/hkplayer/
├── MainActivity.kt              permissions, NavHost routes, deep links, app lock
├── data/                        MediaStore library, playback store, settings,
│                                WebDAV client, subtitle matching, updater
├── playback/                    foreground media session + notification
├── player/                      PlayerController contract, ExoPlayer and
│                                libmpv backends, fallback controller
└── ui/                          Compose screens: library, folder, all videos,
                                 network, history, player, settings, lock
```

The UI only talks to `PlayerController`; `FallbackPlayerController` runs
ExoPlayer first and hands over to libmpv on errors or unseekable media. Files
that had to fall back are remembered, so they open directly in mpv next time.

## Permissions

- `READ_MEDIA_VIDEO` (and `READ_MEDIA_VISUAL_USER_SELECTED` on Android 14+)
- `INTERNET` for network streams, WebDAV and update checks
- `POST_NOTIFICATIONS` for the playback notification
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` for background audio
- `REQUEST_INSTALL_PACKAGES` for in-app updates
- `USE_BIOMETRIC` for the optional app lock

## Troubleshooting

**Network playback or update checks fail but Wi-Fi/mobile data works:** check
Developer options → *Restricted networking mode* and turn it off. It blocks all
app networking, and apps cannot detect or change it themselves (Android 12+
hides that setting from apps).

## License

HK Player is licensed under the
[GNU General Public License v3.0 or later](LICENSE).

It links GPLv3 components (libmpv/FFmpeg, the Jellyfin Media3 FFmpeg decoder)
and Apache-2.0 libraries (AndroidX, Compose, Media3, Coil, ...). See
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for the complete list; the same
notices and license texts are available in the app under *About HK Player →
Licenses*.
