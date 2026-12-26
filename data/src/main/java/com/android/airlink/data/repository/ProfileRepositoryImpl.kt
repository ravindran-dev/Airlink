package com.android.airlink.data.repository

import android.os.Build
import com.android.airlink.core.crypto.Base64Compat
import com.android.airlink.core.crypto.CryptoEngine
import com.android.airlink.core.storage.prefs.EncryptedPrefs
import com.android.airlink.domain.model.ConnectionType
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.ThemeMode
import com.android.airlink.domain.model.VisibilityMode
import com.android.airlink.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val encryptedPrefs: EncryptedPrefs,
    private val cryptoEngine: CryptoEngine
) : ProfileRepository {

    private companion object {
        const val MAX_NAME_LENGTH = 40
    }

    private val _visibilityFlow = MutableStateFlow(
        // "CONTACTS" was offered by earlier versions but always behaved like EVERYONE.
        if (encryptedPrefs.getVisibilityMode() == VisibilityMode.HIDDEN) VisibilityMode.HIDDEN
        else VisibilityMode.EVERYONE
    )
    private val themeFlow = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == encryptedPrefs.getThemeMode() } ?: ThemeMode.SYSTEM
    )
    private val _nameFlow = MutableStateFlow(encryptedPrefs.getDeviceName())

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

    override fun getDeviceName(): Flow<String> = _nameFlow.asStateFlow()

    override fun updateDeviceName(name: String) {
        // The name travels over BLE with the rest of the profile, which has to fit in 512 bytes.
        val cleaned = name.trim().take(MAX_NAME_LENGTH)
        if (cleaned.isEmpty()) return
        encryptedPrefs.putDeviceName(cleaned)
        _nameFlow.value = cleaned
    }

    override fun getVisibilityMode(): Flow<String> {
        return _visibilityFlow.asStateFlow()
    }

    override suspend fun updateVisibilityMode(mode: String) {
        encryptedPrefs.putVisibilityMode(mode)
        _visibilityFlow.value = mode
    }

    override fun getThemeMode(): StateFlow<ThemeMode> = themeFlow.asStateFlow()

    override fun updateThemeMode(mode: ThemeMode) {
        encryptedPrefs.putThemeMode(mode.name)
        themeFlow.value = mode
    }

    override fun isOnboardingCompleted(): Boolean {
        return encryptedPrefs.isOnboardingCompleted()
    }

    override fun setOnboardingCompleted(completed: Boolean) {
        encryptedPrefs.putOnboardingCompleted(completed)
    }
}
