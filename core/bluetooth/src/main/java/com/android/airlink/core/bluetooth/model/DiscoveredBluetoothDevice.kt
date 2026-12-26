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

/**
 * Phones change their BLE address regularly, so one phone can briefly appear under two. Keeps the
 * most recently seen entry for each phone, closest first.
 */
internal fun latestPerDevice(devices: Collection<DiscoveredBluetoothDevice>): List<DiscoveredBluetoothDevice> =
    devices
        .sortedByDescending { it.lastSeen }
        .distinctBy { it.id }
        .sortedByDescending { it.rssi }
