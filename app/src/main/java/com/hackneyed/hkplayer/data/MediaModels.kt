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
    val relativePath: String,
    val mimeType: String = "",
    /** Real filesystem path, when MediaStore knows it (fast player startup). */
    val path: String = "",
    /** Container rotation flag for camera videos (0/90/180/270). */
    val rotation: Int = 0
) {
    /** Width as displayed: portrait camera videos are stored landscape. */
    val displayWidth: Int
        get() = if (rotation == 90 || rotation == 270) height else width

    /** Height as displayed: portrait camera videos are stored landscape. */
    val displayHeight: Int
        get() = if (rotation == 90 || rotation == 270) width else height
}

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

/** Container name from the MediaStore MIME type, falling back to the extension. */
fun containerLabel(mimeType: String, displayName: String): String? {
    val fromMime = when (mimeType.substringBefore(';').trim().lowercase()) {
        "video/mp4" -> "MP4"
        "video/x-matroska" -> "MKV"
        "video/webm" -> "WEBM"
        "video/quicktime" -> "MOV"
        "video/mp2t" -> "TS"
        "video/3gpp" -> "3GP"
        "video/x-msvideo" -> "AVI"
        "video/x-flv" -> "FLV"
        else -> null
    }
    if (fromMime != null) return fromMime
    val extension = displayName.substringAfterLast('.', "").uppercase(Locale.US)
    return extension.takeIf {
        it in setOf("MKV", "MP4", "M4V", "WEBM", "MOV", "TS", "M2TS", "AVI", "3GP", "FLV")
    }
}

/** Best-effort codec badge from the file name (MediaStore has no codec column). */
fun codecLabel(displayName: String): String? {
    val name = displayName.lowercase(Locale.US)
    return when {
        "av1" in name -> "AV1"
        "hevc" in name || "h.265" in name || "h265" in name || "x265" in name -> "H.265"
        "h.264" in name || "h264" in name || "x264" in name || "avc" in name -> "H.264"
        "vp9" in name -> "VP9"
        "vp8" in name -> "VP8"
        else -> null
    }
}

/** HDR badge from the file name, e.g. HDR10, Dolby Vision or HLG. */
fun hdrLabel(displayName: String): String? {
    val name = displayName.lowercase(Locale.US)
    return when {
        "dolby vision" in name || ".dv." in name || ".dv-" in name || "dovi" in name -> "DV"
        "hdr10+" in name -> "HDR10+"
        "hdr" in name || "hlg" in name || "pq" in name -> "HDR"
        else -> null
    }
}
