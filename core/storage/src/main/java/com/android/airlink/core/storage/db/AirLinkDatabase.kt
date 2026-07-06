package com.android.airlink.core.storage.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [TransferEntity::class, TrustedDeviceEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AirLinkDatabase : RoomDatabase() {
    abstract fun airLinkDao(): AirLinkDao
}
