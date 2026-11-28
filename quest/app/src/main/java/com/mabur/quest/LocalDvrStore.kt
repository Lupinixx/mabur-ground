package com.mabur.quest

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LocalDvrStore(private val context: Context) {
    companion object {
        const val PUBLIC_SUBDIR = "MaburXR"
        private const val TAG = "mabur_dvr"
    }

    private val stagingDir: File by lazy {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        File(base, "mabur").apply { mkdirs() }
    }

    fun fileFor(name: String): File {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(stagingDir, safe)
    }

    fun createMediaStoreEntry(name: String): Uri? {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, safe)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$PUBLIC_SUBDIR")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        return try {
            context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        } catch (e: Exception) {
            Log.e(TAG, "createMediaStoreEntry failed for $safe", e)
            null
        }
    }

    fun openParcelFileDescriptor(uri: Uri): ParcelFileDescriptor? {
        return context.contentResolver.openFileDescriptor(uri, "rw")
    }

    fun finishMediaStoreEntry(uri: Uri, commit: Boolean) {
        try {
            if (commit) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, values, null, null)
            } else {
                context.contentResolver.delete(uri, null, null)
            }
        } catch (e: Exception) {
            Log.e(TAG, "finishMediaStoreEntry($commit) failed", e)
        }
    }

    fun publishToGallery(name: String): Uri? {
        val src = fileFor(name)
        if (!src.exists() || src.length() == 0L) return null
        val uri = createMediaStoreEntry(src.name) ?: return null
        return try {
            val out = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("openOutputStream returned null")
            out.use { dst ->
                src.inputStream().use { input -> input.copyTo(dst, 256 * 1024) }
            }
            finishMediaStoreEntry(uri, true)
            src.delete()
            Log.i(TAG, "Published ${src.name} to Movies/$PUBLIC_SUBDIR")
            uri
        } catch (e: Exception) {
            Log.e(TAG, "publishToGallery failed for ${src.name}", e)
            finishMediaStoreEntry(uri, false)
            null
        }
    }

    fun displayPath(name: String): String {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (findMediaStoreId(safe) != null) {
            return "${Environment.DIRECTORY_MOVIES}/$PUBLIC_SUBDIR/$safe"
        }
        return fileFor(safe).absolutePath
    }

    fun delete(name: String) {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val f = fileFor(safe)
        if (f.exists()) f.delete()
        val id = findMediaStoreId(safe)
        if (id != null) {
            try {
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                context.contentResolver.delete(uri, null, null)
            } catch (e: Exception) {
                Log.e(TAG, "delete MediaStore row failed for $safe", e)
            }
        }
    }

    fun listJson(): String {
        val byName = LinkedHashMap<String, Pair<Long, Long>>() // name -> (size, modifiedSec)

        try {
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED
            )
            val sel = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("${Environment.DIRECTORY_MOVIES}/$PUBLIC_SUBDIR%")
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                sel,
                args,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { c ->
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                while (c.moveToNext()) {
                    val n = c.getString(nameCol) ?: continue
                    if (!n.endsWith(".mp4")) continue
                    val sz = c.getLong(sizeCol)
                    val dt = c.getLong(dateCol)
                    if (sz > 0L) byName[n] = Pair(sz, dt)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "query MediaStore failed", e)
        }

        stagingDir.listFiles { f -> f.isFile && f.name.endsWith(".mp4") }?.forEach { f ->
            if (!byName.containsKey(f.name)) {
                byName[f.name] = Pair(f.length(), f.lastModified() / 1000L)
            }
        }

        val sorted = byName.entries.sortedByDescending { it.key }
        val arr = JSONArray()
        var used = 0L
        for ((name, meta) in sorted) {
            used += meta.first
            arr.put(JSONObject().put("name", name).put("size", meta.first))
        }

        val statPath = Environment.getExternalStorageDirectory()?.absolutePath ?: stagingDir.absolutePath
        val stat = StatFs(statPath)
        val freeBytes = stat.availableBytes
        val storage = "${formatBytes(used)} used · ${formatBytes(freeBytes)} free · Movies/$PUBLIC_SUBDIR"
        val warn = if (freeBytes < (1L shl 30)) {
            "Low device storage: ~${freeBytes / (1024 * 1024)} MB free"
        } else {
            JSONObject.NULL
        }
        return JSONObject()
            .put("available", true)
            .put("items", arr)
            .put("storage", storage)
            .put("warn", warn)
            .toString()
    }

    private fun findMediaStoreId(safeName: String): Long? {
        return try {
            val projection = arrayOf(MediaStore.Video.Media._ID)
            val sel = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.DISPLAY_NAME} = ?"
            val args = arrayOf("${Environment.DIRECTORY_MOVIES}/$PUBLIC_SUBDIR%", safeName)
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                sel,
                args,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatBytes(b: Long): String {
        return when {
            b >= (1L shl 30) -> "%.1f GB".format(b.toDouble() / (1L shl 30))
            b >= (1L shl 20) -> "%.1f MB".format(b.toDouble() / (1L shl 20))
            b >= 1024 -> "%.0f KB".format(b.toDouble() / 1024.0)
            else -> "$b B"
        }
    }
}
