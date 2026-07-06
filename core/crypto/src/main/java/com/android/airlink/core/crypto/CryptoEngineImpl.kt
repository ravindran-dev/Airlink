package com.android.airlink.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CryptoEngineImpl @Inject constructor() : CryptoEngine {

    private val secureRandom = SecureRandom()
    private val keyStore: KeyStore? by lazy {
        try {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        } catch (e: Exception) {
            Timber.w("AndroidKeyStore is not available, likely running on host JVM for testing: %s", e.message)
            null
        }
    }

    companion object {
        private const val IDENTITY_KEY_ALIAS = "AirLinkIdentityKey"
        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_IV_SIZE_BYTES = 12
        private const val GCM_TAG_SIZE_BITS = 128
    }

    override fun generateKeyPair(alias: String): KeyPair {
        return try {
            val kpg = KeyPairGenerator.getInstance("EC")
            kpg.initialize(ECGenParameterSpec("secp256r1"))
            kpg.generateKeyPair()
        } catch (e: Exception) {
            Timber.e(e, "Failed to generate key pair: $alias")
            throw e
        }
    }

    override fun getOrCreateIdentityKeyPair(): KeyPair {
        val ks = keyStore ?: return generateKeyPair(IDENTITY_KEY_ALIAS)
        return try {
            if (ks.containsAlias(IDENTITY_KEY_ALIAS)) {
                val privateKey = ks.getKey(IDENTITY_KEY_ALIAS, null) as PrivateKey
                val publicKey = ks.getCertificate(IDENTITY_KEY_ALIAS).publicKey
                KeyPair(publicKey, privateKey)
            } else {
                generateIdentityKeyInKeyStore()
            }
        } catch (e: Exception) {
            Timber.w(e, "Android KeyStore identity generation failed, falling back to dynamic EC key pair")
            generateKeyPair(IDENTITY_KEY_ALIAS)
        }
    }

    private fun generateIdentityKeyInKeyStore(): KeyPair {
        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        val builder = KeyGenParameterSpec.Builder(
            IDENTITY_KEY_ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        ).apply {
            setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            setDigests(KeyProperties.DIGEST_SHA256)
        }
        kpg.initialize(builder.build())
        return kpg.generateKeyPair()
    }

    override fun computeSharedSecret(privateKey: PrivateKey, otherPublicKey: PublicKey): ByteArray {
        return try {
            val agreement = KeyAgreement.getInstance("ECDH")
            agreement.init(privateKey)
            agreement.doPhase(otherPublicKey, true)
            agreement.generateSecret()
        } catch (e: Exception) {
            Timber.e(e, "ECDH Key Agreement failed")
            throw e
        }
    }

    override fun deriveAesKey(sharedSecret: ByteArray, salt: ByteArray?, info: ByteArray?): SecretKey {
        // HKDF SHA-256 implementation
        val derivedBytes = hkdfExpandExtract(sharedSecret, salt, info, AES_KEY_SIZE_BITS / 8)
        return SecretKeySpec(derivedBytes, "AES")
    }

    private fun hkdfExpandExtract(ikm: ByteArray, salt: ByteArray?, info: ByteArray?, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        
        // 1. Extract
        val actualSalt = salt ?: ByteArray(32) // Default salt is zeroed array
        mac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        
        // 2. Expand
        val actualInfo = info ?: ByteArray(0)
        val result = ByteArray(length)
        var offset = 0
        var count = 1
        var t = ByteArray(0)
        
        while (offset < length) {
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(t)
            mac.update(actualInfo)
            mac.update(count.toByte())
            t = mac.doFinal()
            
            val copyLength = minOf(t.size, length - offset)
            System.arraycopy(t, 0, result, offset, copyLength)
            offset += copyLength
            count++
        }
        return result
    }

    override fun encrypt(data: ByteArray, secretKey: SecretKey): EncryptedPayload {
        return try {
            val iv = ByteArray(GCM_IV_SIZE_BYTES)
            secureRandom.nextBytes(iv)
            
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(GCM_TAG_SIZE_BITS, iv)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec)
            
            val cipherText = cipher.doFinal(data)
            EncryptedPayload(iv, cipherText)
        } catch (e: Exception) {
            Timber.e(e, "AES Encryption failed")
            throw e
        }
    }

    override fun decrypt(encryptedPayload: EncryptedPayload, secretKey: SecretKey): ByteArray {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(GCM_TAG_SIZE_BITS, encryptedPayload.iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            cipher.doFinal(encryptedPayload.cipherText)
        } catch (e: Exception) {
            Timber.e(e, "AES Decryption failed")
            throw e
        }
    }

    override fun calculateSha256(data: ByteArray): ByteArray {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.digest(data)
        } catch (e: Exception) {
            Timber.e(e, "SHA-256 hash failed")
            throw e
        }
    }

    override fun calculateFileSha256(filePath: String): ByteArray {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val file = File(filePath)
            val buffer = ByteArray(8192)
            var bytesRead: Int
            
            FileInputStream(file).use { fis ->
                while (fis.read(buffer).also { bytesRead = it } != -1) {
                    digest.update(buffer, 0, bytesRead)
                }
            }
            digest.digest()
        } catch (e: Exception) {
            Timber.e(e, "SHA-256 file hash failed for: $filePath")
            throw e
        }
    }
}
