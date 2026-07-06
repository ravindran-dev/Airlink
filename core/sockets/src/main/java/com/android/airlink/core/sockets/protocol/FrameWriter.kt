package com.android.airlink.core.sockets.protocol

import java.io.DataOutputStream
import java.io.OutputStream

object FrameWriter {
    fun writeFrame(outputStream: OutputStream, frame: SocketFrame) {
        val dataOutput = DataOutputStream(outputStream)
        
        val ivSize = if (frame.isEncrypted) 12 else 0
        val length = 1 + 1 + ivSize + frame.payload.size
        
        dataOutput.writeInt(length)
        dataOutput.writeByte(frame.type.value.toInt())
        dataOutput.writeByte(if (frame.isEncrypted) 1 else 0)
        
        if (frame.isEncrypted) {
            dataOutput.write(frame.iv)
        }
        
        dataOutput.write(frame.payload)
        dataOutput.flush()
    }
}
