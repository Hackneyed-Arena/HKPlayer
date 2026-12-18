package com.hackneyed.hkplayer.data

/**
 * In-memory queue for "play next": the video that was opened plus the rest of
 * its folder in library order. Kept outside the navigation arguments so long
 * queues don't bloat the back stack.
 */
object PlaybackQueue {
    private var items: List<VideoItem> = emptyList()
    private var index: Int = -1

    /** Seeds the queue with [video] inside [allVideos] (usually the cached library). */
    fun set(video: VideoItem, allVideos: List<VideoItem>) {
        val ordered = allVideos
            .filter { it.bucketId == video.bucketId }
            .sortedByDescending { it.dateAdded }
        items = if (ordered.any { it.id == video.id }) ordered else listOf(video) + ordered
        index = items.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
    }

    fun next(): VideoItem? = items.getOrNull(index + 1)

    /** Moves to the next video and returns it, or null at the end of the queue. */
    fun advance(): VideoItem? {
        if (index + 1 >= items.size) return null
        index++
        return items[index]
    }

    fun clear() {
        items = emptyList()
        index = -1
    }
}
