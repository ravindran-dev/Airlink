package com.android.airlink.domain.model

data class Device(
    val id: String,
    val name: String,
    val model: String,
    val publicKeyBase64: String,
    val capabilities: String,
    val appVersion: Int,
    val ipAddress: String? = null,
    val port: Int? = null,
    val connectionType: ConnectionType = ConnectionType.UNKNOWN,
    // BLE hardware (MAC) address used to reach this device's GATT server for connection signalling.
    val bleAddress: String? = null,
    // Latest BLE signal strength in dBm; higher (closer to 0) means physically closer.
    val rssi: Int? = null
)

enum class ConnectionType {
    BLE,
    WIFI_DIRECT,
    LOCAL_WIFI,
    UNKNOWN
}
