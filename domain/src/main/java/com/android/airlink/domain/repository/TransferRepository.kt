package com.android.airlink.domain.repository

import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.PickedFile
import com.android.airlink.domain.model.TransferJob
import kotlinx.coroutines.flow.Flow

interface TransferRepository {
    /** Names and sizes to show before sending. */
    suspend fun describeFiles(fileUris: List<String>): List<PickedFile>
    /** A small encoded picture of the file, or null if it has none. */
    suspend fun loadPreview(fileUri: String): ByteArray?
    fun sendFiles(device: Device, fileUris: List<String>): Flow<TransferJob>
    fun acceptTransfer(jobId: String)
    fun rejectTransfer(jobId: String)
    fun cancelTransfer(jobId: String)
    fun observeActiveTransfers(): Flow<List<TransferJob>>
    fun observeIncomingTransferRequest(): Flow<TransferJob?>
}
