package com.hackneyed.hkplayer.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.OnPictureInPictureModeChangedProvider
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hackneyed.hkplayer.data.PlaybackHistoryStore
import com.hackneyed.hkplayer.data.PlaybackStore
import com.hackneyed.hkplayer.data.SettingsStore
import com.hackneyed.hkplayer.data.SubtitleMatcher
import com.hackneyed.hkplayer.data.EnginePreference
import com.hackneyed.hkplayer.data.formatDuration
import com.hackneyed.hkplayer.playback.AudioOnlyBridge
import com.hackneyed.hkplayer.playback.PlaybackService
import com.hackneyed.hkplayer.player.FallbackPlayerController
import com.hackneyed.hkplayer.player.MpvEngine
import com.hackneyed.hkplayer.player.PlayerController
import com.hackneyed.hkplayer.player.PlayerState
import com.hackneyed.hkplayer.player.ResizeMode
import com.hackneyed.hkplayer.player.TrackOption
import com.hackneyed.hkplayer.ui.components.HkIconButton
import kotlin.math.roundToInt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private val SpeedValues = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val SpeedLabels = listOf("0.75x", "1.0x", "1.25x", "1.5x", "2.0x")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    videoUri: Uri,
    title: String,
    startMs: Long,
    initialVideoWidth: Int = 0,
    initialVideoHeight: Int = 0,
    localPath: String = "",
    playbackStore: PlaybackStore,
    settingsStore: SettingsStore,
    historyStore: PlaybackHistoryStore,
    onBack: () -> Unit,
    onNext: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    // Creating an mpv player opens the media through MediaProvider, which can
    // block for seconds: never do it on the main thread (it caused an ANR).
    val preferredEngine = remember { settingsStore.settings.value.enginePreference }
    var controllerOrNull by remember(videoUri) { mutableStateOf<PlayerController?>(null) }
    LaunchedEffect(videoUri) {
        // Wait (cancellably) for the previous mpv instance to finish tearing
        // down: leaving this screen now cancels the wait instead of keeping
        // the next video blocked.
        if (preferredEngine == EnginePreference.MPV) MpvEngine.awaitIdle()
        // Non-cancellable: if the screen is left while mpv is initializing,
        // withContext would otherwise discard the constructed player and its
        // mpv singleton count would leak, blocking every later video.
        val created = withContext(NonCancellable) {
            if (preferredEngine == EnginePreference.MPV) {
                withContext(MpvEngine.dispatcher) {
                    FallbackPlayerController(context, videoUri, startMs, preferredEngine, localPath)
                }
            } else {
                FallbackPlayerController(context, videoUri, startMs, preferredEngine, localPath)
            }
        }
        if (isActive) controllerOrNull = created else created.release()
    }
    val controller = controllerOrNull
    if (controller == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
            )
        }
        return
    }
    val state by controller.state.collectAsStateWithLifecycle()
    val appSettings by settingsStore.settings.collectAsStateWithLifecycle()

    // Push stored audio/subtitle tuning into the backend on open.
    LaunchedEffect(controller) {
        controller.setSubtitleDelay(appSettings.subtitleDelayMs)
        controller.setAudioDelay(appSettings.audioDelayMs)
        controller.setDialogueNormalization(appSettings.dialogueNormalization)
    }

    // Load sidecar subtitles that match the video's name from the folder the
    // user picked in Settings.
    LaunchedEffect(controller, appSettings.autoMatchSubtitles, appSettings.subtitleFolderUri) {
        if (!appSettings.autoMatchSubtitles) return@LaunchedEffect
        val folder = appSettings.subtitleFolderUri?.let(Uri::parse) ?: return@LaunchedEffect
        SubtitleMatcher.findSidecarSubtitles(context, folder, title)
            .forEach { controller.addExternalSubtitle(it) }
    }

    var hudVisible by remember { mutableStateOf(true) }
    // Pinch-to-zoom / two-finger pan over the video.
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var panX by rememberSaveable { mutableFloatStateOf(0f) }
    var panY by rememberSaveable { mutableFloatStateOf(0f) }
    val multiTouch = remember { mutableStateOf(false) }
    // Read only inside the auto-hide coroutine, so scrubbing does not
    // recompose the whole screen on every pointer move.
    val lastInteraction = remember { mutableLongStateOf(System.currentTimeMillis()) }
    var locked by rememberSaveable { mutableStateOf(false) }
    // Orientation follows the video once its dimensions are known, unless
    // the user has rotated manually.
    var autoOriented by rememberSaveable { mutableStateOf(false) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var showTelemetry by remember { mutableStateOf(false) }
    var showSyncSheet by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var subtitleDelayMs by remember { mutableLongStateOf(appSettings.subtitleDelayMs) }
    var audioDelayMs by remember { mutableLongStateOf(appSettings.audioDelayMs) }
    var overflowOpen by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var gestureIndicator by remember { mutableStateOf<GestureIndicator?>(null) }
    val subtitlePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) controller.addExternalSubtitle(uri) }
    var exiting by remember { mutableStateOf(false) }

    /**
     * Rotates back to the system orientation shortly after the pop, once the
     * folder screen is on screen. Rotating while the bright player is still
     * visible makes the system rotation animation flash.
     */
    fun exitPlayer() {
        if (!exiting) {
            exiting = true
            val act = activity
            val landscape =
                act?.resources?.configuration?.orientation == Configuration.ORIENTATION_LANDSCAPE
            if (!landscape) {
                act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
            } else {
                // Let the folder screen draw first; rotating while the
                // player is still visible makes the rotation animation flash.
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
                }, 80)
            }
        }
        onBack()
    }

    // Portrait videos open in portrait, landscape videos in landscape. The
    // dimensions from the library are available immediately; the player's own
    // report is only a fallback (e.g. when resuming from history).
    val knownWidth = if (state.videoWidth > 0) state.videoWidth else initialVideoWidth
    val knownHeight = if (state.videoHeight > 0) state.videoHeight else initialVideoHeight
    LaunchedEffect(knownWidth, knownHeight) {
        if (appSettings.autoRotateByVideo && !autoOriented && knownWidth > 0 && knownHeight > 0) {
            autoOriented = true
            activity?.requestedOrientation =
                if (knownHeight > knownWidth) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
        }
    }

    fun showToast(message: String) {
        toastMessage = message
    }

    fun revealHud() {
        hudVisible = true
        lastInteraction.longValue = System.currentTimeMillis()
    }

    fun guarded(action: () -> Unit) {
        if (locked) showToast("Controls locked") else action()
    }

    var unlockChipVisible by remember { mutableStateOf(false) }
    LaunchedEffect(unlockChipVisible, locked) {
        if (unlockChipVisible && locked) {
            delay(3_000)
            unlockChipVisible = false
        }
    }
    fun lockControls() {
        locked = true
        hudVisible = false
        unlockChipVisible = false
    }
    fun unlockControls() {
        locked = false
        unlockChipVisible = false
        revealHud()
    }
    fun toggleHud() {
        if (locked) {
            unlockChipVisible = true
            return
        }
        if (hudVisible) {
            hudVisible = false
        } else {
            revealHud()
        }
    }

    BackHandler { exitPlayer() }

    // Hold-to-2x temporary speed boost.
    var boostActive by remember { mutableStateOf(false) }
    var boostPrevSpeed by remember { mutableFloatStateOf(1f) }
    fun setBoost(active: Boolean) {
        if (active) {
            if (locked || !state.isPlaying) return
            boostPrevSpeed = state.speed
            boostActive = true
            controller.setSpeed(2f)
            revealHud()
        } else if (boostActive) {
            boostActive = false
            controller.setSpeed(boostPrevSpeed)
        }
    }


    fun seekGuarded(deltaMs: Long) {
        guarded {
            controller.seekBy(deltaMs)
            revealHud()
        }
    }

    fun toggleOrientation() {
        guarded {
            autoOriented = true
            activity?.let { act ->
                val landscape =
                    act.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                act.requestedOrientation = if (landscape) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }
        }
    }

    // Keyboard: Space play/pause, arrows seek/volume, M mute, F rotate.
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    // 0..1 maps to the system media volume; 1..2 is extra gain (volume boost).
    var appVolume by remember {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf(
            if (max > 0) {
                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            } else {
                1f
            }
        )
    }
    val volumeRange = if (appSettings.volumeBoostEnabled) 2f else 1f
    fun applyVolume(target: Float) {
        val clamped = target.coerceIn(0f, volumeRange)
        appVolume = clamped
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            (clamped.coerceAtMost(1f) * max).roundToInt().coerceIn(0, max),
            0
        )
        controller.setVolumeBoost(clamped.coerceAtLeast(1f))
    }
    fun changeVolume(delta: Float) {
        applyVolume(appVolume + delta)
        showToast("Volume ${(appVolume * 100).roundToInt()}%")
    }
    // The backend can change mid-playback (mpv takes over after an ExoPlayer
    // error), which lowers the range: never leave the level above it.
    LaunchedEffect(volumeRange) {
        if (appVolume > volumeRange) applyVolume(volumeRange)
    }
    var muted by remember { mutableStateOf(false) }
    val keyboardFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { keyboardFocus.requestFocus() }
    fun handleKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (event.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return false
        return when (event.key) {
            androidx.compose.ui.input.key.Key.Spacebar -> {
                guarded { controller.togglePlay() }
                revealHud()
                true
            }

            androidx.compose.ui.input.key.Key.DirectionLeft -> {
                seekGuarded(-10_000)
                true
            }

            androidx.compose.ui.input.key.Key.DirectionRight -> {
                seekGuarded(10_000)
                true
            }

            androidx.compose.ui.input.key.Key.DirectionUp -> {
                changeVolume(0.1f)
                true
            }

            androidx.compose.ui.input.key.Key.DirectionDown -> {
                changeVolume(-0.1f)
                true
            }

            androidx.compose.ui.input.key.Key.VolumeUp -> {
                changeVolume(0.1f)
                true
            }

            androidx.compose.ui.input.key.Key.VolumeDown -> {
                changeVolume(-0.1f)
                true
            }

            androidx.compose.ui.input.key.Key.M -> {
                guarded {
                    muted = !muted
                    controller.setMuted(muted)
                    showToast(if (muted) "Muted" else "Unmuted")
                }
                true
            }

            androidx.compose.ui.input.key.Key.F -> {
                toggleOrientation()
                true
            }

            androidx.compose.ui.input.key.Key.Comma -> {
                guarded { controller.stepFrame(forward = false) }
                revealHud()
                true
            }

            androidx.compose.ui.input.key.Key.Period -> {
                guarded { controller.stepFrame(forward = true) }
                revealHud()
                true
            }

            else -> false
        }
    }

    // A-B repeat loop.
    var loopA by remember { mutableStateOf<Long?>(null) }
    var loopB by remember { mutableStateOf<Long?>(null) }
    fun cycleLoop() {
        val pos = state.positionMs
        val a = loopA
        val b = loopB
        when {
            a == null -> {
                loopA = pos
                loopB = null
                showToast("A: ${formatDuration(pos)}")
            }
            b == null -> {
                if (pos > a + 1_000) {
                    loopB = pos
                    showToast("A-B: ${formatDuration(a)} – ${formatDuration(pos)}")
                } else {
                    loopA = pos
                    showToast("A: ${formatDuration(pos)}")
                }
            }
            else -> {
                loopA = null
                loopB = null
                showToast("Loop off")
            }
        }
    }
    LaunchedEffect(loopA, loopB, state.positionMs) {
        val a = loopA ?: return@LaunchedEffect
        val b = loopB ?: return@LaunchedEffect
        if (state.positionMs >= b) controller.seekTo(a)
    }

    val pinchModifier = Modifier.pinchToZoom(
        enabled = appSettings.playerGestures,
        onTransform = { zoomChange, panChange ->
            val next = (zoom * zoomChange).coerceIn(1f, 5f)
            zoom = next
            if (next <= 1.001f) {
                panX = 0f
                panY = 0f
            } else {
                panX += panChange.x
                panY += panChange.y
            }
        },
        onMultiTouch = { multiTouch.value = it }
    )

    val gestureModifier = playerGestureModifier(
        controller = controller,
        state = state,
        activity = activity,
        locked = locked,
        multiTouch = multiTouch,
        volumeRange = volumeRange,
        currentVolume = { appVolume },
        onVolumeChange = { applyVolume(it) },
        doubleTapSeek = appSettings.doubleTapSeek,
        holdToSpeed = appSettings.holdToSpeed,
        onTap = { toggleHud() },
        onDoubleTapSeek = { forward ->
            if (forward) {
                seekGuarded(10_000)
                showToast("+10s")
            } else {
                seekGuarded(-10_000)
                showToast("-10s")
            }
        },
        onSpeedBoost = { setBoost(it) },
        onIndicator = { gestureIndicator = it }
    )


    // Auto-hide HUD after 4s without interaction while playing.
    LaunchedEffect(hudVisible, state.isPlaying, locked) {
        if (hudVisible && state.isPlaying && !locked) {
            while (true) {
                delay(250)
                if (System.currentTimeMillis() - lastInteraction.longValue >= 4_000) {
                    hudVisible = false
                    break
                }
            }
        }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(1_600)
            toastMessage = null
        }
    }

    // Keep PiP params fresh: leaving the app while playing enters PiP with
    // the video's own aspect ratio (portrait videos stay portrait).
    val pipAspect = remember(state.videoWidth, state.videoHeight) {
        videoPipAspect(state.videoWidth, state.videoHeight)
    }
    LaunchedEffect(state.isPlaying, pipAspect, appSettings.autoPictureInPicture) {
        activity?.setPictureInPictureParams(
            android.app.PictureInPictureParams.Builder()
                .setAspectRatio(pipAspect)
                .setAutoEnterEnabled(state.isPlaying && appSettings.autoPictureInPicture)
                .build()
        )
    }


    // Persist the position when leaving the player.
    val latestState by rememberUpdatedState(state)
    val latestTitle by rememberUpdatedState(title)
    DisposableEffect(controller) {
        onDispose {
            PlaybackService.stop(context)
            AudioOnlyBridge.clear()
            val snapshot = latestState
            if (snapshot.durationMs > 0 && snapshot.positionMs > 0) {
                val finished = snapshot.positionMs >= snapshot.durationMs - 2_000
                historyStore.record(
                    PlaybackHistoryStore.Session(
                        uri = videoUri.toString(),
                        title = latestTitle,
                        playedAt = System.currentTimeMillis(),
                        positionMs = snapshot.positionMs,
                        durationMs = snapshot.durationMs
                    )
                )
                playbackStore.save(
                    PlaybackStore.Entry(
                        uri = videoUri.toString(),
                        title = latestTitle,
                        positionMs = if (finished) snapshot.durationMs else snapshot.positionMs,
                        durationMs = snapshot.durationMs,
                        updatedAt = System.currentTimeMillis(),
                        width = snapshot.videoWidth,
                        height = snapshot.videoHeight,
                        watched = finished
                    )
                )
            }
            controller.release()
        }
    }

    // Background audio: keep a media session + foreground notification alive
    // while the player screen is open so sound continues with the screen off.
    LaunchedEffect(controller, appSettings.backgroundAudio) {
        if (!appSettings.backgroundAudio) {
            AudioOnlyBridge.clear()
            PlaybackService.stop(context)
            return@LaunchedEffect
        }
        AudioOnlyBridge.onPlay = { controller.play() }
        AudioOnlyBridge.onPause = { controller.pause() }
        AudioOnlyBridge.onSeekTo = { controller.seekTo(it) }
        AudioOnlyBridge.onStop = { controller.pause() }
    }
    LaunchedEffect(
        appSettings.backgroundAudio,
        state.isPlaying,
        state.durationMs,
        state.positionMs / 5_000,
        title
    ) {
        if (!appSettings.backgroundAudio) return@LaunchedEffect
        if (AudioOnlyBridge.serviceActive) {
            PlaybackService.update(
                context,
                latestTitle,
                videoUri.toString(),
                latestState.isPlaying,
                latestState.positionMs,
                latestState.durationMs
            )
        } else if (latestState.isPlaying) {
            PlaybackService.start(
                context,
                latestTitle,
                videoUri.toString(),
                latestState.isPlaying,
                latestState.positionMs,
                latestState.durationMs
            )
        }
    }

    // Autoplay the next video in the folder when the current one ends.
    val latestOnNext by rememberUpdatedState(onNext)
    val playbackFinished = state.isEnded ||
        (state.durationMs > 0 && state.positionMs >= state.durationMs - 250 && !state.isPlaying)
    LaunchedEffect(playbackFinished, appSettings.autoplayNext) {
        if (playbackFinished && appSettings.autoplayNext && latestOnNext != null) {
            delay(400)
            latestOnNext?.invoke()
        }
    }

    // Pause when the app is truly backgrounded (not PiP), unless the user
    // asked for audio to keep playing in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, appSettings.backgroundAudio) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP &&
                activity?.isInPictureInPictureMode != true &&
                !appSettings.backgroundAudio
            ) {
                controller.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Closing the PiP window stops playback instead of leaving audio running,
    // unless background audio is enabled.
    DisposableEffect(activity, lifecycleOwner, appSettings.backgroundAudio) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            if (!info.isInPictureInPictureMode &&
                !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                !appSettings.backgroundAudio
            ) {
                controller.pause()
            }
        }
        (activity as? OnPictureInPictureModeChangedProvider)
            ?.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            (activity as? OnPictureInPictureModeChangedProvider)
                ?.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    // Immersive edge-to-edge canvas.
    DisposableEffect(Unit) {
        val window = activity?.window
        val insetsController =
            window?.let { WindowCompat.getInsetsController(it, window.decorView) }
        insetsController?.apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.let { win ->
                val attrs = win.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = attrs
            }
            // Hand orientation back to the system (respects the user's
            // rotation lock / auto-rotate setting) unless the back flow is
            // already scheduling it after the pop.
            if (!exiting) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
            }
            // Don't auto-enter PiP from other screens.
            activity?.setPictureInPictureParams(
                android.app.PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(false)
                    .build()
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(keyboardFocus)
            .focusable()
            .onKeyEvent { event -> handleKey(event) }
    ) {

        // ---- Video viewport (centered landscape frame) ------------------
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val videoAspect = if (state.videoWidth > 0 && state.videoHeight > 0) {
                state.videoWidth.toFloat() / state.videoHeight
            } else {
                16f / 9f
            }
            val targetRatio = when (state.resizeMode) {
                ResizeMode.SIXTEEN_NINE -> 16f / 9f
                ResizeMode.FOUR_THREE -> 4f / 3f
                ResizeMode.ONE_ONE -> 1f
                else -> null
            }
            val viewportModifier = when {
                targetRatio != null -> {
                    // Contain the preset inside the screen, then crop to fill.
                    val width = minOf(maxWidth, maxHeight * targetRatio)
                    Modifier.size(width, width / targetRatio)
                }

                state.resizeMode == ResizeMode.FIT -> {
                    // Letterbox: contain the video inside both dimensions.
                    val width = minOf(maxWidth, maxHeight * videoAspect)
                    Modifier.size(width, width / videoAspect)
                }

                else -> Modifier.fillMaxSize()
            }
            Box(
                modifier = viewportModifier
                    .clipToBounds()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = panX
                        translationY = panY
                    }
            ) {
                controller.VideoSurface(Modifier.fillMaxSize())
            }
        }

        // ---- Full-canvas tap layer: toggles the HUD from anywhere --------
        val tapInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = tapInteraction,
                    indication = null
                ) { toggleHud() }
                .then(pinchModifier)
                .then(if (appSettings.playerGestures) gestureModifier else Modifier)
        )

        if (state.errorMessage != null) {
            Text(
                text = state.errorMessage ?: "",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            )
        }

        if (state.isBuffering && !hudVisible) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(36.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
            )
        }

        // ---- Center transport controls -----------------------------------
        AnimatedVisibility(
            visible = hudVisible && !locked,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            val scrimInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null
                    ) { toggleHud() }
                    .then(pinchModifier)
                    .then(if (appSettings.playerGestures) gestureModifier else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    CircleTransportButton(
                        icon = Icons.Rounded.Replay10,
                        contentDescription = "Rewind 10 seconds"
                    ) { seekGuarded(-10_000) }

                    PlayPauseButton(
                        isPlaying = state.isPlaying,
                        onClick = {
                            guarded {
                                controller.togglePlay()
                                revealHud()
                            }
                        }
                    )

                    CircleTransportButton(
                        icon = Icons.Rounded.Forward10,
                        contentDescription = "Forward 10 seconds"
                    ) { seekGuarded(10_000) }
                }
            }
        }

        // ---- Top HUD ------------------------------------------------------
        AnimatedVisibility(
            visible = hudVisible && !locked,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HkIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to folder",
                    onClick = ::exitPlayer,
                    tint = Color.White
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = decoderSubtitle(state),
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HkIconButton(
                    icon = Icons.Rounded.Subtitles,
                    contentDescription = "Audio & Subtitles",
                    onClick = {
                        guarded {
                            revealHud()
                            showTrackDialog = true
                        }
                    },
                    size = 36.dp,
                    iconSize = 20.dp,
                    tint = Color.White
                )
                Box {
                    HkIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "Media info",
                        onClick = {
                            guarded {
                                revealHud()
                                overflowOpen = true
                            }
                        },
                        size = 36.dp,
                        iconSize = 20.dp,
                        tint = Color.White
                    )
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        DropdownMenuItem(
                            text = { Text("Play from start") },
                            onClick = {
                                overflowOpen = false
                                guarded { controller.seekTo(0) }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Previous frame") },
                            onClick = {
                                overflowOpen = false
                                guarded { controller.stepFrame(forward = false) }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Next frame") },
                            onClick = {
                                overflowOpen = false
                                guarded { controller.stepFrame(forward = true) }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Reset zoom & pan") },
                            onClick = {
                                overflowOpen = false
                                zoom = 1f
                                panX = 0f
                                panY = 0f
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Audio & subtitle sync") },
                            onClick = {
                                overflowOpen = false
                                showSyncSheet = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Video info") },
                            onClick = {
                                overflowOpen = false
                                showInfoSheet = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Subtitle file…") },
                            onClick = {
                                overflowOpen = false
                                subtitlePicker.launch(arrayOf("*/*"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Audio effects") },
                            onClick = {
                                overflowOpen = false
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.media.audiofx.AudioEffect
                                                .ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL
                                        )
                                    )
                                }.onFailure { showToast("No audio effects app") }
                            }
                        )
                        if (videoUri.scheme in setOf("http", "https", "rtsp", "rtsps", "rtmp")) {
                            DropdownMenuItem(
                                text = { Text("Stream telemetry") },
                                onClick = {
                                    overflowOpen = false
                                    showTelemetry = true
                                }
                            )
                        }
                    }
                }
            }
        }

        // ---- Bottom HUD ---------------------------------------------------
        AnimatedVisibility(
            visible = hudVisible && !locked,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            BottomControls(
                state = state,
                locked = locked,
                onLockToggle = {
                    lockControls()
                    showToast("Screen locked")
                },
                loopLabel = when {
                    loopA == null -> "A-B"
                    loopB == null -> "A"
                    else -> "A-B"
                },
                loopActive = loopA != null && loopB != null,
                onCycleLoop = { cycleLoop() },
                onSeek = { fraction ->
                    guarded {
                        val duration = state.durationMs
                        if (duration > 0) controller.scrubTo((fraction * duration).toLong())
                    }
                },
                onScrubInteraction = { revealHud() },
                onSpeedCycle = {
                    guarded {
                        val current = SpeedValues.indexOfFirst {
                            kotlin.math.abs(it - state.speed) < 0.01f
                        }.coerceAtLeast(0)
                        val next = SpeedValues[(current + 1) % SpeedValues.size]
                        controller.setSpeed(next)
                        showToast("Playback speed: ${SpeedLabels[(current + 1) % SpeedLabels.size]}")
                    }
                },
                onPictureInPicture = {
                    guarded {
                        if (activity != null) {
                            hudVisible = false
                            activity.enterPictureInPictureMode(
                                android.app.PictureInPictureParams.Builder()
                                    .setAspectRatio(pipAspect)
                                    .build()
                            )
                        } else {
                            showToast("Picture-in-Picture unavailable")
                        }
                    }
                },
                onSelectAspect = { mode ->
                    guarded {
                        controller.setResizeMode(mode)
                        // Old zoom/pan would be meaningless in the new frame.
                        zoom = 1f
                        panX = 0f
                        panY = 0f
                        showToast("Aspect: ${mode.label}")
                    }
                },
                onRotate = { toggleOrientation() },
                zoom = zoom,
                onResetZoom = {
                    zoom = 1f
                    panX = 0f
                    panY = 0f
                }
            )
        }

        // ---- Locked chip: minimal floating unlock affordance --------------
        AnimatedVisibility(
            visible = locked && unlockChipVisible,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable { unlockControls() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = Color.White
                )
                Text("Locked • tap to unlock", color = Color.White, fontSize = 12.sp)
            }
        }

        // ---- Gesture indicator -------------------------------------------
        gestureIndicator?.let { indicator ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                indicator.icon?.let { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = Color.White
                    )
                }
                Text(
                    text = indicator.text,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                indicator.subText?.let { sub ->
                    Text(
                        text = sub,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // ---- Floating toast ----------------------------------------------
        toastMessage?.let { message ->
            Text(
                text = message,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (showTrackDialog) {
            TrackSelectionDialog(
                audioTracks = state.audioTracks,
                subtitleTracks = state.subtitleTracks,
                subtitlesEnabled = state.subtitlesEnabled,
                onSelectAudio = { controller.selectAudioTrack(it) },
                onSelectSubtitle = { controller.selectSubtitleTrack(it) },
                onDismiss = { showTrackDialog = false }
            )
        }

        if (showTelemetry) {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showTelemetry = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                StreamTelemetrySheet(uri = videoUri, state = state, title = title)
            }
        }

        if (showSyncSheet) {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showSyncSheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                PlayerSyncSheet(
                    subtitleDelayMs = subtitleDelayMs,
                    audioDelayMs = audioDelayMs,
                    onSubtitleDelay = {
                        subtitleDelayMs = it
                        controller.setSubtitleDelay(it)
                        settingsStore.update { s -> s.copy(subtitleDelayMs = it) }
                    },
                    onAudioDelay = {
                        audioDelayMs = it
                        controller.setAudioDelay(it)
                        settingsStore.update { s -> s.copy(audioDelayMs = it) }
                    },
                    onReset = {
                        subtitleDelayMs = 0L
                        audioDelayMs = 0L
                        controller.setSubtitleDelay(0L)
                        controller.setAudioDelay(0L)
                        settingsStore.update { it.copy(subtitleDelayMs = 0L, audioDelayMs = 0L) }
                    }
                )
            }
        }

        if (showInfoSheet) {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showInfoSheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                VideoInfoSheet(
                    title = title,
                    uri = videoUri,
                    localPath = localPath,
                    state = state
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Player UI pieces
// ---------------------------------------------------------------------------

@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit) {
    val corner by animateDpAsState(
        targetValue = if (isPlaying) 18.dp else 32.dp,
        animationSpec = tween(250),
        label = "playPauseCorner"
    )
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            modifier = Modifier.size(34.dp),
            tint = MaterialTheme.colorScheme.onPrimary
        )
    }
}

@Composable
private fun CircleTransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp),
            tint = Color.White
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BottomControls(
    state: PlayerState,
    locked: Boolean,
    onLockToggle: () -> Unit,
    loopLabel: String,
    loopActive: Boolean,
    onCycleLoop: () -> Unit,
    onSeek: (Float) -> Unit,
    onScrubInteraction: () -> Unit,
    onSpeedCycle: () -> Unit,
    onPictureInPicture: () -> Unit,
    onSelectAspect: (ResizeMode) -> Unit,
    onRotate: () -> Unit,
    zoom: Float,
    onResetZoom: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    // After release, keep the thumb at the requested position until the
    // player actually gets there (exact seeks on large files take a moment).
    var pendingSeek by remember { mutableStateOf<Float?>(null) }
    val fraction = if (state.durationMs > 0) {
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderValue = when {
        dragging -> dragValue
        pendingSeek != null -> pendingSeek!!
        else -> fraction
    }

    LaunchedEffect(fraction, dragging) {
        val pending = pendingSeek ?: return@LaunchedEffect
        if (!dragging && kotlin.math.abs(fraction - pending) < 0.02f) {
            pendingSeek = null
        }
    }
    LaunchedEffect(pendingSeek) {
        if (pendingSeek != null) {
            delay(6_000)
            pendingSeek = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 20.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Time labels + scrubber
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(if (dragging) (dragValue * state.durationMs).toLong() else state.positionMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                var showRemaining by remember { mutableStateOf(false) }
                val totalInteraction = remember { MutableInteractionSource() }
                Text(
                    text = if (showRemaining) {
                        "-" + formatDuration((state.durationMs - state.positionMs).coerceAtLeast(0L))
                    } else {
                        formatDuration(state.durationMs)
                    },
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = totalInteraction,
                            indication = null
                        ) { showRemaining = !showRemaining }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            val sliderState = remember { SliderState() }
            // Follow playback unless the user is dragging.
            SideEffect { if (!dragging) sliderState.value = sliderValue }
            Slider(
                state = sliderState,
                onValueChange = {
                    // Keep the HUD alive while scrubbing; it may otherwise
                    // auto-hide mid-drag and cancel the gesture.
                    onScrubInteraction()
                    dragging = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    pendingSeek = dragValue
                    onSeek(dragValue)
                    dragging = false
                },
                enabled = !locked,
                colors = SliderDefaults.colors(
                    thumbColor = Color.Transparent,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    disabledThumbColor = Color.Transparent,
                    disabledActiveTrackColor = Color.Transparent,
                    disabledInactiveTrackColor = Color.Transparent
                ),
                thumb = {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(16.dp)
                            .clip(CircleShape)
                            .background(
                                if (locked) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.primary
                            )
                    )
                },
                track = { trackState ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxWidth(trackState.value.coerceIn(0f, 1f))
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            )
        }

        // Lock + grouped pill utility bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val lockInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (locked) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.1f)
                    )
                    .clickable(
                        interactionSource = lockInteraction,
                        indication = null,
                        onClick = onLockToggle
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = "Lock controls",
                    modifier = Modifier.size(19.dp),
                    tint = if (locked) MaterialTheme.colorScheme.onPrimary else Color.White
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (zoom > 1.001f) {
                    val zoomInteraction = remember { MutableInteractionSource() }
                    Text(
                        text = "${(zoom * 10).roundToInt() / 10f}x",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = zoomInteraction,
                                indication = null,
                                onClick = onResetZoom
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                val speedLabel = SpeedLabels.getOrNull(
                    SpeedValues.indexOfFirst { kotlin.math.abs(it - state.speed) < 0.01f }
                ) ?: "1.0x"
                val speedInteraction = remember { MutableInteractionSource() }
                Text(
                    text = speedLabel,
                    color = if (locked) Color.White.copy(alpha = 0.4f) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = speedInteraction,
                            indication = null,
                            onClick = onSpeedCycle
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
                val loopInteraction = remember { MutableInteractionSource() }
                Text(
                    text = loopLabel,
                    color = if (loopActive) MaterialTheme.colorScheme.primary
                    else if (locked) Color.White.copy(alpha = 0.4f) else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = loopInteraction,
                            indication = null,
                            onClick = onCycleLoop
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                PlayerUtilButton(Icons.Rounded.PictureInPictureAlt, "Picture-in-Picture", onPictureInPicture)
                PlayerUtilButton(
                    Icons.Rounded.AspectRatio,
                    "Aspect ratio",
                    onClick = {
                        val modes = ResizeMode.entries
                        val next = modes[(modes.indexOf(state.resizeMode) + 1) % modes.size]
                        onSelectAspect(next)
                    }
                )
                PlayerUtilButton(Icons.Rounded.ScreenRotation, "Rotate", onRotate)
            }
        }
    }
}

@Composable
private fun PlayerUtilButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
            tint = Color.White
        )
    }
}

@Composable
private fun TrackSelectionDialog(
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    subtitlesEnabled: Boolean,
    onSelectAudio: (String?) -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = "Audio & Subtitles",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            // Track lists can be long (many embedded subtitles): cap the height
            // so the column actually scrolls instead of being clipped.
            val maxListHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
            Column(
                modifier = Modifier
                    .heightIn(max = maxListHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                SectionLabel("Audio Tracks")
                if (audioTracks.isEmpty()) {
                    Text(
                        "No audio tracks",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                audioTracks.forEach { track ->
                    TrackRow(
                        label = track.label,
                        selected = track.selected,
                        onClick = { onSelectAudio(track.id) }
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SectionLabel("Subtitles (SPU)")
                subtitleTracks.forEach { track ->
                    TrackRow(
                        label = track.label,
                        selected = track.selected,
                        onClick = { onSelectSubtitle(track.id) }
                    )
                }
                TrackRow(
                    label = "Disable Subtitles",
                    selected = !subtitlesEnabled,
                    onClick = { onSelectSubtitle(null) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Done",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 2.dp)
    )
}

@Composable
private fun TrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .border(
                    width = 2.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun decoderSubtitle(state: PlayerState): String {
    val video = listOfNotNull(
        state.videoCodec,
        minOf(state.videoWidth, state.videoHeight).takeIf { it > 0 }?.let { "${it}p" },
        state.dynamicRange?.takeIf { it != "SDR" }
    ).joinToString(" ")
    if (video.isBlank() && state.audioCodec == null) return "Media3 • ExoPlayer"
    return buildString {
        append(video.ifBlank { "Video" })
        state.audioCodec?.let { append(" • $it") }
        if (state.audioSampleRate > 0) append(" ${state.audioSampleRate / 1000}kHz")
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** PiP aspect ratio matching the video, clamped to the platform's limits. */
private fun videoPipAspect(width: Int, height: Int): Rational {
    if (width <= 0 || height <= 0) return Rational(16, 9)
    val ratio = width.toFloat() / height
    return when {
        ratio < 0.42f -> Rational(42, 100) // narrowest allowed: 1:2.39
        ratio > 2.39f -> Rational(239, 100) // widest allowed: 2.39:1
        else -> Rational(width, height)
    }
}

// ---------------------------------------------------------------------------
// Pinch-to-zoom: only reacts to two-finger gestures, so the single-finger
// brightness / volume / seek gestures keep working untouched.
// ---------------------------------------------------------------------------

private fun Modifier.pinchToZoom(
    enabled: Boolean,
    onTransform: (zoom: Float, pan: Offset) -> Unit,
    onMultiTouch: (Boolean) -> Unit
): Modifier = if (!enabled) {
    this
} else {
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var wasMultiTouch = false
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) {
                    if (!wasMultiTouch) {
                        wasMultiTouch = true
                        onMultiTouch(true)
                    }
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    if (zoom != 1f || pan != Offset.Zero) {
                        onTransform(zoom, pan)
                        event.changes.forEach { change ->
                            if (change.positionChanged()) change.consume()
                        }
                    }
                }
            } while (event.changes.any { it.pressed })
            if (wasMultiTouch) onMultiTouch(false)
        }
    }
}


private enum class DragMode { BRIGHTNESS, VOLUME, SEEK }

internal data class GestureIndicator(
    val icon: androidx.compose.ui.graphics.vector.ImageVector?,
    val text: String,
    val subText: String? = null
)

// ---------------------------------------------------------------------------
// Swipe gestures: brightness (left), volume (right), seek (horizontal)
// ---------------------------------------------------------------------------

@Composable
private fun playerGestureModifier(
    controller: PlayerController,
    state: PlayerState,
    activity: Activity?,
    locked: Boolean,
    multiTouch: androidx.compose.runtime.State<Boolean>,
    volumeRange: Float,
    currentVolume: () -> Float,
    onVolumeChange: (Float) -> Unit,
    doubleTapSeek: Boolean,
    holdToSpeed: Boolean,
    onTap: () -> Unit,
    onDoubleTapSeek: (Boolean) -> Unit,
    onSpeedBoost: (Boolean) -> Unit,
    onIndicator: (GestureIndicator?) -> Unit
): Modifier {
    val latestState by rememberUpdatedState(state)
    val latestLocked by rememberUpdatedState(locked)
    val latestMultiTouch by rememberUpdatedState(multiTouch)
    val latestIndicator by rememberUpdatedState(onIndicator)
    val latestCurrentVolume by rememberUpdatedState(currentVolume)
    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)

    val latestOnTap by rememberUpdatedState(onTap)
    val latestDoubleTap by rememberUpdatedState(onDoubleTapSeek)
    val latestBoost by rememberUpdatedState(onSpeedBoost)
    val seekOnDoubleTap by rememberUpdatedState(doubleTapSeek)
    val boostOnHold by rememberUpdatedState(holdToSpeed)

    return remember(controller, activity, doubleTapSeek, holdToSpeed, volumeRange) {
        Modifier
            .pointerInput(controller, seekOnDoubleTap, boostOnHold) {
                when {
                    seekOnDoubleTap && boostOnHold -> detectTapGestures(
                        onTap = { latestOnTap() },
                        onDoubleTap = { offset -> latestDoubleTap(offset.x > size.width / 2f) },
                        onLongPress = { latestBoost(true) },
                        onPress = {
                            tryAwaitRelease()
                            latestBoost(false)
                        }
                    )
                    seekOnDoubleTap -> detectTapGestures(
                        onTap = { latestOnTap() },
                        onDoubleTap = { offset -> latestDoubleTap(offset.x > size.width / 2f) }
                    )
                    boostOnHold -> detectTapGestures(
                        onTap = { latestOnTap() },
                        onLongPress = { latestBoost(true) },
                        onPress = {
                            tryAwaitRelease()
                            latestBoost(false)
                        }
                    )
                    else -> detectTapGestures(onTap = { latestOnTap() })
                }
            }
            .pointerInput(controller, activity) {
            var mode: DragMode? = null
            var totalX = 0f
            var totalY = 0f
            var startX = 0f
            var startBrightness = 0.5f
            var startVolume = 1f
            var seekStartMs = 0L
            var seekTargetMs = 0L

            fun applyBrightness(value: Float) {
                val window = activity?.window ?: return
                val attrs = window.attributes
                attrs.screenBrightness = value
                window.attributes = attrs
            }

            detectDragGestures(
                onDragStart = { position ->
                    if (!latestLocked && !latestMultiTouch.value) {
                        mode = null
                        totalX = 0f
                        totalY = 0f
                        startX = position.x
                        startBrightness = activity?.window?.attributes?.screenBrightness
                            ?.takeIf { it >= 0f } ?: 0.5f
                        startVolume = latestCurrentVolume()
                        seekStartMs = latestState.positionMs
                        seekTargetMs = seekStartMs
                    }
                },
                onDrag = { change, amount ->
                    if (latestLocked || latestMultiTouch.value) return@detectDragGestures
                    change.consume()
                    totalX += amount.x
                    totalY += amount.y
                    val slop = 20.dp.toPx()
                    if (mode == null &&
                        (kotlin.math.abs(totalX) > slop || kotlin.math.abs(totalY) > slop)
                    ) {
                        mode = if (kotlin.math.abs(totalX) > kotlin.math.abs(totalY)) {
                            DragMode.SEEK
                        } else if (startX < size.width / 2f) {
                            DragMode.BRIGHTNESS
                        } else {
                            DragMode.VOLUME
                        }
                    }
                    when (mode) {
                        DragMode.BRIGHTNESS -> {
                            val value =
                                (startBrightness - totalY / size.height).coerceIn(0.01f, 1f)
                            applyBrightness(value)
                            latestIndicator(
                                GestureIndicator(
                                    icon = Icons.Rounded.BrightnessMedium,
                                    text = "${(value * 100).toInt()}%"
                                )
                            )
                        }

                        DragMode.VOLUME -> {
                            val target = (startVolume - totalY / size.height * volumeRange)
                                .coerceIn(0f, volumeRange)
                            latestOnVolumeChange(target)
                            latestIndicator(
                                GestureIndicator(
                                    icon = if (target <= 0.001f) {
                                        Icons.AutoMirrored.Rounded.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    },
                                    text = "${(target * 100).roundToInt()}%"
                                )
                            )
                        }

                        DragMode.SEEK -> {
                            val duration = latestState.durationMs
                            if (duration > 0) {
                                val range = (duration * 0.05f).toLong()
                                    .coerceIn(30_000L, 600_000L)
                                seekTargetMs = (seekStartMs + (totalX / size.width * range).toLong())
                                    .coerceIn(0L, duration)
                                val signed = seekTargetMs - seekStartMs
                                latestIndicator(
                                    GestureIndicator(
                                        icon = if (signed >= 0) Icons.Rounded.FastForward
                                        else Icons.Rounded.FastRewind,
                                        text = formatDuration(seekTargetMs),
                                        subText = (if (signed >= 0) "+" else "-") +
                                            formatDuration(kotlin.math.abs(signed))
                                    )
                                )
                            }
                        }

                        null -> Unit
                    }
                },
                onDragEnd = {
                    if (mode == DragMode.SEEK && !latestLocked) controller.scrubTo(seekTargetMs)
                    mode = null
                    latestIndicator(null)
                },
                onDragCancel = {
                    mode = null
                    latestIndicator(null)
                }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Network stream telemetry
// ---------------------------------------------------------------------------

@Composable
private fun VideoInfoSheet(title: String, uri: Uri, localPath: String, state: PlayerState) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val sourcePath = localPath.takeIf { it.isNotBlank() } ?: uri.path?.takeIf { uri.scheme == "file" }
    val sourceValue = sourcePath ?: uri.toString()
    val resolution = if (state.videoWidth > 0 && state.videoHeight > 0) {
        "${state.videoWidth}×${state.videoHeight}"
    } else null
    val fps = state.videoFps.takeIf { it > 0f }?.let {
        val rounded = if (it % 1f == 0f) it.toInt().toString() else String.format("%.3f", it).trimEnd('0').trimEnd('.')
        "$rounded fps"
    }
    val videoBitrate = formatBitrate(state.videoBitrate)
    val audioBitrate = formatBitrate(state.audioBitrate)
    val channels = when (state.audioChannels) {
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> state.audioChannels.takeIf { it > 0 }?.let { "$it ch" }
    }
    val audioDetails = listOfNotNull(
        state.audioCodec,
        state.audioSampleRate.takeIf { it > 0 }?.let { "${"%.1f".format(it / 1000f).trimEnd('0').trimEnd('.')} kHz" },
        channels,
        audioBitrate
    ).joinToString(" • ").ifBlank { null }
    val videoDetails = listOfNotNull(
        state.videoCodec,
        resolution,
        fps,
        videoBitrate,
        state.dynamicRange
    ).joinToString(" • ").ifBlank { null }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Video info",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        TelemetryRow("Title", title)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(
                text = if (sourcePath != null) "Path" else "Source",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(72.dp)
            )
            Text(
                text = sourceValue,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy path",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(16.dp)
                    .clickable {
                        clipboard.setText(AnnotatedString(sourceValue))
                        android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                    }
            )
        }
        TelemetryRow("Engine", state.engineName.ifBlank { "Unknown" })
        TelemetryRow("Decoder", state.decoder ?: if (state.engineName == "ExoPlayer") "System default" else "Unknown")
        TelemetryRow("Video", videoDetails ?: "Unknown")
        TelemetryRow("Audio", audioDetails ?: "Unknown")
        TelemetryRow(
            "Duration",
            "${formatDuration(state.positionMs)} / ${formatDuration(state.durationMs)}"
        )
        TelemetryRow("Speed", "${state.speed}x")
    }
}

private fun formatBitrate(bitsPerSecond: Int): String? {
    if (bitsPerSecond <= 0) return null
    val kbps = bitsPerSecond / 1000f
    return if (kbps >= 1000f) {
        "${"%.1f".format(kbps / 1000f).trimEnd('0').trimEnd('.')} Mbps"
    } else {
        "${kbps.toInt()} kbps"
    }
}

@Composable
private fun StreamTelemetrySheet(uri: Uri, state: PlayerState, title: String) {
    val context = LocalContext.current
    val network = remember(uri) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as android.net.ConnectivityManager
        val caps = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        val downKbps = caps?.linkDownstreamBandwidthKbps ?: 0
        if (downKbps > 0) "$transport • ${downKbps / 1000} Mbps down" else transport
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Stream telemetry",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        TelemetryRow("URL", uri.toString())
        TelemetryRow("Network", network)
        TelemetryRow("Engine", state.engineName.ifBlank { "ExoPlayer" })
        TelemetryRow(
            "Video",
            listOfNotNull(
                state.videoCodec,
                state.videoWidth.takeIf { it > 0 }?.let { width ->
                    "$width×${state.videoHeight}"
                }
            ).joinToString(" • ").ifBlank { "Unknown" }
        )
        TelemetryRow(
            "Audio",
            listOfNotNull(
                state.audioCodec,
                state.audioSampleRate.takeIf { it > 0 }?.let { "${it / 1000} kHz" }
            ).joinToString(" • ").ifBlank { "Unknown" }
        )
        TelemetryRow("Speed", "${state.speed}x")
        TelemetryRow("HDR", state.dynamicRange ?: "Unknown")
        if (com.hackneyed.hkplayer.data.hdrLabel(title) != null && state.dynamicRange == "SDR") {
            TelemetryRow(
                "Check",
                "The file name suggests HDR but this engine reports SDR (possible tone-map)"
            )
        }
        TelemetryRow("Buffering", if (state.isBuffering) "Yes" else "No")
        TelemetryRow(
            "Position",
            "${formatDuration(state.positionMs)} / ${formatDuration(state.durationMs)}"
        )
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp)
        )
        Text(
            text = value,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

// ---------------------------------------------------------------------------
// In-player audio / subtitle sync
// ---------------------------------------------------------------------------

@Composable
private fun PlayerSyncSheet(
    subtitleDelayMs: Long,
    audioDelayMs: Long,
    onSubtitleDelay: (Long) -> Unit,
    onAudioDelay: (Long) -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Audio & subtitle sync",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        DelayControl(
            label = "Subtitle delay",
            valueMs = subtitleDelayMs,
            range = -2000L..2000L,
            onChange = onSubtitleDelay
        )
        DelayControl(
            label = "Audio delay",
            valueMs = audioDelayMs,
            range = -1000L..1000L,
            onChange = onAudioDelay
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onReset) { Text("Reset") }
            Text(
                text = "Applied live by libmpv; ExoPlayer ignores delays.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
private fun DelayControl(
    label: String,
    valueMs: Long,
    range: LongRange,
    onChange: (Long) -> Unit
) {
    val step = 100L
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label  ${signedDelay(valueMs)}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange((valueMs - step).coerceIn(range)) }) {
                Icon(Icons.Rounded.Remove, contentDescription = "100 ms earlier")
            }
            Slider(
                value = valueMs.toFloat(),
                onValueChange = { onChange(it.toLong()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = ((range.last - range.first) / step).toInt() - 1,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onChange((valueMs + step).coerceIn(range)) }) {
                Icon(Icons.Rounded.Add, contentDescription = "100 ms later")
            }
        }
    }
}

private fun signedDelay(ms: Long): String {
    if (ms == 0L) return "0.0s"
    val sign = if (ms > 0) "+" else "-"
    return "$sign${String.format(java.util.Locale.US, "%.1f", kotlin.math.abs(ms) / 1000f)}s"
}
