package com.android.airlink.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.android.airlink.core.bluetooth.model.DiscoveredBluetoothDevice
import com.android.airlink.core.bluetooth.model.latestPerDevice
import com.android.airlink.core.logging.AirLinkLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BleScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val bluetoothManager: BluetoothManager? = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private var scanner: BluetoothLeScanner? = null
    
    private val _discoveredDevices = MutableStateFlow<List<DiscoveredBluetoothDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredBluetoothDevice>> = _discoveredDevices.asStateFlow()

    private val lastBumps = ConcurrentHashMap<String, Byte>()
    private val _bumpedDeviceIds = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** IDs of discovered phones, each emitted once whenever that phone says it felt a bump. */
    val bumpedDeviceIds: SharedFlow<String> = _bumpedDeviceIds.asSharedFlow()

    private val deviceCache = ConcurrentHashMap<String, DiscoveredBluetoothDevice>()
    private val retryAfter = ConcurrentHashMap<String, Long>()
    private val gattConnections = ConcurrentHashMap<String, BluetoothGatt>()
    private var scanCallback: ScanCallback? = null
    
    private var isScanning = false
    private var scanScope: CoroutineScope? = null
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private const val TAG = "BleScanner"
        private const val DEVICE_TIMEOUT_MS = 12000L // 12 seconds timeout to disappear
        private const val CLEANUP_INTERVAL_MS = 4000L
        private const val RESOLVE_TIMEOUT_MS = 10_000L
        private const val RESOLVE_RETRY_MS = 2_000L
    }

    @SuppressLint("MissingPermission")
    fun startScanning(): Boolean {
        if (isScanning) return true
        
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            AirLinkLogger.w(TAG, "Bluetooth is disabled or not supported")
            return false
        }

        scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            AirLinkLogger.w(TAG, "BLE Scanning not supported on this device")
            return false
        }

        isScanning = true
        deviceCache.clear()
        _discoveredDevices.value = emptyList()
        scanScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

        // Start background cache cleaner
        startCacheCleaner()

        val filters = listOf(
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(BleAdvertiser.SERVICE_UUID))
                .build(),
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(BumpBeacon.SERVICE_UUID))
                .build()
        )

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                result?.let { handleScanResult(it) }
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                results?.forEach { handleScanResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                AirLinkLogger.e(TAG, "Scan failed with error code: $errorCode")
                // Clears the scan state, so the next startScanning() really starts one.
                handler.post { stopScanning() }
            }
        }

        try {
            scanner?.startScan(filters, settings, scanCallback)
        } catch (e: SecurityException) {
            AirLinkLogger.e(TAG, "Bluetooth permission missing, not scanning", e)
            stopScanning()
            return false
        }
        AirLinkLogger.i(TAG, "BLE Scanning started successfully")
        return true
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        // A bump beacon comes from its own address, so it must not be taken for another phone.
        val record = result.scanRecord
        if (record?.serviceUuids?.contains(ParcelUuid(BumpBeacon.SERVICE_UUID)) == true) {
            BumpBeacon.parse(record.getManufacturerSpecificData(BumpBeacon.MANUFACTURER_ID))?.let(::handleBump)
            return
        }

        val device = result.device
        val address = device.address
        val rssi = result.rssi

        val cached = deviceCache[address]
        if (cached != null) {
            // If already fully resolved, just update RSSI and last seen timestamp
            deviceCache[address] = cached.copy(rssi = rssi, lastSeen = System.currentTimeMillis())
            updateState()
            return
        }

        // If we see a new device, we need to connect via GATT and read the complete profile
        if (gattConnections.containsKey(address)) return // Connection already in progress
        if (System.currentTimeMillis() < (retryAfter[address] ?: 0L)) return
        // Pushed back again on every attempt, so an unreachable phone isn't retried on every scan result.
        retryAfter[address] = System.currentTimeMillis() + RESOLVE_RETRY_MS

        AirLinkLogger.d(TAG, "Discovered new AirLink device: $address, resolving GATT metadata...")
        
        // Connect to GATT server
        val callback = object : BluetoothGattCallback() {
            private val outputStream = ByteArrayOutputStream()
            private var offset = 0

            override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    AirLinkLogger.d(TAG, "GATT connected to $address, discovering services...")
                    gatt?.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    AirLinkLogger.d(TAG, "GATT disconnected from $address")
                    gattConnections.remove(address)
                    gatt?.close()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    val service = gatt?.getService(BleAdvertiser.SERVICE_UUID)
                    val char = service?.getCharacteristic(BleAdvertiser.METADATA_CHAR_UUID)
                    if (char != null) {
                        AirLinkLogger.d(TAG, "Characteristic found, reading first chunk...")
                        offset = 0
                        outputStream.reset()
                        gatt.readCharacteristic(char)
                    } else {
                        AirLinkLogger.w(TAG, "AirLink characteristic not found on GATT server")
                        gatt?.disconnect()
                    }
                } else {
                    AirLinkLogger.w(TAG, "GATT Service discovery failed: $status")
                    gatt?.disconnect()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt?,
                characteristic: BluetoothGattCharacteristic?,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS && characteristic != null) {
                    val value = characteristic.value
                    if (value == null || value.isEmpty()) {
                        // Done reading metadata
                        parseAndCacheMetadata(address, outputStream.toByteArray(), rssi)
                        gatt?.disconnect()
                    } else {
                        outputStream.write(value)
                        offset += value.size
                        // Unfortunately, BLE read API doesn't support direct offset updates on read.
                        // However, on Android standard BLE GATT client, the read characteristic retrieves the whole value
                        // if MTU allows, or we can just parse it if it fits in one MTU.
                        // To be safe, if we received the entire payload, we parse it. Since our payload is ~200 bytes,
                        // we can request MTU of 512 bytes on connect, or we can read it directly.
                        // Let's check: most devices fit JSON within 200-300 bytes. If we read it and it's valid JSON, we parse.
                        try {
                            val str = String(outputStream.toByteArray(), Charsets.UTF_8)
                            JSONObject(str) // Check if complete JSON
                            parseAndCacheMetadata(address, outputStream.toByteArray(), rssi)
                            gatt?.disconnect()
                        } catch (e: Exception) {
                            // Incomplete JSON or other error, let's disconnect or retry
                            // Usually, onCharacteristicRead retrieves the entire characteristic value automatically.
                            // So we can assume it's done.
                            parseAndCacheMetadata(address, outputStream.toByteArray(), rssi)
                            gatt?.disconnect()
                        }
                    }
                } else {
                    AirLinkLogger.w(TAG, "GATT Read failed: status=$status")
                    gatt?.disconnect()
                }
            }
        }

        val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        gatt?.let {
            gattConnections[address] = it
            // Some stacks never report a failed connection; without this the phone stays unseen.
            handler.postDelayed({
                if (gattConnections.remove(address, it)) {
                    it.disconnect()
                    it.close()
                }
            }, RESOLVE_TIMEOUT_MS)
        }
    }

    private fun handleBump(beacon: BumpBeacon) {
        val id = deviceCache.values.firstOrNull { BumpBeacon.keyFor(it.id) == beacon.phoneKey }?.id ?: return
        // The same beacon is received many times.
        if (lastBumps.put(beacon.phoneKey, beacon.sequence) != beacon.sequence) _bumpedDeviceIds.tryEmit(id)
    }

    private fun parseAndCacheMetadata(address: String, data: ByteArray, rssi: Int) {
        try {
            val jsonStr = String(data, Charsets.UTF_8).trim()
            val json = JSONObject(jsonStr)
            
            val device = DiscoveredBluetoothDevice(
                id = json.getString("id"),
                name = json.getString("name"),
                model = json.getString("model"),
                publicKeyBase64 = json.getString("publicKey"),
                capabilities = json.getString("capabilities"),
                appVersion = json.getInt("version"),
                deviceAddress = address,
                rssi = rssi,
                lastSeen = System.currentTimeMillis()
            )

            deviceCache[address] = device
            updateState()
            AirLinkLogger.i(TAG, "Successfully resolved metadata for: ${device.name} ($address)")
        } catch (e: Exception) {
            AirLinkLogger.e(TAG, "Failed to parse metadata JSON: ${String(data)}", e)
        }
    }

    private fun updateState() {
        scanScope?.launch {
            _discoveredDevices.value = latestPerDevice(deviceCache.values)
        }
    }

    private fun startCacheCleaner() {
        scanScope?.launch {
            while (isActive && isScanning) {
                delay(CLEANUP_INTERVAL_MS)
                val now = System.currentTimeMillis()
                var changed = false
                
                deviceCache.forEach { (address, device) ->
                    if (now - device.lastSeen > DEVICE_TIMEOUT_MS) {
                        AirLinkLogger.d(TAG, "Device timed out (disappeared): ${device.name} ($address)")
                        deviceCache.remove(address)
                        changed = true
                    }
                }
                
                if (changed) {
                    updateState()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        if (!isScanning) return
        
        isScanning = false
        scanScope?.cancel()
        scanScope = null

        try {
            scanner?.stopScan(scanCallback)
        } catch (e: Exception) {
            AirLinkLogger.w(TAG, "Error stopping BLE scanner: ${e.message}")
        }
        scanCallback = null

        gattConnections.forEach { (address, gatt) ->
            try {
                gatt.disconnect()
                gatt.close()
            } catch (e: Exception) {
                AirLinkLogger.w(TAG, "Error closing GATT for $address: ${e.message}")
            }
        }
        gattConnections.clear()
        retryAfter.clear()
        deviceCache.clear()
        _discoveredDevices.value = emptyList()
        AirLinkLogger.i(TAG, "BLE Scanning stopped")
    }
}
