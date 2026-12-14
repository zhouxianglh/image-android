package com.zhouxianglh.gallery.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.MediaPlayer
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zhouxianglh.gallery.data.Prefs
import com.zhouxianglh.gallery.model.AudioItem
import com.zhouxianglh.gallery.model.DateUtil
import com.zhouxianglh.gallery.model.MediaFolder
import com.zhouxianglh.gallery.model.MediaItem
import com.zhouxianglh.gallery.model.MediaType
import com.zhouxianglh.gallery.ui.components.AlbumPickerDialog
import com.zhouxianglh.gallery.ui.components.AllFilesAccessDialog
import com.zhouxianglh.gallery.util.findActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Slideshow: auto-advances through images, rotates the screen to match each
 * picture's aspect ratio, supports sequential or random order and background music.
 *
 * Pictures cross-fade into each other (the next image is loaded on a hidden layer
 * and only fades in once it is ready), so the screen never flashes black between
 * slides. Delete and move act on the picture currently on screen.
 */
@Composable
fun SlideshowScreen(
    items: List<MediaItem>,
    vm: GalleryViewModel,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val prefs = remember { vm.prefs() }
    val uiState by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Pictures deleted or moved away during this slideshow disappear immediately,
    // without waiting for the library reload to finish.
    var hiddenIds by remember { mutableStateOf(setOf<Long>()) }
    val active = remember(items, hiddenIds) { items.filterNot { it.id in hiddenIds } }

    var random by remember { mutableStateOf(prefs.slideshowRandom) }
    var interval by remember { mutableIntStateOf(prefs.slideshowIntervalSec) }
    var musicUri by remember { mutableStateOf(prefs.slideshowMusicUri) }
    var musicTitle by remember { mutableStateOf(prefs.slideshowMusicTitle) }
    var playing by remember { mutableStateOf(true) }
    var index by remember { mutableIntStateOf(0) }
    var controlsVisible by remember { mutableStateOf(true) }
    var settingsOpen by remember { mutableStateOf(false) }
    var musicPickerOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var moveDialogOpen by remember { mutableStateOf(false) }
    var movePermissionOpen by remember { mutableStateOf(false) }
    var moveAlbums by remember { mutableStateOf<List<MediaFolder>>(emptyList()) }
    var lastMoveTarget by remember { mutableStateOf<String?>(null) }
    var pendingIds by remember { mutableStateOf(setOf<Long>()) }
    // True while a delete / move is in flight (copying the file, or waiting for the
    // system confirmation dialog). The slideshow holds still meanwhile.
    var busy by remember { mutableStateOf(false) }

    val ordered = remember(active, random) {
        if (random) active.shuffled() else active
    }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    if (ordered.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            EmptyHint(text = "没有可播放的图片")
            IconButton(
                onClick = onExit,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding(),
            ) {
                Icon(Icons.Default.Close, contentDescription = "退出", tint = Color.White)
            }
        }
        return
    }

    val current = ordered[index.coerceIn(0, ordered.lastIndex)]
    var appliedOrientation by remember { mutableStateOf<Int?>(null) }

    // Rotate the screen to match the current picture.
    LaunchedEffect(current.id, busy) {
        if (busy) return@LaunchedEffect
        if (current.width > 0 && current.height > 0) {
            val target = if (current.width > current.height) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            if (appliedOrientation != target) {
                appliedOrientation = target
                activity?.requestedOrientation = target
            }
        }
    }

    // Advance while playing. Dialogs and pending file operations pause the
    // slideshow so the picture does not change underneath a confirmation.
    val dialogOpen = settingsOpen || musicPickerOpen || confirmDelete || moveDialogOpen || busy
    LaunchedEffect(index, playing, interval, ordered, dialogOpen) {
        if (!playing || dialogOpen) return@LaunchedEffect
        delay(interval * 1000L)
        index = (index + 1) % ordered.size
    }

    // Immersive mode, keep the screen awake while playing, restore on exit.
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Background music.
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { player.stop() }
            player.release()
        }
    }
    LaunchedEffect(musicUri) {
        runCatching {
            if (musicUri.isNullOrBlank()) {
                if (player.isPlaying) player.stop()
                player.reset()
            } else {
                player.reset()
                player.setDataSource(context, Uri.parse(musicUri))
                player.isLooping = true
                player.setOnPreparedListener { it.start() }
                player.prepareAsync()
            }
        }
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        busy = false
        if (result.resultCode == Activity.RESULT_OK) {
            hiddenIds = hiddenIds + pendingIds
            vm.refresh()
        }
        pendingIds = emptySet()
    }

    fun deleteCurrent() {
        pendingIds = setOf(current.id)
        val sender = vm.requestDelete(listOf(current.uri))
        if (sender == null) {
            pendingIds = emptySet()
            vm.showMessage("无法删除这个文件")
            return
        }
        busy = true
        deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    fun openMovePicker() {
        if (!vm.canMoveWithoutPrompt()) {
            movePermissionOpen = true
            return
        }
        scope.launch {
            moveAlbums = vm.albumsFor(MediaType.IMAGE)
            lastMoveTarget = vm.lastMoveTarget(MediaType.IMAGE)
            moveDialogOpen = true
        }
    }

    fun moveCurrentTo(relativePath: String, albumName: String) {
        val target = current
        busy = true
        // The file is renamed on disk, so no delete confirmation appears.
        vm.moveItems(listOf(target), relativePath, MediaType.IMAGE) { result ->
            busy = false
            if (result == null) return@moveItems
            if (result.needsAllFilesAccess) {
                movePermissionOpen = true
                return@moveItems
            }
            if (result.movedCount > 0) {
                hiddenIds = hiddenIds + target.id
                vm.showMessage("已移动到「$albumName」")
            } else if (result.failures.isNotEmpty()) {
                vm.showMessage("${result.failures.size} 个文件移动失败")
            } else {
                vm.showMessage("这个图片已经在「$albumName」中")
            }
            vm.refresh()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { controlsVisible = !controlsVisible },
    ) {
        FadeImage(item = current, modifier = Modifier.fillMaxSize())

        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { openMovePicker() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.DriveFileMove,
                        contentDescription = "移动到相册",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
                IconButton(onClick = onExit) {
                    Icon(Icons.Default.Close, contentDescription = "退出", tint = Color.White)
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xAA000000))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "${index + 1} / ${ordered.size} · ${current.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                )
                if (!musicTitle.isNullOrBlank()) {
                    Text(
                        text = "背景音乐：$musicTitle",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB0B8C1),
                        maxLines = 1,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        index = if (index == 0) ordered.lastIndex else index - 1
                    }) {
                        Icon(Icons.Default.SkipPrevious, "上一张", tint = Color.White)
                    }
                    IconButton(onClick = { playing = !playing }) {
                        Icon(
                            imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playing) "暂停" else "播放",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = { index = (index + 1) % ordered.size }) {
                        Icon(Icons.Default.SkipNext, "下一张", tint = Color.White)
                    }
                    IconButton(onClick = {
                        random = !random
                        prefs.slideshowRandom = random
                        index = 0
                    }) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "随机播放",
                            tint = if (random) MaterialTheme.colorScheme.primary else Color.White,
                        )
                    }
                    IconButton(onClick = { settingsOpen = true }) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "设置",
                            tint = Color.White,
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 120.dp),
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这张图片？") },
            text = { Text("${current.name}\n文件会从手机存储中永久删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    deleteCurrent()
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }

    if (moveDialogOpen) {
        AlbumPickerDialog(
            type = MediaType.IMAGE,
            albums = moveAlbums,
            excludeRelativePaths = remember(current.id) {
                setOf(current.relativePath.trimEnd('/'))
            },
            lastUsedRelativePath = lastMoveTarget,
            onDismiss = { moveDialogOpen = false },
            onConfirm = { relativePath, albumName ->
                moveDialogOpen = false
                moveCurrentTo(relativePath, albumName)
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

    if (settingsOpen) {
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            title = { Text("幻灯片设置") },
            text = {
                Column {
                    Text("每张停留 ${interval} 秒", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = interval.toFloat(),
                        onValueChange = {
                            interval = it.toInt().coerceIn(2, 30)
                            prefs.slideshowIntervalSec = interval
                        },
                        valueRange = 2f..30f,
                        steps = 27,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("随机播放")
                        Switch(
                            checked = random,
                            onCheckedChange = {
                                random = it
                                prefs.slideshowRandom = it
                                index = 0
                            },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = musicTitle ?: "未选择背景音乐",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        TextButton(onClick = { musicPickerOpen = true }) {
                            Icon(Icons.Default.MusicNote, contentDescription = null)
                            Text(" 选择")
                        }
                    }
                    if (!musicTitle.isNullOrBlank()) {
                        TextButton(onClick = {
                            musicUri = null
                            musicTitle = null
                            prefs.slideshowMusicUri = null
                            prefs.slideshowMusicTitle = null
                        }) { Text("关闭背景音乐") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { settingsOpen = false }) { Text("完成") }
            },
        )
    }

    if (musicPickerOpen) {
        MusicPickerDialog(
            vm = vm,
            onDismiss = { musicPickerOpen = false },
            onPick = { track ->
                musicUri = track.uri.toString()
                musicTitle = track.title
                prefs.slideshowMusicUri = musicUri
                prefs.slideshowMusicTitle = track.title
                musicPickerOpen = false
            },
        )
    }
}

/**
 * Shows [item] on top of the previously shown picture and fades it in only once
 * it has finished loading, so switching slides never exposes the black background.
 *
 * The decode size is fixed instead of following the layout, so rotating the
 * screen does not start a new request: the picture already on screen stays
 * drawn while the window is resized, and there is no black flash.
 */
@Composable
private fun FadeImage(item: MediaItem, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(item) }
    var incoming by remember { mutableStateOf<MediaItem?>(null) }
    var incomingReady by remember { mutableStateOf(false) }

    val alpha by animateFloatAsState(
        targetValue = if (incomingReady) 1f else 0f,
        animationSpec = tween(durationMillis = 600, easing = LinearOutSlowInEasing),
        label = "slideshowFade",
    )

    LaunchedEffect(item.id) {
        if (item.id == shown.id) {
            incoming = null
            incomingReady = false
            return@LaunchedEffect
        }
        // A previous fade was still running: finish it at once so the picture on
        // screen never jumps back to an older one.
        val pending = incoming
        if (pending != null && incomingReady) shown = pending
        incoming = item
        incomingReady = false
    }

    // Once the fade has completed, promote the incoming picture to the base layer
    // and drop the overlay a moment later, after the base layer has drawn it.
    LaunchedEffect(incomingReady, incoming?.id) {
        if (!incomingReady) return@LaunchedEffect
        delay(650)
        val settled = incoming ?: return@LaunchedEffect
        shown = settled
        delay(150)
        if (incoming?.id == settled.id) {
            incoming = null
            incomingReady = false
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        AsyncImage(
            model = slideRequest(shown),
            contentDescription = shown.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        incoming?.let { target ->
            AsyncImage(
                model = slideRequest(target),
                contentDescription = target.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(alpha),
                onSuccess = { incomingReady = true },
                onError = { incomingReady = true },
            )
        }
    }
}

/** Longest edge the slideshow decodes to; constant so rotation never re-requests. */
private const val SLIDE_DECODE_PX = 2560

/**
 * Image request for one slide. Remembered per picture and built with a fixed
 * size, so the same request object survives an orientation change and the
 * picture stays on screen instead of being reloaded from scratch.
 */
@Composable
private fun slideRequest(item: MediaItem): ImageRequest {
    val context = LocalContext.current
    return remember(item.id) {
        ImageRequest.Builder(context)
            .data(item.uri)
            .size(SLIDE_DECODE_PX)
            .allowRgb565(true)
            .build()
    }
}

@Composable
private fun MusicPickerDialog(
    vm: GalleryViewModel,
    onDismiss: () -> Unit,
    onPick: (AudioItem) -> Unit,
) {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf<List<AudioItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var audioGranted by remember { mutableStateOf(hasAudioPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        audioGranted = granted
    }

    LaunchedEffect(audioGranted) {
        if (!audioGranted) {
            permissionLauncher.launch(AUDIO_PERMISSION)
            return@LaunchedEffect
        }
        tracks = runCatching { vm.audioTracks() }.getOrDefault(emptyList())
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择背景音乐") },
        text = {
            when {
                !audioGranted -> Text("需要音乐权限才能列出手机里的音乐文件，请在系统设置中允许访问音频。")
                loading -> Text("正在读取音乐…")
                tracks.isEmpty() -> Text("手机里没有找到音乐文件")
                else -> LazyColumn(modifier = Modifier.width(320.dp)) {
                    items(tracks, key = { it.id }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(track) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                )
                                if (track.artist.isNotBlank()) {
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Text(
                                text = DateUtil.formatDuration(track.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
