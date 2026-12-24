package com.zhouxianglh.gallery.model

import android.net.Uri

enum class MediaType { IMAGE, VIDEO }

/** One image or video row from MediaStore. */
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val folderId: String,
    val folderName: String,
    val relativePath: String,
    val mimeType: String,
    val size: Long,
    val dateCreated: Long,
    val dateModified: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val type: MediaType,
) {
    val pixels: Long get() = width.toLong() * height.toLong()

    /** 2026-12-11 style key used to group by day. */
    fun dayKey(): String = DateUtil.dayKey(dateCreated)

    fun displayDate(): String = DateUtil.formatDateTime(dateCreated)
}

/** A folder that contains media, derived from MediaStore bucket columns. */
data class MediaFolder(
    val id: String,
    val name: String,
    val relativePath: String,
    val count: Int,
    val coverUri: Uri?,
    val coverIsVideo: Boolean,
    val type: MediaType,
)

enum class SortField(val label: String) {
    DATE_CREATED("创建时间"),
    DATE_MODIFIED("修改时间"),
    SIZE("文件大小"),
    DURATION("视频时长"),
}

enum class SortOrder(val label: String) {
    DESC("降序"),
    ASC("升序"),
}

data class SortSpec(
    val field: SortField = SortField.DATE_CREATED,
    val order: SortOrder = SortOrder.DESC,
    val groupByDay: Boolean = false,
)

/** One audio track offered as slideshow background music. */
data class AudioItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val durationMs: Long,
)
