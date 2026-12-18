package com.hackneyed.hkplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** User-configurable behavior. New roadmap options live here. */
data class AppSettings(
    val autoRotateByVideo: Boolean = true,
    val playerGestures: Boolean = true,
    val autoPictureInPicture: Boolean = true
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
            .apply()
    }

    private fun load(): AppSettings = AppSettings(
        autoRotateByVideo = prefs.getBoolean(KEY_AUTO_ROTATE, true),
        playerGestures = prefs.getBoolean(KEY_GESTURES, true),
        autoPictureInPicture = prefs.getBoolean(KEY_AUTO_PIP, true)
    )

    private companion object {
        const val PREFS_NAME = "hk_player_settings"
        const val KEY_AUTO_ROTATE = "auto_rotate_by_video"
        const val KEY_GESTURES = "player_gestures"
        const val KEY_AUTO_PIP = "auto_picture_in_picture"
    }
}
