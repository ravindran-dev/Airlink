package com.android.airlink.core.wifi

import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo

data class WifiDirectState(
    val isEnabled: Boolean = false,
    val peers: List<WifiP2pDevice> = emptyList(),
    val connectionInfo: WifiP2pInfo? = null,
    val groupOwnerAddress: String? = null,
    val isGroupOwner: Boolean = false,
    val isConnected: Boolean = false,
    // Credentials of the hosted Wi-Fi Direct group (only populated on the group owner).
    // These are shared with the sender over BLE so it can join the group as a station.
    val groupSsid: String? = null,
    val groupPassphrase: String? = null
)
