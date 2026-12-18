package com.hackneyed.hkplayer.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Queries the device's MediaStore for videos and groups them into folders
 * (MediaStore "buckets").
 *
 * The full video list is cached in memory, so navigating between the folder
 * list, a folder and the "All videos" tab never re-runs the MediaStore cursor
 * (call [invalidate] to force a fresh scan). All access happens off the main
 * thread and fails soft when the permission has not been granted yet.
 */
class MediaRepository(context: Context) {

    private val appContext = context.applicationContext

    private val _videos = MutableStateFlow<List<VideoItem>?>(null)
    val videos: StateFlow<List<VideoItem>?> = _videos.asStateFlow()

    private val mutex = Mutex()

    suspend fun allVideos(forceRefresh: Boolean = false): List<VideoItem> {
        if (!forceRefresh) _videos.value?.let { return it }
        return mutex.withLock {
            if (!forceRefresh) _videos.value?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) { queryVideos() }
            _videos.value = loaded
            loaded
        }
    }

    suspend fun folders(forceRefresh: Boolean = false): List<FolderItem> =
        allVideos(forceRefresh)
            .groupBy { it.bucketId }
            .map { (bucketId, videos) ->
                FolderItem(
                    bucketId = bucketId,
                    name = videos.firstOrNull()?.bucketName?.ifBlank { "Unknown" } ?: "Unknown",
                    videos = videos
                )
            }
            .sortedBy { it.name.lowercase() }

    suspend fun videosInBucket(bucketId: Long, forceRefresh: Boolean = false): List<VideoItem> =
        allVideos(forceRefresh).filter { it.bucketId == bucketId }

    /** Drops the cache so the next read re-scans MediaStore. */
    fun invalidate() {
        _videos.value = null
    }

    private fun queryVideos(): List<VideoItem> {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            "_id",
            "_display_name",
            "duration",
            "_size",
            "width",
            "height",
            "date_added",
            "bucket_id",
            "bucket_display_name",
            "relative_path",
            "mime_type"
        )
        val sortOrder = "date_added DESC"

        val videos = mutableListOf<VideoItem>()
        try {
            appContext.contentResolver.query(
                collection, projection, null, null, sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow("_id")
                val nameCol = cursor.getColumnIndexOrThrow("_display_name")
                val durationCol = cursor.getColumnIndex("duration")
                val sizeCol = cursor.getColumnIndex("_size")
                val widthCol = cursor.getColumnIndex("width")
                val heightCol = cursor.getColumnIndex("height")
                val dateCol = cursor.getColumnIndex("date_added")
                val bucketIdCol = cursor.getColumnIndex("bucket_id")
                val bucketNameCol = cursor.getColumnIndex("bucket_display_name")
                val pathCol = cursor.getColumnIndex("relative_path")
                val mimeCol = cursor.getColumnIndex("mime_type")

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else 0L
                    val bucketName =
                        if (bucketNameCol >= 0) cursor.getString(bucketNameCol) ?: "" else ""
                    videos += VideoItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        displayName = cursor.getString(nameCol) ?: "Video $id",
                        durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                        sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                        width = if (widthCol >= 0) cursor.getInt(widthCol) else 0,
                        height = if (heightCol >= 0) cursor.getInt(heightCol) else 0,
                        dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        relativePath = if (pathCol >= 0) cursor.getString(pathCol) ?: "" else "",
                        mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                    )
                }
            }
        } catch (e: SecurityException) {
            android.util.Log.w("MediaRepository", "MediaStore query denied", e)
            // Permission revoked / not granted: return what we have.
        } catch (e: IllegalArgumentException) {
            android.util.Log.w("MediaRepository", "MediaStore query rejected", e)
            // Some OEM MediaStore implementations reject a projection column.
        }
        return videos
    }
}
