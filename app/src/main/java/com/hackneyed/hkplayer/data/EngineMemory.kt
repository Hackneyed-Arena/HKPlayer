package com.hackneyed.hkplayer.data

import android.content.Context
import android.net.Uri

/**
 * Remembers media that ExoPlayer could not play or seek, so the next open goes
 * straight to libmpv instead of retrying ExoPlayer first.
 *
 * Scoped to the installed app version: an update clears the memory and lets
 * ExoPlayer try again (it may have learned to handle the file).
 */
class EngineMemory(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val key = "mpv_needed_${versionCode()}"

    private fun versionCode(): Long = runCatching {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).longVersionCode
    }.getOrDefault(0L)

    fun needsMpv(uri: Uri): Boolean =
        prefs.getStringSet(key, emptySet())?.contains(uri.toString()) == true

    fun remember(uri: Uri) {
        val current = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (current.add(uri.toString())) {
            prefs.edit().putStringSet(key, current).apply()
        }
    }

    private companion object {
        const val PREFS_NAME = "hk_player_engine_memory"
    }
}
