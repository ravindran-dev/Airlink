package com.android.airlink.domain.repository

import com.android.airlink.domain.model.Device
import kotlinx.coroutines.flow.Flow

interface ConnectionRepository {
    fun connectToDevice(device: Device): Flow<ConnectionState>
    fun disconnect()
    fun getActiveConnection(): Flow<Device?>
}

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    HANDSHAKING,
    SECURE_CONNECTED,
    FAILED
}
