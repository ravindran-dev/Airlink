package com.android.airlink.feature.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TransferViewModel @Inject constructor(
    private val transferRepository: TransferRepository,
    private val discoveryRepository: DiscoveryRepository,
    private val bumpDetector: BumpDetector
) : ViewModel() {

    companion object {
        // Gate used when a specific device was already chosen from the list.
        private const val RSSI_NEAR_DBM = -55
        // Stricter gate for "identify by touch" mode, since the bump itself picks the device —
        // we want higher confidence that this really is the phone we just touched, not some
        // other AirLink device merely sitting nearby.
        private const val RSSI_CONTACT_DBM = -50
        private const val BUMP_MISSED_RESET_MS = 1800L
    }

    private val _currentJob = MutableStateFlow<TransferJob?>(null)
    val currentJob: StateFlow<TransferJob?> = _currentJob.asStateFlow()

    /** True while waiting for the user to bring the phones together (device already chosen). */
    private val _awaitingBump = MutableStateFlow(false)
    val awaitingBump: StateFlow<Boolean> = _awaitingBump.asStateFlow()

    /** True while waiting for contact with ANY nearby device (NameDrop-style — no device chosen yet). */
    private val _awaitingContact = MutableStateFlow(false)
    val awaitingContact: StateFlow<Boolean> = _awaitingContact.asStateFlow()

    /** Live RSSI of the current target (chosen device, or the closest nearby device in contact mode). */
    private val _targetRssi = MutableStateFlow<Int?>(null)
    val targetRssi: StateFlow<Int?> = _targetRssi.asStateFlow()

    /** Name of the current target, shown once identified. */
    private val _targetDeviceName = MutableStateFlow<String?>(null)
    val targetDeviceName: StateFlow<String?> = _targetDeviceName.asStateFlow()

    /** Set for one frame when the bump fires, so the UI can play haptics/pulse. */
    private val _bumpTriggered = MutableStateFlow(false)
    val bumpTriggered: StateFlow<Boolean> = _bumpTriggered.asStateFlow()

    /** Set briefly when a bump fires in contact mode but no device was close enough to identify. */
    private val _bumpMissed = MutableStateFlow(false)
    val bumpMissed: StateFlow<Boolean> = _bumpMissed.asStateFlow()

    private var armedDevice: Device? = null
    private var armedUris: List<String> = emptyList()
    private var bumpWatcher: Job? = null
    private var latestNearby: List<Device> = emptyList()

    /**
     * Device-first flow: a specific device was already tapped from the list. The transfer starts
     * when the phones are brought together (or via the "Send Now" fallback).
     */
    fun armBumpToSend(device: Device, fileUris: List<String>) {
        if (_awaitingBump.value || _awaitingContact.value || _currentJob.value != null) return
        armedDevice = device
        armedUris = fileUris
        _awaitingBump.value = true
        _targetRssi.value = device.rssi
        _targetDeviceName.value = device.name

        discoveryRepository.startDiscovery()

        bumpWatcher = viewModelScope.launch {
            launch {
                discoveryRepository.observeNearbyDevices().collect { devices ->
                    devices.firstOrNull { it.id == device.id }?.rssi?.let { _targetRssi.value = it }
                }
            }
            bumpDetector.bumps().collect {
                val rssi = _targetRssi.value
                // Fire when the peer reads as very close; if we have no fresh reading, trust the
                // bump alone rather than leaving the user stuck.
                if (rssi == null || rssi >= RSSI_NEAR_DBM) {
                    _bumpTriggered.value = true
                    finishBump()
                }
            }
        }
    }

    /**
     * NameDrop-style flow: files are already picked, no device chosen. Bringing the phones into
     * contact both identifies the peer (whichever nearby device reads strongest at that instant)
     * and starts the transfer to it immediately — one physical gesture does both jobs.
     */
    fun armContactToSend(fileUris: List<String>) {
        if (_awaitingBump.value || _awaitingContact.value || _currentJob.value != null) return
        armedUris = fileUris
        _awaitingContact.value = true
        _targetRssi.value = null
        _targetDeviceName.value = null

        discoveryRepository.startDiscovery()

        bumpWatcher = viewModelScope.launch {
            launch {
                discoveryRepository.observeNearbyDevices().collect { devices ->
                    latestNearby = devices
                    val strongest = devices.maxByOrNull { it.rssi ?: Int.MIN_VALUE }
                    _targetRssi.value = strongest?.rssi
                    _targetDeviceName.value = strongest?.name
                }
            }
            bumpDetector.bumps().collect {
                val candidate = latestNearby.maxByOrNull { it.rssi ?: Int.MIN_VALUE }
                if (candidate != null && (candidate.rssi ?: Int.MIN_VALUE) >= RSSI_CONTACT_DBM) {
                    armedDevice = candidate
                    _bumpTriggered.value = true
                    finishBump()
                } else {
                    // Contact felt, but nobody read close enough to identify — let them try again.
                    _bumpMissed.value = true
                    launch {
                        kotlinx.coroutines.delay(BUMP_MISSED_RESET_MS)
                        _bumpMissed.value = false
                    }
                }
            }
        }
    }

    /** Manual fallback when the bump gesture isn't practical (e.g. phone lying flat). */
    fun sendNow() {
        if (_awaitingContact.value) {
            val candidate = latestNearby.maxByOrNull { it.rssi ?: Int.MIN_VALUE } ?: return
            armedDevice = candidate
        }
        finishBump()
    }

    private fun finishBump() {
        if (!_awaitingBump.value && !_awaitingContact.value) return
        _awaitingBump.value = false
        _awaitingContact.value = false
        bumpWatcher?.cancel()
        bumpWatcher = null

        val device = armedDevice ?: return
        val uris = armedUris
        viewModelScope.launch {
            transferRepository.sendFiles(device, uris).collect { job ->
                _currentJob.value = job
            }
        }
    }

    fun consumeBumpTrigger() {
        _bumpTriggered.value = false
    }

    fun cancelTransfer(jobId: String) {
        transferRepository.cancelTransfer(jobId)
    }

    override fun onCleared() {
        bumpWatcher?.cancel()
        super.onCleared()
    }
}
