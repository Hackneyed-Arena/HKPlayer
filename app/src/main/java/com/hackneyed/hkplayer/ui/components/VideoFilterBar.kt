package com.hackneyed.hkplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackneyed.hkplayer.data.PlaybackStore
import com.hackneyed.hkplayer.data.VideoItem

/** Quick filters shared by the video lists. */
enum class VideoFilter(val label: String) {
    ALL("All"),
    UNWATCHED("Unwatched"),
    IN_PROGRESS("In progress"),
    FOUR_K("4K"),
    HDR("HDR")
}

/** True when [video] belongs in [filter], using watch progress and metadata. */
fun matchesVideoFilter(
    video: VideoItem,
    entry: PlaybackStore.Entry?,
    filter: VideoFilter
): Boolean = when (filter) {
    VideoFilter.ALL -> true
    VideoFilter.UNWATCHED -> entry == null || entry.fraction <= 0.01f
    VideoFilter.IN_PROGRESS -> entry != null && entry.fraction > 0.01f && entry.fraction < 0.98f
    VideoFilter.FOUR_K -> minOf(video.width, video.height) >= 2160 ||
        video.displayName.contains("2160p", ignoreCase = true) ||
        video.displayName.contains("4K", ignoreCase = true)

    VideoFilter.HDR -> com.hackneyed.hkplayer.data.hdrLabel(video.displayName) != null
}

@Composable
fun VideoFilterBar(
    selected: VideoFilter,
    onSelect: (VideoFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(VideoFilter.entries.toList(), key = { it.name }) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(filter.label, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
        }
    }
}
