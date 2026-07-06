package com.android.airlink.domain.model

data class TransferRecord(
    val id: String,
    val fileName: String,
    val fileSize: Long,
    val direction: TransferDirection,
    val status: TransferStatus,
    val deviceId: String,
    val deviceName: String,
    val timestamp: Long,
    val durationMs: Long,
    val speedBytesPerSecond: Double,
    val storagePath: String
)
