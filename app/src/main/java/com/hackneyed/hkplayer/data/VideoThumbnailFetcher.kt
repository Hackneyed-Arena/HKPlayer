package com.hackneyed.hkplayer.data

import android.content.Context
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

/**
 * Fast thumbnail fetcher for MediaStore video URIs.
 *
 * On API 29+ it uses [android.content.ContentResolver.loadThumbnail], which
 * returns the MediaProvider's already-generated, downscaled thumbnail for the
 * requested size. This avoids decoding full-resolution video frames inside
 * our process (which used to spin up a codec per list row and saturate the
 * CPU while scrolling).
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
        return try {
            val bitmap = context.contentResolver.loadThumbnail(
                uri,
                android.util.Size(width, height),
                null
            )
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

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!isVideoMediaUri(data)) return null
            return VideoThumbnailFetcher(options.context, data, options.size)
        }
    }

    private companion object {
        const val DEFAULT_EDGE = 512
        const val MAX_EDGE = 1280

        /** True for content://media/<volume>/video/... URIs. */
        fun isVideoMediaUri(uri: Uri): Boolean =
            uri.scheme == "content" &&
                uri.authority == "media" &&
                uri.pathSegments.contains("video")
    }
}
