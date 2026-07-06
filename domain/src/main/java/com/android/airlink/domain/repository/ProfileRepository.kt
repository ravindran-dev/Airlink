package com.android.airlink.domain.repository

import com.android.airlink.domain.model.Device
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    suspend fun getDeviceProfile(): Device
    suspend fun updateDeviceName(name: String)
    fun getVisibilityMode(): Flow<String>
    suspend fun updateVisibilityMode(mode: String)
    fun isOnboardingCompleted(): Boolean
    fun setOnboardingCompleted(completed: Boolean)
}
