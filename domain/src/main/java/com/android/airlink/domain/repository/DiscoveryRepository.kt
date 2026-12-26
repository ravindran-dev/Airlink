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
    /** Emits when this phone is touched against something. */
    fun observeBumps(): Flow<Unit>
    /** Emits the ID of a nearby phone when it says it was touched. Older versions never say so. */
    fun observeTouchedPhones(): Flow<String>
    /** Emits when a nearby phone starts connecting to send something. */
    fun observeIncomingConnections(): Flow<Unit>
    /** Makes this phone visible, and tells others when it is touched. */
    fun startBroadcasting(deviceId: String, deviceName: String, deviceModel: String, publicKeyBase64: String)
    fun stopBroadcasting()
}
