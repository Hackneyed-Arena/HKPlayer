package com.hackneyed.hkplayer.ui.settings

import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hackneyed.hkplayer.data.SettingsStore
import com.hackneyed.hkplayer.data.LibraryPrefs
import com.hackneyed.hkplayer.ui.components.AboutDialog
import com.hackneyed.hkplayer.ui.components.HkIconButton
import com.hackneyed.hkplayer.ui.components.TonalIconCircle

@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    libraryPrefs: LibraryPrefs,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val settings by settingsStore.settings.collectAsStateWithLifecycle()
    val hiddenFolders by libraryPrefs.hiddenFolders.collectAsStateWithLifecycle()
    var showAbout by remember { mutableStateOf(false) }
    val context = LocalContext.current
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
                    onValueChange = { value ->
                        settingsStore.update { it.copy(audioDelayMs = value.toLong()) }
                    }
                )
                SettingSliderRow(
                    title = "Volume boost",
                    description = "Extra gain for quiet videos, up to 200%",
                    valueLabel = "${(settings.volumeBoost * 100).toInt()}%",
                    value = settings.volumeBoost,
                    valueRange = 1f..2f,
                    steps = 9,
                    onValueChange = { value ->
                        settingsStore.update { it.copy(volumeBoost = value) }
                    }
                )
                SettingSwitchRow(
                    title = "Dialogue normalization",
                    description = "Even out loud and quiet passages (libmpv engine)",
                    checked = settings.dialogueNormalization,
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

            if (hiddenFolders.isNotEmpty()) {
                SectionLabel("Library")
                SettingsCard {
                    hiddenFolders.entries.sortedBy { it.value.lowercase() }.forEach { (id, name) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Hidden from the library",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { libraryPrefs.unhide(id) }) {
                                Text("Show", fontSize = 12.sp)
                            }
                        }
                    }
                }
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
        modifier = Modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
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
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

