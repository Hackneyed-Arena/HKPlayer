package com.hackneyed.hkplayer.player

/**
 * Current subtitle appearance, mirrored from [com.hackneyed.hkplayer.data.SettingsStore]
 * so the player backends can read it when they initialize.
 */
object PlaybackStyle {
    @Volatile
    var subtitleScale: Float = 1f

    /** 0 = low, 1 = default, 2 = high. */
    @Volatile
    var subtitlePosition: Int = 1
}
