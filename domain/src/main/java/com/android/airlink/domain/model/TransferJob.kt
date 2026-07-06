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
    val receivedUris: List<String> = emptyList()
)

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
    PAUSED
}
