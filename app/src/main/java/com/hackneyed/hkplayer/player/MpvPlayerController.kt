package com.hackneyed.hkplayer.player

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Serializes mpv lifecycle calls (create/init/destroy) on one background thread
 * so they never block the main thread and never race each other.
 */
internal object MpvEngine {
    val dispatcher: CoroutineDispatcher =
        java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mpv-lifecycle")
        }.asCoroutineDispatcher()

    val scope = CoroutineScope(SupervisorJob() + dispatcher)

    /**
     * Number of live mpv instances. libmpv is a process-wide singleton, so a
     * new player must wait until the previous one has been destroyed.
     */
    private val _activeInstances = kotlinx.coroutines.flow.MutableStateFlow(0)
    val activeInstances: kotlinx.coroutines.flow.StateFlow<Int> = _activeInstances

    fun instanceCreated() {
        _activeInstances.value += 1
    }

    fun instanceDestroyed() {
        _activeInstances.value = (_activeInstances.value - 1).coerceAtLeast(0)
    }

    /** Suspends until no mpv instance is alive (returns immediately if none). */
    suspend fun awaitIdle() {
        val settled = kotlinx.coroutines.withTimeoutOrNull(5_000) {
            _activeInstances.first { it == 0 }
        }
        if (settled == null) {
            android.util.Log.w(
                "MpvEngine",
                "awaitIdle: ${_activeInstances.value} mpv instance(s) still alive after 5s"
            )
            _activeInstances.first { it == 0 }
        }
    }
}

/**
 * libmpv implementation of [PlayerController], used as a fallback when
 * ExoPlayer cannot play or seek a file. mpv's FFmpeg-based demuxing seeks even
 * without a container index and decodes almost any codec in software.
 */
