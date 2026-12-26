package com.android.airlink.domain.model

data class TransferJob(
    val id: String,
    val device: Device,
    val fileNames: List<String>,
    val totalSizeBytes: Long,
    val direction: TransferDirection,
    val status: TransferStatus,
    val bytesTransferred: Long = 0L,
    val progress: Float = 0.0f,
    val speedBytesPerSecond: Double = 0.0,
    val timeRemainingSeconds: Long = 0,
    val error: String? = null,
    // Content URIs of files saved on the receiving side, used to open them after the transfer.
    val receivedUris: List<String> = emptyList(),
    /** One size per entry of [fileNames]. */
    val fileSizes: List<Long> = emptyList(),
    /** How many files, counted from the first, have fully arrived and been checked. */
    val filesDone: Int = 0,
    val elapsedMs: Long = 0L,
    /** The transfer failed because the phones lost each other. */
    val connectionLost: Boolean = false,
    /** A small encoded picture of the first file, if it has one. */
    val preview: ByteArray? = null
) {
    /** Progress of the file at [index], from 0 to 1. */
    fun fileProgress(index: Int): Float {
        if (index < filesDone) return 1f
        val size = fileSizes.getOrNull(index)?.takeIf { it > 0 } ?: return 0f
        val before = fileSizes.take(index).sum()
        return ((bytesTransferred - before).toDouble() / size).toFloat().coerceIn(0f, 1f)
    }
}

enum class TransferDirection {
    SEND,
    RECEIVE
}

enum class TransferStatus {
    PENDING,
    PREPARING,
    WAITING_FOR_ACCEPT,
    ACCEPTED,
    REJECTED,
    TRANSFERRING,
    SUCCESS,
    FAILED,
    CANCELLED,
    PAUSED;

    /** True once nothing more will happen to the transfer. */
    val isFinished: Boolean
        get() = this == SUCCESS || this == REJECTED || this == FAILED || this == CANCELLED
}
