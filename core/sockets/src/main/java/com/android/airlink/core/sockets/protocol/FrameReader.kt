package com.android.airlink.core.sockets.protocol

import java.io.DataInputStream
import java.io.InputStream

object FrameReader {
    fun readFrame(inputStream: InputStream): SocketFrame {
        val dataInput = DataInputStream(inputStream)
        val length = dataInput.readInt()
        if (length <= 0 || length > 15 * 1024 * 1024) { // Cap at 15MB to prevent memory exhaustion
            throw IllegalArgumentException("Invalid frame length: $length")
        }
        
        val typeByte = dataInput.readByte()
        val type = PacketType.fromByte(typeByte)
        
        val isEncrypted = dataInput.readByte().toInt() == 1
        
        val ivSize = if (isEncrypted) 12 else 0
        val iv = ByteArray(ivSize)
        if (isEncrypted) {
            dataInput.readFully(iv)
        }
        
        val payloadSize = length - 1 - 1 - ivSize
        if (payloadSize < 0) {
            throw IllegalArgumentException("Invalid payload size: $payloadSize")
        }
        val payload = ByteArray(payloadSize)
        dataInput.readFully(payload)
        
        return SocketFrame(type, isEncrypted, iv, payload)
    }
}
