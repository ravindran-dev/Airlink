package com.android.airlink.domain.repository

import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.TransferJob
import kotlinx.coroutines.flow.Flow

interface TransferRepository {
    fun sendFiles(device: Device, fileUris: List<String>): Flow<TransferJob>
    fun acceptTransfer(jobId: String)
    fun rejectTransfer(jobId: String)
    fun cancelTransfer(jobId: String)
    fun observeActiveTransfers(): Flow<List<TransferJob>>
    fun observeIncomingTransferRequest(): Flow<TransferJob?>
}
