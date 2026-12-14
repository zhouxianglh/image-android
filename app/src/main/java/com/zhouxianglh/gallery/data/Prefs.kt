package com.zhouxianglh.gallery.data

import android.content.Context
import android.content.SharedPreferences
import com.zhouxianglh.gallery.model.MediaType
import com.zhouxianglh.gallery.model.SortField
import com.zhouxianglh.gallery.model.SortOrder
import com.zhouxianglh.gallery.model.SortSpec

/** Small persistent settings: grid density, sort order, slideshow options, ignored dup groups. */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("taohuayuan_gallery", Context.MODE_PRIVATE)

    var gridColumns: Int
        get() = sp.getInt(KEY_COLUMNS, 3).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        set(value) = sp.edit().putInt(KEY_COLUMNS, value.coerceIn(MIN_COLUMNS, MAX_COLUMNS)).apply()

    /** Folder cards use their own density so they do not fight the media grid. */
    var folderColumns: Int
        get() = sp.getInt(KEY_FOLDER_COLUMNS, 2).coerceIn(MIN_FOLDER_COLUMNS, MAX_FOLDER_COLUMNS)
        set(value) = sp.edit()
            .putInt(KEY_FOLDER_COLUMNS, value.coerceIn(MIN_FOLDER_COLUMNS, MAX_FOLDER_COLUMNS))
            .apply()

    fun sortSpec(key: String): SortSpec {
        val field = runCatching {
            SortField.valueOf(sp.getString("${key}_field", SortField.DATE_CREATED.name)!!)
        }.getOrDefault(SortField.DATE_CREATED)
        val order = runCatching {
            SortOrder.valueOf(sp.getString("${key}_order", SortOrder.DESC.name)!!)
        }.getOrDefault(SortOrder.DESC)
        val group = sp.getBoolean("${key}_group", false)
        return SortSpec(field, order, group && field == SortField.DATE_CREATED)
    }

    fun saveSortSpec(key: String, spec: SortSpec) {
        sp.edit()
            .putString("${key}_field", spec.field.name)
            .putString("${key}_order", spec.order.name)
            .putBoolean("${key}_group", spec.groupByDay)
            .apply()
    }

    var slideshowIntervalSec: Int
        get() = sp.getInt(KEY_SLIDE_INTERVAL, 4).coerceIn(2, 30)
        set(value) = sp.edit().putInt(KEY_SLIDE_INTERVAL, value.coerceIn(2, 30)).apply()

    var slideshowRandom: Boolean
        get() = sp.getBoolean(KEY_SLIDE_RANDOM, false)
        set(value) = sp.edit().putBoolean(KEY_SLIDE_RANDOM, value).apply()

    var slideshowMusicUri: String?
        get() = sp.getString(KEY_SLIDE_MUSIC, null)
        set(value) = sp.edit().putString(KEY_SLIDE_MUSIC, value).apply()

    var slideshowMusicTitle: String?
        get() = sp.getString(KEY_SLIDE_MUSIC_TITLE, null)
        set(value) = sp.edit().putString(KEY_SLIDE_MUSIC_TITLE, value).apply()

    var videoLoopMode: String
        get() = sp.getString(KEY_VIDEO_LOOP, "ALL") ?: "ALL"
        set(value) = sp.edit().putString(KEY_VIDEO_LOOP, value).apply()

    /** Stable ids of duplicate groups the user chose to ignore. */
    fun ignoredGroups(): Set<String> = sp.getStringSet(KEY_IGNORED_GROUPS, emptySet()) ?: emptySet()

    fun ignoreGroup(groupId: String) {
        val current = ignoredGroups().toMutableSet()
        current.add(groupId)
        sp.edit().putStringSet(KEY_IGNORED_GROUPS, current).apply()
    }

    fun clearIgnoredGroups() {
        sp.edit().remove(KEY_IGNORED_GROUPS).apply()
    }

    /** Album the files were moved to last time, so it can be offered first. */
    fun lastMoveTarget(type: MediaType): String? =
        sp.getString(if (type == MediaType.IMAGE) KEY_LAST_MOVE_IMAGE else KEY_LAST_MOVE_VIDEO, null)

    fun saveLastMoveTarget(type: MediaType, relativePath: String) {
        sp.edit()
            .putString(
                if (type == MediaType.IMAGE) KEY_LAST_MOVE_IMAGE else KEY_LAST_MOVE_VIDEO,
                relativePath.trim().trim('/'),
            )
            .apply()
    }

    companion object {
        const val MIN_COLUMNS = 1
        const val MAX_COLUMNS = 8
        const val MIN_FOLDER_COLUMNS = 2
        const val MAX_FOLDER_COLUMNS = 5
        const val SORT_IMAGES = "sort_images"
        const val SORT_VIDEOS = "sort_videos"

        private const val KEY_COLUMNS = "grid_columns"
        private const val KEY_FOLDER_COLUMNS = "folder_columns"
        private const val KEY_SLIDE_INTERVAL = "slide_interval"
        private const val KEY_SLIDE_RANDOM = "slide_random"
        private const val KEY_SLIDE_MUSIC = "slide_music_uri"
        private const val KEY_SLIDE_MUSIC_TITLE = "slide_music_title"
        private const val KEY_VIDEO_LOOP = "video_loop"
        private const val KEY_IGNORED_GROUPS = "ignored_dup_groups"
        private const val KEY_LAST_MOVE_IMAGE = "last_move_image"
        private const val KEY_LAST_MOVE_VIDEO = "last_move_video"
    }
}
