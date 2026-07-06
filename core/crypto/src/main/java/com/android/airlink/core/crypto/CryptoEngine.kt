package com.android.airlink.core.crypto

import java.security.KeyPair
import java.security.PublicKey
import javax.crypto.SecretKey

interface CryptoEngine {
    fun generateKeyPair(alias: String): KeyPair
    fun getOrCreateIdentityKeyPair(): KeyPair
    fun computeSharedSecret(privateKey: java.security.PrivateKey, otherPublicKey: PublicKey): ByteArray
    fun deriveAesKey(sharedSecret: ByteArray, salt: ByteArray? = null, info: ByteArray? = null): SecretKey
    fun encrypt(data: ByteArray, secretKey: SecretKey): EncryptedPayload
    fun decrypt(encryptedPayload: EncryptedPayload, secretKey: SecretKey): ByteArray
    fun calculateSha256(data: ByteArray): ByteArray
    fun calculateFileSha256(filePath: String): ByteArray
}

data class EncryptedPayload(
    val iv: ByteArray,
    val cipherText: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as EncryptedPayload
        if (!iv.contentEquals(other.iv)) return false
        if (!cipherText.contentEquals(other.cipherText)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = iv.contentHashCode()
        result = 31 * result + cipherText.contentHashCode()
        return result
    }
}
