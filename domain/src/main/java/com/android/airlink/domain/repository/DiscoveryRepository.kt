package com.android.airlink.domain.repository

import com.android.airlink.domain.model.Device
import kotlinx.coroutines.flow.Flow

interface DiscoveryRepository {
    fun startDiscovery()
    fun stopDiscovery()
    fun observeNearbyDevices(): Flow<List<Device>>
    fun startBroadcasting(deviceId: String, deviceName: String, deviceModel: String, publicKeyBase64: String)
    fun stopBroadcasting()
}
