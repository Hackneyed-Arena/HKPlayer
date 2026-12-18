package com.hackneyed.hkplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A saved WebDAV server. The password lives in [SecureCredentialStore]. */
data class ShareServer(
    val id: String,
    val name: String,
    val url: String,
    val username: String
)

/** Persists saved share servers and their encrypted credentials. */
class ShareStore(
    context: Context,
    private val credentials: SecureCredentialStore
) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _servers = MutableStateFlow(load())
    val servers: StateFlow<List<ShareServer>> = _servers.asStateFlow()

    fun add(name: String, url: String, username: String, password: String): ShareServer {
        val server = ShareServer(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { url.trim() },
            url = url.trim(),
            username = username.trim()
        )
        if (password.isNotEmpty()) credentials.put(server.id, password)
        persist(_servers.value + server)
        return server
    }

    fun remove(id: String) {
        credentials.remove(id)
        persist(_servers.value.filterNot { it.id == id })
    }

    fun password(id: String): String? = credentials.get(id)

    private fun persist(servers: List<ShareServer>) {
        val array = JSONArray()
        servers.forEach { server ->
            array.put(
                JSONObject()
                    .put("id", server.id)
                    .put("name", server.name)
                    .put("url", server.url)
                    .put("username", server.username)
            )
        }
        prefs.edit().putString(KEY_SERVERS, array.toString()).apply()
        _servers.value = servers
    }

    private fun load(): List<ShareServer> {
        val raw = prefs.getString(KEY_SERVERS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.getJSONObject(index)
                    add(
                        ShareServer(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            url = obj.optString("url"),
                            username = obj.optString("username")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val PREFS_NAME = "hk_player_shares"
        const val KEY_SERVERS = "servers"
    }
}
