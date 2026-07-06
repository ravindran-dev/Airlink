package com.android.airlink.core.sockets.protocol

data class SocketFrame(
    val type: PacketType,
    val isEncrypted: Boolean,
    val iv: ByteArray,
    val payload: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as SocketFrame
        if (type != other.type) return false
        if (isEncrypted != other.isEncrypted) return false
        if (!iv.contentEquals(other.iv)) return false
        if (!payload.contentEquals(other.payload)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = type.hashCode()
        result = 31 * result + isEncrypted.hashCode()
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + payload.contentHashCode()
        return result
    }
}
