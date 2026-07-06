package com.android.airlink.feature.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DiscoveryViewModel @Inject constructor(
    private val discoveryRepository: DiscoveryRepository,
    private val profileRepository: ProfileRepository
) : ViewModel() {

    val nearbyDevices: StateFlow<List<Device>> = discoveryRepository.observeNearbyDevices()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _localDevice = MutableStateFlow<Device?>(null)
    val localDevice: StateFlow<Device?> = _localDevice.asStateFlow()

    init {
        loadLocalProfile()
    }

    private fun loadLocalProfile() {
        viewModelScope.launch {
            val profile = profileRepository.getDeviceProfile()
            _localDevice.value = profile
            discoveryRepository.startBroadcasting(
                deviceId = profile.id,
                deviceName = profile.name,
                deviceModel = profile.model,
                publicKeyBase64 = profile.publicKeyBase64
            )
        }
    }

    fun startDiscovery() {
        discoveryRepository.startDiscovery()
    }

    fun stopDiscovery() {
        discoveryRepository.stopDiscovery()
    }

    override fun onCleared() {
        discoveryRepository.stopDiscovery()
        discoveryRepository.stopBroadcasting()
        super.onCleared()
    }
}
