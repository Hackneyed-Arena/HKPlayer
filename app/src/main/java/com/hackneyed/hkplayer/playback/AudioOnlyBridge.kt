package com.hackneyed.hkplayer.playback

/**
 * Connects the media-session notification to the on-screen player without
 * moving playback out of the Compose screen. The service owns the media
 * session / foreground notification; the player registers callbacks here.
 */
object AudioOnlyBridge {
    /** True while [PlaybackService] is running its foreground session. */
    @Volatile
    var serviceActive: Boolean = false

    @Volatile
    var onPlay: (() -> Unit)? = null

    @Volatile
    var onPause: (() -> Unit)? = null

    @Volatile
    var onSeekTo: ((Long) -> Unit)? = null

    @Volatile
    var onStop: (() -> Unit)? = null

    fun clear() {
        onPlay = null
        onPause = null
        onSeekTo = null
        onStop = null
    }
}
