package com.android.airlink.feature.receive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.TransferDirection
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.repository.AppInstaller
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReceiveViewModel @Inject constructor(
    private val transferRepository: TransferRepository,
    private val appInstaller: AppInstaller,
    discoveryRepository: DiscoveryRepository
) : ViewModel() {

    /** Emits when another phone starts connecting, a few seconds before its request arrives. */
    val incomingConnections: Flow<Unit> = discoveryRepository.observeIncomingConnections()

    private val dismissedIds = MutableStateFlow<Set<String>>(emptySet())

    /**
     * The receive-side job currently worth showing: incoming request, in-flight transfer, or its
     * final result (until dismissed).
     */
    val activeReceive: StateFlow<TransferJob?> = combine(
        transferRepository.observeActiveTransfers(),
        dismissedIds
    ) { jobs, dismissed ->
        jobs.lastOrNull { job ->
            job.direction == TransferDirection.RECEIVE &&
                job.id !in dismissed &&
                job.status in setOf(
                    TransferStatus.WAITING_FOR_ACCEPT,
                    TransferStatus.TRANSFERRING,
                    TransferStatus.SUCCESS,
                    TransferStatus.FAILED
                )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun acceptTransfer(jobId: String) {
        viewModelScope.launch {
            transferRepository.acceptTransfer(jobId)
        }
    }

    fun rejectTransfer(jobId: String) {
        viewModelScope.launch {
            transferRepository.rejectTransfer(jobId)
        }
        dismiss(jobId)
    }

    fun installApps(job: TransferJob) = appInstaller.install(job.receivedUris)

    fun cancelTransfer(jobId: String) {
        transferRepository.cancelTransfer(jobId)
    }

    fun dismiss(jobId: String) {
        dismissedIds.update { it + jobId }
    }
}
