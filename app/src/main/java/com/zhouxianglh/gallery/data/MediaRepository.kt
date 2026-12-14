package com.zhouxianglh.gallery.data

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import com.zhouxianglh.gallery.model.AudioItem
import com.zhouxianglh.gallery.model.MediaFolder
import com.zhouxianglh.gallery.model.MediaItem
import com.zhouxianglh.gallery.model.MediaType
import com.zhouxianglh.gallery.model.SortField
import com.zhouxianglh.gallery.model.SortSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads images / videos / audio from MediaStore.
 * Everything is queried on IO and returned as plain models.
 */
class MediaRepository(private val context: Context) {

    private val imageCollection: Uri =
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    private val videoCollection: Uri =
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    private val audioCollection: Uri =
        MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    private val commonProjection = arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.BUCKET_ID,
        MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
        MediaStore.MediaColumns.RELATIVE_PATH,
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_TAKEN,
        MediaStore.MediaColumns.DATE_ADDED,
        MediaStore.MediaColumns.DATE_MODIFIED,
        MediaStore.MediaColumns.WIDTH,
        MediaStore.MediaColumns.HEIGHT,
    )

    private val videoProjection = commonProjection + MediaStore.Video.Media.DURATION

    suspend fun loadAll(type: MediaType): List<MediaItem> = withContext(Dispatchers.IO) {
        val collection = if (type == MediaType.IMAGE) imageCollection else videoCollection
        val projection = if (type == MediaType.IMAGE) commonProjection else videoProjection
        val out = ArrayList<MediaItem>(512)
        context.contentResolver.query(collection, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                readItem(c, type, collection)?.let { out.add(it) }
            }
        }
        out
    }

    suspend fun loadFolders(type: MediaType): List<MediaFolder> = withContext(Dispatchers.IO) {
        val items = loadAll(type)
        buildFolders(items, type)
    }

    /** Groups already-loaded items into folders, newest cover first. */
    fun buildFolders(items: List<MediaItem>, type: MediaType): List<MediaFolder> {
        return items.groupBy { it.folderId }
            .map { (folderId, list) ->
                val cover = list.maxByOrNull { it.dateCreated }
                MediaFolder(
                    id = folderId,
                    name = cover?.folderName ?: "未命名",
                    relativePath = cover?.relativePath ?: "",
                    count = list.size,
                    coverUri = cover?.uri,
                    coverIsVideo = cover?.type == MediaType.VIDEO,
                    type = type,
                )
            }
            .sortedByDescending { it.count }
    }

    fun sort(items: List<MediaItem>, spec: SortSpec): List<MediaItem> =
        com.zhouxianglh.gallery.model.MediaSorter.sort(items, spec)

    private fun readItem(c: Cursor, type: MediaType, collection: Uri): MediaItem? {
        val id = c.getLongOr(MediaStore.MediaColumns._ID, -1L)
        if (id < 0) return null
        val name = c.getStringOr(MediaStore.MediaColumns.DISPLAY_NAME) ?: "未命名"
        val bucketId = c.getStringOr(MediaStore.MediaColumns.BUCKET_ID) ?: "0"
        val bucketName = c.getStringOr(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        val relativePath = c.getStringOr(MediaStore.MediaColumns.RELATIVE_PATH) ?: ""
        val mime = c.getStringOr(MediaStore.MediaColumns.MIME_TYPE) ?: ""
        val size = c.getLongOr(MediaStore.MediaColumns.SIZE, 0L)
        val width = c.getIntOr(MediaStore.MediaColumns.WIDTH, 0)
        val height = c.getIntOr(MediaStore.MediaColumns.HEIGHT, 0)

        val dateTaken = c.getLongOr(MediaStore.MediaColumns.DATE_TAKEN, 0L)
        val dateAdded = c.getLongOr(MediaStore.MediaColumns.DATE_ADDED, 0L) * 1000L
        val dateModified = c.getLongOr(MediaStore.MediaColumns.DATE_MODIFIED, 0L) * 1000L
        // MediaStore has no true creation time; prefer EXIF capture time, then insertion time.
        val created = when {
            dateTaken > 0L -> dateTaken
            dateAdded > 0L -> dateAdded
            else -> dateModified
        }

        val duration = if (type == MediaType.VIDEO) {
            c.getLongOr(MediaStore.Video.Media.DURATION, 0L)
        } else 0L

        val folderName = bucketName
            ?: relativePath.trimEnd('/').substringAfterLast('/', "").ifEmpty { "内部存储" }

        return MediaItem(
            id = id,
            uri = ContentUris.withAppendedId(collection, id),
            name = name,
            folderId = bucketId,
            folderName = folderName,
            relativePath = relativePath,
            mimeType = mime,
            size = size,
            dateCreated = created,
            dateModified = if (dateModified > 0L) dateModified else created,
            width = width,
            height = height,
            durationMs = duration,
            type = type,
        )
    }

    suspend fun loadAudio(): List<AudioItem> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.IS_MUSIC,
        )
        val out = ArrayList<AudioItem>(128)
        context.contentResolver.query(
            audioCollection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLongOr(MediaStore.Audio.Media._ID, -1L)
                if (id < 0) continue
                val title = c.getStringOr(MediaStore.Audio.Media.TITLE)
                    ?: c.getStringOr(MediaStore.Audio.Media.DISPLAY_NAME)
                    ?: "未命名"
                out.add(
                    AudioItem(
                        id = id,
                        uri = ContentUris.withAppendedId(audioCollection, id),
                        title = title,
                        artist = c.getStringOr(MediaStore.Audio.Media.ARTIST) ?: "",
                        durationMs = c.getLongOr(MediaStore.Audio.Media.DURATION, 0L),
                    )
                )
            }
        }
        out
    }

    private fun Cursor.getLongOr(column: String, fallback: Long): Long {
        val idx = getColumnIndex(column)
        return if (idx < 0 || isNull(idx)) fallback else getLong(idx)
    }

    private fun Cursor.getIntOr(column: String, fallback: Int): Int {
        val idx = getColumnIndex(column)
        return if (idx < 0 || isNull(idx)) fallback else getInt(idx)
    }

    private fun Cursor.getStringOr(column: String): String? {
        val idx = getColumnIndex(column)
        return if (idx < 0 || isNull(idx)) null else getString(idx)
    }
}
