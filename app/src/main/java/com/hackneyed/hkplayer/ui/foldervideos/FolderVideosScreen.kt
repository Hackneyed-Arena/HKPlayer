package com.hackneyed.hkplayer.ui.foldervideos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hackneyed.hkplayer.data.MediaRepository
import com.hackneyed.hkplayer.data.PlaybackStore
import com.hackneyed.hkplayer.data.VideoItem
import com.hackneyed.hkplayer.data.formatBytes
import com.hackneyed.hkplayer.ui.components.HkIconButton
import com.hackneyed.hkplayer.ui.components.OneUiHeader
import com.hackneyed.hkplayer.ui.components.VideoFilter
import com.hackneyed.hkplayer.ui.components.VideoFilterBar
import com.hackneyed.hkplayer.ui.components.VideoGridCard
import com.hackneyed.hkplayer.ui.components.VideoRow
import com.hackneyed.hkplayer.ui.components.matchesVideoFilter
import com.hackneyed.hkplayer.ui.components.nestedScrollConnection
import com.hackneyed.hkplayer.ui.components.rememberCollapsibleHeaderState
import com.hackneyed.hkplayer.ui.components.rememberDelayedLoading

@Composable
fun FolderVideosScreen(
    repository: MediaRepository,
    playbackStore: PlaybackStore,
    bucketId: Long,
    folderName: String,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem, Long) -> Unit
) {
    var videos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var gridMode by rememberSaveable { mutableStateOf(false) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(VideoFilter.ALL) }
    var menuVideo by remember { mutableStateOf<VideoItem?>(null) }
    val focusManager = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(searchActive) {
        if (searchActive) {
            searchFocus.requestFocus()
            keyboardController?.show()
        }
    }

    // Back closes the search field before leaving the screen.
    BackHandler(enabled = searchActive) {
        searchActive = false
        query = ""
        focusManager.clearFocus()
    }

    LaunchedEffect(bucketId) {
        loading = true
        videos = repository.videosInBucket(bucketId)
        loading = false
    }

    val playbackEntries by playbackStore.entries.collectAsStateWithLifecycle()
    val visibleVideos = remember(videos, query, filter, playbackEntries) {
        videos.filter { video ->
            (query.isBlank() || video.displayName.contains(query, ignoreCase = true)) &&
                matchesVideoFilter(video, playbackEntries[video.uri.toString()], filter)
        }
    }
    val showLoading = rememberDelayedLoading(loading)

    val headerState = rememberCollapsibleHeaderState()
    val headerScroll = remember(headerState) { headerState.nestedScrollConnection() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .nestedScroll(headerScroll)
    ) {
        // ---- One UI expanded header + compact action bar -----------------
        OneUiHeader(
            title = folderName,
            subtitle = "${videos.size} ${if (videos.size == 1) "video" else "videos"} • " +
                formatBytes(videos.sumOf { it.sizeBytes }),
            state = headerState,
            actionBarHorizontalPadding = 8.dp,
            leading = {
                HkIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Folders",
                    onClick = onBack,
                    size = 36.dp,
                    iconSize = 21.dp
                )
            },
            actions = {
                HkIconButton(
                    icon = if (gridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = "Switch list / grid view",
                    onClick = { gridMode = !gridMode },
                    size = 36.dp,
                    iconSize = 20.dp
                )
                HkIconButton(
                    icon = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = "Search inside folder",
                    onClick = {
                        if (searchActive) {
                            query = ""
                            focusManager.clearFocus()
                        }
                        searchActive = !searchActive
                    },
                    size = 36.dp,
                    iconSize = 20.dp
                )
            }
        )

        if (searchActive) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                .focusRequester(searchFocus)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 8.dp),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            "Search videos",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
            )
        }

        VideoFilterBar(
            selected = filter,
            onSelect = { filter = it },
            modifier = Modifier.padding(bottom = 6.dp)
        )

        // ---- Content -----------------------------------------------------
        Box(modifier = Modifier.weight(1f)) {
            when {
                showLoading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )

                !loading && visibleVideos.isEmpty() -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (query.isBlank()) "No videos in this folder"
                        else "No videos match \"$query\"",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                gridMode -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleVideos, key = { it.id }) { video ->
                        VideoGridCard(
                            video = video,
                            watchedFraction = playbackEntries[video.uri.toString()]?.fraction ?: 0f,
                            onClick = {
                                onPlayVideo(
                                    video,
                                    playbackEntries[video.uri.toString()]?.positionMs ?: 0L
                                )
                            }
                        )
                    }
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleVideos, key = { it.id }) { video ->
                        Box {
                            VideoRow(
                                video = video,
                                watchedFraction = playbackEntries[video.uri.toString()]?.fraction
                                    ?: 0f,
                                onClick = {
                                    onPlayVideo(
                                        video,
                                        playbackEntries[video.uri.toString()]?.positionMs ?: 0L
                                    )
                                },
                                onMenuClick = { menuVideo = video }
                            )
                            DropdownMenu(
                                expanded = menuVideo?.id == video.id,
                                onDismissRequest = { menuVideo = null },
                                shape = RoundedCornerShape(12.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Play") },
                                    onClick = {
                                        menuVideo = null
                                        onPlayVideo(
                                            video,
                                            playbackEntries[video.uri.toString()]?.positionMs ?: 0L
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Play from start") },
                                    onClick = {
                                        menuVideo = null
                                        onPlayVideo(video, 0L)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear watch progress") },
                                    onClick = {
                                        playbackStore.clear(video.uri.toString())
                                        menuVideo = null
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
