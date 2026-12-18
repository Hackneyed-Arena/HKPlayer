package com.hackneyed.hkplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/**
 * Persists per-video playback positions so folder rows can show a watched
 * progress bar and the home screen can offer a mini resume strip.
 */
class PlaybackStore(context: Context) {

    data class Entry(
        val uri: String,
        val title: String,
        val positionMs: Long,
        val durationMs: Long,
        val updatedAt: Long,
        val width: Int = 0,
        val height: Int = 0,
        val watched: Boolean = false
    ) {
        val fraction: Float
            get() = when {
                watched -> 1f
                durationMs > 0 -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                else -> 0f
            }

        val remainingMs: Long
            get() = if (watched) 0L else (durationMs - positionMs).coerceAtLeast(0)
    }

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<Map<String, Entry>> = _entries.asStateFlow()

    fun save(entry: Entry) {
        persist(_entries.value + (entry.uri to entry))
    }

    fun clear(uri: String) {
        persist(_entries.value - uri)
    }

    fun progressFor(uri: String): Float = _entries.value[uri]?.fraction ?: 0f

    /** Where playback should start: 0 for finished videos, else the saved position. */
    fun resumePosition(uri: String): Long =
        _entries.value[uri]?.takeIf { !it.watched }?.positionMs ?: 0L

    /** Most recent entry that can still be resumed. */
    fun resumable(): Entry? = _entries.value.values
        .filter {
            !it.watched && it.positionMs > 2_000 && it.durationMs > 0 &&
                it.positionMs < it.durationMs - 3_000
        }
        .maxByOrNull { it.updatedAt }

    private fun persist(entries: Map<String, Entry>) {
        val json = JSONObject()
        entries.values.forEach { entry ->
            json.put(
                entry.uri,
                JSONObject()
                    .put("title", entry.title)
                    .put("position", entry.positionMs)
                    .put("duration", entry.durationMs)
                    .put("updated", entry.updatedAt)
                    .put("width", entry.width)
                    .put("height", entry.height)
                    .put("watched", entry.watched)
            )
        }
        prefs.edit().putString(KEY_ENTRIES, json.toString()).apply()
        _entries.update { entries }
    }

    private fun load(): Map<String, Entry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { uri ->
                    val obj = json.getJSONObject(uri)
                    put(
                        uri,
                        Entry(
                            uri = uri,
                            title = obj.optString("title", "Video"),
                            positionMs = obj.optLong("position"),
                            durationMs = obj.optLong("duration"),
                            updatedAt = obj.optLong("updated"),
                            width = obj.optInt("width"),
                            height = obj.optInt("height"),
                            watched = obj.optBoolean("watched")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private companion object {
        const val PREFS_NAME = "hk_player_playback"
        const val KEY_ENTRIES = "entries"
    }
}
