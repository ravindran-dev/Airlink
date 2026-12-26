package com.android.airlink.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.android.airlink.core.logging.AirLinkLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class BleAdvertiser @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val bluetoothManager: BluetoothManager? = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private var advertiser: BluetoothLeAdvertiser? = null
    private var gattServer: BluetoothGattServer? = null

    private var advertiseCallback: AdvertiseCallback? = null
    private var isAdvertising = false

    // Current device metadata (served over the metadata characteristic).
    @Volatile private var metadataBytes: ByteArray = ByteArray(0)

    // Connection info (Wi-Fi Direct group credentials) to hand to a requesting sender.
    @Volatile private var connectionInfoBytes: ByteArray = ByteArray(0)

    // Centrals (senders) that subscribed to conn-info notifications, keyed by address.
    private val subscribers = ConcurrentHashMap<String, BluetoothDevice>()

    private val handler = Handler(Looper.getMainLooper())
    private var bumpCallback: AdvertiseCallback? = null
    private var bumpSequence = Random.nextInt().toByte()
    private val stopBump = Runnable { stopBumpBeacon() }

    // Emitted whenever a sender writes a connect-request to the control characteristic.
    private val _connectRequests = MutableSharedFlow<ConnectRequest>(extraBufferCapacity = 8)
    val connectRequests: SharedFlow<ConnectRequest> = _connectRequests.asSharedFlow()

    data class ConnectRequest(
        val senderId: String,
        val senderName: String,
        val bleAddress: String,
        // Echoed back in the published credentials so the sender can reject stale publishes.
        val nonce: String
    )

    companion object {
        private const val TAG = "BleAdvertiser"
        private const val BUMP_BEACON_MS = 1_000L
        val SERVICE_UUID: UUID = UUID.fromString("8f3d0001-cafe-4b35-86f1-ec46ffb088b9")
        val METADATA_CHAR_UUID: UUID = UUID.fromString("8f3d0002-cafe-4b35-86f1-ec46ffb088b9")
        // Sender -> receiver: "I want to send you files" (JSON: {id, name}).
        val CONTROL_CHAR_UUID: UUID = UUID.fromString("8f3d0003-cafe-4b35-86f1-ec46ffb088b9")
        // Receiver -> sender: Wi-Fi Direct group credentials (JSON: {ssid, passphrase, host, port}).
        val CONNINFO_CHAR_UUID: UUID = UUID.fromString("8f3d0004-cafe-4b35-86f1-ec46ffb088b9")
        // Standard Client Characteristic Configuration Descriptor.
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    @SuppressLint("MissingPermission")
    fun startAdvertising(
        deviceId: String,
        deviceName: String,
        deviceModel: String,
        publicKeyBase64: String,
        capabilities: String,
        appVersion: Int
    ): Boolean {
        if (isAdvertising) return true

        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            AirLinkLogger.w(TAG, "Bluetooth is disabled or not supported")
            return false
        }

        advertiser = adapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            AirLinkLogger.w(TAG, "BLE Advertising not supported on this device")
            return false
        }

        // 1. Prepare JSON Device Metadata
        val metadataJson = JSONObject().apply {
            put("id", deviceId)
            put("name", deviceName)
            put("model", deviceModel)
            put("publicKey", publicKeyBase64)
            put("capabilities", capabilities)
            put("version", appVersion)
        }.toString()

        metadataBytes = metadataJson.toByteArray(Charsets.UTF_8)

        // 2. Set up BLE GATT Server
        gattServer = try {
            bluetoothManager?.openGattServer(context, gattServerCallback)
        } catch (e: SecurityException) {
            AirLinkLogger.e(TAG, "Bluetooth permission missing, not advertising", e)
            return false
        }

        // 3. Add Service and Characteristics to GATT
        val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)

        service.addCharacteristic(
            BluetoothGattCharacteristic(
                METADATA_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            )
        )

        service.addCharacteristic(
            BluetoothGattCharacteristic(
                CONTROL_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
        )

        val connInfoChar = BluetoothGattCharacteristic(
            CONNINFO_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        connInfoChar.addDescriptor(
            BluetoothGattDescriptor(
                CCCD_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
        )
        service.addCharacteristic(connInfoChar)

        gattServer?.addService(service)

        // 4. Start LE Advertising
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .build()

        // The scan response has room for 13 bytes of name; more makes advertising fail outright.
        val shortName = truncateUtf8(deviceName, 10)
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()

        val scanResponse = AdvertiseData.Builder()
            .addServiceData(ParcelUuid(SERVICE_UUID), shortName)
            .build()

        advertiseCallback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                AirLinkLogger.i(TAG, "BLE advertising started successfully")
            }

            override fun onStartFailure(errorCode: Int) {
                AirLinkLogger.e(TAG, "BLE advertising failed with error code: $errorCode")
                isAdvertising = false
                stopAdvertising()
            }
        }

        // Set before the asynchronous callback, so a second call can't open another GATT server.
        isAdvertising = true
        try {
            advertiser?.startAdvertising(settings, data, scanResponse, advertiseCallback)
        } catch (e: SecurityException) {
            AirLinkLogger.e(TAG, "Bluetooth permission missing, not advertising", e)
            stopAdvertising()
            return false
        }
        return true
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice?, status: Int, newState: Int) {
            AirLinkLogger.d(TAG, "GATT connection state change: device=${device?.address}, status=$status, newState=$newState")
            if (newState == BluetoothProfile.STATE_DISCONNECTED && device != null) {
                subscribers.remove(device.address)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice?,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic?
        ) {
            val source = when (characteristic?.uuid) {
                METADATA_CHAR_UUID -> metadataBytes
                CONNINFO_CHAR_UUID -> connectionInfoBytes
                else -> {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null)
                    return
                }
            }
            if (offset > source.size) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
                return
            }
            val chunk = source.copyOfRange(offset, source.size)
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, chunk)
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice?,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic?,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (characteristic?.uuid == CONTROL_CHAR_UUID && value != null && device != null) {
                handleConnectRequest(device, value)
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
                }
            } else if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWriteRequest(
            device: BluetoothDevice?,
            requestId: Int,
            descriptor: BluetoothGattDescriptor?,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (descriptor?.uuid == CCCD_UUID && device != null) {
                val enable = value != null && value.isNotEmpty() && value[0].toInt() != 0
                if (enable) subscribers[device.address] = device else subscribers.remove(device.address)
                AirLinkLogger.d(TAG, "Conn-info notifications ${if (enable) "enabled" else "disabled"} for ${device.address}")
                // Note: deliberately no push of existing credentials here — credentials are only
                // valid for the request nonce they answer, so stale publishes are never sent.
            }
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
            }
        }
    }

    private fun handleConnectRequest(device: BluetoothDevice, value: ByteArray) {
        try {
            val json = JSONObject(String(value, Charsets.UTF_8))
            val request = ConnectRequest(
                senderId = json.optString("id"),
                senderName = json.optString("name"),
                bleAddress = device.address,
                nonce = json.optString("nonce")
            )
            AirLinkLogger.i(TAG, "Incoming connect request from ${request.senderName} (${request.bleAddress})")
            _connectRequests.tryEmit(request)
        } catch (e: Exception) {
            AirLinkLogger.e(TAG, "Failed to parse connect request", e)
        }
    }

    /** Clears previously published credentials (e.g. before hosting a fresh group). */
    fun clearConnectionInfo() {
        connectionInfoBytes = ByteArray(0)
    }

    /**
     * Publishes the hosted Wi-Fi Direct group credentials and notifies subscribed senders so they
     * can immediately join the group.
     */
    @SuppressLint("MissingPermission")
    fun publishConnectionInfo(ssid: String, passphrase: String, host: String, port: Int, nonce: String) {
        val json = JSONObject().apply {
            put("ssid", ssid)
            put("passphrase", passphrase)
            put("host", host)
            put("port", port)
            // Echo the sender's request nonce so it can reject credentials from an older session.
            put("nonce", nonce)
        }.toString()
        connectionInfoBytes = json.toByteArray(Charsets.UTF_8)

        val server = gattServer ?: return
        val characteristic = server.getService(SERVICE_UUID)?.getCharacteristic(CONNINFO_CHAR_UUID) ?: return

        subscribers.values.forEach { device ->
            try {
                notifyConnInfo(server, device, characteristic, connectionInfoBytes)
            } catch (e: Exception) {
                AirLinkLogger.w(TAG, "Failed to notify ${device.address}: ${e.message}")
            }
        }
        AirLinkLogger.i(TAG, "Published connection info to ${subscribers.size} subscriber(s)")
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun notifyConnInfo(
        server: BluetoothGattServer,
        device: BluetoothDevice,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            server.notifyCharacteristicChanged(device, characteristic, false, payload)
        } else {
            characteristic.value = payload
            server.notifyCharacteristicChanged(device, characteristic, false)
        }
    }

    /**
     * Tells nearby phones for a moment that this one felt a bump. Runs beside the normal
     * advertising; a phone that can't do both only loses this hint.
     */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun announceBump(deviceId: String) {
        if (!isAdvertising) return
        stopBumpBeacon()
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(false)
            .build()
        val beacon = BumpBeacon(BumpBeacon.keyFor(deviceId), ++bumpSequence)
        val data = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(BumpBeacon.SERVICE_UUID))
            .addManufacturerData(BumpBeacon.MANUFACTURER_ID, beacon.toBytes())
            .build()
        val callback = object : AdvertiseCallback() {
            override fun onStartFailure(errorCode: Int) {
                AirLinkLogger.w(TAG, "Bump beacon failed with error code: $errorCode")
            }
        }
        bumpCallback = callback
        try {
            advertiser?.startAdvertising(settings, data, callback)
        } catch (e: Exception) {
            AirLinkLogger.w(TAG, "Could not announce the bump: ${e.message}")
        }
        handler.postDelayed(stopBump, BUMP_BEACON_MS)
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    private fun stopBumpBeacon() {
        handler.removeCallbacks(stopBump)
        val callback = bumpCallback ?: return
        bumpCallback = null
        try {
            advertiser?.stopAdvertising(callback)
        } catch (e: Exception) {
            AirLinkLogger.w(TAG, "Error stopping the bump beacon: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAdvertising() {
        stopBumpBeacon()
        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (e: Exception) {
            AirLinkLogger.w(TAG, "Error stopping BLE advertiser: ${e.message}")
        }
        advertiseCallback = null
        isAdvertising = false
        subscribers.clear()
        connectionInfoBytes = ByteArray(0)

        try {
            gattServer?.clearServices()
            gattServer?.close()
        } catch (e: Exception) {
            AirLinkLogger.w(TAG, "Error closing GATT Server: ${e.message}")
        }
        gattServer = null
        AirLinkLogger.i(TAG, "BLE Advertising and GATT Server stopped")
    }
}
