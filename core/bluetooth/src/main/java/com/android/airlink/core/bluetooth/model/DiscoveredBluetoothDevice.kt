package com.android.airlink.core.bluetooth.model

data class DiscoveredBluetoothDevice(
    val id: String,
    val name: String,
    val model: String,
    val publicKeyBase64: String,
    val capabilities: String,
    val appVersion: Int,
    val deviceAddress: String,
    val rssi: Int,
    val lastSeen: Long = System.currentTimeMillis()
)
