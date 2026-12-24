package com.zhouxianglh.gallery.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete

import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhouxianglh.gallery.model.GridRow
import com.zhouxianglh.gallery.model.MediaFolder
import com.zhouxianglh.gallery.model.MediaItem
import com.zhouxianglh.gallery.model.MediaSorter
import com.zhouxianglh.gallery.model.MediaType
import com.zhouxianglh.gallery.model.SortField
import com.zhouxianglh.gallery.model.SortOrder
import com.zhouxianglh.gallery.ui.components.AlbumPickerDialog
import com.zhouxianglh.gallery.ui.components.AllFilesAccessDialog
import com.zhouxianglh.gallery.ui.components.DayHeader
import com.zhouxianglh.gallery.ui.components.MediaThumb
import com.zhouxianglh.gallery.ui.components.PinchZoomGrid
import com.zhouxianglh.gallery.ui.components.gridSpacing
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGridScreen(
    type: MediaType,
    folderId: String?,
    folderName: String,
    vm: GalleryViewModel,
    onBack: () -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onSlideshow: () -> Unit,
    onDuplicates: () -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val all = if (type == MediaType.IMAGE) state.images else state.videos
    val spec = if (type == MediaType.IMAGE) state.imageSort else state.videoSort

    val items = remember(all, spec, folderId) {
        val filtered = if (folderId == null) all else all.filter { it.folderId == folderId }
        MediaSorter.sort(filtered, spec)
    }
    val rows = remember(items, spec.groupByDay) {
        MediaSorter.buildRows(items, spec.groupByDay)
    }

    var selected by remember { mutableStateOf(setOf<Long>()) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var moveDialogOpen by remember { mutableStateOf(false) }
    var movePermissionOpen by remember { mutableStateOf(false) }
    var moveAlbums by remember { mutableStateOf<List<MediaFolder>>(emptyList()) }
    val snackbar = remember { SnackbarHostState() }

    val selectedItems = remember(selected, items) {
        items.filter { it.id in selected }
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selected = emptySet()
            vm.refresh()
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    fun launchDelete(uris: List<android.net.Uri>) {
        val sender = vm.requestDelete(uris) ?: return
        deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    fun openMovePicker() {
        if (!vm.canMoveWithoutPrompt()) {
            movePermissionOpen = true
            return
        }
        scope.launch {
            moveAlbums = vm.albumsFor(type)
            moveDialogOpen = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selected.isEmpty()) {
                TopAppBar(
                    title = { Text(folderName) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        if (type == MediaType.IMAGE) {
                            IconButton(onClick = onSlideshow) {
                                Icon(Icons.Default.Slideshow, contentDescription = "幻灯片")
                            }
                            IconButton(onClick = onDuplicates) {
                                Icon(Icons.Default.Fingerprint, contentDescription = "重复图片")
                            }
                        }
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "排序")
                        }
                        SortMenu(
                            expanded = sortMenuOpen,
                            type = type,
                            spec = spec,
                            onDismiss = { sortMenuOpen = false },
                            onChange = { vm.setSort(type, it) },
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            } else {
                TopAppBar(
                    title = { Text("已选 ${selected.size} 项") },
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "取消选择")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            selected = if (selected.size == items.size) emptySet()
                            else items.map { it.id }.toSet()
                        }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "全选")
                        }
                        IconButton(onClick = { openMovePicker() }) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "移动到相册")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (items.isEmpty()) {
            EmptyHint(
                text = "这个文件夹是空的",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        } else {
            PinchZoomGrid(
                columns = state.gridColumns,
                onColumnsChange = { vm.setGridColumns(it) },
                minColumns = 1,
                maxColumns = 8,
                gridState = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                rows.forEach { row ->
                    when (row) {
                        is GridRow.Header -> item(
                            key = "header_${row.key}",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            DayHeader(row.title)
                        }
                        is GridRow.Cell -> item(key = row.item.id) {
                            MediaThumb(
                                item = row.item,
                                selected = row.item.id in selected,
                                selectionMode = selected.isNotEmpty(),
                                onClick = {
                                    if (selected.isNotEmpty()) {
                                        selected = if (row.item.id in selected) {
                                            selected - row.item.id
                                        } else {
                                            selected + row.item.id
                                        }
                                    } else {
                                        onOpenItem(row.item)
                                    }
                                },
                                onLongClick = {
                                    selected = if (row.item.id in selected) {
                                        selected - row.item.id
                                    } else {
                                        selected + row.item.id
                                    }
                                },
                                modifier = Modifier.padding(gridSpacing / 2),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除 ${selectedItems.size} 个文件？") },
            text = { Text("文件会从手机存储中永久删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    launchDelete(selectedItems.map { it.uri })
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }

    if (moveDialogOpen) {
        AlbumPickerDialog(
            type = type,
            albums = moveAlbums,
            excludeRelativePaths = remember(selectedItems) {
                selectedItems.map { it.relativePath.trimEnd('/') }.toSet()
            },
            lastUsedRelativePath = remember { vm.lastMoveTarget(type) },
            onDismiss = { moveDialogOpen = false },
            onConfirm = { target, albumName ->
                // Tapping an album moves straight away; no extra confirmation.
                moveDialogOpen = false
                val moving = selectedItems
                if (moving.isEmpty()) return@AlbumPickerDialog
                vm.moveItems(moving, target, type) { result ->
                    if (result == null) return@moveItems
                    if (result.needsAllFilesAccess) {
                        movePermissionOpen = true
                        return@moveItems
                    }
                    selected = emptySet()
                    vm.refresh()
                    vm.showMessage(
                        when {
                            result.failures.isNotEmpty() ->
                                "已移动 ${result.movedCount} 项到「$albumName」，${result.failures.size} 项失败"
                            result.movedCount > 0 -> "已移动 ${result.movedCount} 项到「$albumName」"
                            else -> "这些文件已经在「$albumName」中"
                        }
                    )
                }
            },
        )
    }

    if (movePermissionOpen) {
        AllFilesAccessDialog(
            onDismiss = { movePermissionOpen = false },
            onGranted = {
                movePermissionOpen = false
                openMovePicker()
            },
        )
    }
}

@Composable
private fun SortMenu(
    expanded: Boolean,
    type: MediaType,
    spec: com.zhouxianglh.gallery.model.SortSpec,
    onDismiss: () -> Unit,
    onChange: (com.zhouxianglh.gallery.model.SortSpec) -> Unit,
) {
    val fields = if (type == MediaType.VIDEO) {
        SortField.entries
    } else {
        SortField.entries.filter { it != SortField.DURATION }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        fields.forEach { field ->
            DropdownMenuItem(
                text = { Text(field.label) },
                trailingIcon = {
                    if (spec.field == field) {
                        Icon(Icons.Default.Check, contentDescription = null)
                    }
                },
                onClick = {
                    onChange(spec.copy(field = field))
                    onDismiss()
                },
            )
        }
        HorizontalDivider()
        SortOrder.entries.forEach { order ->
            DropdownMenuItem(
                text = { Text(order.label) },
                trailingIcon = {
                    if (spec.order == order) {
                        Icon(Icons.Default.Check, contentDescription = null)
                    }
                },
                onClick = {
                    onChange(spec.copy(order = order))
                    onDismiss()
                },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("按时间分组") },
            enabled = spec.field == SortField.DATE_CREATED,
            leadingIcon = {
                Checkbox(
                    checked = spec.groupByDay,
                    onCheckedChange = {
                        onChange(spec.copy(groupByDay = it))
                        onDismiss()
                    },
                    enabled = spec.field == SortField.DATE_CREATED,
                )
            },
            onClick = {
                onChange(spec.copy(groupByDay = !spec.groupByDay))
                onDismiss()
            },
        )
    }
}
