package com.hackneyed.hkplayer.ui.folders

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hackneyed.hkplayer.data.FolderItem
import com.hackneyed.hkplayer.data.LibraryPrefs
import com.hackneyed.hkplayer.data.MediaRepository
import com.hackneyed.hkplayer.data.PlaybackStore
import com.hackneyed.hkplayer.data.SettingsStore
import com.hackneyed.hkplayer.data.VideoItem
import com.hackneyed.hkplayer.data.formatDuration
import com.hackneyed.hkplayer.ui.components.AboutDialog
import com.hackneyed.hkplayer.ui.components.FolderRow
import com.hackneyed.hkplayer.ui.components.HkBottomNav
import com.hackneyed.hkplayer.ui.components.HkIconButton
import com.hackneyed.hkplayer.ui.components.HomeTab
import com.hackneyed.hkplayer.ui.components.LocalThumbnailLoader
import com.hackneyed.hkplayer.ui.components.OneUiHeader
import com.hackneyed.hkplayer.ui.components.ThumbnailGeneration
import com.hackneyed.hkplayer.ui.components.VideoRow
import com.hackneyed.hkplayer.ui.components.nestedScrollConnection
import com.hackneyed.hkplayer.ui.components.rememberCollapsibleHeaderState
import com.hackneyed.hkplayer.ui.components.rememberDelayedLoading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class FolderSort(val label: String) {
    NAME("Name"),
    NEWEST("Newest"),
    SIZE("Size"),
    VIDEO_COUNT("Video count")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    repository: MediaRepository,
    playbackStore: PlaybackStore,
    libraryPrefs: LibraryPrefs,
    settingsStore: SettingsStore,
    onOpenFolder: (FolderItem) -> Unit,
    onResumeVideo: (PlaybackStore.Entry) -> Unit,
    onPlayVideo: (VideoItem, Long) -> Unit,
    onOpenSettings: () -> Unit,
    onSelectTab: (HomeTab) -> Unit
) {
    var folders by remember { mutableStateOf<List<FolderItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(FolderSort.NAME) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    val permissionContext = LocalContext.current
    fun hasPartialAccess(): Boolean =
        Build.VERSION.SDK_INT >= 34 &&
            ContextCompat.checkSelfPermission(
                permissionContext,
                "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
            ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                permissionContext,
                Manifest.permission.READ_MEDIA_VIDEO
            ) != PackageManager.PERMISSION_GRANTED
    var partialAccess by remember { mutableStateOf(hasPartialAccess()) }
    val accessLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { partialAccess = hasPartialAccess() }
    val focusManager = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val thumbnailLoader = LocalThumbnailLoader.current
    val regenScope = rememberCoroutineScope()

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

    LaunchedEffect(refreshKey) {
        loading = true
        folders = repository.folders()
        loading = false
    }

    val playbackEntries by playbackStore.entries.collectAsStateWithLifecycle()
    val appSettings by settingsStore.settings.collectAsStateWithLifecycle()
    val hiddenFolders by libraryPrefs.hiddenFolders.collectAsStateWithLifecycle()
    val shownFolders = remember(folders, hiddenFolders) {
        folders.filter { it.bucketId !in hiddenFolders }
    }
    var folderToHide by remember { mutableStateOf<FolderItem?>(null) }
    // Continue-watching shelf: resumable videos, newest first.
    val resumeEntries = remember(playbackEntries) {
        playbackEntries.values
            .filter {
                !it.watched && it.positionMs > 2_000 && it.durationMs > 0 &&
                    it.positionMs < it.durationMs - 3_000
            }
            .sortedByDescending { it.updatedAt }
            .take(8)
    }
    // A dismissed card stays hidden until that video plays again.
    var dismissedResume by rememberSaveable { mutableStateOf("") }
    val dismissedKeys = remember(dismissedResume) {
        dismissedResume.split(',').filter { it.isNotBlank() }.toSet()
    }
    val visibleResume = resumeEntries.filter { "${it.uri}@${it.updatedAt}" !in dismissedKeys }
    val showLoading = rememberDelayedLoading(loading)

    val visibleFolders = remember(shownFolders, query, sort) {
        val filtered = if (query.isBlank()) shownFolders
        else shownFolders.filter { it.name.contains(query, ignoreCase = true) }
        when (sort) {
            FolderSort.NAME -> filtered.sortedBy { it.name.lowercase() }
            FolderSort.NEWEST -> filtered.sortedByDescending { it.newestDate }
            FolderSort.SIZE -> filtered.sortedByDescending { it.totalSize }
            FolderSort.VIDEO_COUNT -> filtered.sortedByDescending { it.videoCount }
        }
    }

    // Search is global: matching video files are listed below matching folders.
    val matchingVideos = remember(shownFolders, query) {
        if (query.isBlank()) emptyList()
        else shownFolders
            .flatMap { it.videos }
            .filter { it.displayName.contains(query, ignoreCase = true) }
            .sortedByDescending { it.dateAdded }
    }

    val headerState = rememberCollapsibleHeaderState()
    val libraryListState = rememberLazyListState()
    val headerScroll = remember(headerState, libraryListState) {
        headerState.nestedScrollConnection {
            libraryListState.firstVisibleItemIndex == 0 &&
                libraryListState.firstVisibleItemScrollOffset == 0
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .nestedScroll(headerScroll)
    ) {
        // ---- One UI expanded header + compact action bar -----------------
        OneUiHeader(
            title = "Library",
            subtitle = "${shownFolders.size} folders • ${shownFolders.sumOf { it.videoCount }} videos",
            state = headerState,
            actions = {
                HkIconButton(
                    icon = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = "Search videos & folders",
                    onClick = {
                        if (searchActive) {
                            query = ""
                            focusManager.clearFocus()
                        }
                        searchActive = !searchActive
                    },
                    size = 36.dp,
                    iconSize = 21.dp
                )
                Box {
                    HkIconButton(
                        icon = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort folders",
                        onClick = { sortMenuOpen = true },
                        size = 36.dp,
                        iconSize = 21.dp
                    )
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        FolderSort.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = mode.label,
                                        color = if (mode == sort) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    sort = mode
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }
                }
                Box {
                    HkIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "Settings",
                        onClick = { overflowOpen = true },
                        size = 36.dp,
                        iconSize = 21.dp
                    )
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rescan library") },
                            onClick = {
                                overflowOpen = false
                                repository.invalidate()
                                refreshKey++
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Regenerate thumbnails") },
                            onClick = {
                                overflowOpen = false
                                thumbnailLoader.memoryCache?.clear()
                                regenScope.launch(Dispatchers.IO) {
                                    thumbnailLoader.diskCache?.clear()
                                }
                                ThumbnailGeneration.bump()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            onClick = {
                                overflowOpen = false
                                onOpenSettings()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("About HK Player") },
                            onClick = {
                                overflowOpen = false
                                showAbout = true
                            }
                        )
                    }
                }
            }
        )

        // Partial access banner (Android 14+): only selected media visible.
        if (partialAccess) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Limited access: only selected videos are visible",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        accessLauncher.launch(arrayOf(Manifest.permission.READ_MEDIA_VIDEO))
                    }
                ) {
                    Text("Select more", fontSize = 11.sp)
                }
            }
        }

        if (searchActive) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 16.sp,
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
                            "Search folders & videos",
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
            )
        }

        // ---- Folder list -------------------------------------------------
        var refreshing by remember { mutableStateOf(false) }
        val refreshScope = rememberCoroutineScope()
        Box(modifier = Modifier.weight(1f)) {
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    refreshing = true
                    refreshScope.launch {
                        repository.invalidate()
                        folders = repository.folders()
                        refreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) {
            when {
                showLoading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )

                !loading && visibleFolders.isEmpty() && matchingVideos.isEmpty() -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (query.isBlank()) "No videos found on this device"
                        else "No folders or videos match \"$query\"",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = libraryListState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 12.dp,
                        vertical = 4.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(visibleFolders, key = { "f${it.bucketId}" }) { folder ->
                        FolderRow(
                            folder = folder,
                            isNew = folder.isNew(),
                            onClick = { onOpenFolder(folder) },
                            onLongClick = { folderToHide = folder }
                        )
                    }
                    if (matchingVideos.isNotEmpty()) {
                        item(key = "videos-header") {
                            Text(
                                text = "Videos",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    start = 10.dp,
                                    top = 10.dp,
                                    bottom = 4.dp
                                )
                            )
                        }
                        items(matchingVideos, key = { "v${it.id}" }) { video ->
                            val entry = playbackEntries[video.uri.toString()]
                            VideoRow(
                                video = video,
                                watchedFraction = entry?.fraction ?: 0f,
                                onClick = { onPlayVideo(video, playbackStore.resumePosition(video.uri.toString())) },
                                onMenuClick = { onPlayVideo(video, playbackStore.resumePosition(video.uri.toString())) }
                            )
                        }
                    }
                }
            }
            }
        }

        // ---- Continue-watching shelf (optional) --------------------------
        if (appSettings.continueWatchingShelf && visibleResume.isNotEmpty()) {
            ContinueWatchingShelf(
                entries = visibleResume,
                onClick = { onResumeVideo(it) },
                onDismiss = { entry ->
                    val key = "${entry.uri}@${entry.updatedAt}"
                    dismissedResume = (dismissedKeys + key).joinToString(",")
                }
            )
        }

        // ---- Bottom navigation -------------------------------------------
        HkBottomNav(selected = HomeTab.FOLDERS, onSelect = onSelectTab)

        if (showAbout) AboutDialog { showAbout = false }

        folderToHide?.let { folder ->
            AlertDialog(
                onDismissRequest = { folderToHide = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                title = {
                    Text(
                        text = "Hide folder?",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    Text(
                        text = "\"${folder.name}\" will be removed from the library. You can restore it in Settings.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        libraryPrefs.hide(folder.bucketId, folder.name)
                        folderToHide = null
                    }) { Text("Hide") }
                },
                dismissButton = {
                    TextButton(onClick = { folderToHide = null }) { Text("Cancel") }
                }
            )
        }
    }
}

@Composable
private fun ContinueWatchingShelf(
    entries: List<PlaybackStore.Entry>,
    onClick: (PlaybackStore.Entry) -> Unit,
    onDismiss: (PlaybackStore.Entry) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Text(
            text = "Continue watching",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 18.dp, bottom = 6.dp)
        )
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(entries, key = { "${it.uri}@${it.updatedAt}" }) { entry ->
                ResumeCard(
                    entry = entry,
                    onClick = { onClick(entry) },
                    onDismiss = { onDismiss(entry) }
                )
            }
        }
    }
}

@Composable
private fun ResumeCard(
    entry: PlaybackStore.Entry,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val thumbRequest = remember(entry.uri) {
        ImageRequest.Builder(context)
            .data(entry.uri)
            .size(320, 180)
            .crossfade(false)
            .build()
    }
    Column(
        modifier = Modifier
            .width(160.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clickable(onClick = onClick)
        ) {
            AsyncImage(
                model = thumbRequest,
                imageLoader = LocalThumbnailLoader.current,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(entry.fraction.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove from continue watching",
                    modifier = Modifier.size(13.dp),
                    tint = Color.White
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            Text(
                text = entry.title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = "${formatDuration(entry.remainingMs)} left",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
    }
}
