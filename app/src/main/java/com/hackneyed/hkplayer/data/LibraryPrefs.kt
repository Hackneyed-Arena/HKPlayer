package com.hackneyed.hkplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Small library preferences that are not player settings: currently the set
 * of folders hidden from the library (bucket id -> display name).
 */
class LibraryPrefs(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _hiddenFolders = MutableStateFlow(load())
    val hiddenFolders: StateFlow<Map<Long, String>> = _hiddenFolders.asStateFlow()

    fun hide(bucketId: Long, name: String) {
        persist(_hiddenFolders.value + (bucketId to name))
    }

    fun unhide(bucketId: Long) {
        persist(_hiddenFolders.value - bucketId)
    }

    fun isHidden(bucketId: Long): Boolean = _hiddenFolders.value.containsKey(bucketId)

    private fun persist(folders: Map<Long, String>) {
        val json = JSONObject()
        folders.forEach { (id, name) -> json.put(id.toString(), name) }
        prefs.edit().putString(KEY_HIDDEN, json.toString()).apply()
        _hiddenFolders.value = folders
    }

    private fun load(): Map<Long, String> {
        val raw = prefs.getString(KEY_HIDDEN, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { key ->
                    key.toLongOrNull()?.let { id -> put(id, json.optString(key, "Folder")) }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private companion object {
        const val PREFS_NAME = "hk_player_library"
        const val KEY_HIDDEN = "hidden_folders"
    }
}
