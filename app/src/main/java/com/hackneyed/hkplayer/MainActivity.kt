package com.hackneyed.hkplayer

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.hackneyed.hkplayer.data.AppUpdate
import com.hackneyed.hkplayer.data.MediaRepository
import com.hackneyed.hkplayer.data.UpdateChecker
import com.hackneyed.hkplayer.data.UpdateInstaller
import com.hackneyed.hkplayer.data.AppLockStore
import com.hackneyed.hkplayer.data.LibraryPrefs
import com.hackneyed.hkplayer.data.PlaybackHistoryStore
import com.hackneyed.hkplayer.data.PlaybackQueue
import com.hackneyed.hkplayer.data.PlaybackStore
import com.hackneyed.hkplayer.data.SecureCredentialStore
import com.hackneyed.hkplayer.data.SettingsStore
import com.hackneyed.hkplayer.data.ShareStore
import com.hackneyed.hkplayer.data.StreamHistoryStore
import com.hackneyed.hkplayer.data.VideoItem
import com.hackneyed.hkplayer.data.VideoThumbnailFetcher
import com.hackneyed.hkplayer.player.PlaybackStyle
import com.hackneyed.hkplayer.player.MpvEngine
import com.hackneyed.hkplayer.ui.allvideos.AllVideosScreen
import com.hackneyed.hkplayer.ui.components.HomeTab
import com.hackneyed.hkplayer.ui.components.LocalThumbnailLoader
import com.hackneyed.hkplayer.ui.components.TonalIconCircle
import com.hackneyed.hkplayer.ui.components.UpdateDialog
import com.hackneyed.hkplayer.ui.components.UpdateDialogState
import com.hackneyed.hkplayer.ui.folders.FoldersScreen
import com.hackneyed.hkplayer.ui.foldervideos.FolderVideosScreen
import com.hackneyed.hkplayer.ui.history.HistoryScreen
import com.hackneyed.hkplayer.ui.lock.LockScreen
import com.hackneyed.hkplayer.ui.lock.PinRecoveryCodeDialog
import com.hackneyed.hkplayer.ui.lock.PinSetupDialog
import com.hackneyed.hkplayer.ui.lock.RecoveryCodeDialog
import com.hackneyed.hkplayer.ui.network.NetworkScreen
import com.hackneyed.hkplayer.ui.network.WebDavScreen
import com.hackneyed.hkplayer.ui.player.VideoPlayerScreen
import com.hackneyed.hkplayer.ui.settings.SettingsScreen
import com.hackneyed.hkplayer.ui.theme.HKPlayerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // "Open with HK Player" / ACTION_VIEW deep link.
        val deepLinkUri = intent
            ?.takeIf { it.action == android.content.Intent.ACTION_VIEW }
            ?.data
        setContent {
            HKPlayerTheme {
                HKPlayerApp(initialVideoUri = deepLinkUri)
            }
        }
    }
}

