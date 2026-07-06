package com.android.airlink.core.sockets.protocol

enum class PacketType(val value: Byte) {
    HELLO(1),
    HELLO_RESPONSE(2),
    AUTH(3),
    PAIR(4),
    START_TRANSFER(5),
    FILE_METADATA(6),
    FILE_CHUNK(7),
    ACK(8),
    RESUME(9),
    COMPLETE(10),
    VERIFY(11),
    CANCEL(12),
    ERROR(13),
    HEARTBEAT(14);

    companion object {
        fun fromByte(value: Byte): PacketType {
            return values().firstOrNull { it.value == value }
                ?: throw IllegalArgumentException("Unknown PacketType: $value")
        }
    }
}
