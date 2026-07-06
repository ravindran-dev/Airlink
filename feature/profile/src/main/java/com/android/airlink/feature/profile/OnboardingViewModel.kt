package com.android.airlink.feature.profile

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.core.permissions.PermissionManager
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

    private val _isBluetoothGranted = MutableStateFlow(false)
    val isBluetoothGranted: StateFlow<Boolean> = _isBluetoothGranted.asStateFlow()

    private val _isWifiGranted = MutableStateFlow(false)
    val isWifiGranted: StateFlow<Boolean> = _isWifiGranted.asStateFlow()

    private val _isStorageGranted = MutableStateFlow(false)
    val isStorageGranted: StateFlow<Boolean> = _isStorageGranted.asStateFlow()

    private val _isCameraGranted = MutableStateFlow(false)
    val isCameraGranted: StateFlow<Boolean> = _isCameraGranted.asStateFlow()

    private val _isNotificationGranted = MutableStateFlow(false)
    val isNotificationGranted: StateFlow<Boolean> = _isNotificationGranted.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = profileRepository.getDeviceProfile()
            _deviceName.value = profile.name
        }
    }

    fun updateDeviceName(name: String) {
        _deviceName.value = name
    }

    fun checkPermissions(context: Context) {
        _isBluetoothGranted.value = PermissionManager.arePermissionsGranted(context, PermissionManager.bluetoothPermissions)
        _isWifiGranted.value = PermissionManager.arePermissionsGranted(context, PermissionManager.wifiPermissions)
        _isStorageGranted.value = PermissionManager.arePermissionsGranted(context, PermissionManager.storagePermissions)
        _isCameraGranted.value = PermissionManager.arePermissionsGranted(context, PermissionManager.cameraPermissions)
        _isNotificationGranted.value = PermissionManager.arePermissionsGranted(context, PermissionManager.notificationPermissions)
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
