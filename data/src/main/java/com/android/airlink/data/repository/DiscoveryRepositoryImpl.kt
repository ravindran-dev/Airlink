package com.android.airlink.data.repository

import com.android.airlink.core.bluetooth.BleAdvertiser
import com.android.airlink.core.bluetooth.BleScanner
import com.android.airlink.core.storage.prefs.EncryptedPrefs
import com.android.airlink.domain.model.ConnectionType
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.repository.DiscoveryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiscoveryRepositoryImpl @Inject constructor(
    private val bleScanner: BleScanner,
    private val bleAdvertiser: BleAdvertiser,
    private val encryptedPrefs: EncryptedPrefs
) : DiscoveryRepository {

    override fun startDiscovery() {
        bleScanner.startScanning()
    }

    override fun stopDiscovery() {
        bleScanner.stopScanning()
    }

    override fun observeNearbyDevices(): Flow<List<Device>> {
        val myId = encryptedPrefs.getDeviceId()
        return bleScanner.discoveredDevices.map { bleDevices ->
            bleDevices.filter { it.id != myId }.map { bleDevice ->
                Device(
                    id = bleDevice.id,
                    name = bleDevice.name,
                    model = bleDevice.model,
                    publicKeyBase64 = bleDevice.publicKeyBase64,
                    capabilities = bleDevice.capabilities,
                    appVersion = bleDevice.appVersion,
                    ipAddress = null, // Will be resolved during connection negotiation
                    port = null,
                    connectionType = ConnectionType.BLE,
                    bleAddress = bleDevice.deviceAddress,
                    rssi = bleDevice.rssi
                )
            }
        }
    }

    override fun startBroadcasting(
        deviceId: String,
        deviceName: String,
        deviceModel: String,
        publicKeyBase64: String
    ) {
        bleAdvertiser.startAdvertising(
            deviceId = deviceId,
            deviceName = deviceName,
            deviceModel = deviceModel,
            publicKeyBase64 = publicKeyBase64,
            capabilities = "P2P,ENC,WIFI_DIRECT,LAN",
            appVersion = 1
        )
    }

    override fun stopBroadcasting() {
        bleAdvertiser.stopAdvertising()
    }
}
