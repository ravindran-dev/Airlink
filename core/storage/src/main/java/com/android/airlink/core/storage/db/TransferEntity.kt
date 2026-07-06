package com.android.airlink.core.storage.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transfer_history")
data class TransferEntity(
    @PrimaryKey
    val id: String,
    val fileName: String,
    val fileSize: Long,
    val direction: String, // "SEND" or "RECEIVE"
    val status: String,    // "SUCCESS", "FAILED", "CANCELLED"
    val deviceId: String,
    val deviceName: String,
    val timestamp: Long,
    val durationMs: Long,
    val speedBytesPerSecond: Double,
    val storagePath: String
)
