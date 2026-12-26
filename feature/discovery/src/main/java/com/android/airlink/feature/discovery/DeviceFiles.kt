package com.android.airlink.feature.discovery

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/** Folders that can be shown inside the app. Android keeps the rest behind its own file picker. */
enum class Folder(val title: String) { RECEIVED("Received"), IMAGES("Images"), VIDEOS("Videos"), MUSIC("Music") }

data class DeviceFile(val uri: String, val name: String, val sizeBytes: Long, val modifiedMs: Long)

class DeviceFiles @Inject constructor(@ApplicationContext private val context: Context) {

    /** Newest first. */
    suspend fun list(folder: Folder): List<DeviceFile> = withContext(Dispatchers.IO) {
        try {
            query(folder)
        } catch (e: SecurityException) {
            Timber.w(e, "No access to $folder")
            emptyList()
        }
    }

    private fun query(folder: Folder): List<DeviceFile> {
        val columns = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        val (source, filter, arguments) = sourceOf(folder)
        return context.contentResolver.query(
            source, columns, filter, arguments, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        )?.use { it.toFiles(source) }.orEmpty()
    }

    private fun sourceOf(folder: Folder): Triple<Uri, String?, Array<String>?> = when (folder) {
        Folder.IMAGES -> Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null)
        Folder.VIDEOS -> Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null)
        Folder.MUSIC -> Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null)
        Folder.RECEIVED -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Triple(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?",
                arrayOf(context.packageName)
            )
        } else {
            @Suppress("DEPRECATION")
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).path
            @Suppress("DEPRECATION")
            Triple(MediaStore.Files.getContentUri("external"), "${MediaStore.MediaColumns.DATA} LIKE ?", arrayOf("$downloads/%"))
        }
    }

    private fun Cursor.toFiles(source: Uri): List<DeviceFile> = buildList {
        while (moveToNext()) {
            val name = getString(1) ?: continue
            // Empty entries are folders or files still being written.
            val size = getLong(2).takeIf { it > 0 } ?: continue
            add(DeviceFile(ContentUris.withAppendedId(source, getLong(0)).toString(), name, size, getLong(3) * 1000))
        }
    }
}
