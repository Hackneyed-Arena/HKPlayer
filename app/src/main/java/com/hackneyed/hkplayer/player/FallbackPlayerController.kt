package com.hackneyed.hkplayer.player

import android.content.Context
import android.net.Uri
import com.hackneyed.hkplayer.data.EngineMemory
import com.hackneyed.hkplayer.data.EnginePreference
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Keeps ExoPlayer as the default backend and transparently falls back to
 * libmpv when ExoPlayer fails to play the file or cannot seek it (e.g.
 * Matroska without a Cues index).
 */
class FallbackPlayerController(
    private val context: Context,
    private val mediaUri: Uri,
    startPositionMs: Long = 0L,
    preferredEngine: EnginePreference = EnginePreference.AUTO,
    /** Filesystem path resolved by the library, so mpv can skip MediaProvider. */
    private val localPath: String = ""
) : PlayerController {

    private val allowFallback = preferredEngine == EnginePreference.AUTO
    private val engineMemory = EngineMemory(context)

    private val _state = MutableStateFlow(PlayerState())
    override val state = _state.asStateFlow()

    private val activeController = MutableStateFlow<PlayerController?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null
    private var usingFallback = false
    private var lastPositionMs = startPositionMs
    private var released = false
    private var pendingSeekMs: Long? = null

    // Tuning survives the ExoPlayer -> mpv handover.
    private var subtitleDelayMs = PlaybackStyle.subtitleDelayMs
    private var audioDelayMs = PlaybackStyle.audioDelayMs
    private var volumeBoost = 1f
    private var dialogueNormalization = PlaybackStyle.dialogueNormalization

    init {
        // Skip ExoPlayer entirely for files it already failed on.
        if (preferredEngine == EnginePreference.MPV ||
            (allowFallback && engineMemory.needsMpv(mediaUri))
        ) {
            usingFallback = true
            bind(MpvPlayerController(context, mediaUri, startPositionMs, localPath))
        } else {
            bind(ExoPlayerController(context, mediaUri, startPositionMs, localPath))
        }
    }

    private fun bind(controller: PlayerController) {
        activeJob?.cancel()
        activeController.value?.release()
        activeController.value = controller
        controller.setSubtitleDelay(subtitleDelayMs)
        controller.setAudioDelay(audioDelayMs)
        controller.setVolumeBoost(volumeBoost)
        controller.setDialogueNormalization(dialogueNormalization)
        activeJob = scope.launch {
            controller.state.collect { snapshot ->
                _state.update { previous ->
                    if (snapshot.durationMs > 0) {
                        snapshot
                    } else {
                        // The new backend has not loaded yet: keep the last
                        // known timing so the UI does not flash 00:00.
                        snapshot.copy(
                            positionMs = previous.positionMs,
                            durationMs = previous.durationMs
                        )
                    }
                }
                if (snapshot.positionMs > 0) lastPositionMs = snapshot.positionMs
                if (snapshot.errorMessage != null && allowFallback && !usingFallback && !released) {
                    switchToFallback(lastPositionMs)
                }
            }
        }
    }

    /**
     * Hands playback over to mpv. Runs off the main thread: creating the mpv
     * player opens the media through MediaProvider, which can block for
     * seconds and used to ANR the app when scrubbing.
     */
    private fun switchToFallback(positionMs: Long, seekAfter: Long? = null) {
        if (usingFallback || released) return
        usingFallback = true
        // Next time open this file directly in mpv.
        engineMemory.remember(mediaUri)
        pendingSeekMs = seekAfter
        scope.launch {
            // Wait for the previous instance first; this wait is cancellable.
            MpvEngine.awaitIdle()
            // Non-cancellable so a cancelled scope cannot discard the newly
            // constructed mpv player and leak the singleton count.
            val mpv = withContext(NonCancellable + MpvEngine.dispatcher) {
                MpvPlayerController(context, mediaUri, positionMs, localPath)
            }
            if (released) {
                MpvEngine.scope.launch { mpv.release() }
                return@launch
            }
            bind(mpv)
            pendingSeekMs?.let { target ->
                pendingSeekMs = null
                mpv.seekTo(target)
            }
        }
    }

    override fun play() = activeController.value?.play() ?: Unit

    override fun pause() = activeController.value?.pause() ?: Unit

    override fun togglePlay() = activeController.value?.togglePlay() ?: Unit

    /**
     * Returns the backend that can seek this media, handing over to mpv when
     * ExoPlayer cannot seek the current file.
     */
    private fun seekableBackend(positionMs: Long): PlayerController? {
        val active = activeController.value ?: return null
        if (allowFallback && !usingFallback && !_state.value.isSeekable) {
            switchToFallback(positionMs, seekAfter = positionMs)
            return null
        }
        if (usingFallback && active !is MpvPlayerController) {
            // Handover still in flight: apply the seek once mpv is bound.
            pendingSeekMs = positionMs
            return null
        }
        return active
    }

    override fun seekTo(positionMs: Long) {
        seekableBackend(positionMs)?.seekTo(positionMs)
    }

    override fun scrubTo(positionMs: Long) {
        seekableBackend(positionMs)?.scrubTo(positionMs)
    }

    override fun seekBy(deltaMs: Long) {
        val target = (_state.value.positionMs + deltaMs).coerceAtLeast(0L)
        seekTo(target)
    }

    override fun setSpeed(speed: Float) = activeController.value?.setSpeed(speed) ?: Unit

    override fun setMuted(muted: Boolean) = activeController.value?.setMuted(muted) ?: Unit

    override fun stepFrame(forward: Boolean) =
        activeController.value?.stepFrame(forward) ?: Unit

    override fun setResizeMode(mode: ResizeMode) {
        activeController.value?.setResizeMode(mode)
        _state.update { it.copy(resizeMode = mode) }
    }

    override fun selectAudioTrack(id: String?) =
        activeController.value?.selectAudioTrack(id) ?: Unit

    override fun selectSubtitleTrack(id: String?) =
        activeController.value?.selectSubtitleTrack(id) ?: Unit

    override fun addExternalSubtitle(uri: Uri) =
        activeController.value?.addExternalSubtitle(uri) ?: Unit

    override fun setSubtitleDelay(delayMs: Long) {
        subtitleDelayMs = delayMs
        activeController.value?.setSubtitleDelay(delayMs)
    }

    override fun setAudioDelay(delayMs: Long) {
        audioDelayMs = delayMs
        activeController.value?.setAudioDelay(delayMs)
    }

    override fun setVolumeBoost(boost: Float) {
        volumeBoost = boost
        activeController.value?.setVolumeBoost(boost)
    }

    override fun setDialogueNormalization(enabled: Boolean) {
        dialogueNormalization = enabled
        activeController.value?.setDialogueNormalization(enabled)
    }

    override fun release() {
        if (released) return
        released = true
        activeJob?.cancel()
        val controller = activeController.value
        activeController.value = null
        if (controller is MpvPlayerController) {
            // mpv teardown can block for seconds: never on the main thread.
            MpvEngine.scope.launch { controller.release() }
        } else {
            controller?.release()
        }
        scope.cancel()
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        val controller by activeController.collectAsState()
        controller?.VideoSurface(modifier)
    }
}
