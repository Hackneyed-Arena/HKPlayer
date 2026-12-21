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
            "mime_type",
            "orientation"
        )
        val sortOrder = "date_added DESC"

        val videos = mutableListOf<VideoItem>()
        // Every mounted external volume: primary storage plus SD cards / USB
        // OTG drives. Each volume is queried separately and fails soft.
        val volumes = runCatching { MediaStore.getExternalVolumeNames(appContext) }
            .getOrDefault(setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY))
            .ifEmpty { setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY) }

        volumes.forEach { volume ->
            val collection = MediaStore.Video.Media.getContentUri(volume)
            // MediaStore ids are only unique inside one volume: fold the
            // volume into the id so list keys and selection stay distinct.
            val volumeKey = volume.hashCode().toLong()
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
                    val rotationCol = cursor.getColumnIndex("orientation")
                    // MediaProvider rejects the deprecated DATA column in bulk
                    // queries on some ROMs, so compose the path from the
                    // volume root + relative path + file name instead.
                    val volumeRoot = if (volume == MediaStore.VOLUME_EXTERNAL_PRIMARY) {
                        android.os.Environment.getExternalStorageDirectory().absolutePath
                    } else {
                        "/storage/$volume"
                    }

                    while (cursor.moveToNext()) {
                        val mediaId = cursor.getLong(idCol)
                        val rawBucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else 0L
                        val bucketName =
                            if (bucketNameCol >= 0) cursor.getString(bucketNameCol) ?: "" else ""
                        val relativePath =
                            if (pathCol >= 0) cursor.getString(pathCol) ?: "" else ""
                        val displayName = cursor.getString(nameCol) ?: "Video $mediaId"
                        videos += VideoItem(
                            id = (volumeKey shl 40) xor mediaId,
                            uri = ContentUris.withAppendedId(collection, mediaId),
                            displayName = displayName,
                            durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                            sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                            width = if (widthCol >= 0) cursor.getInt(widthCol) else 0,
                            height = if (heightCol >= 0) cursor.getInt(heightCol) else 0,
                            dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                            bucketId = (volumeKey shl 40) xor rawBucketId,
                            bucketName = bucketName,
                            relativePath = relativePath,
                            mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else "",
                            rotation = if (rotationCol >= 0) cursor.getInt(rotationCol) else 0,
                            path = if (relativePath.isNotEmpty()) {
                                volumeRoot + "/" + relativePath.trimEnd('/') + "/" + displayName
                            } else {
                                ""
                            }
                        )
                    }
                }
            } catch (e: SecurityException) {
                android.util.Log.w("MediaRepository", "MediaStore query denied for $volume", e)
                // Permission revoked / not granted: keep other volumes.
            } catch (e: IllegalArgumentException) {
                android.util.Log.w("MediaRepository", "MediaStore query rejected for $volume", e)
                // Some OEM MediaStore implementations reject a projection column.
            }
        }
        return videos.sortedByDescending { it.dateAdded }
    }
}
