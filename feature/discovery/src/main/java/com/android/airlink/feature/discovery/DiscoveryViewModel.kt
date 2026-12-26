package com.android.airlink.feature.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.Proximity
import com.android.airlink.domain.model.VisibilityMode
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NearbyPhone(val device: Device, val proximity: Proximity)

/**
 * Owns scanning and broadcasting: both stop when this is cleared, so only the home screen may
 * create it. Other screens read what they need from the repositories.
 */
@HiltViewModel
class DiscoveryViewModel @Inject constructor(
    private val discoveryRepository: DiscoveryRepository,
    private val profileRepository: ProfileRepository
) : ViewModel() {

    /** Closest first. */
    val nearbyPhones: StateFlow<List<NearbyPhone>> = discoveryRepository.observeNearbyDevices()
        .runningFold(emptyList<NearbyPhone>()) { previous, devices ->
            val known = previous.associate { it.device.id to it.proximity }
            devices
                .map { NearbyPhone(it, Proximity.of(it.rssi, known[it.id])) }
                // By name within a distance, so that the list doesn't reorder with every signal change.
                .sortedWith(compareBy({ it.proximity }, { it.device.name.lowercase() }, { it.device.id }))
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val isBluetoothOn: StateFlow<Boolean> = discoveryRepository.observeBluetoothEnabled()
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val isWifiOn: StateFlow<Boolean> = discoveryRepository.observeWifiEnabled()
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val isVisible: StateFlow<Boolean> = profileRepository.getVisibilityMode()
        .map { it != VisibilityMode.HIDDEN }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val _localDevice = MutableStateFlow<Device?>(null)
    val localDevice: StateFlow<Device?> = _localDevice.asStateFlow()

    init {
        // Follows the name and visibility chosen in Settings.
        viewModelScope.launch {
            combine(
                profileRepository.getDeviceName(),
                profileRepository.getVisibilityMode()
            ) { _, visibility -> visibility }.collect { visibility ->
                val profile = profileRepository.getDeviceProfile()
                _localDevice.value = profile
                if (visibility == VisibilityMode.HIDDEN) {
                    discoveryRepository.stopBroadcasting()
                } else {
                    discoveryRepository.startBroadcasting(
                        deviceId = profile.id,
                        deviceName = profile.name,
                        deviceModel = profile.model,
                        publicKeyBase64 = profile.publicKeyBase64
                    )
                }
            }
        }
    }

    fun startDiscovery() {
        discoveryRepository.startDiscovery()
    }

    fun refreshDiscovery() {
        discoveryRepository.refreshDiscovery()
    }

    override fun onCleared() {
        discoveryRepository.stopDiscovery()
        discoveryRepository.stopBroadcasting()
        super.onCleared()
    }
}
