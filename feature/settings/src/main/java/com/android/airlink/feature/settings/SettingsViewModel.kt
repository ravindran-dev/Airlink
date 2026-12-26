package com.android.airlink.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.ThemeMode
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

    /** Null until the saved name has loaded. */
    val deviceName: StateFlow<String?> = profileRepository.getDeviceName()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val visibilityMode: StateFlow<String?> = profileRepository.getVisibilityMode()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val themeMode: StateFlow<ThemeMode> = profileRepository.getThemeMode()

    fun updateThemeMode(mode: ThemeMode) = profileRepository.updateThemeMode(mode)

    /** Blank names are ignored, keeping the last good one. */
    fun updateDeviceName(name: String) {
        profileRepository.updateDeviceName(name)
    }

    fun updateVisibilityMode(mode: String) {
        viewModelScope.launch {
            profileRepository.updateVisibilityMode(mode)
        }
    }
}
