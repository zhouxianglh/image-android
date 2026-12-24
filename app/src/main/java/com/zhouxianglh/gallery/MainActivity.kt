package com.zhouxianglh.gallery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zhouxianglh.gallery.model.MediaItem
import com.zhouxianglh.gallery.model.MediaSorter
import com.zhouxianglh.gallery.model.MediaType
import com.zhouxianglh.gallery.ui.DuplicateScreen
import com.zhouxianglh.gallery.ui.GalleryViewModel
import com.zhouxianglh.gallery.ui.HomeScreen
import com.zhouxianglh.gallery.ui.MediaGridScreen
import com.zhouxianglh.gallery.ui.PermissionGate
import com.zhouxianglh.gallery.ui.PhotoViewerScreen
import com.zhouxianglh.gallery.ui.SlideshowScreen
import com.zhouxianglh.gallery.ui.VideoPlayerScreen
import com.zhouxianglh.gallery.ui.theme.TaohuayuanTheme

sealed interface Route {
    data object Home : Route
    data class Grid(val type: MediaType, val folderId: String?, val folderName: String) : Route
    data class Photo(val folderId: String?, val startId: Long) : Route
    data class Slides(val folderId: String?) : Route
    data object Duplicates : Route
    data class Video(val folderId: String?, val startId: Long) : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            TaohuayuanTheme {
                PermissionGate {
                    GalleryRoot()
                }
            }
        }
    }
}

@Composable
private fun GalleryRoot() {
    val vm: GalleryViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val stack = remember { mutableStateListOf<Route>(Route.Home) }
    // One grid state per folder so leaving for the viewer/player and coming back
    // lands on the same item instead of jumping back to the top.
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }
    val current = stack.last()

    LaunchedEffect(Unit) { vm.refresh() }

    BackHandler(enabled = stack.size > 1) { stack.removeAt(stack.lastIndex) }

    fun itemsFor(type: MediaType, folderId: String?): List<MediaItem> {
        val all = if (type == MediaType.IMAGE) state.images else state.videos
        val spec = if (type == MediaType.IMAGE) state.imageSort else state.videoSort
        val filtered = if (folderId == null) all else all.filter { it.folderId == folderId }
        return MediaSorter.sort(filtered, spec)
    }

    when (current) {
        is Route.Home -> HomeScreen(
            vm = vm,
            onOpenFolder = { type, folderId, name ->
                stack.add(Route.Grid(type, folderId, name))
            },
        )

        is Route.Grid -> {
            val gridKey = "${current.type.name}:${current.folderId ?: "ALL"}"
            val gridState = remember(gridKey) {
                gridStates.getOrPut(gridKey) { LazyGridState() }
            }
            MediaGridScreen(
                type = current.type,
                folderId = current.folderId,
                folderName = current.folderName,
                vm = vm,
                onBack = { stack.removeAt(stack.lastIndex) },
                onOpenItem = { item ->
                    if (current.type == MediaType.IMAGE) {
                        stack.add(Route.Photo(current.folderId, item.id))
                    } else {
                        stack.add(Route.Video(current.folderId, item.id))
                    }
                },
                onSlideshow = { stack.add(Route.Slides(current.folderId)) },
                onDuplicates = { stack.add(Route.Duplicates) },
                gridState = gridState,
            )
        }

        is Route.Photo -> PhotoViewerScreen(
            items = itemsFor(MediaType.IMAGE, current.folderId),
            startId = current.startId,
            vm = vm,
            onBack = { stack.removeAt(stack.lastIndex) },
        )

        is Route.Slides -> SlideshowScreen(
            items = itemsFor(MediaType.IMAGE, current.folderId),
            vm = vm,
            onExit = { stack.removeAt(stack.lastIndex) },
        )

        is Route.Duplicates -> DuplicateScreen(
            vm = vm,
            onBack = { stack.removeAt(stack.lastIndex) },
        )

        is Route.Video -> VideoPlayerScreen(
            items = itemsFor(MediaType.VIDEO, current.folderId),
            startId = current.startId,
            vm = vm,
            onBack = { stack.removeAt(stack.lastIndex) },
        )
    }
}
