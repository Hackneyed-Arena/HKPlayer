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

    private val _bookmarks = MutableStateFlow(loadBookmarks())
    val bookmarks: StateFlow<List<String>> = _bookmarks.asStateFlow()

    fun add(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        persist(listOf(trimmed) + _streams.value.filter { it != trimmed }.take(MAX_ENTRIES - 1))
    }

    fun remove(url: String) {
        persist(_streams.value - url)
    }

    fun isBookmarked(url: String): Boolean = _bookmarks.value.contains(url)

    fun toggleBookmark(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val next = if (_bookmarks.value.contains(trimmed)) {
            _bookmarks.value - trimmed
        } else {
            (listOf(trimmed) + _bookmarks.value).take(MAX_ENTRIES)
        }
        prefs.edit().putString(KEY_BOOKMARKS, next.joinToString("\n")).apply()
        _bookmarks.value = next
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

    private fun loadBookmarks(): List<String> =
        prefs.getString(KEY_BOOKMARKS, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?: emptyList()

    private companion object {
        const val PREFS_NAME = "hk_player_streams"
        const val KEY_STREAMS = "recent_streams"
        const val KEY_BOOKMARKS = "bookmarked_streams"
        const val MAX_ENTRIES = 20
    }
}
