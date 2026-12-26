package com.android.airlink.data.repository

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.SystemClock
import com.android.airlink.core.bluetooth.BleAdvertiser
import com.android.airlink.core.bluetooth.BleScanner
import com.android.airlink.core.storage.prefs.EncryptedPrefs
import com.android.airlink.data.sensor.BumpDetector
import com.android.airlink.domain.model.ConnectionType
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.repository.DiscoveryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiscoveryRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val bleScanner: BleScanner,
    private val bleAdvertiser: BleAdvertiser,
    private val encryptedPrefs: EncryptedPrefs,
    private val bumpDetector: BumpDetector
) : DiscoveryRepository {

    private data class Broadcast(val id: String, val name: String, val model: String, val publicKey: String)

    private companion object {
        // Android blocks an app that starts more than five scans in 30 seconds.
        const val MIN_REFRESH_INTERVAL_MS = 7_000L
    }

    private val bluetoothEnabled = MutableStateFlow(
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
    )

    private val wifiEnabled = MutableStateFlow(
        (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.isWifiEnabled == true
    )

    // What the app wants running. Bluetooth being switched off stops both; they resume with it.
    private var wantsScan = false
    private var broadcast: Broadcast? = null
    private var lastRefreshAt = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var bumpReports: Job? = null

    init {
        // Lives as long as the process, like this singleton.
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_ON -> onBluetoothOn()
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> onBluetoothOff()
                }
            }
        }, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val state = intent?.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                // Turning on or off is not final, so wait for the result.
                if (state == WifiManager.WIFI_STATE_ENABLED) wifiEnabled.value = true
                if (state == WifiManager.WIFI_STATE_DISABLED) wifiEnabled.value = false
            }
        }, IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION))
    }

    @Synchronized
    private fun onBluetoothOn() {
        bluetoothEnabled.value = true
        if (wantsScan) bleScanner.startScanning()
        broadcast?.let(::advertise)
    }

    @Synchronized
    private fun onBluetoothOff() {
        bluetoothEnabled.value = false
        bleScanner.stopScanning()
        bleAdvertiser.stopAdvertising()
    }

    override fun observeBluetoothEnabled(): Flow<Boolean> = bluetoothEnabled.asStateFlow()

    override fun observeWifiEnabled(): Flow<Boolean> = wifiEnabled.asStateFlow()

    @Synchronized
    override fun startDiscovery() {
        wantsScan = true
        bleScanner.startScanning()
    }

    @Synchronized
    override fun stopDiscovery() {
        wantsScan = false
        bleScanner.stopScanning()
    }

    @Synchronized
    override fun refreshDiscovery() {
        val now = SystemClock.elapsedRealtime()
        if (lastRefreshAt == 0L || now - lastRefreshAt >= MIN_REFRESH_INTERVAL_MS) {
            lastRefreshAt = now
            bleScanner.stopScanning()
        }
        startDiscovery()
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

    override fun observeBumps(): Flow<Unit> = bumpDetector.bumps(BumpDetector.TOUCH)

    override fun observeTouchedPhones(): Flow<String> = bleScanner.bumpedDeviceIds

    override fun observeIncomingConnections(): Flow<Unit> = bleAdvertiser.connectRequests.map { }

    @Synchronized
    override fun startBroadcasting(
        deviceId: String,
        deviceName: String,
        deviceModel: String,
        publicKeyBase64: String
    ) {
        val next = Broadcast(deviceId, deviceName, deviceModel, publicKeyBase64)
        // Restarting makes nearby phones read the new details instead of keeping the old ones.
        if (broadcast != null && broadcast != next) bleAdvertiser.stopAdvertising()
        broadcast = next
        advertise(next)
        bumpReports?.cancel()
        bumpReports = scope.launch {
            bumpDetector.bumps(BumpDetector.TOUCHED).collect { bleAdvertiser.announceBump(deviceId) }
        }
    }

    private fun advertise(details: Broadcast) {
        bleAdvertiser.startAdvertising(
            deviceId = details.id,
            deviceName = details.name,
            deviceModel = details.model,
            publicKeyBase64 = details.publicKey,
            capabilities = "P2P,ENC,WIFI_DIRECT,LAN",
            appVersion = 1
        )
    }

    @Synchronized
    override fun stopBroadcasting() {
        broadcast = null
        bumpReports?.cancel()
        bleAdvertiser.stopAdvertising()
    }
}
