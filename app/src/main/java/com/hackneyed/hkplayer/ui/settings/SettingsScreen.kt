package com.hackneyed.hkplayer.ui.settings

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hackneyed.hkplayer.data.SettingsStore
import com.hackneyed.hkplayer.data.LibraryPrefs
import com.hackneyed.hkplayer.data.AppLockStore
import com.hackneyed.hkplayer.data.FolderItem
import com.hackneyed.hkplayer.data.MediaRepository
import com.hackneyed.hkplayer.ui.components.AboutDialog
import com.hackneyed.hkplayer.ui.components.HkIconButton
import com.hackneyed.hkplayer.ui.components.TonalIconCircle
import com.hackneyed.hkplayer.ui.lock.PinRecoveryCodeDialog
import com.hackneyed.hkplayer.ui.lock.PinSetupDialog
import com.hackneyed.hkplayer.ui.lock.RecoveryCodeDialog

@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    libraryPrefs: LibraryPrefs,
    appLock: AppLockStore,
    repository: MediaRepository,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onCheckForUpdates: () -> Unit = {}
) {
    val settings by settingsStore.settings.collectAsStateWithLifecycle()
    val hiddenFolders by libraryPrefs.hiddenFolders.collectAsStateWithLifecycle()
    // Delay / normalization options are only implemented by the libmpv engine.
    val mpvSettingsEnabled =
        settings.enginePreference != com.hackneyed.hkplayer.data.EnginePreference.EXOPLAYER
    val context = LocalContext.current
    var lockEnabled by remember { mutableStateOf(appLock.isEnabled()) }
    var biometricEnabled by remember { mutableStateOf(appLock.isBiometricEnabled()) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinRequiresCurrent by remember { mutableStateOf(false) }
    var enableAfterPin by remember { mutableStateOf(false) }
    var recoveryCodeToShow by remember { mutableStateOf<String?>(null) }
    var showRecoveryEntry by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var allFolders by remember { mutableStateOf<List<FolderItem>>(emptyList()) }
    var foldersLoading by remember { mutableStateOf(false) }
    LaunchedEffect(showFolderPicker) {
        if (showFolderPicker) {
            foldersLoading = true
            allFolders = repository.folders()
            foldersLoading = false
        }
    }
    val biometricSupported = remember(context) {
        val pm = context.packageManager
        pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
            pm.hasSystemFeature(PackageManager.FEATURE_FACE) ||
            pm.hasSystemFeature(PackageManager.FEATURE_IRIS)
    }
    var showAbout by remember { mutableStateOf(false) }
    val subtitleFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            settingsStore.update { it.copy(subtitleFolderUri = uri.toString()) }
        }
    }
    val pinRecoveryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            pinRequiresCurrent = false
            showPinDialog = true
        }
    }
    fun launchPinRecovery() {
        // Offer the device screen lock and the saved recovery code together.
        showRecoveryEntry = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HkIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Text(
                text = "Settings",
                fontSize = 20.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            SectionLabel("Player")
            SettingsCard {
                SettingSwitchRow(
                    title = "Rotate to match video",
                    description = "Portrait videos open in portrait, landscape in landscape",
                    checked = settings.autoRotateByVideo,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(autoRotateByVideo = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Swipe gestures",
                    description = "Brightness, volume and seek gestures in the player",
                    checked = settings.playerGestures,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(playerGestures = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Double-tap to seek",
                    description = "Double-tap the left or right side of the video",
                    checked = settings.doubleTapSeek,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(doubleTapSeek = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Hold for 2x speed",
                    description = "Press and hold the video for temporary 2x playback",
                    checked = settings.holdToSpeed,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(holdToSpeed = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Auto picture-in-picture",
                    description = "Enter PiP when leaving the app during playback",
                    checked = settings.autoPictureInPicture,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(autoPictureInPicture = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Background audio",
                    description = "Keep sound playing when the screen is off or the app is in the background",
                    checked = settings.backgroundAudio,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(backgroundAudio = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Autoplay next video",
                    description = "Continue with the next video in the folder when one finishes",
                    checked = settings.autoplayNext,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(autoplayNext = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Continue-watching shelf",
                    description = "Show resumable videos above the library tabs",
                    checked = settings.continueWatchingShelf,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(continueWatchingShelf = value) }
                    }
                )
            }

            SettingsCard {
                var sizeMenu by remember { mutableStateOf(false) }
                var positionMenu by remember { mutableStateOf(false) }
                val sizeOptions = listOf(0.85f to "Small", 1f to "Default", 1.3f to "Large")
                val positionOptions = listOf(0 to "Low", 1 to "Default", 2 to "High")
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { sizeMenu = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subtitle size",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = sizeOptions.firstOrNull { it.first == settings.subtitleScale }?.second
                                ?: "Default",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    DropdownMenu(
                        expanded = sizeMenu,
                        onDismissRequest = { sizeMenu = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        sizeOptions.forEach { (scale, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    settingsStore.update { it.copy(subtitleScale = scale) }
                                    sizeMenu = false
                                }
                            )
                        }
                    }
                }
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { positionMenu = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subtitle position",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = positionOptions.firstOrNull { it.first == settings.subtitlePosition }?.second
                                ?: "Default",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    DropdownMenu(
                        expanded = positionMenu,
                        onDismissRequest = { positionMenu = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        positionOptions.forEach { (position, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    settingsStore.update { it.copy(subtitlePosition = position) }
                                    positionMenu = false
                                }
                            )
                        }
                    }
                }
                SettingSwitchRow(
                    title = "Subtitle outline",
                    description = "Draw an outline and shadow around subtitle text",
                    checked = settings.subtitleOutline,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(subtitleOutline = value) }
                    }
                )
                SettingSliderRow(
                    title = "Subtitle delay",
                    description = "Positive values show subtitles later (libmpv engine)",
                    valueLabel = formatDelay(settings.subtitleDelayMs),
                    value = settings.subtitleDelayMs.toFloat(),
                    valueRange = -2000f..2000f,
                    steps = 39,
                    enabled = mpvSettingsEnabled,
                    onValueChange = { value ->
                        settingsStore.update { it.copy(subtitleDelayMs = value.toLong()) }
                    }
                )
                SettingSliderRow(
                    title = "Audio delay",
                    description = "Sync the soundtrack with the picture (libmpv engine)",
                    valueLabel = formatDelay(settings.audioDelayMs),
                    value = settings.audioDelayMs.toFloat(),
                    valueRange = -1000f..1000f,
                    steps = 19,
                    enabled = mpvSettingsEnabled,
                    onValueChange = { value ->
                        settingsStore.update { it.copy(audioDelayMs = value.toLong()) }
                    }
                )
                SettingSwitchRow(
                    title = "Volume boost",
                    description = "Let in-player volume gestures and keys go up to 200%",
                    checked = settings.volumeBoostEnabled,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(volumeBoostEnabled = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Dialogue normalization",
                    description = "Even out loud and quiet passages (libmpv engine)",
                    checked = settings.dialogueNormalization,
                    enabled = mpvSettingsEnabled,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(dialogueNormalization = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Auto-match subtitles",
                    description = "Load sidecar .srt/.ass files that share the video's name",
                    checked = settings.autoMatchSubtitles,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(autoMatchSubtitles = value) }
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { subtitleFolderPicker.launch(null) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Subtitle folder",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Where auto-matching looks for sidecar files",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Text(
                        text = folderLabel(settings.subtitleFolderUri),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }

            SettingsCard {
                var engineMenu by remember { mutableStateOf(false) }
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { engineMenu = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Playback engine",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Automatic falls back to libmpv when ExoPlayer can't play or seek",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Text(
                            text = settings.enginePreference.label,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = engineMenu,
                        onDismissRequest = { engineMenu = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        com.hackneyed.hkplayer.data.EnginePreference.entries.forEach { engine ->
                            DropdownMenuItem(
                                text = { Text(engine.label) },
                                onClick = {
                                    settingsStore.update { it.copy(enginePreference = engine) }
                                    engineMenu = false
                                }
                            )
                        }
                    }
                }
            }

            SectionLabel("Library")
            SettingsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFolderPicker = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Folders in library",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hiddenFolders.isEmpty()) {
                                "All folders are shown"
                            } else {
                                "${hiddenFolders.size} excluded from the library"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Text(
                        text = "Choose",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SectionLabel("Security")
            SettingsCard {
                SettingSwitchRow(
                    title = "App lock",
                    description = "Require a PIN when opening the app or returning from the background",
                    checked = lockEnabled,
                    onCheckedChange = { value ->
                        if (value) {
                            if (appLock.hasPin()) {
                                appLock.enable()
                                lockEnabled = true
                            } else {
                                enableAfterPin = true
                                pinRequiresCurrent = false
                                showPinDialog = true
                            }
                        } else {
                            appLock.disable()
                            lockEnabled = false
                            biometricEnabled = false
                        }
                    }
                )
                if (lockEnabled) {
                    if (biometricSupported) {
                        SettingSwitchRow(
                            title = "Unlock with biometrics",
                            description = "Use your fingerprint or face in addition to the PIN",
                            checked = biometricEnabled,
                            onCheckedChange = { value ->
                                appLock.setBiometricEnabled(value)
                                biometricEnabled = value
                            }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                enableAfterPin = false
                                pinRequiresCurrent = true
                                showPinDialog = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Change PIN",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "4 digits",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SectionLabel("Updates")
            SettingsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCheckForUpdates() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TonalIconCircle(icon = Icons.Rounded.Refresh, size = 36.dp, iconSize = 18.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Check for updates",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Look for a new GitHub release now",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SettingSwitchRow(
                    title = "Auto-check for updates",
                    description = "Check GitHub releases when the app opens",
                    checked = settings.autoCheckUpdates,
                    onCheckedChange = { value ->
                        settingsStore.update { it.copy(autoCheckUpdates = value) }
                    }
                )
            }

            SectionLabel("App")
            SettingsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenHistory() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TonalIconCircle(icon = Icons.Rounded.History, size = 36.dp, iconSize = 18.dp)
                    Text(
                        text = "Playback history & stats",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAbout = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TonalIconCircle(icon = Icons.Rounded.Info, size = 36.dp, iconSize = 18.dp)
                    Text(
                        text = "About HK Player",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showFolderPicker) {
        AlertDialog(
            onDismissRequest = { showFolderPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = "Folders in library",
                    fontSize = 16.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                if (foldersLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(allFolders, key = { it.bucketId }) { folder ->
                            val excluded = hiddenFolders.containsKey(folder.bucketId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (excluded) {
                                            libraryPrefs.unhide(folder.bucketId)
                                        } else {
                                            libraryPrefs.hide(folder.bucketId, folder.name)
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.name,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${folder.videoCount} videos",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = !excluded,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            libraryPrefs.unhide(folder.bucketId)
                                        } else {
                                            libraryPrefs.hide(folder.bucketId, folder.name)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFolderPicker = false }) { Text("Done") }
            }
        )
    }

    if (showPinDialog) {
        PinSetupDialog(
            title = when {
                pinRequiresCurrent -> "Change PIN"
                appLock.hasPin() -> "Set a new PIN"
                else -> "Set a PIN"
            },
            requireCurrentPin = pinRequiresCurrent,
            verifyCurrentPin = { appLock.verify(it) },
            onDismiss = { showPinDialog = false },
            onSave = { pin ->
                appLock.setPin(pin)
                recoveryCodeToShow = appLock.lastRecoveryCode
                if (enableAfterPin) {
                    appLock.enable()
                    lockEnabled = true
                }
                enableAfterPin = false
                showPinDialog = false
            },
            onForgotPin = {
                showPinDialog = false
                launchPinRecovery()
            }
        )
    }

    recoveryCodeToShow?.let { code ->
        RecoveryCodeDialog(code = code, onDismiss = { recoveryCodeToShow = null })
    }

    if (showRecoveryEntry) {
        val credentialIntent = remember(showRecoveryEntry) {
            (context.getSystemService(android.content.Context.KEYGUARD_SERVICE)
                as android.app.KeyguardManager).createConfirmDeviceCredentialIntent(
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
                pinRequiresCurrent = false
                showPinDialog = true
            },
            onUseDeviceCredential = credentialIntent?.let { intent ->
                {
                    showRecoveryEntry = false
                    pinRecoveryLauncher.launch(intent)
                }
            }
        )
    }

    if (showAbout) AboutDialog { showAbout = false }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** Human-readable millisecond offset such as "+0.6s" or "-1.2s". */
private fun formatDelay(ms: Long): String {
    if (ms == 0L) return "0.0s"
    val sign = if (ms > 0) "+" else "-"
    return "$sign${String.format(java.util.Locale.US, "%.1f", kotlin.math.abs(ms) / 1000f)}s"
}

/** Short folder label from a SAF tree URI, e.g. "Movies/Subtitles". */
private fun folderLabel(uriString: String?): String {
    if (uriString.isNullOrBlank()) return "Not set"
    val decoded = Uri.decode(uriString)
    val path = decoded.substringAfter("tree/", decoded).substringAfter(':', "")
    return path.ifBlank { "Selected folder" }
}

@Composable
private fun SettingSliderRow(
    title: String,
    description: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Text(
                text = valueLabel,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

