package com.zhouxianglh.gallery.ui

import android.app.Application
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zhouxianglh.gallery.data.KeyedImage
import com.zhouxianglh.gallery.data.MediaOperations
import com.zhouxianglh.gallery.data.MediaRepository
import com.zhouxianglh.gallery.data.PerceptualHasher
import com.zhouxianglh.gallery.data.Prefs
import com.zhouxianglh.gallery.model.MediaFolder
import com.zhouxianglh.gallery.model.MediaItem
import com.zhouxianglh.gallery.model.MediaType
import com.zhouxianglh.gallery.model.SortField
import com.zhouxianglh.gallery.model.SortSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DupGroup(
    val id: String,
    val items: List<MediaItem>,
    val bestId: Long,
)

data class GalleryUiState(
    val loading: Boolean = false,
    val images: List<MediaItem> = emptyList(),
    val videos: List<MediaItem> = emptyList(),
    val imageFolders: List<MediaFolder> = emptyList(),
    val videoFolders: List<MediaFolder> = emptyList(),
    val imageSort: SortSpec = SortSpec(),
    val videoSort: SortSpec = SortSpec(),
    val gridColumns: Int = 3,
    val folderColumns: Int = 2,
    val message: String? = null,
    // duplicate scan
    val scanning: Boolean = false,
    val scanProgress: Float = 0f,
    val scanTotal: Int = 0,
    val dupGroups: List<DupGroup> = emptyList(),
)

