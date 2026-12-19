package com.hackneyed.hkplayer.ui.foldervideos

import android.app.Activity
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalContext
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
import com.hackneyed.hkplayer.ui.components.SelectionActionBar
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
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            repository.invalidate()
            refreshKey++
            selectionMode = false
            selectedIds = emptySet()
        }
    }

    LaunchedEffect(searchActive) {
        if (searchActive) {
            searchFocus.requestFocus()
            keyboardController?.show()
        }
    }

    // Back closes the search field or selection before leaving the screen.
    BackHandler(enabled = searchActive) {
        searchActive = false
        query = ""
        focusManager.clearFocus()
    }
    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
    }

    LaunchedEffect(bucketId, refreshKey) {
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
    val selectedVideos = remember(videos, selectedIds) { videos.filter { it.id in selectedIds } }
    val allSelectedWatched = selectedVideos.isNotEmpty() && selectedVideos.all {
        playbackEntries[it.uri.toString()]?.watched == true
    }
    val showLoading = rememberDelayedLoading(loading)

    fun toggleSelection(video: VideoItem) {
        selectedIds = if (video.id in selectedIds) selectedIds - video.id else selectedIds + video.id
    }

    fun openOrSelect(video: VideoItem) {
        if (selectionMode) {
            toggleSelection(video)
        } else {
            onPlayVideo(video, playbackStore.resumePosition(video.uri.toString()))
        }
    }

    fun shareSelected() {
        if (selectedVideos.isEmpty()) return
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "video/*"
            putParcelableArrayListExtra(
                Intent.EXTRA_STREAM,
                ArrayList(selectedVideos.map { it.uri })
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share videos"))
    }

    fun toggleWatchedSelected() {
        val now = System.currentTimeMillis()
        selectedVideos.forEach { video ->
            if (allSelectedWatched) {
                playbackStore.clear(video.uri.toString())
            } else {
                playbackStore.save(
                    PlaybackStore.Entry(
                        uri = video.uri.toString(),
                        title = video.displayName,
                        positionMs = video.durationMs,
                        durationMs = video.durationMs,
                        updatedAt = now,
                        width = video.width,
                        height = video.height,
                        watched = true
                    )
                )
            }
        }
    }

    fun deleteSelected() {
        if (selectedVideos.isEmpty()) return
        val request = MediaStore.createDeleteRequest(
            context.contentResolver,
            selectedVideos.map { it.uri }
        )
        deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
    }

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
            title = if (selectionMode) "${selectedIds.size} selected" else folderName,
            subtitle = "${videos.size} ${if (videos.size == 1) "video" else "videos"} • " +
                formatBytes(videos.sumOf { it.sizeBytes }),
            state = headerState,
            actionBarHorizontalPadding = 8.dp,
            leading = {
                HkIconButton(
                    icon = if (selectionMode) Icons.Rounded.Close
                    else Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = if (selectionMode) "Exit selection" else "Back to Folders",
                    onClick = {
                        if (selectionMode) {
                            selectionMode = false
                            selectedIds = emptySet()
                        } else {
                            onBack()
                        }
                    },
                    size = 36.dp,
                    iconSize = 21.dp
                )
            },
            actions = {
                if (selectionMode) {
                    HkIconButton(
                        icon = Icons.Rounded.SelectAll,
                        contentDescription = "Select all",
                        onClick = {
                            selectedIds =
                                if (selectedIds.size == visibleVideos.size) emptySet()
                                else visibleVideos.map { it.id }.toSet()
                        },
                        size = 36.dp,
                        iconSize = 20.dp
                    )
                } else {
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
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                            selected = video.id in selectedIds,
                            onClick = { openOrSelect(video) },
                            onLongClick = {
                                selectionMode = true
                                selectedIds = selectedIds + video.id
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
                                selected = video.id in selectedIds,
                                onClick = { openOrSelect(video) },
                                onLongClick = {
                                    selectionMode = true
                                    selectedIds = selectedIds + video.id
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
                                            playbackStore.resumePosition(video.uri.toString())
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

        if (selectionMode) {
            SelectionActionBar(
                selectedCount = selectedIds.size,
                allWatched = allSelectedWatched,
                onShare = ::shareSelected,
                onToggleWatched = ::toggleWatchedSelected,
                onDelete = ::deleteSelected
            )
        }
    }
}
