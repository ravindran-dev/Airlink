package com.android.airlink.core.storage.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trusted_devices")
data class TrustedDeviceEntity(
    @PrimaryKey
    val deviceId: String,
    val deviceName: String,
    val publicKeyBase64: String,
    val addedAt: Long
)
