package com.android.airlink.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.android.airlink.core.logging.AirLinkLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Sender-side signalling over BLE GATT.
 *
 * Connects to the receiver's GATT server, negotiates a large MTU, subscribes to the
 * connection-info characteristic, writes a connect-request to the control characteristic, and
 * waits for the receiver to publish the credentials of the Wi-Fi Direct group it just created.
 *
 * Credentials are picked up through two redundant paths so a lost or truncated notification can
 * never wedge the handshake:
 *  1. Notification fast-path (parsed directly, or triggering an immediate read).
 *  2. A polling read of the characteristic every [POLL_INTERVAL_MS] after the request is sent.
 */
@Singleton
class BleSignalClient @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter = bluetoothManager?.adapter

    data class GroupCredentials(
        val ssid: String,
        val passphrase: String,
        val host: String,
        val port: Int
    )

    companion object {
        private const val TAG = "BleSignalClient"
        private const val ATTEMPT_TIMEOUT_MS = 30_000L
        private const val POLL_INTERVAL_MS = 1_500L
        private const val MAX_ATTEMPTS = 2
        private const val RETRY_DELAY_MS = 800L
    }

    /**
     * Asks the peer at [bleAddress] to host a Wi-Fi Direct group and returns its credentials, or
     * null if all attempts time out or fail.
     */
    suspend fun requestGroup(bleAddress: String, myId: String, myName: String): GroupCredentials? {
        for (attempt in 1..MAX_ATTEMPTS) {
            AirLinkLogger.i(TAG, "Signalling attempt $attempt/$MAX_ATTEMPTS to $bleAddress")
            val creds = attemptRequestGroup(bleAddress, myId, myName)
            if (creds != null) return creds
            // An immediate reconnect usually fails the same way; let the Bluetooth stack settle.
            if (attempt < MAX_ATTEMPTS) delay(RETRY_DELAY_MS)
        }
        AirLinkLogger.e(TAG, "All signalling attempts to $bleAddress failed")
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun attemptRequestGroup(
        bleAddress: String,
        myId: String,
        myName: String
    ): GroupCredentials? {
        val remote = try {
            adapter?.getRemoteDevice(bleAddress)
        } catch (e: Exception) {
            AirLinkLogger.e(TAG, "Invalid BLE address $bleAddress", e)
            null
        } ?: return null

        // Unique token for this attempt: credentials are only accepted if they echo it back,
        // which rejects stale publishes left over from a previous session's group.
        val nonce = java.util.UUID.randomUUID().toString().substring(0, 8)

        val requestJson = JSONObject().apply {
            put("id", myId)
            put("name", myName)
            put("nonce", nonce)
        }.toString().toByteArray(Charsets.UTF_8)

        val handler = Handler(Looper.getMainLooper())
        val done = AtomicBoolean(false)
        var gatt: BluetoothGatt? = null

        return try {
            withTimeoutOrNull(ATTEMPT_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    fun finish(result: GroupCredentials?) {
                        if (done.compareAndSet(false, true)) {
                            handler.removeCallbacksAndMessages(null)
                            try {
                                if (cont.isActive) cont.resume(result)
                            } catch (_: IllegalStateException) {
                            }
                        }
                    }

                    val callback = object : BluetoothGattCallback() {

                        private fun connInfoChar(g: BluetoothGatt): BluetoothGattCharacteristic? =
                            g.getService(BleAdvertiser.SERVICE_UUID)
                                ?.getCharacteristic(BleAdvertiser.CONNINFO_CHAR_UUID)

                        override fun onConnectionStateChange(g: BluetoothGatt?, status: Int, newState: Int) {
                            if (newState == BluetoothProfile.STATE_CONNECTED) {
                                // Negotiate a larger MTU first so the (~120 byte) group-credential
                                // payload isn't truncated to the default 20-byte ATT payload.
                                AirLinkLogger.d(TAG, "Signalling GATT connected (status=$status), requesting MTU")
                                if (g?.requestMtu(517) != true) {
                                    g?.discoverServices()
                                }
                            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                                AirLinkLogger.w(TAG, "Signalling GATT disconnected (status=$status)")
                                finish(null)
                            }
                        }

                        override fun onMtuChanged(g: BluetoothGatt?, mtu: Int, status: Int) {
                            AirLinkLogger.d(TAG, "MTU negotiated: $mtu (status=$status), discovering services")
                            g?.discoverServices()
                        }

                        override fun onServicesDiscovered(g: BluetoothGatt?, status: Int) {
                            if (g == null || status != BluetoothGatt.GATT_SUCCESS) {
                                AirLinkLogger.w(TAG, "Service discovery failed: status=$status")
                                finish(null)
                                return
                            }
                            val connInfo = connInfoChar(g)
                            if (connInfo == null) {
                                AirLinkLogger.w(TAG, "Conn-info characteristic not found on peer")
                                finish(null)
                                return
                            }
                            // Subscribe to notifications, then (in onDescriptorWrite) send the request.
                            g.setCharacteristicNotification(connInfo, true)
                            val cccd = connInfo.getDescriptor(BleAdvertiser.CCCD_UUID)
                            if (cccd != null) {
                                writeDescriptorCompat(g, cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                            } else {
                                writeControlRequest(g)
                            }
                        }

                        override fun onDescriptorWrite(g: BluetoothGatt?, descriptor: BluetoothGattDescriptor?, status: Int) {
                            if (descriptor?.uuid == BleAdvertiser.CCCD_UUID && g != null) {
                                writeControlRequest(g)
                            }
                        }

                        override fun onCharacteristicWrite(g: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?, status: Int) {
                            if (characteristic?.uuid == BleAdvertiser.CONTROL_CHAR_UUID && g != null) {
                                AirLinkLogger.i(TAG, "Connect request delivered (status=$status), waiting for group credentials")
                                schedulePoll(g)
                            }
                        }

                        // Notification fast-path (pre-Android 13 callback).
                        @Deprecated("Deprecated in Java")
                        override fun onCharacteristicChanged(g: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?) {
                            @Suppress("DEPRECATION")
                            val value = characteristic?.value
                            if (!tryParse(value) && g != null) readConnInfo(g)
                        }

                        // Notification fast-path (Android 13+ callback).
                        override fun onCharacteristicChanged(
                            g: BluetoothGatt,
                            characteristic: BluetoothGattCharacteristic,
                            value: ByteArray
                        ) {
                            if (!tryParse(value)) readConnInfo(g)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onCharacteristicRead(g: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?, status: Int) {
                            @Suppress("DEPRECATION")
                            val value = characteristic?.value
                            if (g != null && characteristic != null) handleRead(g, characteristic, value, status)
                        }

                        override fun onCharacteristicRead(
                            g: BluetoothGatt,
                            characteristic: BluetoothGattCharacteristic,
                            value: ByteArray,
                            status: Int
                        ) {
                            handleRead(g, characteristic, value, status)
                        }

                        private fun handleRead(
                            g: BluetoothGatt,
                            characteristic: BluetoothGattCharacteristic,
                            value: ByteArray?,
                            status: Int
                        ) {
                            if (characteristic.uuid != BleAdvertiser.CONNINFO_CHAR_UUID) return
                            if (status == BluetoothGatt.GATT_SUCCESS && tryParse(value)) return
                            // Not published yet (or read failed) — poll again shortly.
                            schedulePoll(g)
                        }

                        private fun schedulePoll(g: BluetoothGatt) {
                            if (done.get()) return
                            handler.postDelayed({ readConnInfo(g) }, POLL_INTERVAL_MS)
                        }

                        private fun readConnInfo(g: BluetoothGatt) {
                            if (done.get()) return
                            val characteristic = connInfoChar(g)
                            if (characteristic == null) {
                                finish(null)
                                return
                            }
                            if (!g.readCharacteristic(characteristic)) {
                                // GATT busy with another operation — retry on the next poll tick.
                                schedulePoll(g)
                            }
                        }

                        private fun tryParse(value: ByteArray?): Boolean {
                            if (value == null || value.isEmpty()) return false
                            return try {
                                val json = JSONObject(String(value, Charsets.UTF_8))
                                // Reject credentials from an older request — they may describe a
                                // group that no longer exists (or has a rotated passphrase).
                                if (json.optString("nonce") != nonce) return false
                                val creds = GroupCredentials(
                                    ssid = json.getString("ssid"),
                                    passphrase = json.getString("passphrase"),
                                    host = json.optString("host", "192.168.49.1"),
                                    port = json.optInt("port", 8888)
                                )
                                AirLinkLogger.i(TAG, "Received group credentials: ssid=${creds.ssid}")
                                finish(creds)
                                true
                            } catch (_: Exception) {
                                false
                            }
                        }

                        @SuppressLint("MissingPermission")
                        private fun writeControlRequest(g: BluetoothGatt) {
                            val control = g.getService(BleAdvertiser.SERVICE_UUID)
                                ?.getCharacteristic(BleAdvertiser.CONTROL_CHAR_UUID)
                            if (control == null) {
                                AirLinkLogger.w(TAG, "Control characteristic not found on peer")
                                finish(null)
                                return
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                g.writeCharacteristic(control, requestJson, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                            } else {
                                @Suppress("DEPRECATION")
                                control.value = requestJson
                                @Suppress("DEPRECATION")
                                g.writeCharacteristic(control)
                            }
                        }

                        @SuppressLint("MissingPermission")
                        private fun writeDescriptorCompat(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, payload: ByteArray) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                g.writeDescriptor(descriptor, payload)
                            } else {
                                @Suppress("DEPRECATION")
                                descriptor.value = payload
                                @Suppress("DEPRECATION")
                                g.writeDescriptor(descriptor)
                            }
                        }
                    }

                    gatt = remote.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
                    if (gatt == null) finish(null)

                    cont.invokeOnCancellation {
                        handler.removeCallbacksAndMessages(null)
                    }
                }
            }
        } finally {
            handler.removeCallbacksAndMessages(null)
            try { gatt?.disconnect() } catch (_: Exception) {}
            try { gatt?.close() } catch (_: Exception) {}
        }
    }
}
