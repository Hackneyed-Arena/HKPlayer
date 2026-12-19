# Third-party notices

HK Player is licensed under **GPL-3.0-or-later** (see `LICENSE`). It links or
bundles the following third-party components.

## GNU General Public License v3

- **libmpv / mpv** - https://github.com/mpv-player/mpv - GPL-2.0-or-later.
  The `dev.jdtech.mpv:libmpv` Android binaries are effectively
  GPL-3.0-or-later because they link FFmpeg built with `--enable-gpl
  --enable-version3`.
- **FFmpeg** - https://ffmpeg.org - GPL-3.0-or-later (built with
  `--enable-gpl --enable-version3`). The exact build recipe is in
  `tools/libmpv/`.
- **Media3 FFmpeg decoder** (`org.jellyfin.media3:media3-ffmpeg-decoder`) -
  https://github.com/jellyfin - GPL-3.0.
- **libmpv-android** (`dev.jdtech.mpv:libmpv`) - MIT-licensed wrapper code -
  https://github.com/jarnedemeulemeester/libmpv-android.
- **Lua** - https://www.lua.org - MIT (statically linked into libmpv).

## Apache License 2.0

- **AndroidX / Jetpack Compose / Media3** - https://developer.android.com/jetpack
- **Material Icons** - https://fonts.google.com/icons
- **Coil** - https://github.com/coil-kt/coil

## Test-only (not distributed)

- **JUnit 4** - https://junit.org - EPL-1.0.
