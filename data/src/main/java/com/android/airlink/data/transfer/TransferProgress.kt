package com.android.airlink.data.transfer

import com.android.airlink.domain.model.TransferJob

/** Tracks bytes moved and limits how often progress is published to the UI and notification. */
internal class TransferProgress(
    private val totalBytes: Long,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val startedAt = now()
    private var lastPublishedAt = 0L

    var bytes = 0L
        private set

    val elapsedMs: Long get() = now() - startedAt

    val bytesPerSecond: Double
        get() = elapsedMs.let { if (it > 0) bytes * 1000.0 / it else 0.0 }

    /** Adds [count] bytes; returns true when it is time to publish an update. */
    fun add(count: Int): Boolean {
        bytes += count
        val time = now()
        if (bytes < totalBytes && time - lastPublishedAt < PUBLISH_INTERVAL_MS) return false
        lastPublishedAt = time
        return true
    }

    fun applyTo(job: TransferJob): TransferJob {
        val speed = bytesPerSecond
        return job.copy(
            bytesTransferred = bytes,
            progress = if (totalBytes > 0) (bytes.toDouble() / totalBytes).toFloat() else 0f,
            elapsedMs = elapsedMs,
            speedBytesPerSecond = speed,
            timeRemainingSeconds = if (speed > 0) ((totalBytes - bytes) / speed).toLong() else 0L
        )
    }

    private companion object {
        const val PUBLISH_INTERVAL_MS = 100L
    }
}
