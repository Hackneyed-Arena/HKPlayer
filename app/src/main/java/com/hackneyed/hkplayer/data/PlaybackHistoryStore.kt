package com.hackneyed.hkplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Rolling log of playback sessions used by the history screen and the
 * watch-time statistics. Entries are capped so the prefs blob stays small.
 */
class PlaybackHistoryStore(context: Context) {

    data class Session(
        val uri: String,
        val title: String,
        val playedAt: Long,
        val positionMs: Long,
        val durationMs: Long
    ) {
        val fraction: Float
            get() = if (durationMs > 0) {
                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            } else {
                0f
            }

        val completed: Boolean get() = durationMs > 0 && positionMs >= durationMs - 2_000
    }

    data class Stats(
        val plays: Int,
        val uniqueVideos: Int,
        val watchedMs: Long,
        val completed: Int
    )

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _sessions = MutableStateFlow(load())
    val sessions: StateFlow<List<Session>> = _sessions.asStateFlow()

    val stats: Stats
        get() {
            val list = _sessions.value
            return Stats(
                plays = list.size,
                uniqueVideos = list.map { it.uri }.distinct().size,
                watchedMs = list.sumOf { it.positionMs.coerceAtLeast(0) },
                completed = list.count { it.completed }
            )
        }

    fun record(session: Session) {
        persist((listOf(session) + _sessions.value).take(MAX_ENTRIES))
    }

    fun clear() {
        persist(emptyList())
    }

    private fun persist(sessions: List<Session>) {
        val array = JSONArray()
        sessions.forEach { session ->
            array.put(
                JSONObject()
                    .put("uri", session.uri)
                    .put("title", session.title)
                    .put("at", session.playedAt)
                    .put("position", session.positionMs)
                    .put("duration", session.durationMs)
            )
        }
        prefs.edit().putString(KEY_SESSIONS, array.toString()).apply()
        _sessions.value = sessions
    }

    private fun load(): List<Session> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.getJSONObject(index)
                    add(
                        Session(
                            uri = obj.optString("uri"),
                            title = obj.optString("title", "Video"),
                            playedAt = obj.optLong("at"),
                            positionMs = obj.optLong("position"),
                            durationMs = obj.optLong("duration")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val PREFS_NAME = "hk_player_history"
        const val KEY_SESSIONS = "sessions"
        const val MAX_ENTRIES = 100
    }
}
