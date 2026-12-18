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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.hackneyed.hkplayer.data.MediaRepository
import com.hackneyed.hkplayer.data.PlaybackStore
import com.hackneyed.hkplayer.data.VideoItem
import com.hackneyed.hkplayer.data.formatDuration
import com.hackneyed.hkplayer.ui.components.AboutDialog
import com.hackneyed.hkplayer.ui.components.FolderRow
import com.hackneyed.hkplayer.ui.components.HkBottomNav
import com.hackneyed.hkplayer.ui.components.HkIconButton
import com.hackneyed.hkplayer.ui.components.HomeTab
import com.hackneyed.hkplayer.ui.components.LocalThumbnailLoader
import com.hackneyed.hkplayer.ui.components.OneUiHeader
import com.hackneyed.hkplayer.ui.components.VideoRow
import com.hackneyed.hkplayer.ui.components.nestedScrollConnection
import com.hackneyed.hkplayer.ui.components.rememberCollapsibleHeaderState
import com.hackneyed.hkplayer.ui.components.rememberDelayedLoading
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
    val resumeEntry = remember(playbackEntries) {
        playbackEntries.values
            .filter { it.positionMs > 2_000 && it.durationMs > 0 && it.positionMs < it.durationMs - 3_000 }
            .maxByOrNull { it.updatedAt }
    }
    // A dismissed strip comes back as soon as that video (or another) plays again.
    var dismissedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val resumeKey = resumeEntry?.let { "${it.uri}@${it.updatedAt}" }
    val visibleResume = resumeEntry?.takeIf { resumeKey != dismissedKey }
    val showLoading = rememberDelayedLoading(loading)

    val visibleFolders = remember(folders, query, sort) {
        val filtered = if (query.isBlank()) folders
        else folders.filter { it.name.contains(query, ignoreCase = true) }
        when (sort) {
            FolderSort.NAME -> filtered.sortedBy { it.name.lowercase() }
            FolderSort.NEWEST -> filtered.sortedByDescending { it.newestDate }
            FolderSort.SIZE -> filtered.sortedByDescending { it.totalSize }
            FolderSort.VIDEO_COUNT -> filtered.sortedByDescending { it.videoCount }
        }
    }

    // Search is global: matching video files are listed below matching folders.
    val matchingVideos = remember(folders, query) {
        if (query.isBlank()) emptyList()
        else folders
            .flatMap { it.videos }
            .filter { it.displayName.contains(query, ignoreCase = true) }
            .sortedByDescending { it.dateAdded }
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
            title = "Library",
            subtitle = "${folders.size} folders • ${folders.sumOf { it.videoCount }} videos",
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
                            onClick = { onOpenFolder(folder) }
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
                                onClick = { onPlayVideo(video, entry?.positionMs ?: 0L) },
                                onMenuClick = { onPlayVideo(video, entry?.positionMs ?: 0L) }
                            )
                        }
                    }
                }
            }
            }
        }

        // ---- Mini resume strip -------------------------------------------
        if (visibleResume != null) {
            MiniResumeStrip(
                entry = visibleResume,
                onClick = { onResumeVideo(visibleResume) },
                onDismiss = { dismissedKey = resumeKey }
            )
        }

        // ---- Bottom navigation -------------------------------------------
        HkBottomNav(selected = HomeTab.FOLDERS, onSelect = onSelectTab)

        if (showAbout) AboutDialog { showAbout = false }
    }
}

@Composable
private fun MiniResumeStrip(
    entry: PlaybackStore.Entry,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    var offsetY by remember(entry.uri) { mutableFloatStateOf(0f) }
    val thumbRequest = remember(entry.uri) {
        ImageRequest.Builder(context)
            .data(entry.uri)
            .size(176, 128)
            .crossfade(false)
            .build()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp)
            .graphicsLayer {
                translationY = offsetY
                alpha = 1f - (offsetY / 400f).coerceIn(0f, 1f)
            }
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pointerInput(entry.uri) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        offsetY = (offsetY + dragAmount).coerceAtLeast(0f)
                    },
                    onDragEnd = {
                        if (offsetY > 48.dp.toPx()) {
                            onDismiss()
                        } else {
                            scope.launch {
                                animate(offsetY, 0f, animationSpec = tween(160)) { value, _ ->
                                    offsetY = value
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            animate(offsetY, 0f, animationSpec = tween(160)) { value, _ ->
                                offsetY = value
                            }
                        }
                    }
                )
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black)
        ) {
            AsyncImage(
                model = thumbRequest,
                imageLoader = LocalThumbnailLoader.current,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = "Resume • ${formatDuration(entry.remainingMs)} left",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Resume",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}
