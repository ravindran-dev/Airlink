package com.android.airlink.data.repository

import android.os.Build
import com.android.airlink.core.crypto.Base64Compat
import com.android.airlink.core.crypto.CryptoEngine
import com.android.airlink.core.storage.prefs.EncryptedPrefs
import com.android.airlink.domain.model.ConnectionType
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val encryptedPrefs: EncryptedPrefs,
    private val cryptoEngine: CryptoEngine
) : ProfileRepository {

    private val _visibilityFlow = MutableStateFlow(encryptedPrefs.getVisibilityMode())

    override suspend fun getDeviceProfile(): Device {
        val keyPair = cryptoEngine.getOrCreateIdentityKeyPair()
        val pubKeyBase64 = Base64Compat.encode(keyPair.public.encoded)
        return Device(
            id = encryptedPrefs.getDeviceId(),
            name = encryptedPrefs.getDeviceName(),
            model = Build.MODEL ?: "Android Device",
            publicKeyBase64 = pubKeyBase64,
            capabilities = "P2P,ENC,WIFI_DIRECT,LAN",
            appVersion = 1,
            connectionType = ConnectionType.UNKNOWN
        )
    }

    override suspend fun updateDeviceName(name: String) {
        encryptedPrefs.putDeviceName(name)
    }

    override fun getVisibilityMode(): Flow<String> {
        return _visibilityFlow.asStateFlow()
    }

    override suspend fun updateVisibilityMode(mode: String) {
        encryptedPrefs.putVisibilityMode(mode)
        _visibilityFlow.value = mode
    }

    override fun isOnboardingCompleted(): Boolean {
        return encryptedPrefs.isOnboardingCompleted()
    }

    override fun setOnboardingCompleted(completed: Boolean) {
        encryptedPrefs.putOnboardingCompleted(completed)
    }
}
