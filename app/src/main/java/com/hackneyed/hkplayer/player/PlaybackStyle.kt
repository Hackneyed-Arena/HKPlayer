package com.hackneyed.hkplayer.player

/**
 * Current subtitle appearance and audio tuning, mirrored from
 * [com.hackneyed.hkplayer.data.SettingsStore] so the player backends can read
 * it when they initialize.
 */
object PlaybackStyle {
    @Volatile
    var subtitleScale: Float = 1f

    /** 0 = low, 1 = default, 2 = high. */
    @Volatile
    var subtitlePosition: Int = 1

    /** Draw an outline/shadow around subtitle text. */
    @Volatile
    var subtitleOutline: Boolean = true

    /** Positive values show subtitles later, negative earlier. */
    @Volatile
    var subtitleDelayMs: Long = 0L

    /** Positive values delay the audio, negative play it earlier. */
    @Volatile
    var audioDelayMs: Long = 0L

    /** Linear gain applied on top of the normal volume: 1f = 100%, 2f = 200%. */
    @Volatile
    var volumeBoost: Float = 1f

    /** Even out loud dialogue and quiet whispers (libmpv only). */
    @Volatile
    var dialogueNormalization: Boolean = false
}
