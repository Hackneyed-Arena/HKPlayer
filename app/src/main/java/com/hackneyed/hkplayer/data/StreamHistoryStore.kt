package com.hackneyed.hkplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Recently played network stream URLs. */
class StreamHistoryStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _streams = MutableStateFlow(load())
    val streams: StateFlow<List<String>> = _streams.asStateFlow()

    fun add(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        persist(listOf(trimmed) + _streams.value.filter { it != trimmed }.take(MAX_ENTRIES - 1))
    }

    fun remove(url: String) {
        persist(_streams.value - url)
    }

    private fun persist(list: List<String>) {
        prefs.edit().putString(KEY_STREAMS, list.joinToString("\n")).apply()
        _streams.value = list
    }

    private fun load(): List<String> =
        prefs.getString(KEY_STREAMS, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?: emptyList()

    private companion object {
        const val PREFS_NAME = "hk_player_streams"
        const val KEY_STREAMS = "recent_streams"
        const val MAX_ENTRIES = 20
    }
}
