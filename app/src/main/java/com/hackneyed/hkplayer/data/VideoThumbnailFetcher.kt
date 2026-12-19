package com.hackneyed.hkplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import coil.size.Size
import coil.size.pxOrElse
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Fast thumbnail fetcher for MediaStore video URIs.
 *
 * On API 29+ it uses [android.content.ContentResolver.loadThumbnail], which
 * returns the MediaProvider's already-generated, downscaled thumbnail for the
 * requested size. This avoids decoding full-resolution video frames inside
 * our process (which used to spin up a codec per list row and saturate the
 * CPU while scrolling).
 *
 * Thumbnails are also kept in a small private disk cache. Coil cannot cache a
 * decoded drawable, and regenerating one through MediaProvider is slow for
 * large videos, so a lost memory cache (e.g. the process being killed while a
 * big video plays) would otherwise blank the whole list for seconds.
 *
 * Returns null on failure so Coil can fall back to the regular video-frame
 * decoder.
 */
class VideoThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val size: Size
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val width = size.width.pxOrElse { DEFAULT_EDGE }.coerceIn(1, MAX_EDGE)
        val height = size.height.pxOrElse { DEFAULT_EDGE }.coerceIn(1, MAX_EDGE)
        val cacheFile = cacheFile(width, height)
        readCached(cacheFile)?.let { bitmap ->
            return DrawableResult(
                drawable = BitmapDrawable(context.resources, bitmap),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }
        return try {
            val bitmap = context.contentResolver.loadThumbnail(
                uri,
                android.util.Size(width, height),
                null
            )
            writeCached(bitmap, cacheFile)
            DrawableResult(
                drawable = BitmapDrawable(context.resources, bitmap),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun cacheFile(width: Int, height: Int): File {
        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val digest = MessageDigest.getInstance("MD5")
            .digest("$uri@${width}x$height".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, digest)
    }

    private fun readCached(file: File): Bitmap? {
        if (!file.isFile) return null
        val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        if (bitmap != null) file.setLastModified(System.currentTimeMillis())
        return bitmap
    }

    private fun writeCached(bitmap: Bitmap, target: File) {
        runCatching {
            val temp = File(target.parentFile, target.name + ".tmp")
            FileOutputStream(temp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            temp.renameTo(target)
            pruneIfNeeded()
        }
    }

    /** Keeps the cache bounded, dropping the least recently used files. */
    private fun pruneIfNeeded() {
        runCatching {
            val files = File(context.cacheDir, CACHE_DIR).listFiles() ?: return
            var total = files.sumOf { it.length() }
            if (total <= MAX_CACHE_BYTES) return
            files.sortedBy { it.lastModified() }.forEach { file ->
                if (total <= MAX_CACHE_BYTES) return
                total -= file.length()
                file.delete()
            }
        }
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!isVideoMediaUri(data)) return null
            return VideoThumbnailFetcher(options.context, data, options.size)
        }
    }

    private companion object {
        const val DEFAULT_EDGE = 512
        const val MAX_EDGE = 1280
        const val CACHE_DIR = "video_thumbnails"
        const val MAX_CACHE_BYTES = 64L * 1024 * 1024

        /** True for content://media/<volume>/video/... URIs. */
        fun isVideoMediaUri(uri: Uri): Boolean =
            uri.scheme == "content" &&
                uri.authority == "media" &&
                uri.pathSegments.contains("video")
    }
}