class MpvPlayerController(
    context: Context,
    mediaUri: Uri,
    startPositionMs: Long = 0L,
    /** Path already resolved by the library; skips the MediaProvider query. */
    private val knownPath: String? = null
) : PlayerController {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(PlayerState(isBuffering = false, isSeekable = true, engineName = "libmpv"))
    override val state = _state.asStateFlow()

    // All mpv JNI calls run on the process-wide mpv thread: property reads
    // can block for seconds while a file loads and must never stall the UI
    // thread (this caused an input-dispatch ANR).
    private val scope = CoroutineScope(SupervisorJob() + MpvEngine.dispatcher)
    private var released = false
    private var pendingSeekMs: Long? = null
    private var mediaFd: ParcelFileDescriptor? = null
    private var mpvFd: ParcelFileDescriptor? = null
    private var mediaTarget: String = ""
    private var loadRequested = false

    // Audio focus: pause for calls / other players, duck for notifications.
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var resumeOnFocusGain = false
    private var ducked = false
    // mpv's `volume` property is cubic (200% = +18 dB) and is applied by the
    // AO *after* the filter chain, so it is only used for ducking/mute. The
    // 100-200% boost goes through a volume filter in front of a limiter.
    private var boostGain = 1f
    private var dialogueNormalization = false
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (released) return@OnAudioFocusChangeListener
        // Listener runs on the main looper; mpv calls go to the mpv thread.
        scope.launch {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    resumeOnFocusGain = false
                    MPVLib.setPropertyBoolean("pause", true)
                }

                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    resumeOnFocusGain = MPVLib.getPropertyBoolean("pause") != true
                    MPVLib.setPropertyBoolean("pause", true)
                }

                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    ducked = true
                    MPVLib.setPropertyDouble("volume", 30.0)
                }

                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (ducked) {
                        ducked = false
                        MPVLib.setPropertyDouble("volume", 100.0)
                    }
                    if (resumeOnFocusGain) {
                        resumeOnFocusGain = false
                        _state.update { it.copy(isEnded = false) }
                        MPVLib.setPropertyBoolean("pause", false)
                    }
                }
            }
        }
    }
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
        )
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener(focusListener, Handler(Looper.getMainLooper()))
        .build()

    private fun loadFileIfNeeded() {
        if (loadRequested || released) return
        loadRequested = true
        MPVLib.command(arrayOf("loadfile", mediaTarget))
    }

    /**
     * Real filesystem path for a media URI when it is readable. Going through
     * MediaProvider's openFileDescriptor can take seconds on huge files; mpv
     * opens the path directly instead.
     */
    private fun localFilePath(uri: Uri): String? {
        val started = android.os.SystemClock.elapsedRealtime()
        val known = knownPath?.takeIf { it.isNotBlank() && java.io.File(it).canRead() }
        if (known != null) return known
        if (uri.scheme == "file") return uri.path
        if (uri.scheme != "content" ||
            uri.authority != android.provider.MediaStore.AUTHORITY
        ) {
            return null
        }
        val path = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(android.provider.MediaStore.Video.Media.DATA),
                null,
                null,
                null
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        android.util.Log.i(
            "MpvLoad",
            "localFilePath query took ${android.os.SystemClock.elapsedRealtime() - started}ms"
        )
        return path?.takeIf { it.isNotBlank() && java.io.File(it).canRead() }
    }

    private fun updateSurfaceSize(holder: SurfaceHolder) {
        val frame = holder.surfaceFrame
        if (frame.width() > 0 && frame.height() > 0) {
            MPVLib.setPropertyString(
                "android-surface-size",
                "${frame.width()}x${frame.height()}"
            )
        }
    }

    private val observer = object : MPVLib.EventObserver {
        override fun eventProperty(property: String) {
            if (property == "track-list") refreshTracks()
        }

        override fun eventProperty(property: String, value: Long) = Unit

        override fun eventProperty(property: String, value: Double) = Unit

        override fun eventProperty(property: String, value: Boolean) = Unit

        override fun eventProperty(property: String, value: String) = Unit

        override fun event(event: Int) {
            when (event) {
                MPVLib.MPV_EVENT_FILE_LOADED -> {
                    _state.update { it.copy(isBuffering = false, isEnded = false) }
                    // Never call the mpv API from its own event thread.
                    scope.launch {
                        pendingSeekMs?.let { target ->
                            pendingSeekMs = null
                            // Keyframe seek keeps the handover fast on huge files.
                            MPVLib.command(
                                arrayOf("seek", (target / 1000.0).toString(), "absolute+keyframes")
                            )
                        }
                        refreshTracksNow()
                        refreshMediaInfoNow()
                    }
                }

                MPVLib.MPV_EVENT_END_FILE -> {
                    _state.update { it.copy(isPlaying = false, isEnded = true) }
                }
            }
        }
    }

    init {
        MPVLib.create(appContext)
        MPVLib.setOptionString("config", "no")
        MPVLib.setOptionString("idle", "yes")
        MPVLib.setOptionString("keep-open", "yes")
        MPVLib.setOptionString("vo", "gpu")
        MPVLib.setOptionString("gpu-context", "android")
        MPVLib.setOptionString("hwdec", "mediacodec")
        // Don't route plain http(s) streams through youtube-dl.
        MPVLib.setOptionString("ytdl", "no")
        MPVLib.setOptionString("msg-level", "all=warn")
        MPVLib.setOptionString(
            "sub-font-size",
            (55 * PlaybackStyle.subtitleScale).toInt().toString()
        )
        MPVLib.setOptionString(
            "sub-pos",
            when (PlaybackStyle.subtitlePosition) {
                0 -> "96"
                2 -> "82"
                else -> "90"
            }
        )
        MPVLib.setOptionString(
            "sub-border-style",
            if (PlaybackStyle.subtitleOutline) "outline-and-shadow" else "no"
        )
        MPVLib.setOptionString("sub-delay", (PlaybackStyle.subtitleDelayMs / 1000.0).toString())
        MPVLib.setOptionString("audio-delay", (PlaybackStyle.audioDelayMs / 1000.0).toString())
        // Volume boost up to 200% is applied by the audio filter chain; the
        // `volume` property itself is only used for ducking/mute.
        MPVLib.setOptionString("volume-max", "200")
        MPVLib.setOptionString("volume", "100")
        if (startPositionMs > 0) {
            // Let mpv seek during loading: otherwise it shows the first frame
            // of the file and then visibly jumps to the resume position.
            MPVLib.setOptionString("start", (startPositionMs / 1000.0).toString())
        }
        // Software Dolby decoding + FUSE-backed reads need a little slack to
        // avoid audio underruns.
        MPVLib.setOptionString("audio-buffer", "0.5")
        MPVLib.setOptionString("cache", "yes")
        MPVLib.setOptionString("demuxer-max-bytes", "64MiB")
        MPVLib.init()
        MpvEngine.instanceCreated()
        runCatching { audioManager.requestAudioFocus(focusRequest) }
        MPVLib.addObserver(observer)
        MPVLib.observeProperty("track-list", MPVLib.MPV_FORMAT_NONE)
        // mpv cannot open content:// URIs through this JNI wrapper, so hand it
        // a duplicated file descriptor from the content resolver instead.
        // Prefer the real file path: opening through MediaProvider can take
        // several seconds for large files, while the path opens instantly.
        val localPath = localFilePath(mediaUri)
        mediaTarget = if (localPath != null) {
            localPath
        } else {
            runCatching {
                appContext.contentResolver.openFileDescriptor(mediaUri, "r")
            }.getOrNull()?.let { pfd ->
                mediaFd = pfd
                runCatching { ParcelFileDescriptor.dup(pfd.fileDescriptor) }
                    .getOrNull()
                    ?.let { duplicate ->
                        mpvFd = duplicate
                        "fd://${duplicate.fd}"
                    }
            } ?: mediaUri.toString()
        }
        // The file is loaded from VideoSurface() once an output surface
        // exists; initializing the GPU output without one aborts mpv.

        scope.launch {
            while (isActive) {
                if (!released) pollPosition()
                delay(250)
            }
        }
    }

    private fun pollPosition() {
        val position = MPVLib.getPropertyDouble("time-pos")
        val duration = MPVLib.getPropertyDouble("duration")
        val paused = MPVLib.getPropertyBoolean("pause") ?: false
        val speed = MPVLib.getPropertyDouble("speed")
        _state.update {
            it.copy(
                isPlaying = !paused && position != null,
                positionMs = position?.let { p -> (p * 1000).toLong() } ?: it.positionMs,
                durationMs = duration?.let { d -> (d * 1000).toLong() } ?: it.durationMs,
                speed = speed?.toFloat() ?: it.speed
            )
        }
    }

    private fun refreshTracks() {
        scope.launch { refreshTracksNow() }
    }

    private fun refreshTracksNow() {
        if (released) return
        val count = MPVLib.getPropertyInt("track-list/count") ?: 0
        val audio = mutableListOf<TrackOption>()
        val subtitles = mutableListOf<TrackOption>()
        for (index in 0 until count) {
            val type = MPVLib.getPropertyString("track-list/$index/type") ?: continue
            val id = MPVLib.getPropertyInt("track-list/$index/id")?.toString() ?: continue
            val language = MPVLib.getPropertyString("track-list/$index/lang")
            val title = MPVLib.getPropertyString("track-list/$index/title")
            val codec = MPVLib.getPropertyString("track-list/$index/codec")
            val selected = MPVLib.getPropertyBoolean("track-list/$index/selected") == true
            val label = buildString {
                append(title ?: language?.let(::mpvLanguageName) ?: "Audio")
                codec?.let { append(" ($it)") }
            }
            when (type) {
                "audio" -> audio += TrackOption(id, label, selected)
                "sub" -> subtitles += TrackOption(id, label, selected)
            }
        }
        _state.update {
            it.copy(
                audioTracks = audio,
                subtitleTracks = subtitles,
                subtitlesEnabled = subtitles.any { track -> track.selected }
            )
        }
    }

    private fun refreshMediaInfo() {
        scope.launch { refreshMediaInfoNow() }
    }

    private fun refreshMediaInfoNow() {
        if (released) return
        val videoCodec = MPVLib.getPropertyString("video-codec")
        val codedWidth = MPVLib.getPropertyInt("width") ?: 0
        val codedHeight = MPVLib.getPropertyInt("height") ?: 0
        // Container rotation metadata (portrait clips are often stored
        // landscape): swap the axes so the UI sees the display size.
        val rotation = MPVLib.getPropertyInt("video-params/rotate") ?: 0
        val rotated = rotation % 180 != 0
        val displayWidth = if (rotated) codedHeight else codedWidth
        val displayHeight = if (rotated) codedWidth else codedHeight
        val audioCodec = MPVLib.getPropertyString("audio-codec-name")
        val sampleRate = MPVLib.getPropertyInt("audio-params/samplerate") ?: 0
        val audioChannels = MPVLib.getPropertyInt("audio-params/channel-count") ?: 0
        val videoFps = MPVLib.getPropertyDouble("container-fps")?.toFloat()?.takeIf { it > 0f }
            ?: MPVLib.getPropertyDouble("estimated-vf-fps")?.toFloat()?.takeIf { it > 0f }
            ?: 0f
        val videoBitrate = MPVLib.getPropertyInt("video-bitrate") ?: 0
        val audioBitrate = MPVLib.getPropertyInt("audio-bitrate") ?: 0
        val hwdec = MPVLib.getPropertyString("hwdec-current")?.takeIf { it.isNotBlank() }
        val decoder = when {
            hwdec == null -> null
            hwdec == "no" -> "Software"
            hwdec.startsWith("mediacodec") -> "Hardware (MediaCodec)"
            else -> "Hardware ($hwdec)"
        }
        val gamma = MPVLib.getPropertyString("video-params/gamma")?.lowercase()
        val dynamicRange = when {
            gamma == null -> null
            gamma == "pq" -> "HDR10"
            gamma == "hlg" -> "HLG"
            else -> "SDR"
        }
        _state.update {
            it.copy(
                videoCodec = videoCodec?.substringBefore(' '),
                videoWidth = displayWidth,
                videoHeight = displayHeight,
                videoFps = videoFps,
                videoBitrate = videoBitrate,
                audioCodec = audioCodec?.uppercase(),
                audioSampleRate = sampleRate,
                audioChannels = audioChannels,
                audioBitrate = audioBitrate,
                decoder = decoder ?: it.decoder,
                dynamicRange = dynamicRange
            )
        }
    }

    override fun play() {
        if (!released) {
            _state.update { it.copy(isEnded = false) }
            MPVLib.setPropertyBoolean("pause", false)
        }
    }

    override fun pause() {
        if (!released) MPVLib.setPropertyBoolean("pause", true)
    }

    override fun togglePlay() {
        if (released) return
        val paused = MPVLib.getPropertyBoolean("pause") ?: false
        MPVLib.setPropertyBoolean("pause", !paused)
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        _state.update { it.copy(isEnded = false) }
        val duration = _state.value.durationMs
        if (duration <= 0) {
            pendingSeekMs = positionMs
            return
        }
        MPVLib.command(arrayOf("seek", (positionMs / 1000.0).toString(), "absolute"))
    }

    override fun seekBy(deltaMs: Long) {
        if (released) return
        MPVLib.command(arrayOf("seek", (deltaMs / 1000.0).toString(), "relative"))
    }

    /**
     * Scrubbing uses keyframe seeks: near-instant even on huge files, at the
     * cost of landing on the closest keyframe instead of the exact frame.
     */
    override fun scrubTo(positionMs: Long) {
        if (released) return
        _state.update { it.copy(isEnded = false) }
        val duration = _state.value.durationMs
        if (duration <= 0) {
            pendingSeekMs = positionMs
            return
        }
        MPVLib.command(arrayOf("seek", (positionMs / 1000.0).toString(), "absolute+keyframes"))
    }

    override fun setSpeed(speed: Float) {
        if (!released) MPVLib.setPropertyDouble("speed", speed.toDouble())
    }

    override fun setMuted(muted: Boolean) {
        if (!released) MPVLib.setPropertyBoolean("mute", muted)
    }

    override fun stepFrame(forward: Boolean) {
        if (released) return
        // frame-step pauses playback on its own; frame-back-step needs a pause.
        if (!forward) MPVLib.setPropertyBoolean("pause", true)
        MPVLib.command(arrayOf(if (forward) "frame-step" else "frame-back-step"))
    }

    override fun setSubtitleDelay(delayMs: Long) {
        if (!released) MPVLib.setPropertyDouble("sub-delay", delayMs / 1000.0)
    }

    override fun setAudioDelay(delayMs: Long) {
        if (!released) MPVLib.setPropertyDouble("audio-delay", delayMs / 1000.0)
    }

    override fun setVolumeBoost(boost: Float) {
        val gain = boost.coerceIn(1f, 2f)
        if (kotlin.math.abs(gain - boostGain) < 0.005f) return
        val wasBoosted = boostGain > 1.001f
        boostGain = gain
        if (AUDIO_FILTERS_AVAILABLE && wasBoosted && gain > 1.001f) {
            // Keep the chain stable while dragging: only retune the gain.
            MPVLib.command(arrayOf("af-command", "hkboost", "level_in", gain.toString()))
        } else {
            rebuildAudioFilters()
        }
    }

    override fun setDialogueNormalization(enabled: Boolean) {
        if (dialogueNormalization == enabled) return
        dialogueNormalization = enabled
        rebuildAudioFilters()
    }

    /**
     * Boost gain runs inside the filter chain (not the `volume` property,
     * which is applied afterwards at the AO) so the limiter can catch the
     * peaks. `alimiter` only attenuates above its limit, so loudness rises
     * without hard clipping.
     */
    private fun rebuildAudioFilters() {
        if (released || !AUDIO_FILTERS_AVAILABLE) return
        val filters = buildList {
            if (dialogueNormalization) add("dynaudnorm")
            if (boostGain > 1.001f) {
                // One lavfi graph: level_in is the boost, the limiter keeps
                // the peaks below full scale. Both are runtime options, so
                // level_in can be retuned with af-command while dragging.
                add(
                    "@hkboost:lavfi=[alimiter@hkboost=level_in=$boostGain" +
                        ":limit=0.95:attack=5:release=50:level=0]"
                )
            }
        }
        MPVLib.setPropertyString("af", filters.joinToString(","))
    }

    override fun setResizeMode(mode: ResizeMode) {
        if (released) return
        when (mode) {
            ResizeMode.FIT -> {
                MPVLib.setPropertyString("video-aspect-override", "-1")
                MPVLib.setPropertyDouble("panscan", 0.0)
                MPVLib.setPropertyBoolean("keepaspect", true)
            }

            else -> {
                // Fill / aspect presets crop to the viewport instead of
                // letterboxing (the viewport already has the target ratio).
                MPVLib.setPropertyString("video-aspect-override", "-1")
                MPVLib.setPropertyBoolean("keepaspect", true)
                MPVLib.setPropertyDouble("panscan", 1.0)
            }
        }
        _state.update { it.copy(resizeMode = mode) }
    }

    override fun selectAudioTrack(id: String?) {
        if (!released) MPVLib.setPropertyString("aid", id ?: "auto")
    }

    override fun selectSubtitleTrack(id: String?) {
        if (!released) MPVLib.setPropertyString("sid", id ?: "no")
    }

    override fun addExternalSubtitle(uri: Uri) {
        if (released) return
        // mpv needs a real file path: copy the picked document into cache.
        val name = appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        } ?: uri.lastPathSegment ?: "subtitle.srt"
        val dir = java.io.File(appContext.cacheDir, "subtitles").apply { mkdirs() }
        val target = java.io.File(dir, name)
        runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }.onSuccess {
            MPVLib.command(arrayOf("sub-add", target.absolutePath, "select"))
        }
    }

    override fun release() {
        if (released) return
        released = true
        scope.cancel()
        try {
            runCatching { MPVLib.removeObserver(observer) }
            runCatching { MPVLib.command(arrayOf("stop")) }
            runCatching { MPVLib.destroy() }
            runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
            // mpv owns the duplicated fd once playback stops; closing it again
            // is harmless but may report EBADF.
            runCatching { mpvFd?.close() }
            runCatching { mediaFd?.close() }
            mpvFd = null
            mediaFd = null
        } finally {
            // Must always run: a leaked count makes every later player wait
            // forever for the singleton.
            MpvEngine.instanceDestroyed()
        }
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            if (released) return
                            MPVLib.attachSurface(holder.surface)
                            // Re-enable the VO; it is switched off while the
                            // surface is gone (see surfaceDestroyed).
                            runCatching { MPVLib.setPropertyString("force-window", "yes") }
                            runCatching { MPVLib.setPropertyString("vo", "gpu") }
                            updateSurfaceSize(holder)
                            loadFileIfNeeded()
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder,
                            format: Int,
                            width: Int,
                            height: Int
                        ) {
                            if (released) return
                            updateSurfaceSize(holder)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            if (released) return
                            // Stop the VO before dropping the surface, or it
                            // keeps rendering into the abandoned buffer queue
                            // (black picture with audio still playing).
                            runCatching { MPVLib.setPropertyString("vo", "null") }
                            runCatching { MPVLib.setPropertyString("force-window", "no") }
                            MPVLib.detachSurface()
                        }
                    })
                }
            }
        )
    }

    companion object {
        /**
         * Whether the bundled libmpv was built with the FFmpeg audio filters
         * (dynaudnorm, alimiter, ...). The AAR built by
         * tools/libmpv/build-libmpv.sh has them; the published one does not.
         */
        const val AUDIO_FILTERS_AVAILABLE = true
    }
}

internal fun mpvLanguageName(code: String): String = when (code.lowercase()) {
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
