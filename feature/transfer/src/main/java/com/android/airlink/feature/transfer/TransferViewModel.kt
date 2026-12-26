package com.android.airlink.feature.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.PickedFile
import com.android.airlink.domain.model.Proximity
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.ProfileRepository
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Waiting for the phones to touch. */
data class BringTogether(
    /** Null until a phone is found, when no phone was chosen beforehand. */
    val target: Device?,
    val proximity: Proximity?,
    /** The phones touched, or "Send now" was tapped, but no phone was close enough to pick. */
    val missed: Boolean = false
)

@HiltViewModel
class TransferViewModel @Inject constructor(
    private val transferRepository: TransferRepository,
    private val discoveryRepository: DiscoveryRepository,
    private val bumpDetector: BumpDetector,
    profileRepository: ProfileRepository
) : ViewModel() {

    private companion object {
        // Stricter than "very close", because the touch itself picks the phone: it has to be the
        // one we just touched, not another one lying nearby.
        const val CONTACT_DBM = -50
    }

    val myName: StateFlow<String> = profileRepository.getDeviceName()
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _files = MutableStateFlow<List<PickedFile>>(emptyList())
    val files: StateFlow<List<PickedFile>> = _files.asStateFlow()

    /** Null once sending has started. */
    private val _bringTogether = MutableStateFlow<BringTogether?>(null)
    val bringTogether: StateFlow<BringTogether?> = _bringTogether.asStateFlow()

    private val _currentJob = MutableStateFlow<TransferJob?>(null)
    val currentJob: StateFlow<TransferJob?> = _currentJob.asStateFlow()

    /** True if the current transfer was started by touching the phones. */
    private val _touched = MutableStateFlow(false)
    val touched: StateFlow<Boolean> = _touched.asStateFlow()

    private var uris: List<String> = emptyList()
    private var chosen: Device? = null
    private var watcher: Job? = null
    private var sending: Job? = null

    /**
     * Waits for the phones to touch, then sends. Without a [device], whichever phone is touched
     * receives the files.
     */
    fun prepare(device: Device?, fileUris: List<String>) {
        // Called again after a rotation.
        if (uris.isNotEmpty()) return
        uris = fileUris
        chosen = device
        _bringTogether.value = BringTogether(device, device?.rssi?.let { Proximity.of(it) })
        viewModelScope.launch { _files.value = transferRepository.describeFiles(fileUris) }

        discoveryRepository.startDiscovery()
        watcher = viewModelScope.launch {
            launch { discoveryRepository.observeNearbyDevices().collect(::onNearbyChanged) }
            bumpDetector.bumps().collect { onTouch() }
        }
    }

    private fun onNearbyChanged(devices: List<Device>) {
        val chosenId = chosen?.id
        val found = if (chosenId != null) devices.firstOrNull { it.id == chosenId } else devices.maxByOrNull { it.rssi ?: Int.MIN_VALUE }
        _bringTogether.update { state ->
            when {
                state == null -> null
                // Keep showing a chosen phone that has briefly dropped out.
                found == null -> state.copy(target = chosen, proximity = if (chosen != null) state.proximity else null)
                else -> BringTogether(
                    target = found,
                    proximity = Proximity.of(found.rssi, state.proximity.takeIf { state.target?.id == found.id }),
                    missed = state.missed && (found.rssi ?: Int.MIN_VALUE) < CONTACT_DBM
                )
            }
        }
    }

    private fun onTouch() {
        val state = _bringTogether.value ?: return
        val rssi = state.target?.rssi
        val isMatch = if (chosen != null) {
            // With no reading yet, trust the touch rather than leaving the user stuck.
            rssi == null || rssi >= Proximity.VERY_CLOSE_DBM
        } else {
            rssi != null && rssi >= CONTACT_DBM
        }
        when {
            isMatch -> start(state.target ?: return, touched = true)
            // A phone already chosen just needs to come closer, which the screen says anyway.
            chosen == null -> _bringTogether.value = state.copy(missed = true)
        }
    }

    /** For when touching the phones isn't practical. */
    fun sendNow() {
        val state = _bringTogether.value ?: return
        val target = state.target
        if (target == null) _bringTogether.value = state.copy(missed = true) else start(target, touched = false)
    }

    fun tryFindingAgain() {
        _bringTogether.update { it?.copy(missed = false) }
        discoveryRepository.refreshDiscovery()
    }

    /** Sends whatever hasn't arrived yet to the same phone. */
    fun sendRemaining() {
        val job = _currentJob.value?.takeIf { it.status.isFinished } ?: return
        uris = uris.drop(job.filesDone)
        _files.update { it.drop(job.filesDone) }
        start(job.device, touched = false)
    }

    private fun start(device: Device, touched: Boolean) {
        watcher?.cancel()
        _touched.value = touched
        _currentJob.value = null
        _bringTogether.value = null
        sending?.cancel()
        sending = viewModelScope.launch {
            transferRepository.sendFiles(device, uris).collect { _currentJob.value = it }
        }
    }

    fun cancelTransfer() {
        _currentJob.value?.let { transferRepository.cancelTransfer(it.id) }
    }

    override fun onCleared() {
        // Leaving the screen stops the transfer; there is no way back to its progress.
        _currentJob.value?.takeIf { !it.status.isFinished }?.let { transferRepository.cancelTransfer(it.id) }
        super.onCleared()
    }
}
