package com.android.airlink.data.transfer

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Size
import com.android.airlink.data.apps.InstalledApps
import com.android.airlink.domain.model.appPackageOf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/** Largest preview sent or accepted. */
const val MAX_PREVIEW_BYTES = 96 * 1024

/** Makes the small pictures that travel ahead of the files. */
class Previews @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apps: InstalledApps
) {
    private companion object {
        const val SIZE = 320
        const val ICON_SIZE = 192
    }

    suspend fun load(fileUri: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            bitmapOf(fileUri)?.let(::encode)?.takeIf { it.size <= MAX_PREVIEW_BYTES }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Many files have no picture, and providers fail in their own ways. An icon does too.
            Timber.d("No preview: ${e.message}")
            null
        }
    }

    private fun bitmapOf(fileUri: String): Bitmap? {
        appPackageOf(fileUri)?.let { return apps.icon(it, ICON_SIZE) }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return context.contentResolver.loadThumbnail(Uri.parse(fileUri), Size(SIZE, SIZE), null)
    }

    private fun encode(bitmap: Bitmap): ByteArray {
        @Suppress("DEPRECATION") // The replacement needs Android 11.
        val format = Bitmap.CompressFormat.WEBP
        return ByteArrayOutputStream().also { bitmap.compress(format, 75, it) }.toByteArray()
    }
}
