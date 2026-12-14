package com.zhouxianglh.gallery.data

import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.zhouxianglh.gallery.model.MediaItem
import com.zhouxianglh.gallery.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import kotlin.coroutines.resume

/**
 * Write-side operations against MediaStore and the shared storage volume.
 *
 * Android 13 (API 33) scoped storage: deleting a file this app does not own needs
 * the user to confirm through a system dialog, so [buildDeleteRequest] returns an
 * IntentSender the caller must launch.
 *
 * Moving is deliberately different: a move must not ask the user to confirm a
 * deletion, so [moveItems] renames the files on disk instead. That needs
 * all-files access; without it the move is refused rather than degraded into a
 * copy plus a delete prompt.
 */
class MediaOperations(private val context: Context) {

    private val resolver get() = context.contentResolver

    /**
     * Builds the system delete-confirmation request for [uris].
     * Returns null when the list is empty.
     */
    fun buildDeleteRequest(uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createDeleteRequest(resolver, uris).intentSender
    }

    /**
     * True when files can be renamed directly, i.e. the user granted
     * "All files access" to this app.
     */
    fun canMoveWithoutPrompt(): Boolean = Environment.isExternalStorageManager()

    /**
     * Moves every item into [targetRelativePath] by renaming the file on disk and
     * rescanning the affected paths so MediaStore follows. Nothing is copied unless
     * the rename fails, and no system dialog is shown.
     */
    suspend fun moveItems(
        items: List<MediaItem>,
        targetRelativePath: String,
    ): MoveResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext MoveResult(0, emptyList())
        if (!canMoveWithoutPrompt()) {
            return@withContext MoveResult(0, emptyList(), needsAllFilesAccess = true)
        }
        val normalized = targetRelativePath.trim().trim('/')
        if (normalized.isEmpty()) return@withContext MoveResult(0, items.map { it.name })

        val root = Environment.getExternalStorageDirectory()
        val targetDir = File(root, normalized)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return@withContext MoveResult(0, items.map { it.name })
        }

        val moved = ArrayList<String>()
        val failures = ArrayList<String>()
        val scanPaths = ArrayList<String>()

        for (item in items) {
            val currentPath = item.relativePath.trim('/')
            // Already in the destination album: nothing to do.
            if (currentPath.equals(normalized, ignoreCase = true)) continue
            val source = File(root, "$currentPath/${item.name}")
            if (!source.exists()) {
                failures.add(item.name)
                continue
            }
            val dest = uniqueTarget(targetDir, item.name)
            val ok = source.renameTo(dest) || copyThenDelete(source, dest)
            if (ok) {
                moved.add(item.name)
                scanPaths.add(source.absolutePath)
                scanPaths.add(dest.absolutePath)
            } else {
                failures.add(item.name)
            }
        }

        if (scanPaths.isNotEmpty()) rescan(scanPaths)
        MoveResult(moved.size, failures)
    }

    /** Never overwrites: picks "name(1).ext", "name(2).ext", ... when needed. */
    private fun uniqueTarget(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base($n)$ext")
            n++
        }
        return candidate
    }

    /** Fallback for renames the file system refuses (for example across volumes). */
    private fun copyThenDelete(source: File, dest: File): Boolean {
        val copied = runCatching {
            source.inputStream().use { input ->
                dest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
        }.isSuccess
        if (!copied || !source.delete()) {
            // Do not leave a duplicate behind when the original survives.
            runCatching { dest.delete() }
            return false
        }
        return true
    }

    /** Waits for MediaStore to pick up the renamed files, with a short safety timeout. */
    private suspend fun rescan(paths: List<String>) {
        withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { cont ->
                var pending = paths.size
                MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, _ ->
                    pending--
                    if (pending <= 0 && cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    /** Saves a JPEG screenshot into Pictures/桃花源截图. */
    suspend fun saveScreenshot(file: File): Uri? = withContext(Dispatchers.IO) {
        val name = "screenshot_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/桃花源截图")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return@withContext null
        val ok = runCatching {
            resolver.openOutputStream(uri)?.use { out: OutputStream ->
                FileInputStream(file).use { input -> input.copyTo(out, 64 * 1024) }
            } ?: error("cannot open output")
        }.isSuccess
        if (!ok) {
            runCatching { resolver.delete(uri, null, null) }
            return@withContext null
        }
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        runCatching { resolver.update(uri, done, null, null) }
        uri
    }

    companion object {
        /**
         * Top-level directory a new album is created under, matching the media type.
         */
        fun defaultRoot(type: MediaType): String =
            if (type == MediaType.IMAGE) "Pictures" else "Movies"

        val supportsDirectDelete: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }
}

data class MoveResult(
    val movedCount: Int,
    val failures: List<String>,
    val needsAllFilesAccess: Boolean = false,
)
