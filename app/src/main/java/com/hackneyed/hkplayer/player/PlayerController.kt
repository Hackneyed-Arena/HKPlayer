package com.hackneyed.hkplayer.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.StateFlow

/** How the video surface maps the picture into the viewport. */
enum class ResizeMode(val label: String) {
    FIT("Fit"),
    FILL("Fill (crop)"),
    SIXTEEN_NINE("16:9"),
    FOUR_THREE("4:3"),
    ONE_ONE("1:1")
}

/** One selectable audio or subtitle track. */
data class TrackOption(
    val id: String,
    val label: String,
    val selected: Boolean
)

/** Immutable snapshot of everything the player UI needs to render. */
data class PlayerState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val isSeekable: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val resizeMode: ResizeMode = ResizeMode.FIT,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesEnabled: Boolean = false,
    val videoCodec: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoFps: Float = 0f,
    val videoBitrate: Int = 0,
    val audioCodec: String? = null,
    val audioSampleRate: Int = 0,
    val audioChannels: Int = 0,
    val audioBitrate: Int = 0,
    val decoder: String? = null,
    val engineName: String = "",
    val errorMessage: String? = null,
    val isEnded: Boolean = false,
    /** Reported dynamic range: SDR, HDR10, HLG or Dolby Vision. */
    val dynamicRange: String? = null
)

/**
 * Backend-agnostic playback contract. The UI only ever talks to this
 * interface, so the current Media3 ExoPlayer implementation can be replaced
 * by a LibVLC implementation without touching any screen code.
 */
interface PlayerController {
    val state: StateFlow<PlayerState>

    fun play()
    fun pause()
    fun togglePlay()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)

    /**
     * Seek while scrubbing (slider / swipe). Backends may land on a nearby
     * keyframe for speed; defaults to an exact [seekTo].
     */
    fun scrubTo(positionMs: Long) = seekTo(positionMs)
    fun setSpeed(speed: Float)
    fun setResizeMode(mode: ResizeMode)

    /** Mute or unmute output without losing the volume level. */
    fun setMuted(muted: Boolean) {}

    /** Pause and move exactly one frame forward or backward. */
    fun stepFrame(forward: Boolean) {}

    /** Select an audio track by [TrackOption.id], or null for the default. */
    fun selectAudioTrack(id: String?)

    /** Select a subtitle track by id, or null to disable subtitles. */
    fun selectSubtitleTrack(id: String?)

    /** Load an external subtitle file (.srt, .ass, .vtt, ...) for the current media. */
    fun addExternalSubtitle(uri: android.net.Uri) {}

    /** Shift subtitle timing in milliseconds (positive = later). */
    fun setSubtitleDelay(delayMs: Long) {}

    /** Shift audio timing in milliseconds (positive = later). */
    fun setAudioDelay(delayMs: Long) {}

    /** Linear volume gain above the normal level: 1f = 100%, 2f = 200%. */
    fun setVolumeBoost(boost: Float) {}

    /** Even out loud and quiet passages. Backends without support ignore it. */
    fun setDialogueNormalization(enabled: Boolean) {}

    fun release()

    /** The actual video surface, provided by the backend implementation. */
    @Composable
    fun VideoSurface(modifier: Modifier)
}
