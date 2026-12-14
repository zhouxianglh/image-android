package com.zhouxianglh.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zhouxianglh.gallery.data.MediaOperations
import com.zhouxianglh.gallery.model.MediaFolder
import com.zhouxianglh.gallery.model.MediaType

/**
 * Picks the album a set of files should be moved into.
 *
 * Tapping an album moves the files straight away — there is no extra confirm
 * button. The album used for the previous move is listed first. Albums the files
 * already live in are hidden, and a new album can be created inline.
 */
@Composable
fun AlbumPickerDialog(
    type: MediaType,
    albums: List<MediaFolder>,
    excludeRelativePaths: Set<String>,
    lastUsedRelativePath: String?,
    onDismiss: () -> Unit,
    onConfirm: (relativePath: String, albumName: String) -> Unit,
) {
    val candidates = remember(albums, excludeRelativePaths, lastUsedRelativePath) {
        val visible = albums.filter { it.relativePath.trimEnd('/') !in excludeRelativePaths }
        val last = lastUsedRelativePath?.trim()?.trim('/')
        if (last.isNullOrEmpty()) visible
        else visible.sortedByDescending { it.relativePath.trimEnd('/') == last }
    }

    var newAlbum by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("移动到相册") },
        text = {
            Column {
                Text(
                    text = "点击相册立即移动",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (candidates.isEmpty()) {
                    Text(
                        text = "没有其他相册，可以在下面新建一个。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .padding(top = 4.dp),
                    ) {
                        items(candidates, key = { it.id }) { album ->
                            AlbumRow(
                                album = album,
                                recent = !lastUsedRelativePath.isNullOrBlank() &&
                                    album.relativePath.trimEnd('/') ==
                                    lastUsedRelativePath.trim().trim('/'),
                                onClick = { onConfirm(album.relativePath, album.name) },
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                OutlinedTextField(
                    value = newAlbum,
                    onValueChange = { newAlbum = it },
                    label = { Text("新建相册（可选）") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = newAlbum.isNotBlank(),
                onClick = {
                    val name = newAlbum.trim()
                    if (name.isBlank()) return@TextButton
                    onConfirm("${MediaOperations.defaultRoot(type)}/$name", name)
                },
            ) { Text("新建并移动") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AlbumRow(
    album: MediaFolder,
    recent: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (album.coverUri != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(album.coverUri)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (album.coverIsVideo) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(14.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(
                text = album.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (recent) "${album.count} 项 · 上次移动到这里" else "${album.count} 项",
                style = MaterialTheme.typography.labelSmall,
                color = if (recent) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
