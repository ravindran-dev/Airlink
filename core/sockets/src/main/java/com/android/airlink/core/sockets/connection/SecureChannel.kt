package com.android.airlink.core.sockets.connection

import com.android.airlink.core.crypto.Base64Compat
import com.android.airlink.core.crypto.CryptoEngine
import com.android.airlink.core.crypto.EncryptedPayload
import com.android.airlink.core.sockets.protocol.*
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import javax.crypto.SecretKey

class SecureChannel(
    private val socket: Socket,
    private val cryptoEngine: CryptoEngine
) {
    // Buffered: frames are read and written in several small pieces. FrameWriter flushes each frame.
    private val inputStream: InputStream = BufferedInputStream(socket.getInputStream(), BUFFER_SIZE)
    private val outputStream: OutputStream = BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE)
    
    private var sessionKeyPair: KeyPair = cryptoEngine.generateKeyPair("SessionKey")
    private var derivedAesKey: SecretKey? = null
    
    var remoteDeviceId: String? = null
        private set
    var remoteDeviceName: String? = null
        private set
    var remoteDeviceModel: String? = null
        private set

    /** True when the other phone answered the handshake but isn't accepting transfers. */
    var rejectedByPeer: Boolean = false
        private set

    companion object {
        private const val BUFFER_SIZE = 64 * 1024 + 64 // One file chunk plus frame overhead
        private val json = Json { ignoreUnknownKeys = true }
    }

    /**
     * Handshake as the Client (Sender / Initiator).
     * Sends HELLO, receives HELLO_RESPONSE.
     */
    fun performClientHandshake(
        myDeviceId: String,
        myDeviceName: String,
        myDeviceModel: String,
        appVersion: Int
    ): Boolean {
        return try {
            val myPublicKeyBase64 = Base64Compat.encode(sessionKeyPair.public.encoded)
            val helloPayload = HelloPayload(
                deviceId = myDeviceId,
                deviceName = myDeviceName,
                deviceModel = myDeviceModel,
                publicKeyBase64 = myPublicKeyBase64,
                appVersion = appVersion
            )
            
            // 1. Send plaintext HELLO
            val helloJson = json.encodeToString(HelloPayload.serializer(), helloPayload)
            val helloFrame = SocketFrame(
                type = PacketType.HELLO,
                isEncrypted = false,
                iv = ByteArray(0),
                payload = helloJson.toByteArray(Charsets.UTF_8)
            )
            FrameWriter.writeFrame(outputStream, helloFrame)
            Timber.d("Client handshake: HELLO sent")

            // 2. Read plaintext HELLO_RESPONSE
            val responseFrame = FrameReader.readFrame(inputStream)
            if (responseFrame.type != PacketType.HELLO_RESPONSE) {
                Timber.e("Expected HELLO_RESPONSE but got: ${responseFrame.type}")
                return false
            }
            
            val responseJson = String(responseFrame.payload, Charsets.UTF_8)
            val response = json.decodeFromString(HelloResponsePayload.serializer(), responseJson)
            
            if (!response.accepted) {
                Timber.w("Receiver rejected connection during handshake")
                rejectedByPeer = true
                return false
            }

            // 3. Perform ECDH key exchange
            val remotePublicKey = base64ToPublicKey(response.publicKeyBase64)
            val sharedSecret = cryptoEngine.computeSharedSecret(sessionKeyPair.private, remotePublicKey)
            
            // Derive session key
            val salt = "AirLinkSalt".toByteArray()
            val info = (myDeviceId + response.deviceId).toByteArray()
            derivedAesKey = cryptoEngine.deriveAesKey(sharedSecret, salt, info)
            
            remoteDeviceId = response.deviceId
            remoteDeviceName = response.deviceName
            remoteDeviceModel = response.deviceModel
            
            Timber.d("Client handshake complete. Secure AES channel established.")
            true
        } catch (e: Exception) {
            Timber.e(e, "Error performing client handshake")
            false
        }
    }

    /**
     * Handshake as the Server (Receiver / Acceptor).
     * Receives HELLO, sends HELLO_RESPONSE.
     */
    fun performServerHandshake(
        myDeviceId: String,
        myDeviceName: String,
        myDeviceModel: String,
        appVersion: Int,
        acceptConnection: Boolean = true
    ): Boolean {
        return try {
            // 1. Read plaintext HELLO
            val helloFrame = FrameReader.readFrame(inputStream)
            if (helloFrame.type != PacketType.HELLO) {
                Timber.e("Expected HELLO but got: ${helloFrame.type}")
                return false
            }
            
            val helloJson = String(helloFrame.payload, Charsets.UTF_8)
            val hello = json.decodeFromString(HelloPayload.serializer(), helloJson)
            
            remoteDeviceId = hello.deviceId
            remoteDeviceName = hello.deviceName
            remoteDeviceModel = hello.deviceModel

            val myPublicKeyBase64 = Base64Compat.encode(sessionKeyPair.public.encoded)
            val responsePayload = HelloResponsePayload(
                deviceId = myDeviceId,
                deviceName = myDeviceName,
                deviceModel = myDeviceModel,
                publicKeyBase64 = myPublicKeyBase64,
                accepted = acceptConnection
            )
            
            // 2. Send plaintext HELLO_RESPONSE
            val responseJson = json.encodeToString(HelloResponsePayload.serializer(), responsePayload)
            val responseFrame = SocketFrame(
                type = PacketType.HELLO_RESPONSE,
                isEncrypted = false,
                iv = ByteArray(0),
                payload = responseJson.toByteArray(Charsets.UTF_8)
            )
            FrameWriter.writeFrame(outputStream, responseFrame)
            Timber.d("Server handshake: HELLO_RESPONSE sent (accepted=$acceptConnection)")

            if (!acceptConnection) {
                return false
            }

            // 3. Perform ECDH key exchange
            val remotePublicKey = base64ToPublicKey(hello.publicKeyBase64)
            val sharedSecret = cryptoEngine.computeSharedSecret(sessionKeyPair.private, remotePublicKey)
            
            // Derive session key
            val salt = "AirLinkSalt".toByteArray()
            val info = (hello.deviceId + myDeviceId).toByteArray()
            derivedAesKey = cryptoEngine.deriveAesKey(sharedSecret, salt, info)
            
            Timber.d("Server handshake complete. Secure AES channel established.")
            true
        } catch (e: Exception) {
            Timber.e(e, "Error performing server handshake")
            false
        }
    }

    /**
     * Encrypts and writes a JSON payload.
     */
    fun <T> writeJson(type: PacketType, payload: T, serializer: KSerializer<T>) {
        val aesKey = derivedAesKey ?: throw IllegalStateException("Channel not secure. Handshake required.")
        val jsonStr = json.encodeToString(serializer, payload)
        val plainBytes = jsonStr.toByteArray(Charsets.UTF_8)
        
        val encrypted = cryptoEngine.encrypt(plainBytes, aesKey)
        val frame = SocketFrame(
            type = type,
            isEncrypted = true,
            iv = encrypted.iv,
            payload = encrypted.cipherText
        )
        FrameWriter.writeFrame(outputStream, frame)
    }

    /**
     * Reads, decrypts, and parses a JSON payload.
     */
    fun <T> readJson(expectedType: PacketType, serializer: KSerializer<T>): T {
        val frame = readFrame()
        if (frame.type != expectedType) {
            throw IllegalArgumentException("Expected packet type $expectedType but got ${frame.type}")
        }
        
        val plainBytes = decryptFramePayload(frame)
        val jsonStr = String(plainBytes, Charsets.UTF_8)
        return json.decodeFromString(serializer, jsonStr)
    }

    /**
     * Encrypts and writes raw bytes (e.g. file chunk).
     */
    fun writeEncryptedBytes(type: PacketType, bytes: ByteArray) {
        val aesKey = derivedAesKey ?: throw IllegalStateException("Channel not secure. Handshake required.")
        val encrypted = cryptoEngine.encrypt(bytes, aesKey)
        val frame = SocketFrame(
            type = type,
            isEncrypted = true,
            iv = encrypted.iv,
            payload = encrypted.cipherText
        )
        FrameWriter.writeFrame(outputStream, frame)
    }

    /**
     * Reads a frame and decrypts its payload.
     */
    fun readEncryptedBytes(expectedType: PacketType): ByteArray {
        val frame = readFrame()
        if (frame.type != expectedType) {
            throw IllegalArgumentException("Expected packet type $expectedType but got ${frame.type}")
        }
        return decryptFramePayload(frame)
    }

    /**
     * Reads a raw SocketFrame from the stream.
     */
    fun readFrame(): SocketFrame {
        return FrameReader.readFrame(inputStream)
    }

    private fun decryptFramePayload(frame: SocketFrame): ByteArray {
        if (!frame.isEncrypted) {
            throw IllegalStateException("Received unencrypted frame where encryption was required")
        }
        val aesKey = derivedAesKey ?: throw IllegalStateException("AES session key not established")
        val encryptedPayload = EncryptedPayload(frame.iv, frame.payload)
        return cryptoEngine.decrypt(encryptedPayload, aesKey)
    }

    private fun base64ToPublicKey(base64Str: String): PublicKey {
        val keyBytes = Base64Compat.decode(base64Str)
        val spec = X509EncodedKeySpec(keyBytes)
        val kf = KeyFactory.getInstance("EC")
        return kf.generatePublic(spec)
    }

    /**
     * Waits up to [timeoutMs] and reports whether the other side has closed the connection. Data
     * that arrives meanwhile stays available to the next read. Changes the socket's read timeout,
     * and must not run at the same time as another read.
     */
    fun isPeerGone(timeoutMs: Int): Boolean {
        return try {
            socket.soTimeout = timeoutMs
            inputStream.mark(1)
            val next = inputStream.read()
            if (next == -1) {
                true
            } else {
                inputStream.reset()
                false
            }
        } catch (e: SocketTimeoutException) {
            false
        } catch (e: IOException) {
            true
        }
    }

    fun close() {
        try {
            socket.close()
        } catch (e: Exception) {
            Timber.w(e, "Error closing secure channel socket")
        }
    }
}
