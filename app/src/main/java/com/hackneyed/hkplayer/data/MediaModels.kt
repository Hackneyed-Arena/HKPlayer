package com.hackneyed.hkplayer.data

import android.net.Uri
import java.util.Locale

/** A single video discovered in MediaStore. */
data class VideoItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAdded: Long,
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String
)

/** A MediaStore bucket (folder) containing one or more videos. */
data class FolderItem(
    val bucketId: Long,
    val name: String,
    val videos: List<VideoItem>
) {
    val videoCount: Int get() = videos.size
    val totalSize: Long get() = videos.sumOf { it.sizeBytes }
    val newestDate: Long get() = videos.maxOfOrNull { it.dateAdded } ?: 0L

    fun isNew(nowMs: Long = System.currentTimeMillis()): Boolean =
        newestDate > 0 && nowMs - newestDate * 1000L < 7L * 24 * 60 * 60 * 1000
}

// ---------------------------------------------------------------------------
// Formatting helpers shared by all screens
// ---------------------------------------------------------------------------

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.0f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}

fun resolutionLabel(width: Int, height: Int): String {
    val short = minOf(width, height)
    return when {
        short >= 2160 -> "4K"
        short >= 1440 -> "1440p"
        short >= 1080 -> "1080p"
        short >= 720 -> "720p"
        short >= 480 -> "480p"
        short > 0 -> "${short}p"
        else -> "SD"
    }
}
