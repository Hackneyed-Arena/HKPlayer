package com.hackneyed.hkplayer.ui.network

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hackneyed.hkplayer.data.ShareServer
import com.hackneyed.hkplayer.data.ShareStore
import com.hackneyed.hkplayer.data.StreamHistoryStore
import com.hackneyed.hkplayer.ui.components.HkBottomNav
import com.hackneyed.hkplayer.ui.components.HkIconButton
import com.hackneyed.hkplayer.ui.components.HomeTab
import com.hackneyed.hkplayer.ui.components.TonalIconCircle

@Composable
fun NetworkScreen(
    history: StreamHistoryStore,
    shareStore: ShareStore,
    onPlayUrl: (String) -> Unit,
    onOpenShare: (ShareServer) -> Unit,
    onSelectTab: (HomeTab) -> Unit
) {
    var url by rememberSaveable { mutableStateOf("") }
    val streams by history.streams.collectAsStateWithLifecycle()
    val servers by shareStore.servers.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    var showAddServer by remember { mutableStateOf(false) }
    var serverName by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var serverUser by remember { mutableStateOf("") }
    var serverPass by remember { mutableStateOf("") }

    fun play(target: String) {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return
        history.add(trimmed)
        focusManager.clearFocus()
        onPlayUrl(trimmed)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Text(
            text = "Network",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        )

        // ---- Direct URL / M3U8 / RTSP paste sheet ------------------------
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Play from URL",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                BasicTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(onGo = { play(url) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    decorationBox = { inner ->
                        if (url.isEmpty()) {
                            Text(
                                text = "https://… .m3u8 … rtsp://…",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        inner()
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = { play(url) },
                        enabled = url.isNotBlank(),
                        shape = CircleShape
                    ) {
                        Text("Play", fontSize = 13.sp)
                    }
                }
            }
        }

        // ---- Saved WebDAV shares ----------------------------------------
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "WebDAV shares",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    HkIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Add server",
                        onClick = { showAddServer = true },
                        size = 32.dp,
                        iconSize = 20.dp
                    )
                }
                if (servers.isEmpty()) {
                    Text(
                        text = "Add a WebDAV server to browse its folders",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                servers.forEach { server ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenShare(server) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TonalIconCircle(
                            icon = Icons.Rounded.Cloud,
                            size = 34.dp,
                            iconSize = 17.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = server.name,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = server.url,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HkIconButton(
                            icon = Icons.Rounded.Delete,
                            contentDescription = "Remove server",
                            onClick = { shareStore.remove(server.id) },
                            size = 30.dp,
                            iconSize = 17.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // ---- Bookmarks + recent streams ---------------------------------
        val bookmarks by history.bookmarks.collectAsStateWithLifecycle()
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 12.dp,
                vertical = 4.dp
            )
        ) {
            if (bookmarks.isNotEmpty()) {
                item(key = "bookmarks-header") { StreamSectionHeader("Bookmarks") }
                items(bookmarks, key = { "b$it" }) { stream ->
                    StreamRow(
                        stream = stream,
                        bookmarked = true,
                        onPlay = { play(stream) },
                        onRemove = null,
                        onToggleBookmark = { history.toggleBookmark(stream) }
                    )
                }
            }
            if (streams.isNotEmpty()) {
                item(key = "recent-header") { StreamSectionHeader("Recent") }
                items(streams, key = { "r$it" }) { stream ->
                    StreamRow(
                        stream = stream,
                        bookmarked = bookmarks.contains(stream),
                        onPlay = { play(stream) },
                        onRemove = { history.remove(stream) },
                        onToggleBookmark = { history.toggleBookmark(stream) }
                    )
                }
            }
            if (bookmarks.isEmpty() && streams.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 60.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TonalIconCircle(
                            icon = Icons.Rounded.Wifi,
                            size = 64.dp,
                            iconSize = 30.dp
                        )
                        Text(
                            text = "Paste a stream URL to start",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        HkBottomNav(selected = HomeTab.NETWORK, onSelect = onSelectTab)
    }

    if (showAddServer) {
        AlertDialog(
            onDismissRequest = { showAddServer = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = "Add WebDAV server",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = serverName,
                        onValueChange = { serverName = it },
                        label = { Text("Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Server URL") },
                        placeholder = { Text("https://server/dav") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = KeyboardType.Uri
                        )
                    )
                    OutlinedTextField(
                        value = serverUser,
                        onValueChange = { serverUser = it },
                        label = { Text("Username (optional)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = serverPass,
                        onValueChange = { serverPass = it },
                        label = { Text("Password (optional)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = serverUrl.isNotBlank(),
                    onClick = {
                        shareStore.add(serverName, serverUrl, serverUser, serverPass)
                        serverName = ""
                        serverUrl = ""
                        serverUser = ""
                        serverPass = ""
                        showAddServer = false
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddServer = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StreamSectionHeader(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun StreamRow(
    stream: String,
    bookmarked: Boolean,
    onPlay: () -> Unit,
    onRemove: (() -> Unit)?,
    onToggleBookmark: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TonalIconCircle(icon = Icons.Rounded.Wifi, size = 36.dp, iconSize = 18.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stream.substringAfterLast('/').ifBlank { stream },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stream,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        HkIconButton(
            icon = if (bookmarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = if (bookmarked) "Remove bookmark" else "Bookmark stream",
            onClick = onToggleBookmark,
            size = 32.dp,
            iconSize = 18.dp,
            tint = if (bookmarked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        HkIconButton(
            icon = Icons.Rounded.PlayArrow,
            contentDescription = "Play stream",
            onClick = onPlay,
            size = 32.dp,
            iconSize = 18.dp
        )
        if (onRemove != null) {
            HkIconButton(
                icon = Icons.Rounded.Delete,
                contentDescription = "Remove stream",
                onClick = onRemove,
                size = 32.dp,
                iconSize = 18.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
