package com.hackneyed.hkplayer.player

import android.content.Context
import android.view.MotionEvent
import android.graphics.Color as AndroidColor
import android.media.audiofx.LoudnessEnhancer
import android.provider.OpenableColumns
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Media3 ExoPlayer implementation of [PlayerController].
 *
 * Swapping the backend later (e.g. to LibVLC) means writing another
 * implementation of the same interface - the Compose UI stays untouched.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ExoPlayerController(
    context: Context,
    mediaUri: Uri,
    startPositionMs: Long = 0L,
    /** Filesystem path resolved by the library; avoids MediaProvider. */
    knownPath: String? = null
) : PlayerController {

    private val appContext = context.applicationContext

    private val player: ExoPlayer = ExoPlayer.Builder(
        context.applicationContext,
        DefaultRenderersFactory(context.applicationContext)
            // Fall back to the bundled FFmpeg software decoders (Dolby,
            // DTS, ...) only for formats the platform cannot decode.
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
    ).build().apply {
        // Let ExoPlayer handle audio focus (pause on loss, duck when asked).
        setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        val directPath = knownPath?.takeIf {
            it.isNotBlank() && java.io.File(it).canRead()
        }
        if (mediaUri.scheme == "rtsp" || mediaUri.scheme == "rtsps") {
            setMediaSource(RtspMediaSource.Factory().createMediaSource(MediaItem.fromUri(mediaUri)))
        } else if (directPath != null) {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(java.io.File(directPath))))
        } else {
            setMediaItem(MediaItem.fromUri(mediaUri))
        }
        prepare()
        if (startPositionMs > 0) seekTo(startPositionMs)
        playWhenReady = true
    }

    private val _state = MutableStateFlow(PlayerState())
    override val state = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var videoDecoderName: String? = null
    private var audioDecoderName: String? = null

    /**
     * ExoPlayer's volume is capped at 1.0, so extra gain goes through a
     * [LoudnessEnhancer] attached to its audio session instead. The session
     * only exists once the audio sink is initialized, so the effect is
     * attached from [Player.Listener.onAudioSessionIdChanged] (creating it
     * earlier fails with AudioEffect.ERROR_INVALID_OPERATION).
     */
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var enhancerSessionId = C.AUDIO_SESSION_ID_UNSET
    private var volumeBoost = 1f

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachLoudnessEnhancer(audioSessionId)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: "Unable to play this video"
                )
            }
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            videoDecoderName = decoderName
            refresh()
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            audioDecoderName = decoderName
            refresh()
        }
    }

    init {
        player.addListener(listener)
        player.addAnalyticsListener(analyticsListener)
        attachLoudnessEnhancer(player.audioSessionId)
        scope.launch {
            while (isActive) {
                if (player.playWhenReady) syncPosition()
                delay(250)
            }
        }
        refresh()
    }

    private fun syncPosition() {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        _state.update {
            it.copy(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = if (duration > 0) duration else it.durationMs
            )
        }
    }

    private fun refresh() {
        val groups = player.currentTracks.groups
        val audio = mutableListOf<TrackOption>()
        val subtitles = mutableListOf<TrackOption>()
        var videoCodec: String? = null
        var videoWidth = 0
        var videoHeight = 0
        var videoRotation = 0
        var videoFps = 0f
        var videoBitrate = 0
        var dynamicRange: String? = null
        var audioCodec: String? = null
        var audioSampleRate = 0
        var audioChannels = 0
        var audioBitrate = 0

        groups.forEachIndexed { groupIndex, group ->
            val format = (0 until group.length)
                .map { group.getTrackFormat(it) }
                .firstOrNull()
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    val selectedFormat = (0 until group.length)
                        .firstOrNull { group.isTrackSelected(it) }
                        ?.let(group::getTrackFormat)
                    val infoFormat = selectedFormat ?: format
                    videoCodec = videoCodec ?: infoFormat?.sampleMimeType?.let(::videoCodecName)
                    dynamicRange = dynamicRange
                        ?: selectedFormat?.let(::hdrTypeName)
                        ?: format?.let(::hdrTypeName)
                    videoWidth = videoWidth.coerceAtLeast(infoFormat?.width ?: 0)
                    videoHeight = videoHeight.coerceAtLeast(infoFormat?.height ?: 0)
                    if (infoFormat != null && infoFormat.frameRate > 0f) videoFps = infoFormat.frameRate
                    if (infoFormat != null && infoFormat.bitrate > 0) videoBitrate = infoFormat.bitrate
                    if (format != null && format.rotationDegrees != 0) {
                        videoRotation = format.rotationDegrees
                    }
                }

                C.TRACK_TYPE_AUDIO -> {
                    for (trackIndex in 0 until group.length) {
                        val trackFormat = group.getTrackFormat(trackIndex)
                        audio += TrackOption(
                            id = "$groupIndex:$trackIndex",
                            label = audioTrackLabel(trackFormat),
                            selected = group.isTrackSelected(trackIndex)
                        )
                        if (group.isTrackSelected(trackIndex)) {
                            audioCodec = trackFormat.sampleMimeType?.let(::audioCodecName)
                            audioSampleRate = trackFormat.sampleRate
                            audioChannels = trackFormat.channelCount
                            audioBitrate = trackFormat.bitrate
                        }
                    }
                    if (audioCodec == null && format != null) {
                        audioCodec = format.sampleMimeType?.let(::audioCodecName)
                        audioSampleRate = format.sampleRate
                        audioChannels = format.channelCount
                        audioBitrate = format.bitrate
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (trackIndex in 0 until group.length) {
                        val trackFormat = group.getTrackFormat(trackIndex)
                        subtitles += TrackOption(
                            id = "$groupIndex:$trackIndex",
                            label = subtitleTrackLabel(trackFormat, subtitles.size + 1),
                            selected = group.isTrackSelected(trackIndex)
                        )
                    }
                }
            }
        }

        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        // player.videoSize is already display-oriented. Before it is known,
        // fall back to the track format, which is coded size + rotation
        // (portrait camera videos are stored landscape).
        val renderedSize = player.videoSize
        val hasRenderedSize = renderedSize.width > 0 && renderedSize.height > 0
        val rotated = videoRotation == 90 || videoRotation == 270
        val rawWidth = if (hasRenderedSize) renderedSize.width else videoWidth
        val rawHeight = if (hasRenderedSize) renderedSize.height else videoHeight
        val effectiveWidth = if (!hasRenderedSize && rotated) rawHeight else rawWidth
        val effectiveHeight = if (!hasRenderedSize && rotated) rawWidth else rawHeight
        _state.update {
            it.copy(
                isPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                isSeekable = player.isCurrentMediaItemSeekable,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = if (duration > 0) duration else it.durationMs,
                speed = player.playbackParameters.speed,
                audioTracks = audio,
                subtitleTracks = subtitles,
                subtitlesEnabled = subtitles.any { track -> track.selected },
                videoCodec = videoCodec,
                engineName = "ExoPlayer",
                videoWidth = effectiveWidth,
                videoHeight = effectiveHeight,
                videoFps = videoFps,
                videoBitrate = videoBitrate,
                audioCodec = audioCodec,
                audioSampleRate = audioSampleRate,
                audioChannels = audioChannels,
                audioBitrate = audioBitrate,
                decoder = videoDecoderName ?: audioDecoderName,
                isEnded = player.playbackState == Player.STATE_ENDED,
                dynamicRange = dynamicRange
            )
        }
    }

    override fun play() = player.play()

    override fun pause() = player.pause()

    override fun togglePlay() {
        if (player.playWhenReady) player.pause() else player.play()
    }

    override fun seekTo(positionMs: Long) {
        // Seeking media without an index (e.g. Matroska without Cues) would
        // reset playback to the start - leave the position untouched instead.
        if (!player.isCurrentMediaItemSeekable) return
        player.seekTo(positionMs.coerceIn(0L, player.duration.coerceAtLeast(0L)))
        syncPosition()
    }

    override fun seekBy(deltaMs: Long) = seekTo(player.currentPosition + deltaMs)

    override fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        refresh()
    }

    override fun setMuted(muted: Boolean) {
        player.volume = if (muted) 0f else 1f
    }

    override fun stepFrame(forward: Boolean) {
        player.pause()
        val frameRate = player.videoFormat?.frameRate?.takeIf { it > 0f } ?: 30f
        val frameMs = (1000f / frameRate).toLong().coerceAtLeast(8L)
        seekTo(player.currentPosition + if (forward) frameMs else -frameMs)
    }

    override fun setVolumeBoost(boost: Float) {
        volumeBoost = boost
        applyVolumeBoost()
    }

    /** (Re)attaches the enhancer to a live audio session and applies the boost. */
    private fun attachLoudnessEnhancer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        if (audioSessionId == enhancerSessionId) return
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        enhancerSessionId = audioSessionId
        runCatching {
            LoudnessEnhancer(audioSessionId).apply {
                enabled = false
                loudnessEnhancer = this
            }
        }
        applyVolumeBoost()
    }

    private fun applyVolumeBoost() {
        val enhancer = loudnessEnhancer ?: return
        runCatching {
            enhancer.setTargetGain(boostMillibels(volumeBoost))
            enhancer.enabled = volumeBoost > 1.001f
        }
    }

    override fun setResizeMode(mode: ResizeMode) {
        _state.update { it.copy(resizeMode = mode) }
    }

    override fun selectAudioTrack(id: String?) {
        val override = resolveOverride(id) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(override)
            .build()
        refresh()
    }

    override fun selectSubtitleTrack(id: String?) {
        val builder = player.trackSelectionParameters.buildUpon()
        if (id == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            val override = resolveOverride(id) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(override)
        }
        player.trackSelectionParameters = builder.build()
        refresh()
    }

    private fun resolveOverride(id: String?): TrackSelectionOverride? {
        if (id == null) return null
        val parts = id.split(":")
        if (parts.size != 2) return null
        val group = player.currentTracks.groups.getOrNull(parts[0].toIntOrNull() ?: return null)
            ?: return null
        return TrackSelectionOverride(group.mediaTrackGroup, parts[1].toIntOrNull() ?: return null)
    }

    override fun addExternalSubtitle(uri: Uri) {
        val resolver = appContext.contentResolver
        val name = resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        } ?: uri.lastPathSegment ?: "subtitle.srt"
        val mime = when (name.substringAfterLast('.', "").lowercase()) {
            "srt" -> "application/x-subrip"
            "ass", "ssa" -> "text/x-ssa"
            "vtt" -> "text/vtt"
            "ttml", "xml" -> "application/ttml+xml"
            else -> "application/x-subrip"
        }
        val subtitle = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime)
            .setLanguage("und")
            .setLabel(name)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val current = player.currentMediaItem ?: return
        val existing = current.localConfiguration?.subtitleConfigurations ?: emptyList()
        val target = current.buildUpon()
            .setSubtitleConfigurations(existing + subtitle)
            .build()
        val position = player.currentPosition
        val wasPlaying = player.playWhenReady
        player.setMediaItem(target, position)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    override fun release() {
        scope.cancel()
        player.removeListener(listener)
        player.removeAnalyticsListener(analyticsListener)
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        enhancerSessionId = C.AUDIO_SESSION_ID_UNSET
        player.release()
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        val playerState by state.collectAsState()
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                GesturePassThroughPlayerView(ctx).apply {
                    useController = false
                    player = this@ExoPlayerController.player
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setBackgroundColor(AndroidColor.BLACK)
                    subtitleView?.apply {
                        setStyle(
                            CaptionStyleCompat(
                                AndroidColor.WHITE,
                                AndroidColor.TRANSPARENT,
                                AndroidColor.TRANSPARENT,
                                if (PlaybackStyle.subtitleOutline) {
                                    CaptionStyleCompat.EDGE_TYPE_OUTLINE
                                } else {
                                    CaptionStyleCompat.EDGE_TYPE_NONE
                                },
                                AndroidColor.WHITE,
                                null
                            )
                        )
                        setFractionalTextSize(
                            SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * PlaybackStyle.subtitleScale
                        )
                        setBottomPaddingFraction(
                            when (PlaybackStyle.subtitlePosition) {
                                0 -> 0.03f
                                2 -> 0.16f
                                else -> SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION
                            }
                        )
                    }
                }
            },
            update = { view ->
                view.resizeMode = when (playerState.resizeMode) {
                    ResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    ResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Track labels
// ---------------------------------------------------------------------------

/** Linear gain (1x..2x) expressed as LoudnessEnhancer millibels. */
private fun boostMillibels(boost: Float): Int =
    (2000.0 * kotlin.math.log10(boost.coerceIn(1f, 2f))).toInt()

internal fun videoCodecName(mime: String): String = when (mime) {
    "video/avc" -> "H.264"
    "video/hevc" -> "H.265"
    "video/av01" -> "AV1"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/x-vnd.on2.vp8" -> "VP8"
    "video/mp4v-es" -> "MPEG-4"
    else -> mime.substringAfter('/').uppercase()
}

internal fun audioCodecName(mime: String): String = when (mime) {
    "audio/mp4a-latm" -> "AAC"
    "audio/ac3" -> "AC3"
    "audio/eac3" -> "E-AC3"
    "audio/opus" -> "Opus"
    "audio/vorbis" -> "Vorbis"
    "audio/flac" -> "FLAC"
    "audio/mpeg" -> "MP3"
    else -> mime.substringAfter('/').uppercase()
}

/** Dynamic range reported by a video [Format], used for HDR consistency checks. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun hdrTypeName(format: Format): String {
    val codecs = format.codecs?.lowercase().orEmpty()
    val mime = format.sampleMimeType?.lowercase().orEmpty()
    if (mime == "video/dolby-vision" || codecs.startsWith("dvh") || codecs.startsWith("dav")) {
        return "Dolby Vision"
    }
    return when (format.colorInfo?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> "HDR10"
        C.COLOR_TRANSFER_HLG -> "HLG"
        else -> "SDR"
    }
}

private fun audioTrackLabel(format: Format): String {
    val name = format.label
        ?: format.language?.let(::languageName)
        ?: "Audio"
    val codec = format.sampleMimeType?.let(::audioCodecName)
    val channels = when (format.channelCount) {
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> null
    }
    val details = listOfNotNull(channels, codec).joinToString(" ")
    return if (details.isBlank()) name else "$name ($details)"
}

private fun subtitleTrackLabel(format: Format, index: Int): String {
    val language = format.label ?: format.language?.let(::languageName) ?: "Track $index"
    val kind = format.sampleMimeType?.substringAfterLast('/')?.uppercase() ?: "SRT"
    return "$language [$kind]"
}

private fun languageName(code: String): String = when (code.lowercase()) {
    "en" -> "English"
    "hi" -> "Hindi"
    "ml" -> "Malayalam"
    "ta" -> "Tamil"
    "te" -> "Telugu"
    "kn" -> "Kannada"
    "bn" -> "Bengali"
    "mr" -> "Marathi"
    "de" -> "German"
    "fr" -> "French"
    "es" -> "Spanish"
    "ja" -> "Japanese"
    "ko" -> "Korean"
    "zh" -> "Chinese"
    else -> code.uppercase()
}

/**
 * A [PlayerView] used purely for video output and subtitle rendering. It never
 * consumes touch events, so the Compose gesture layer above it keeps working
 * (PlayerView otherwise swallows the whole stream, killing taps and swipes).
 */
private class GesturePassThroughPlayerView(context: Context) : PlayerView(context) {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        super.dispatchTouchEvent(event)
        // Never report the event as handled, whatever the children did with
        // it: the Compose gesture layer above owns taps, swipes and pinch.
        return false
    }
}
