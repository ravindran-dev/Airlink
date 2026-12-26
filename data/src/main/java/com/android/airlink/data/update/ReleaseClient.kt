package com.android.airlink.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

@Serializable
internal data class Release(
    @SerialName("tag_name") val tag: String,
    val body: String? = null,
    val assets: List<Asset> = emptyList()
) {
    val apk: Asset? get() = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }

    @Serializable
    data class Asset(val name: String, val size: Long, val url: String)
}

/** The version code for a tag such as v1.2.3, the same way app/build.gradle.kts makes it. */
internal fun versionCodeOf(tag: String): Long? {
    val match = Regex("""v?(\d{1,3})\.(\d{1,3})\.(\d{1,3})""").matchEntire(tag) ?: return null
    val (major, minor, patch) = match.destructured
    return major.toLong() * 1_000_000 + minor.toLong() * 1_000 + patch.toLong()
}

/** Reads releases from GitHub. */
class ReleaseClient(private val latestReleaseUrl: String, private val retryDelayMs: Long = 1_000) {

    private companion object {
        const val ATTEMPTS = 4
        const val MAX_APK_BYTES = 300L * 1024 * 1024
        const val BUFFER_SIZE = 128 * 1024
    }

    private class RetryableException(message: String) : IOException(message)

    private val json = Json { ignoreUnknownKeys = true }

    /** Null when nothing has been released yet. Drafts and pre-releases are never returned here. */
    internal suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val connection = open(latestReleaseUrl, "application/vnd.github+json")
        try {
            when (val status = connection.responseCode) {
                HttpURLConnection.HTTP_OK ->
                    json.decodeFromString<Release>(connection.inputStream.bufferedReader().use { it.readText() })
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("The update check answered $status")
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Downloads to [target], carrying on from what an earlier attempt left in [partial]. */
    internal suspend fun download(asset: Release.Asset, partial: File, target: File, onProgress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            if (asset.size !in 1..MAX_APK_BYTES) throw IOException("Unexpected update size: ${asset.size}")
            var attempt = 1
            while (true) {
                try {
                    fetch(asset, partial, onProgress)
                    break
                } catch (e: IOException) {
                    // Cancelling can close the connection, which must not count as a failed attempt.
                    ensureActive()
                    if (attempt == ATTEMPTS) throw e
                    delay(retryDelayMs shl (attempt - 1))
                    attempt++
                }
            }
            target.delete()
            if (!partial.renameTo(target)) throw IOException("Couldn't save the update")
        }

    private suspend fun fetch(asset: Release.Asset, partial: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        // Anything larger can't be the start of this file.
        if (partial.length() > asset.size) partial.delete()
        val offset = partial.length()
        if (offset == asset.size) return@withContext

        val connection = open(asset.url, "application/octet-stream")
        if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
        try {
            val status = connection.responseCode
            val resumes = status == HttpURLConnection.HTTP_PARTIAL &&
                connection.getHeaderField("Content-Range")?.startsWith("bytes $offset-") == true
            if (!resumes && status != HttpURLConnection.HTTP_OK) {
                partial.delete()
                throw RetryableException("The download answered $status")
            }
            var received = if (resumes) offset else 0L
            var reported = -1
            connection.inputStream.use { input ->
                FileOutputStream(partial, resumes).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        received += read
                        if (received > asset.size) throw IOException("The update is larger than expected")
                        output.write(buffer, 0, read)
                        val percent = (received * 100 / asset.size).toInt()
                        if (percent != reported) {
                            reported = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
            if (received != asset.size) throw RetryableException("The download stopped early")
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, accept: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
        setRequestProperty("Accept", accept)
        setRequestProperty("User-Agent", "AirLink-Android")
    }
}