@Composable
fun HKPlayerApp(initialVideoUri: Uri? = null) {
    val context = LocalContext.current
    val repository = remember { MediaRepository(context) }
    val playbackStore = remember { PlaybackStore(context) }
    val settingsStore = remember { SettingsStore(context) }
    val streamHistory = remember { StreamHistoryStore(context) }
    val historyStore = remember { PlaybackHistoryStore(context) }
    val libraryPrefs = remember { LibraryPrefs(context) }
    val appLock = remember { AppLockStore(context) }
    val shareStore = remember { ShareStore(context, SecureCredentialStore(context)) }
    var locked by remember { mutableStateOf(appLock.isEnabled()) }
    var biometricUnlock by remember { mutableStateOf(appLock.isBiometricEnabled()) }
    var showPinRecovery by remember { mutableStateOf(false) }
    var showRecoveryEntry by remember { mutableStateOf(false) }
    var recoveryCodeToShow by remember { mutableStateOf<String?>(null) }
    val pinRecoveryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            showPinRecovery = true
        }
    }
    fun launchPinRecovery() {
        // Offer the device screen lock and the saved recovery code together.
        showRecoveryEntry = true
    }
    val lockLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lockLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && appLock.isEnabled()) {
                locked = true
                biometricUnlock = appLock.isBiometricEnabled()
            }
        }
        lockLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lockLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val imageLoader = remember {
        ImageLoader.Builder(context)
            .components {
                // Fast path: MediaProvider's cached, downscaled thumbnails.
                add(VideoThumbnailFetcher.Factory())
                // Fallback for platforms / files without a system thumbnail.
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("thumbnail_cache"))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .crossfade(false)
            .build()
    }

    val appSettings by settingsStore.settings.collectAsStateWithLifecycle()

    // In-app updater: check GitHub releases once per launch.
    val updateScope = rememberCoroutineScope()
    var availableUpdate by remember { mutableStateOf<AppUpdate?>(null) }
    var updateDialogState by remember {
        mutableStateOf<UpdateDialogState>(UpdateDialogState.Idle)
    }
    val currentVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }
    LaunchedEffect(Unit) {
        if (!settingsStore.settings.value.autoCheckUpdates) return@LaunchedEffect
        availableUpdate = UpdateChecker.checkForUpdate(currentVersion)
    }

    LaunchedEffect(appSettings) {
        PlaybackStyle.subtitleScale = appSettings.subtitleScale
        PlaybackStyle.subtitlePosition = appSettings.subtitlePosition
        PlaybackStyle.subtitleOutline = appSettings.subtitleOutline
        PlaybackStyle.subtitleDelayMs = appSettings.subtitleDelayMs
        PlaybackStyle.audioDelayMs = appSettings.audioDelayMs
        PlaybackStyle.dialogueNormalization = appSettings.dialogueNormalization
    }

    fun checkForUpdatesNow() {
        updateScope.launch {
            val update = UpdateChecker.checkForUpdate(currentVersion)
            if (update != null) {
                updateDialogState = UpdateDialogState.Idle
                availableUpdate = update
            } else {
                android.widget.Toast.makeText(
                    context,
                    "No update available",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    MediaPermissionGate {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalThumbnailLoader provides imageLoader
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                HKPlayerNavHost(
                    repository = repository,
                    playbackStore = playbackStore,
                    settingsStore = settingsStore,
                    streamHistory = streamHistory,
                    historyStore = historyStore,
                    libraryPrefs = libraryPrefs,
                    appLock = appLock,
                    shareStore = shareStore,
                    initialVideoUri = initialVideoUri,
                    onCheckForUpdates = ::checkForUpdatesNow
                )
                if (locked && appLock.isEnabled()) {
                    LockScreen(
                        biometricEnabled = biometricUnlock,
                        onBiometric = {
                            showBiometricPrompt(context) { locked = false }
                        },
                        onUnlock = { pin ->
                            if (appLock.verify(pin)) {
                                locked = false
                                true
                            } else {
                                false
                            }
                        },
                        onForgotPin = ::launchPinRecovery
                    )
                }
                if (showPinRecovery) {
                    PinSetupDialog(
                        title = "Reset app PIN",
                        requireCurrentPin = false,
                        verifyCurrentPin = { true },
                        onDismiss = { showPinRecovery = false },
                        onSave = { pin ->
                            appLock.setPin(pin)
                            recoveryCodeToShow = appLock.lastRecoveryCode
                            appLock.enable()
                            showPinRecovery = false
                            locked = false
                        }
                    )
                }
                recoveryCodeToShow?.let { code ->
                    RecoveryCodeDialog(code = code, onDismiss = { recoveryCodeToShow = null })
                }
                if (!locked || !appLock.isEnabled()) {
                    availableUpdate?.let { update ->
                        UpdateDialog(
                            update = update,
                            state = updateDialogState,
                            onDismiss = {
                                availableUpdate = null
                                updateDialogState = UpdateDialogState.Idle
                            },
                            onUpdate = {
                                updateScope.launch {
                                    updateDialogState = UpdateDialogState.Downloading(0f)
                                    val apk = UpdateChecker.downloadApk(
                                        context,
                                        update
                                    ) { done, total ->
                                        val progress = if (total > 0) {
                                            (done.toFloat() / total).coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                        updateDialogState =
                                            UpdateDialogState.Downloading(progress)
                                    }
                                    if (apk == null) {
                                        updateDialogState = UpdateDialogState.Failed(
                                            "Download failed. Check your connection and try again."
                                        )
                                    } else {
                                        updateDialogState = UpdateDialogState.Ready
                                        UpdateInstaller.install(context, apk)
                                        availableUpdate = null
                                        updateDialogState = UpdateDialogState.Idle
                                    }
                                }
                            }
                        )
                    }
                }
                if (showRecoveryEntry) {
                    val credentialIntent = remember(showRecoveryEntry) {
                        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                            .createConfirmDeviceCredentialIntent(
                                "HK Player",
                                "Confirm your screen lock to reset the app PIN"
                            )
                    }
                    PinRecoveryCodeDialog(
                        hasRecoveryCode = appLock.hasRecoveryCode(),
                        verify = { appLock.verifyRecoveryCode(it) },
                        onDismiss = { showRecoveryEntry = false },
                        onRecovered = {
                            showRecoveryEntry = false
                            showPinRecovery = true
                        },
                        onUseDeviceCredential = credentialIntent?.let { intent ->
                            {
                                showRecoveryEntry = false
                                pinRecoveryLauncher.launch(intent)
                            }
                        }
                    )
                }
            }
        }
    }
}

/** Shows the platform biometric prompt; silently does nothing if unavailable. */
private fun showBiometricPrompt(context: Context, onSuccess: () -> Unit) {
    val activity = context as? android.app.Activity ?: return
    val executor = androidx.core.content.ContextCompat.getMainExecutor(activity)
    runCatching {
        val prompt = android.hardware.biometrics.BiometricPrompt.Builder(activity)
            .setTitle("Unlock HK Player")
            .setNegativeButton("Use PIN", executor) { _, _ -> }
            .build()
        prompt.authenticate(
            android.os.CancellationSignal(),
            executor,
            object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult
                ) {
                    onSuccess()
                }
            }
        )
    }
}

