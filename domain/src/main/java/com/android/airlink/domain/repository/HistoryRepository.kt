package com.android.airlink.domain.repository

import com.android.airlink.domain.model.TransferRecord
import kotlinx.coroutines.flow.Flow

interface HistoryRepository {
    fun getHistory(): Flow<List<TransferRecord>>
    suspend fun insertRecord(record: TransferRecord)
    suspend fun clearHistory()
    suspend fun deleteRecord(id: String)
}
