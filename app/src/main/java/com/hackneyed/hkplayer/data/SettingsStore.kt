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
    val subtitlePosition: Int = 1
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
        subtitlePosition = prefs.getInt(KEY_SUB_POS, 1)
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
    }
}
