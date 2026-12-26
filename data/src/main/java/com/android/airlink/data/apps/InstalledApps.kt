package com.android.airlink.data.apps

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import com.android.airlink.domain.model.PickedFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

/** Reads installed apps as files that can be sent. */
class InstalledApps @Inject constructor(@ApplicationContext private val context: Context) {

    private fun info(packageName: String) = try {
        context.packageManager.getApplicationInfo(packageName, 0)
    } catch (e: PackageManager.NameNotFoundException) {
        throw FileNotFoundException("$packageName is not installed").apply { initCause(e) }
    }

    @Throws(IOException::class)
    fun describe(packageName: String): PickedFile {
        val info = info(packageName)
        val label = context.packageManager.getApplicationLabel(info).toString().ifBlank { packageName }
        val parts = info.splitSourceDirs.orEmpty()
        return if (parts.isEmpty()) {
            PickedFile("$label.apk", File(info.sourceDir).length())
        } else {
            PickedFile("$label.apks", archive(info.sourceDir, parts).size)
        }
    }

    @Throws(IOException::class)
    fun open(packageName: String): InputStream {
        val info = info(packageName)
        val parts = info.splitSourceDirs.orEmpty()
        return if (parts.isEmpty()) File(info.sourceDir).inputStream() else archive(info.sourceDir, parts).open()
    }

    fun icon(packageName: String, size: Int): Bitmap =
        context.packageManager.getApplicationIcon(info(packageName)).toBitmap(size, size)

    private fun archive(base: String, parts: Array<out String>) = try {
        StoredZip((listOf(base) + parts).map { File(it) }.map { it.name to it })
    } catch (e: IllegalArgumentException) {
        throw IOException(e)
    }
}
