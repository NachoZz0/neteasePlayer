package com.example.metingmusic.ui.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.metingmusic.data.local.PlaylistDuplicatePair
import com.example.metingmusic.data.local.SavedPlaylist
import com.example.metingmusic.data.model.Song
import com.example.metingmusic.ui.theme.clickableNoRipple

/**
 * 「加入歌单」选择器。
 *
 * 只列出已有歌单；没有歌单时提示先去歌单页创建 ——
 * 这里不做「顺便新建」，是为了让「创建」只有一个入口，避免用户在两个地方各建一遍。
 */
@Composable
fun AddToPlaylistDialog(
    songs: List<Song>,
    playlists: List<SavedPlaylist>,
    onPick: (SavedPlaylist) -> Unit,
    onDismiss: () -> Unit
) {
    if (songs.isEmpty()) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("加入歌单", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = if (songs.size == 1) {
                        "把「${songs.first().name}」加到："
                    } else {
                        "把选中的 ${songs.size} 首歌加到："
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                if (playlists.isEmpty()) {
                    Text(
                        text = "还没有歌单。先去「歌单」页创建一个，或从网易云导入一个。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(playlists, key = { it.playlistId }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickableNoRipple { onPick(playlist) }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("${playlist.size} 首")
                                            if (playlist.isLocalPlaylist) append(" · 本地")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/** 加入歌单前发现重复歌曲时的确认界面。 */
@Composable
internal fun DuplicateSongsToPlaylistDialog(
    playlistName: String,
    duplicates: List<PlaylistDuplicatePair>,
    onReplace: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("发现重复歌曲", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = "歌单「$playlistName」中已存在以下 ${duplicates.size} 首重复歌曲：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    duplicates.forEach { pair ->
                        Column {
                            Text(
                                text = "· ${pair.incoming.name} - ${pair.incoming.artist}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (pair.existing.isLocalUpload) {
                                    "歌单中已有本地版本"
                                } else {
                                    "歌单中已有在线版本"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "选择「替换已有」会用本次歌曲覆盖歌单里的重复项；选择「跳过重复」只加入其余歌曲。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onSkip) { Text("跳过重复") }
                TextButton(onClick = onReplace) {
                    Text("替换已有", fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}