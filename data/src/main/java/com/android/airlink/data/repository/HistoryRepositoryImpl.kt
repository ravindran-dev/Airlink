package com.android.airlink.data.repository

import com.android.airlink.core.storage.db.AirLinkDao
import com.android.airlink.core.storage.db.TransferEntity
import com.android.airlink.domain.model.TransferDirection
import com.android.airlink.domain.model.TransferRecord
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepositoryImpl @Inject constructor(
    private val dao: AirLinkDao
) : HistoryRepository {

    override fun getHistory(): Flow<List<TransferRecord>> {
        return dao.getAllTransfers().map { entities ->
            entities.map { entity ->
                TransferRecord(
                    id = entity.id,
                    fileName = entity.fileName,
                    fileSize = entity.fileSize,
                    direction = TransferDirection.valueOf(entity.direction),
                    status = TransferStatus.valueOf(entity.status),
                    deviceId = entity.deviceId,
                    deviceName = entity.deviceName,
                    timestamp = entity.timestamp,
                    durationMs = entity.durationMs,
                    speedBytesPerSecond = entity.speedBytesPerSecond,
                    storagePath = entity.storagePath
                )
            }
        }
    }

    override suspend fun insertRecord(record: TransferRecord) {
        dao.insertTransfer(
            TransferEntity(
                id = record.id,
                fileName = record.fileName,
                fileSize = record.fileSize,
                direction = record.direction.name,
                status = record.status.name,
                deviceId = record.deviceId,
                deviceName = record.deviceName,
                timestamp = record.timestamp,
                durationMs = record.durationMs,
                speedBytesPerSecond = record.speedBytesPerSecond,
                storagePath = record.storagePath
            )
        )
    }

    override suspend fun clearHistory() {
        dao.clearAllHistory()
    }

    override suspend fun deleteRecord(id: String) {
        dao.deleteTransferById(id)
    }
}
