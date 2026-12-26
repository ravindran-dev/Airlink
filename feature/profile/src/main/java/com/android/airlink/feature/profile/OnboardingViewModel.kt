package com.android.airlink.feature.profile

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val _deviceName = MutableStateFlow("")
    val deviceName: StateFlow<String> = _deviceName.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = profileRepository.getDeviceProfile()
            _deviceName.value = profile.name
        }
    }

    fun updateDeviceName(name: String) {
        _deviceName.value = name
    }

    fun finishOnboarding(onSuccess: () -> Unit) {
        viewModelScope.launch {
            if (_deviceName.value.isNotBlank()) {
                profileRepository.updateDeviceName(_deviceName.value.trim())
            }
            profileRepository.setOnboardingCompleted(true)
            onSuccess()
        }
    }
}
