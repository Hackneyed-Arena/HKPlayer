package com.hackneyed.hkplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Which playback backend to use. */
enum class EnginePreference(val label: String) {
    AUTO("Automatic"),
    EXOPLAYER("ExoPlayer"),
    MPV("libmpv")
}

/** User-configurable behavior. New roadmap options live here. */
data class AppSettings(
    val autoRotateByVideo: Boolean = true,
    val playerGestures: Boolean = true,
    val autoPictureInPicture: Boolean = true,
    val doubleTapSeek: Boolean = true,
    val holdToSpeed: Boolean = true,
    val enginePreference: EnginePreference = EnginePreference.AUTO,
    val subtitleScale: Float = 1f,
    val subtitlePosition: Int = 1,
    val subtitleOutline: Boolean = true,
    val subtitleDelayMs: Long = 0L,
    val audioDelayMs: Long = 0L,
    val volumeBoostEnabled: Boolean = false,
    val dialogueNormalization: Boolean = false,
    val autoMatchSubtitles: Boolean = true,
    val subtitleFolderUri: String? = null,
    val backgroundAudio: Boolean = false,
    val autoplayNext: Boolean = true,
    val continueWatchingShelf: Boolean = false,
    val autoCheckUpdates: Boolean = true
)

/** Persists [AppSettings] and exposes them as a hot [StateFlow]. */
class SettingsStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.update { next }
        prefs.edit()
            .putBoolean(KEY_AUTO_ROTATE, next.autoRotateByVideo)
            .putBoolean(KEY_GESTURES, next.playerGestures)
            .putBoolean(KEY_AUTO_PIP, next.autoPictureInPicture)
            .putBoolean(KEY_DOUBLE_TAP_SEEK, next.doubleTapSeek)
            .putBoolean(KEY_HOLD_TO_SPEED, next.holdToSpeed)
            .putString(KEY_ENGINE, next.enginePreference.name)
            .putFloat(KEY_SUB_SCALE, next.subtitleScale)
            .putInt(KEY_SUB_POS, next.subtitlePosition)
            .putBoolean(KEY_SUB_OUTLINE, next.subtitleOutline)
            .putLong(KEY_SUB_DELAY, next.subtitleDelayMs)
            .putLong(KEY_AUDIO_DELAY, next.audioDelayMs)
            .putBoolean(KEY_VOLUME_BOOST_ENABLED, next.volumeBoostEnabled)
            .putBoolean(KEY_DIALOGUE_NORM, next.dialogueNormalization)
            .putBoolean(KEY_AUTO_MATCH_SUBS, next.autoMatchSubtitles)
            .putString(KEY_SUBTITLE_FOLDER, next.subtitleFolderUri)
            .putBoolean(KEY_BACKGROUND_AUDIO, next.backgroundAudio)
            .putBoolean(KEY_AUTOPLAY_NEXT, next.autoplayNext)
            .putBoolean(KEY_CONTINUE_SHELF, next.continueWatchingShelf)
            .putBoolean(KEY_AUTO_CHECK_UPDATES, next.autoCheckUpdates)
            .apply()
    }

    private fun load(): AppSettings = AppSettings(
        autoRotateByVideo = prefs.getBoolean(KEY_AUTO_ROTATE, true),
        playerGestures = prefs.getBoolean(KEY_GESTURES, true),
        autoPictureInPicture = prefs.getBoolean(KEY_AUTO_PIP, true),
        doubleTapSeek = prefs.getBoolean(KEY_DOUBLE_TAP_SEEK, true),
        holdToSpeed = prefs.getBoolean(KEY_HOLD_TO_SPEED, true),
        enginePreference = prefs.getString(KEY_ENGINE, null)
            ?.let { name -> EnginePreference.entries.firstOrNull { it.name == name } }
            ?: EnginePreference.AUTO,
        subtitleScale = prefs.getFloat(KEY_SUB_SCALE, 1f),
        subtitlePosition = prefs.getInt(KEY_SUB_POS, 1),
        subtitleOutline = prefs.getBoolean(KEY_SUB_OUTLINE, true),
        subtitleDelayMs = prefs.getLong(KEY_SUB_DELAY, 0L),
        audioDelayMs = prefs.getLong(KEY_AUDIO_DELAY, 0L),
        volumeBoostEnabled = prefs.getBoolean(KEY_VOLUME_BOOST_ENABLED, false),
        dialogueNormalization = prefs.getBoolean(KEY_DIALOGUE_NORM, false),
        autoMatchSubtitles = prefs.getBoolean(KEY_AUTO_MATCH_SUBS, true),
        subtitleFolderUri = prefs.getString(KEY_SUBTITLE_FOLDER, null),
        backgroundAudio = prefs.getBoolean(KEY_BACKGROUND_AUDIO, false),
        autoplayNext = prefs.getBoolean(KEY_AUTOPLAY_NEXT, true),
        continueWatchingShelf = prefs.getBoolean(KEY_CONTINUE_SHELF, false),
        autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
    )

    private companion object {
        const val PREFS_NAME = "hk_player_settings"
        const val KEY_AUTO_ROTATE = "auto_rotate_by_video"
        const val KEY_GESTURES = "player_gestures"
        const val KEY_AUTO_PIP = "auto_picture_in_picture"
        const val KEY_DOUBLE_TAP_SEEK = "double_tap_seek"
        const val KEY_HOLD_TO_SPEED = "hold_to_speed"
        const val KEY_ENGINE = "engine_preference"
        const val KEY_SUB_SCALE = "subtitle_scale"
        const val KEY_SUB_POS = "subtitle_position"
        const val KEY_SUB_OUTLINE = "subtitle_outline"
        const val KEY_SUB_DELAY = "subtitle_delay_ms"
        const val KEY_AUDIO_DELAY = "audio_delay_ms"
        const val KEY_VOLUME_BOOST_ENABLED = "volume_boost_enabled"
        const val KEY_DIALOGUE_NORM = "dialogue_normalization"
        const val KEY_AUTO_MATCH_SUBS = "auto_match_subtitles"
        const val KEY_SUBTITLE_FOLDER = "subtitle_folder_uri"
        const val KEY_BACKGROUND_AUDIO = "background_audio"
        const val KEY_AUTOPLAY_NEXT = "autoplay_next"
        const val KEY_CONTINUE_SHELF = "continue_watching_shelf"
        const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
    }
}