@Composable
fun HKPlayerNavHost(
    repository: MediaRepository,
    playbackStore: PlaybackStore,
    settingsStore: SettingsStore,
    streamHistory: StreamHistoryStore,
    historyStore: PlaybackHistoryStore,
    libraryPrefs: LibraryPrefs,
    appLock: AppLockStore,
    shareStore: ShareStore,
    initialVideoUri: Uri? = null,
    onCheckForUpdates: () -> Unit = {}
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    fun openTab(tab: HomeTab) {
        navController.navigate(tab.route) {
            popUpTo("folders") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun playerRoute(
        uri: Uri,
        title: String,
        startMs: Long,
        width: Int,
        height: Int,
        path: String = ""
    ): String =
        "player?uri=${Uri.encode(uri.toString())}" +
            "&title=${Uri.encode(title)}" +
            "&startMs=$startMs" +
            "&w=$width&h=$height" +
            "&path=${Uri.encode(path)}"

    fun navigateToPlayer(route: String) {
        // Only one player screen may exist: a leftover entry in the back stack
        // keeps the mpv singleton alive and the new player would wait for it
        // forever ("tapping a video does nothing" until the app is restarted).
        navController.graph.findNode("player?uri={uri}&title={title}&startMs={startMs}" +
            "&w={w}&h={h}&path={path}")?.let { stale ->
            runCatching { navController.popBackStack(stale.id, inclusive = true) }
        }
        navController.navigate(route)
    }

    fun openUri(uri: Uri, title: String, startMs: Long = 0L, width: Int = 0, height: Int = 0, path: String = "") {
        PlaybackQueue.clear()
        navigateToPlayer(playerRoute(uri, title, startMs, width, height, path))
    }

    // ACTION_VIEW deep link: play the shared video.
    LaunchedEffect(initialVideoUri) {
        val target = initialVideoUri ?: return@LaunchedEffect
        val match = repository.allVideos().firstOrNull { it.uri == target }
        openUri(
            uri = target,
            title = match?.displayName ?: target.lastPathSegment ?: "Video",
            startMs = 0L,
            width = match?.displayWidth ?: 0,
            height = match?.displayHeight ?: 0,
            path = match?.path ?: ""
        )
    }

    fun openPlayer(video: VideoItem, startMs: Long) {
        PlaybackQueue.set(video, repository.videos.value ?: listOf(video))
        // Open right away: the player screen shows a spinner and waits for the
        // previous mpv instance there, where closing the screen cancels it.
        navigateToPlayer(
            playerRoute(
                video.uri,
                video.displayName,
                startMs,
                video.displayWidth,
                video.displayHeight,
                video.path
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = "folders",
            // Tab switches: quick cross-fade instead of the 700ms default.
            enterTransition = { fadeIn(tween(180)) },
            exitTransition = { fadeOut(tween(140)) },
            popEnterTransition = { fadeIn(tween(180)) },
            popExitTransition = { fadeOut(tween(140)) }
        ) {
        composable("folders") {
            FoldersScreen(
                repository = repository,
                playbackStore = playbackStore,
                libraryPrefs = libraryPrefs,
                settingsStore = settingsStore,
                onOpenFolder = { folder ->
                    navController.navigate("folder/${folder.bucketId}?name=${Uri.encode(folder.name)}")
                },
                onResumeVideo = { entry ->
                    // The library already knows the file path; avoid a slow
                    // MediaProvider lookup in the player.
                    val path = repository.videos.value
                        ?.firstOrNull { it.uri.toString() == entry.uri }
                        ?.path
                        .orEmpty()
                    val route = "player?uri=${Uri.encode(entry.uri)}" +
                        "&title=${Uri.encode(entry.title)}" +
                        "&startMs=${entry.positionMs}" +
                        "&w=${entry.width}&h=${entry.height}" +
                        "&path=${Uri.encode(path)}"
                    navController.navigate(route)
                },
                onPlayVideo = { video, startMs -> openPlayer(video, startMs) },
                onOpenSettings = { navController.navigate("settings") },
                onSelectTab = ::openTab
            )
        }

        composable("settings") {
            SettingsScreen(
                settingsStore = settingsStore,
                libraryPrefs = libraryPrefs,
                appLock = appLock,
                repository = repository,
                onBack = { navController.popBackStack() },
                onOpenHistory = { navController.navigate("history") },
                onCheckForUpdates = onCheckForUpdates
            )
        }

        composable("history") {
            HistoryScreen(
                historyStore = historyStore,
                onBack = { navController.popBackStack() }
            )
        }

        composable("allvideos") {
            AllVideosScreen(
                repository = repository,
                playbackStore = playbackStore,
                onPlayVideo = { video, startMs -> openPlayer(video, startMs) },
                onSelectTab = ::openTab
            )
        }

        composable("network") {
            NetworkScreen(
                history = streamHistory,
                shareStore = shareStore,
                onPlayUrl = { url ->
                    val uri = Uri.parse(url)
                    openUri(
                        uri = uri,
                        title = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { url } ?: url,
                        startMs = playbackStore.resumePosition(url)
                    )
                },
                onOpenShare = { server -> navController.navigate("webdav/${server.id}") },
                onSelectTab = ::openTab
            )
        }

        composable(
            route = "webdav/{serverId}",
            arguments = listOf(navArgument("serverId") { type = NavType.StringType })
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getString("serverId").orEmpty()
            val servers by shareStore.servers.collectAsStateWithLifecycle()
            val server = servers.firstOrNull { it.id == serverId }
            if (server != null) {
                WebDavScreen(
                    server = server,
                    shareStore = shareStore,
                    playbackStore = playbackStore,
                    onPlay = { url, title, startMs ->
                        openUri(uri = Uri.parse(url), title = title, startMs = startMs)
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable(
            route = "folder/{bucketId}?name={name}",
            arguments = listOf(
                navArgument("bucketId") { type = NavType.LongType },
                navArgument("name") {
                    type = NavType.StringType
                    defaultValue = "Folder"
                }
            ),
            // Drill-down: slide in from the right, reverse on back.
            enterTransition = {
                slideInHorizontally(animationSpec = tween(280)) { it } + fadeIn(tween(280))
            },
            exitTransition = {
                slideOutHorizontally(animationSpec = tween(240)) { -it / 5 } + fadeOut(tween(240))
            },
            popEnterTransition = {
                slideInHorizontally(animationSpec = tween(240)) { -it / 5 } + fadeIn(tween(240))
            },
            popExitTransition = {
                slideOutHorizontally(animationSpec = tween(280)) { it } + fadeOut(tween(280))
            }
        ) { backStackEntry ->
            val bucketId = backStackEntry.arguments?.getLong("bucketId") ?: 0L
            val name = backStackEntry.arguments?.getString("name") ?: "Folder"
            FolderVideosScreen(
                repository = repository,
                playbackStore = playbackStore,
                bucketId = bucketId,
                folderName = name,
                onBack = { navController.popBackStack() },
                onPlayVideo = { video, startMs -> openPlayer(video, startMs) }
            )
        }

        composable(
            route = "player?uri={uri}&title={title}&startMs={startMs}&w={w}&h={h}&path={path}",
            arguments = listOf(
                navArgument("uri") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("title") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("startMs") {
                    type = NavType.LongType
                    defaultValue = 0L
                },
                navArgument("w") {
                    type = NavType.IntType
                    defaultValue = 0
                },
                navArgument("h") {
                    type = NavType.IntType
                    defaultValue = 0
                },
                navArgument("path") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            ),
            // Player: plain fade into the black canvas; exits instantly so the
            // rotation back to portrait never captures the video frame.
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { ExitTransition.None }
        ) { backStackEntry ->
            val uriString = backStackEntry.arguments?.getString("uri").orEmpty()
            val title = backStackEntry.arguments?.getString("title").orEmpty()
            val startMs = backStackEntry.arguments?.getLong("startMs") ?: 0L
            val initialWidth = backStackEntry.arguments?.getInt("w") ?: 0
            val initialHeight = backStackEntry.arguments?.getInt("h") ?: 0
            val localPath = backStackEntry.arguments?.getString("path").orEmpty()
            if (uriString.isNotEmpty()) {
                val nextVideo = PlaybackQueue.next()
                VideoPlayerScreen(
                    videoUri = Uri.parse(uriString),
                    title = title.ifBlank { "Video" },
                    startMs = startMs,
                    initialVideoWidth = initialWidth,
                    initialVideoHeight = initialHeight,
                    localPath = localPath,
                    playbackStore = playbackStore,
                    settingsStore = settingsStore,
                    historyStore = historyStore,
                    onBack = { navController.popBackStack() },
                    onNext = nextVideo?.let { next ->
                        {
                            PlaybackQueue.advance()
                            val nextRoute = playerRoute(
                                next.uri,
                                next.displayName,
                                0L,
                                next.displayWidth,
                                next.displayHeight,
                                next.path
                            )
                            if (MpvEngine.activeInstances.value == 0) {
                                navController.navigate(nextRoute) {
                                    popUpTo(backStackEntry.destination.id) { inclusive = true }
                                }
                            } else {
                                // Destroy the current (mpv) player first, then
                                // open the next one once the singleton is free.
                                navController.popBackStack(
                                    backStackEntry.destination.id,
                                    inclusive = true
                                )
                                scope.launch {
                                    MpvEngine.awaitIdle()
                                    navController.navigate(nextRoute)
                                }
                            }
                        }
                    }
                )
            }
        }
        }
    }
}

// ---------------------------------------------------------------------------
// Runtime media permission
// ---------------------------------------------------------------------------

@Composable
fun MediaPermissionGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasMediaPermission(context)) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted = hasMediaPermission(context) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = hasMediaPermission(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(mediaPermissions())
    }

    if (granted) {
        content()
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            TonalIconCircle(icon = Icons.Rounded.Folder, size = 64.dp, iconSize = 30.dp)
            Text(
                text = "Access your videos",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                text = "HK Player needs permission to read videos stored on this device.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
            )
            Button(
                onClick = { launcher.launch(mediaPermissions()) },
                shape = RoundedCornerShape(50)
            ) {
                Text("Allow access", fontSize = 13.sp)
            }
        }
    }
}

private fun mediaPermissions(): Array<String> {
    val media = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
        )

        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    // The playback notification needs this from Android 13 on.
    return if (Build.VERSION.SDK_INT >= 33) {
        media + Manifest.permission.POST_NOTIFICATIONS
    } else {
        media
    }
}

private fun hasMediaPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 33) {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            return true
        }
        // Android 14+ can grant access to only the user-selected videos.
        return Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(
            context,
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
        ) == PackageManager.PERMISSION_GRANTED
    }
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_EXTERNAL_STORAGE
    ) == PackageManager.PERMISSION_GRANTED
}
