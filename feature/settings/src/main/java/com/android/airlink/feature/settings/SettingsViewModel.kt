package com.android.airlink.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val profileRepository: ProfileRepository
) : ViewModel() {

    val visibilityMode: StateFlow<String> = profileRepository.getVisibilityMode()
        .stateIn(viewModelScope, SharingStarted.Lazily, "EVERYONE")

    fun updateDeviceName(name: String) {
        viewModelScope.launch {
            profileRepository.updateDeviceName(name)
        }
    }

    fun updateVisibilityMode(mode: String) {
        viewModelScope.launch {
            profileRepository.updateVisibilityMode(mode)
        }
    }
}
