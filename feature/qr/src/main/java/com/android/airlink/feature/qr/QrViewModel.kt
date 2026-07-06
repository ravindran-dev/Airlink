package com.android.airlink.feature.qr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class QrViewModel @Inject constructor(
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val _localDevice = MutableStateFlow<Device?>(null)
    val localDevice: StateFlow<Device?> = _localDevice.asStateFlow()

    init {
        loadLocalProfile()
    }

    private fun loadLocalProfile() {
        viewModelScope.launch {
            _localDevice.value = profileRepository.getDeviceProfile()
        }
    }
}
