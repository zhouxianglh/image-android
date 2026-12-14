package com.zhouxianglh.gallery.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhouxianglh.gallery.model.MediaType

/** Root screen: two tabs (图片 / 视频), each showing its folders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: GalleryViewModel,
    onOpenFolder: (MediaType, String?, String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(MediaType.IMAGE) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("桃花源") },
                actions = {
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = tab == MediaType.IMAGE,
                    onClick = { tab = MediaType.IMAGE },
                    icon = { Icon(Icons.Default.Photo, contentDescription = null) },
                    label = { Text("图片") },
                )
                NavigationBarItem(
                    selected = tab == MediaType.VIDEO,
                    onClick = { tab = MediaType.VIDEO },
                    icon = { Icon(Icons.Default.Videocam, contentDescription = null) },
                    label = { Text("视频") },
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.loading) {
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val folders = if (tab == MediaType.IMAGE) state.imageFolders else state.videoFolders
            val all = if (tab == MediaType.IMAGE) state.images else state.videos
            FolderScreen(
                type = tab,
                folders = folders,
                totalCount = all.size,
                coverUri = all.maxByOrNull { it.dateCreated }?.uri,
                columns = state.folderColumns,
                onColumnsChange = { vm.setFolderColumns(it) },
                onOpenFolder = { folderId, name -> onOpenFolder(tab, folderId, name) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
