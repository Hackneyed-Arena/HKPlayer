package com.hackneyed.hkplayer.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Bumped when the thumbnail caches are cleared, so every thumbnail request is
 * rebuilt and re-fetched instead of keeping its stale painter.
 */
object ThumbnailGeneration {
    var value by mutableIntStateOf(0)
        private set

    fun bump() {
        value++
    }
}
