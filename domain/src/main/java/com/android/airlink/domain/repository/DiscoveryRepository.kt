package com.android.airlink.domain.repository

import com.android.airlink.domain.model.Device
import kotlinx.coroutines.flow.Flow

interface DiscoveryRepository {
    fun startDiscovery()
    fun stopDiscovery()
    /** Starts the scan over, forgetting phones seen so far. */
    fun refreshDiscovery()
    fun observeBluetoothEnabled(): Flow<Boolean>
    /** Wi-Fi carries the files, so sending needs it on even without a network. */
    fun observeWifiEnabled(): Flow<Boolean>
    fun observeNearbyDevices(): Flow<List<Device>>
    fun startBroadcasting(deviceId: String, deviceName: String, deviceModel: String, publicKeyBase64: String)
    fun stopBroadcasting()
}
