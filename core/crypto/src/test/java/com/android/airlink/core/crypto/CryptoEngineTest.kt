package com.android.airlink.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoEngineTest {

    private val cryptoEngine = CryptoEngineImpl()

    @Test
    fun testKeyAgreementAndEncryptionFlow() {
        // 1. Generate ephemeral ECDH key pairs for Sender (Alice) and Receiver (Bob)
        val aliceKeyPair = cryptoEngine.generateKeyPair("AliceSession")
        val bobKeyPair = cryptoEngine.generateKeyPair("BobSession")

        assertNotNull(aliceKeyPair.private)
        assertNotNull(aliceKeyPair.public)
        assertNotNull(bobKeyPair.private)
        assertNotNull(bobKeyPair.public)

        // 2. Compute ECDH shared secret on both sides
        val aliceSharedSecret = cryptoEngine.computeSharedSecret(aliceKeyPair.private, bobKeyPair.public)
        val bobSharedSecret = cryptoEngine.computeSharedSecret(bobKeyPair.private, aliceKeyPair.public)

        // Secrets must be identical
        assertArrayEquals(aliceSharedSecret, bobSharedSecret)

        // 3. Derive AES session keys using HKDF
        val salt = "AirLinkSalt".toByteArray()
        val info = "SessionKeyDerivation".toByteArray()

        val aliceAesKey = cryptoEngine.deriveAesKey(aliceSharedSecret, salt, info)
        val bobAesKey = cryptoEngine.deriveAesKey(bobSharedSecret, salt, info)

        // Key material must match
        assertArrayEquals(aliceAesKey.encoded, bobAesKey.encoded)

        // 4. Encrypt message from Alice to Bob
        val plainText = "Hello Bob! This is a secret message sent via AirLink.".toByteArray()
        val encryptedPayload = cryptoEngine.encrypt(plainText, aliceAesKey)

        assertNotNull(encryptedPayload.iv)
        assertNotNull(encryptedPayload.cipherText)
        assertEquals(12, encryptedPayload.iv.size) // AES GCM IV size should be 12 bytes

        // 5. Decrypt message on Bob's side
        val decryptedText = cryptoEngine.decrypt(encryptedPayload, bobAesKey)

        assertArrayEquals(plainText, decryptedText)
        assertEquals(String(plainText), String(decryptedText))
    }

    @Test
    fun testSha256Hashing() {
        val message = "AirLink P2P Data Integrity".toByteArray()
        val hash = cryptoEngine.calculateSha256(message)

        assertNotNull(hash)
        assertEquals(32, hash.size) // SHA-256 size is 32 bytes (256 bits)
        
        // Verifying hash consistency
        val secondHash = cryptoEngine.calculateSha256(message)
        assertArrayEquals(hash, secondHash)
    }
}
