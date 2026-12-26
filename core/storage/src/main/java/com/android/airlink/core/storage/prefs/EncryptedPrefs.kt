package com.android.airlink.core.storage.prefs

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.airlink.core.crypto.Base64Compat
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EncryptedPrefs @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val sharedPrefs: SharedPreferences = context.getSharedPreferences("airlink_prefs", Context.MODE_PRIVATE)
    private var secretKey: SecretKey? = null

    companion object {
        private const val PREFS_KEY_ALIAS = "AirLinkPrefsAesKey"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_VISIBILITY = "visibility_mode"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_SAVE_DIR = "save_directory"
        private const val KEY_ENCRYPTION = "encryption_enabled"
        private const val KEY_DEV_MODE = "developer_mode"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    }

    init {
        initKey()
    }

    private fun initKey() {
        try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(PREFS_KEY_ALIAS)) {
                secretKey = keyStore.getKey(PREFS_KEY_ALIAS, null) as SecretKey
            } else {
                val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                val keyGenParameterSpec = KeyGenParameterSpec.Builder(
                    PREFS_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                ).apply {
                    setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    setKeySize(256)
                }.build()
                keyGenerator.init(keyGenParameterSpec)
                secretKey = keyGenerator.generateKey()
            }
        } catch (e: Exception) {
            Timber.w(e, "Android KeyStore not available for Prefs, falling back to local simulation")
            secretKey = SecretKeySpec(ByteArray(32), "AES")
        }
    }

    private fun encrypt(value: String): String? {
        val key = secretKey ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encryptedBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encryptedBytes, 0, combined, iv.size, encryptedBytes.size)
            Base64Compat.encode(combined)
        } catch (e: Exception) {
            Timber.e(e, "Failed to encrypt preference value")
            null
        }
    }

    private fun decrypt(encryptedValue: String): String? {
        val key = secretKey ?: return null
        return try {
            val combined = Base64Compat.decode(encryptedValue)
            val iv = ByteArray(12)
            System.arraycopy(combined, 0, iv, 0, 12)
            val encryptedBytes = ByteArray(combined.size - 12)
            System.arraycopy(combined, 12, encryptedBytes, 0, encryptedBytes.size)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)
            val decryptedBytes = cipher.doFinal(encryptedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            Timber.e(e, "Failed to decrypt preference value")
            null
        }
    }

    @Synchronized
    fun getDeviceId(): String {
        var id = getString(KEY_DEVICE_ID)
        if (id.isNullOrEmpty()) {
            id = UUID.randomUUID().toString()
            putString(KEY_DEVICE_ID, id)
        }
        return id
    }

    fun getDeviceName(): String {
        return getString(KEY_DEVICE_NAME) ?: Build.MODEL ?: "Android Device"
    }

    fun putDeviceName(name: String) {
        putString(KEY_DEVICE_NAME, name)
    }

    fun getVisibilityMode(): String {
        return getString(KEY_VISIBILITY) ?: "EVERYONE"
    }

    fun putVisibilityMode(mode: String) {
        putString(KEY_VISIBILITY, mode)
    }

    fun getThemeMode(): String? = getString(KEY_THEME)

    fun putThemeMode(mode: String) {
        putString(KEY_THEME, mode)
    }

    fun getSaveDirectory(): String {
        return getString(KEY_SAVE_DIR) ?: ""
    }

    fun putSaveDirectory(path: String) {
        putString(KEY_SAVE_DIR, path)
    }

    fun isEncryptionEnabled(): Boolean {
        return getBoolean(KEY_ENCRYPTION, true)
    }

    fun putEncryptionEnabled(enabled: Boolean) {
        putBoolean(KEY_ENCRYPTION, enabled)
    }

    fun isDeveloperModeEnabled(): Boolean {
        return getBoolean(KEY_DEV_MODE, false)
    }

    fun putDeveloperModeEnabled(enabled: Boolean) {
        putBoolean(KEY_DEV_MODE, enabled)
    }

    fun isOnboardingCompleted(): Boolean {
        return getBoolean(KEY_ONBOARDING_COMPLETED, false)
    }

    fun putOnboardingCompleted(completed: Boolean) {
        putBoolean(KEY_ONBOARDING_COMPLETED, completed)
    }

    private fun getString(key: String): String? {
        val encrypted = sharedPrefs.getString(key, null) ?: return null
        return decrypt(encrypted)
    }

    private fun putString(key: String, value: String) {
        val encrypted = encrypt(value) ?: return
        sharedPrefs.edit().putString(key, encrypted).apply()
    }

    private fun getBoolean(key: String, defaultValue: Boolean): Boolean {
        val strValue = getString(key) ?: return defaultValue
        return strValue.toBoolean()
    }

    private fun putBoolean(key: String, value: Boolean) {
        putString(key, value.toString())
    }
}
