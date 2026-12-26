package com.android.airlink.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.UpdateState
import com.android.airlink.domain.repository.TransferRepository
import com.android.airlink.domain.repository.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared by the settings row and the sheet, so it belongs to the activity. */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updates: UpdateRepository,
    transfers: TransferRepository
) : ViewModel() {

    val state: StateFlow<UpdateState> = updates.state

    private val isOpen = MutableStateFlow(false)
    private var download: Job? = null

    /** Never during a transfer: installing closes the app. */
    val isSheetVisible: StateFlow<Boolean> = combine(isOpen, transfers.observeActiveTransfers()) { open, jobs ->
        open && jobs.all { it.status.isFinished }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        // Once per start of the app. "Not now" lasts until the next one.
        check()
    }

    /** What tapping the settings row does. */
    fun checkOrOpen() {
        when (state.value) {
            is UpdateState.Available, is UpdateState.Downloading, is UpdateState.Ready, is UpdateState.Failed -> isOpen.value = true
            else -> check()
        }
    }

    private fun check() {
        viewModelScope.launch {
            updates.check()
            if (state.value is UpdateState.Available) isOpen.value = true
        }
    }

    fun startDownload() {
        if (download?.isActive == true) return
        download = viewModelScope.launch { updates.download() }
    }

    fun dismiss() {
        isOpen.value = false
        download?.cancel()
    }
}
