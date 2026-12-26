package com.android.airlink.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.TransferRecord
import com.android.airlink.domain.repository.AppInstaller
import com.android.airlink.domain.repository.HistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val appInstaller: AppInstaller
) : ViewModel() {

    /** Null until the history has been read. */
    val historyRecords: StateFlow<List<TransferRecord>?> = historyRepository.getHistory()
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory()
        }
    }

    fun installApp(record: TransferRecord) = appInstaller.install(listOf(record.storagePath))

    fun deleteRecord(id: String) {
        viewModelScope.launch {
            historyRepository.deleteRecord(id)
        }
    }
}