class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = MediaRepository(app)
    private val ops = MediaOperations(app)
    private val hasher = PerceptualHasher(app)
    private val prefs = Prefs(app)

    private val _state = MutableStateFlow(
        GalleryUiState(
            imageSort = normalizeSort(MediaType.IMAGE, prefs.sortSpec(Prefs.SORT_IMAGES)),
            videoSort = normalizeSort(MediaType.VIDEO, prefs.sortSpec(Prefs.SORT_VIDEOS)),
            gridColumns = prefs.gridColumns,
            folderColumns = prefs.folderColumns,
        )
    )
    val state: StateFlow<GalleryUiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    fun prefs(): Prefs = prefs

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            runCatching {
                val images = repo.loadAll(MediaType.IMAGE)
                val videos = repo.loadAll(MediaType.VIDEO)
                images to videos
            }.onSuccess { (images, videos) ->
                _state.update {
                    it.copy(
                        loading = false,
                        images = images,
                        videos = videos,
                        imageFolders = repo.buildFolders(images, MediaType.IMAGE),
                        videoFolders = repo.buildFolders(videos, MediaType.VIDEO),
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(loading = false, message = "读取媒体失败：${e.message}") }
            }
        }
    }

    fun itemsIn(type: MediaType, folderId: String?): List<MediaItem> {
        val all = if (type == MediaType.IMAGE) _state.value.images else _state.value.videos
        val filtered = if (folderId == null) all else all.filter { it.folderId == folderId }
        val spec = if (type == MediaType.IMAGE) _state.value.imageSort else _state.value.videoSort
        return repo.sort(filtered, spec)
    }

    fun setSort(type: MediaType, spec: SortSpec) {
        val normalized = normalizeSort(type, spec)
        if (type == MediaType.IMAGE) {
            prefs.saveSortSpec(Prefs.SORT_IMAGES, normalized)
            _state.update { it.copy(imageSort = normalized) }
        } else {
            prefs.saveSortSpec(Prefs.SORT_VIDEOS, normalized)
            _state.update { it.copy(videoSort = normalized) }
        }
    }

    private fun normalizeSort(type: MediaType, spec: SortSpec): SortSpec {
        val field = if (type == MediaType.IMAGE && spec.field == SortField.DURATION) {
            SortField.DATE_CREATED
        } else {
            spec.field
        }
        return spec.copy(
            field = field,
            groupByDay = spec.groupByDay && field == SortField.DATE_CREATED,
        )
    }

    fun setGridColumns(columns: Int) {
        prefs.gridColumns = columns
        _state.update { it.copy(gridColumns = prefs.gridColumns) }
    }

    fun setFolderColumns(columns: Int) {
        prefs.folderColumns = columns
        _state.update { it.copy(folderColumns = prefs.folderColumns) }
    }

    fun showMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    // ---------- delete / move ----------

    fun requestDelete(uris: List<Uri>): IntentSender? = ops.buildDeleteRequest(uris)

    /** Moving never shows a delete prompt, so it needs all-files access. */
    fun canMoveWithoutPrompt(): Boolean = ops.canMoveWithoutPrompt()

    fun lastMoveTarget(type: MediaType): String? = prefs.lastMoveTarget(type)

    fun moveItems(
        items: List<MediaItem>,
        targetRelativePath: String,
        type: MediaType,
        onDone: (com.zhouxianglh.gallery.data.MoveResult?) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching { ops.moveItems(items, targetRelativePath) }.getOrNull()
            if (result == null) {
                _state.update { it.copy(message = "移动失败") }
            } else if (result.movedCount > 0) {
                prefs.saveLastMoveTarget(type, targetRelativePath)
            }
            onDone(result)
        }
    }

    /**
     * Albums of [type] offered as move destinations. Re-reads the library so
     * albums created while the app was open show up.
     */
    suspend fun albumsFor(type: MediaType): List<MediaFolder> {
        val items = runCatching { repo.loadAll(type) }.getOrNull() ?: return emptyList()
        val folders = repo.buildFolders(items, type)
        _state.update {
            if (type == MediaType.IMAGE) {
                it.copy(images = items, imageFolders = folders)
            } else {
                it.copy(videos = items, videoFolders = folders)
            }
        }
        return folders
    }

    suspend fun audioTracks(): List<com.zhouxianglh.gallery.model.AudioItem> = repo.loadAudio()

    fun saveScreenshot(file: java.io.File, onDone: (Uri?) -> Unit) {
        viewModelScope.launch {
            val uri = runCatching { ops.saveScreenshot(file) }.getOrNull()
            onDone(uri)
            _state.update {
                it.copy(
                    message = if (uri != null) "截图已保存到 Pictures/桃花源截图" else "截图保存失败"
                )
            }
        }
    }

    // ---------- duplicates ----------

    fun startDuplicateScan(threshold: Int = PerceptualHasher.DEFAULT_THRESHOLD) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _state.update {
                it.copy(scanning = true, scanProgress = 0f, scanTotal = 0, dupGroups = emptyList())
            }

            // Re-read the library so pictures added while the app was open are included.
            val items = runCatching { repo.loadAll(MediaType.IMAGE) }.getOrNull()
            if (items == null) {
                _state.update { it.copy(scanning = false, message = "读取图片失败") }
                return@launch
            }
            _state.update {
                it.copy(
                    images = items,
                    imageFolders = repo.buildFolders(items, MediaType.IMAGE),
                    scanTotal = items.size,
                )
            }
            if (items.isEmpty()) {
                _state.update { it.copy(scanning = false, message = "没有可扫描的图片") }
                return@launch
            }

            val keyed = items.map {
                KeyedImage(it.id, it.uri, "${it.id}_${it.size}_${it.dateModified}")
            }
            val fingerprints = HashMap<String, com.zhouxianglh.gallery.data.Fingerprint>(keyed.size)
            var done = 0
            for (k in keyed) {
                hasher.fingerprint(k)?.let { fingerprints[k.cacheKey] = it }
                done++
                if (done % 8 == 0 || done == keyed.size) {
                    _state.update { it.copy(scanProgress = done.toFloat() / keyed.size) }
                }
            }

            val byId = items.associateBy { it.id }
            val ignored = prefs.ignoredGroups()
            val groups = PerceptualHasher.group(keyed, fingerprints, threshold)
                .map { cluster ->
                    val members = cluster.mapNotNull { byId[it.id] }
                        .sortedByDescending { it.pixels }
                    val best = members.firstOrNull()
                    DupGroup(
                        id = members.map { it.id }.sorted().joinToString("-"),
                        items = members,
                        bestId = best?.id ?: -1L,
                    )
                }
                .filter { it.items.size > 1 && it.id !in ignored }
                .sortedByDescending { it.items.size }

            _state.update {
                it.copy(scanning = false, scanProgress = 1f, dupGroups = groups)
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        _state.update { it.copy(scanning = false) }
    }

    fun ignoreGroup(groupId: String) {
        prefs.ignoreGroup(groupId)
        _state.update { it.copy(dupGroups = it.dupGroups.filterNot { g -> g.id == groupId }) }
    }

    fun resetIgnoredGroups() {
        prefs.clearIgnoredGroups()
    }

    fun context(): Context = getApplication()
}
