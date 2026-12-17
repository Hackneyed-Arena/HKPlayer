package com.hackneyed.hkplayer.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    startPositionMs: Long = 0L
) : PlayerController {

    private val _state = MutableStateFlow(PlayerState())
    override val state = _state.asStateFlow()

    private val activeController = MutableStateFlow<PlayerController?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null
    private var usingFallback = false
    private var lastPositionMs = startPositionMs
    private var released = false

    init {
        bind(ExoPlayerController(context, mediaUri, startPositionMs))
    }

    private fun bind(controller: PlayerController) {
        activeJob?.cancel()
        activeController.value?.release()
        activeController.value = controller
        activeJob = scope.launch {
            controller.state.collect { snapshot ->
                _state.value = snapshot
                if (snapshot.positionMs > 0) lastPositionMs = snapshot.positionMs
                if (snapshot.errorMessage != null && !usingFallback && !released) {
                    switchToFallback(lastPositionMs)
                }
            }
        }
    }

    private fun switchToFallback(positionMs: Long) {
        if (usingFallback || released) return
        usingFallback = true
        bind(MpvPlayerController(context, mediaUri, positionMs))
    }

    override fun play() = activeController.value?.play() ?: Unit

    override fun pause() = activeController.value?.pause() ?: Unit

    override fun togglePlay() = activeController.value?.togglePlay() ?: Unit

    override fun seekTo(positionMs: Long) {
        val active = activeController.value ?: return
        if (!usingFallback && !_state.value.isSeekable) {
            // ExoPlayer cannot seek this file: hand over to mpv at the target.
            switchToFallback(positionMs)
            activeController.value?.seekTo(positionMs)
        } else {
            active.seekTo(positionMs)
        }
    }

    override fun seekBy(deltaMs: Long) {
        val target = (_state.value.positionMs + deltaMs).coerceAtLeast(0L)
        seekTo(target)
    }

    override fun setSpeed(speed: Float) = activeController.value?.setSpeed(speed) ?: Unit

    override fun setResizeMode(mode: ResizeMode) {
        activeController.value?.setResizeMode(mode)
        _state.update { it.copy(resizeMode = mode) }
    }

    override fun selectAudioTrack(id: String?) =
        activeController.value?.selectAudioTrack(id) ?: Unit

    override fun selectSubtitleTrack(id: String?) =
        activeController.value?.selectSubtitleTrack(id) ?: Unit

    override fun release() {
        if (released) return
        released = true
        activeJob?.cancel()
        activeController.value?.release()
        activeController.value = null
        scope.cancel()
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        val controller by activeController.collectAsState()
        controller?.VideoSurface(modifier)
    }
}
