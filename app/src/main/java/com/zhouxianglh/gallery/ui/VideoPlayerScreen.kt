package com.zhouxianglh.gallery.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.zhouxianglh.gallery.model.DateUtil
import com.zhouxianglh.gallery.model.MediaItem
import com.zhouxianglh.gallery.util.findActivity
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

enum class LoopMode(val label: String) {
    ONE("单个循环"),
    ALL("全部循环"),
    SHUFFLE("随机播放"),
}

/**
 * Video player: auto landscape/portrait, loop modes, brightness + volume control,
 * frame capture and delete.
 */
@Composable
fun VideoPlayerScreen(
    items: List<MediaItem>,
    startId: Long,
    vm: GalleryViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val prefs = remember { vm.prefs() }
    val uiState by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    if (items.isEmpty()) {
        EmptyHint(text = "没有可播放的视频", modifier = Modifier.fillMaxSize())
        return
    }

    val startIndex = remember(items, startId) {
        items.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    }

    var loopMode by remember {
        mutableStateOf(
            runCatching { LoopMode.valueOf(prefs.videoLoopMode) }.getOrDefault(LoopMode.ALL)
        )
    }
    var isPlaying by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var currentIndex by remember { mutableStateOf(startIndex) }
    var aspect by remember { mutableFloatStateOf(16f / 9f) }
    var controlsVisible by remember { mutableStateOf(true) }
    var settingsOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var indicator by remember { mutableStateOf<String?>(null) }
    var manualOrientation by remember { mutableStateOf<Int?>(null) }
    var appliedOrientation by remember { mutableStateOf<Int?>(null) }

    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var volume by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
        )
    }
    var brightness by remember {
        val current = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (current > 0f) current else 0.5f)
    }

    val textureView = remember { TextureView(context) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItems(items.map { ExoMediaItem.fromUri(it.uri) }, startIndex, 0L)
            prepare()
            playWhenReady = true
        }
    }

    fun applyLoopMode(mode: LoopMode) {
        loopMode = mode
        prefs.videoLoopMode = mode.name
        player.repeatMode = when (mode) {
            LoopMode.ONE -> Player.REPEAT_MODE_ONE
            LoopMode.ALL, LoopMode.SHUFFLE -> Player.REPEAT_MODE_ALL
        }
        player.shuffleModeEnabled = mode == LoopMode.SHUFFLE
    }

    LaunchedEffect(player) { applyLoopMode(loopMode) }

    DisposableEffect(player) {
        player.setVideoTextureView(textureView)

        fun applyVideoSize(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            aspect = videoSize.width.toFloat() / videoSize.height.toFloat()
            if (manualOrientation == null) {
                val target = if (videoSize.width > videoSize.height) {
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                // Only touch requestedOrientation when the target actually changes,
                // otherwise looping playback keeps re-triggering rotations.
                if (appliedOrientation != target) {
                    appliedOrientation = target
                    activity?.requestedOrientation = target
                }
            }
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(mediaItem: ExoMediaItem?, reason: Int) {
                currentIndex = player.currentMediaItemIndex
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                applyVideoSize(videoSize)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) applyVideoSize(player.videoSize)
            }
        }
        player.addListener(listener)
        // The first size event can fire before the listener is attached.
        applyVideoSize(player.videoSize)
        onDispose {
            player.removeListener(listener)
            player.release()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        // Keep the screen awake for as long as the player is on screen.
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            val d = player.duration
            duration = when {
                d > 0 -> d
                else -> items.getOrNull(currentIndex)?.durationMs ?: 0L
            }
            delay(400)
        }
    }

    LaunchedEffect(indicator) {
        if (indicator != null) {
            delay(900)
            indicator = null
        }
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            vm.refresh()
            onBack()
        }
    }

    val current = items.getOrNull(currentIndex)

    fun setBrightness(value: Float) {
        val clamped = value.coerceIn(0.02f, 1f)
        brightness = clamped
        val window = activity?.window ?: return
        val attrs = window.attributes
        attrs.screenBrightness = clamped
        window.attributes = attrs
        indicator = "亮度 ${(clamped * 100).roundToInt()}%"
    }

    fun setVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        volume = clamped
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            (clamped * maxVolume).roundToInt(),
            0,
        )
        indicator = "音量 ${(clamped * 100).roundToInt()}%"
    }

    fun takeScreenshot() {
        // Capture at the video's native resolution when known, not the stretched view size.
        val size = player.videoSize
        val targetW = if (size.width > 0) size.width else textureView.width
        val targetH = if (size.height > 0) size.height else textureView.height
        val bitmap: Bitmap = runCatching { textureView.getBitmap(targetW, targetH) }.getOrNull() ?: run {
            vm.showMessage("截图失败：画面尚未准备好")
            return
        }
        val file = File(context.cacheDir, "shot_${System.currentTimeMillis()}.jpg")
        val written = runCatching {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
        }.isSuccess
        bitmap.recycle()
        if (!written) {
            vm.showMessage("截图失败")
            return
        }
        vm.saveScreenshot(file) { }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { controlsVisible = !controlsVisible })
            }
            .pointerInput(Unit) {
                var leftSide = true
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        // left half = brightness, right half = volume
                        leftSide = offset.x < size.width / 2f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = -dragAmount / size.height
                        if (leftSide) {
                            setBrightness(brightness + delta)
                        } else {
                            setVolume(volume + delta)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val videoModifier = if (aspect >= 1f) {
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
        } else {
            Modifier
                .fillMaxHeight()
                .aspectRatio(aspect)
        }

        AndroidView(
            factory = { textureView },
            modifier = videoModifier,
        )

        indicator?.let { text ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xAA000000))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(text = text, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xAA000000))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Color.White)
                }
                Text(
                    text = current?.name ?: "",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { takeScreenshot() }) {
                    Icon(Icons.Default.CameraAlt, "截图", tint = Color.White)
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(
                        Icons.Default.Delete,
                        "删除",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { player.seekToPreviousMediaItem() }) {
                    Icon(Icons.Default.SkipPrevious, "上一个", tint = Color.White)
                }
                IconButton(onClick = {
                    if (player.isPlaying) player.pause() else player.play()
                }) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = { player.seekToNextMediaItem() }) {
                    Icon(Icons.Default.SkipNext, "下一个", tint = Color.White)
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
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Slider(
                    value = if (duration > 0) position.toFloat() / duration else 0f,
                    onValueChange = { fraction ->
                        if (duration > 0) player.seekTo((fraction * duration).toLong())
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${DateUtil.formatDuration(position)} / ${DateUtil.formatDuration(duration)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            applyLoopMode(
                                when (loopMode) {
                                    LoopMode.ONE -> LoopMode.ALL
                                    LoopMode.ALL -> LoopMode.SHUFFLE
                                    LoopMode.SHUFFLE -> LoopMode.ONE
                                }
                            )
                            indicator = loopMode.label
                        }) {
                            Icon(
                                imageVector = when (loopMode) {
                                    LoopMode.ONE -> Icons.Default.RepeatOne
                                    LoopMode.ALL -> Icons.Default.Repeat
                                    LoopMode.SHUFFLE -> Icons.Default.Shuffle
                                },
                                contentDescription = loopMode.label,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = {
                            val next = when (manualOrientation) {
                                null -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE ->
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                else -> null
                            }
                            manualOrientation = next
                            appliedOrientation = next
                            activity?.requestedOrientation = next
                                ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            indicator = when (next) {
                                null -> "自动旋转"
                                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> "横屏"
                                else -> "竖屏"
                            }
                        }) {
                            Icon(Icons.Default.ScreenRotation, "横竖屏", tint = Color.White)
                        }
                        IconButton(onClick = { settingsOpen = true }) {
                            Icon(Icons.Default.Tune, "亮度与音量", tint = Color.White)
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 110.dp),
        )
    }

    if (settingsOpen) {
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            title = { Text("亮度与音量") },
            text = {
                Column {
                    Text("亮度 ${(brightness * 100).roundToInt()}%")
                    Slider(
                        value = brightness,
                        onValueChange = { setBrightness(it) },
                        valueRange = 0.02f..1f,
                    )
                    Text("音量 ${(volume * 100).roundToInt()}%")
                    Slider(
                        value = volume,
                        onValueChange = { setVolume(it) },
                        valueRange = 0f..1f,
                    )
                    Text(
                        text = "提示：在画面左半边上下滑动调亮度，右半边调音量。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { settingsOpen = false }) { Text("完成") }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这个视频？") },
            text = { Text(current?.name ?: "") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val uri = current?.uri ?: return@TextButton
                    val sender = vm.requestDelete(listOf(uri)) ?: return@TextButton
                    deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}
