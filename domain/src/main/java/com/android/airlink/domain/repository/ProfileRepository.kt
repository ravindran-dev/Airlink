package com.android.airlink.domain.repository

import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.ThemeMode
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    suspend fun getDeviceProfile(): Device
    fun getDeviceName(): Flow<String>
    fun updateDeviceName(name: String)
    fun getVisibilityMode(): Flow<String>
    suspend fun updateVisibilityMode(mode: String)
    fun getThemeMode(): StateFlow<ThemeMode>
    fun updateThemeMode(mode: ThemeMode)
    fun isOnboardingCompleted(): Boolean
    fun setOnboardingCompleted(completed: Boolean)
}
